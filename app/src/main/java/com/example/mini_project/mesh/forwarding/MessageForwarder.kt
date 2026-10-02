package com.example.mini_project.mesh.forwarding

import android.bluetooth.BluetoothAdapter
import android.util.Log
import com.example.mini_project.ble.BleManager
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.routing.BfsRouter
import com.example.mini_project.mesh.topology.TopologyGraph
import java.nio.charset.StandardCharsets
import java.util.UUID

enum class ForwardingResult {
    DELIVERED_LOCALLY,
    RELAYED,
    QUEUED_FOR_ROUTE,
    CORRUPTED,
    DUPLICATE,
    TTL_EXPIRED,
    DROPPED
}

class MessageForwarder(
    val localNodeId: String,
    val graph: TopologyGraph,
    val duplicateFilter: DuplicatePacketFilter,
    val messageRepository: MessageRepository,
    val peerManager: PeerManager,
    var bleManager: BleManager? = null
) {
    companion object {
        private const val TAG = "MessageForwarder"
    }

    var onMessageDeliveredLocally: ((Message) -> Unit)? = null
    var onMessageStatusUpdated: ((String, MessageStatus) -> Unit)? = null

    fun sendOutgoingMessage(message: Message, onComplete: (MessageStatus) -> Unit) {
        val messageIdUuid = try {
            UUID.fromString(message.messageId)
        } catch (e: Exception) {
            UUID.randomUUID()
        }

        duplicateFilter.markSeen(messageIdUuid)

        if (message.isBroadcast) {
            // Flood to all directly connected neighbors and discovered peers
            val packet = MeshPacket.create(
                type = message.type,
                messageId = messageIdUuid,
                sourceId = localNodeId,
                destinationId = Message.BROADCAST_DESTINATION,
                trekId = message.trekId,
                ttl = message.ttl,
                priority = message.priority,
                payload = message.payload.toByteArray(StandardCharsets.UTF_8)
            )

            val targets = (peerManager.getConnectedPeers() + peerManager.getAllPeers())
                .mapNotNull { it.bluetoothAddress }
                .distinct()

            if (targets.isNotEmpty()) {
                targets.forEach { address ->
                    bleManager?.sendPacket(address, packet) { success ->
                        Log.d(TAG, "[FWD] Broadcast sent to $address: $success")
                    }
                }
                updateStatus(message.messageId, MessageStatus.DELIVERED)
                onComplete(MessageStatus.DELIVERED)
            } else {
                updateStatus(message.messageId, MessageStatus.QUEUED)
                onComplete(MessageStatus.QUEUED)
            }
            return
        }

        // Unicast Destination
        val destinationId = message.destinationId
        val directPeer = peerManager.getPeer(destinationId)
        val directAddress = directPeer?.bluetoothAddress
            ?: if (BluetoothAdapter.checkBluetoothAddress(destinationId)) destinationId else null

        if (directAddress != null) {
            // Direct Link Available (or can connect on-demand via GATT)
            val packet = MeshPacket.create(
                type = message.type,
                messageId = messageIdUuid,
                sourceId = localNodeId,
                destinationId = directPeer?.peerId ?: destinationId,
                trekId = message.trekId,
                ttl = message.ttl,
                priority = message.priority,
                payload = message.payload.toByteArray(StandardCharsets.UTF_8)
            )

            updateStatus(message.messageId, MessageStatus.SENDING)
            bleManager?.sendPacket(directAddress, packet) { success ->
                val finalStatus = if (success) MessageStatus.DELIVERED else MessageStatus.FAILED
                updateStatus(message.messageId, finalStatus)
                onComplete(finalStatus)
            }
        } else {
            // Multi-Hop Path Resolution
            val route = BfsRouter.findShortestRoute(graph, localNodeId, destinationId)
            if (route != null) {
                val nextHopId = route.nextHopAfter(localNodeId)
                val nextHopPeer = nextHopId?.let { peerManager.getPeer(it) }
                val nextHopAddress = nextHopPeer?.bluetoothAddress

                if (nextHopAddress != null) {
                    val packet = MeshPacket.create(
                        type = message.type,
                        messageId = messageIdUuid,
                        sourceId = localNodeId,
                        destinationId = destinationId,
                        trekId = message.trekId,
                        ttl = message.ttl,
                        priority = message.priority,
                        payload = message.payload.toByteArray(StandardCharsets.UTF_8)
                    )

                    updateStatus(message.messageId, MessageStatus.SENDING)
                    bleManager?.sendPacket(nextHopAddress, packet) { success ->
                        val finalStatus = if (success) MessageStatus.FORWARDED else MessageStatus.RETRYING
                        updateStatus(message.messageId, finalStatus)
                        onComplete(finalStatus)
                    }
                } else {
                    updateStatus(message.messageId, MessageStatus.QUEUED)
                    onComplete(MessageStatus.QUEUED)
                }
            } else {
                // No Route Available -> Store and Forward
                Log.d(TAG, "[FWD] No route to $destinationId. Queuing for store-and-forward.")
                updateStatus(message.messageId, MessageStatus.QUEUED)
                onComplete(MessageStatus.QUEUED)
            }
        }
    }

    fun processIncomingPacket(packet: MeshPacket, senderAddress: String): ForwardingResult {
        // 1. Integrity check
        if (!packet.isChecksumValid()) {
            Log.w(TAG, "[FWD] Dropping corrupted packet from $senderAddress")
            return ForwardingResult.CORRUPTED
        }

        // 2. Loop prevention & duplicate filter
        if (!duplicateFilter.markSeen(packet.header.messageId)) {
            Log.d(TAG, "[FWD] Duplicate packet suppressed: ${packet.header.messageId}")
            return ForwardingResult.DUPLICATE
        }

        // 3. TTL check
        if (packet.header.ttl <= 0) {
            Log.w(TAG, "[FWD] Dropping packet ${packet.header.messageId}: TTL exhausted")
            return ForwardingResult.TTL_EXPIRED
        }

        val destination = packet.header.destinationId.trim()
        val localTrimmed = localNodeId.trim()
        val isForMe = destination.equals(localTrimmed, ignoreCase = true) ||
                destination.startsWith(localTrimmed, ignoreCase = true) ||
                localTrimmed.startsWith(destination, ignoreCase = true) ||
                destination == Message.BROADCAST_DESTINATION

        // Handle ACK packet
        if (packet.header.type == MessageType.ACK) {
            val ackMsgId = packet.header.messageId.toString()
            val isE2E = String(packet.payload, StandardCharsets.UTF_8) == "E2E_DELIVERED"
            val targetStatus = if (isE2E) MessageStatus.DELIVERED else MessageStatus.FORWARDED
            updateStatus(ackMsgId, targetStatus)
            return ForwardingResult.DELIVERED_LOCALLY
        }

        if (isForMe) {
            // Local Delivery
            val payloadText = String(packet.payload, StandardCharsets.UTF_8)
            val senderPeer = peerManager.getPeer(packet.header.sourceId)
            val senderName = senderPeer?.displayName ?: "Node-${packet.header.sourceId}"

            val incomingMessage = Message(
                messageId = packet.header.messageId.toString(),
                senderId = packet.header.sourceId,
                senderName = senderName,
                destinationId = destination,
                trekId = packet.header.trekId,
                type = packet.header.type,
                payload = payloadText,
                priority = packet.header.priority,
                ttl = packet.header.ttl.toInt(),
                status = MessageStatus.DELIVERED,
                hopCount = (Message.DEFAULT_TTL - packet.header.ttl.toInt()).coerceAtLeast(0),
                isOutgoing = false
            )

            // Only persist user messages (TEXT, SOS) to repository; skip control packets like PEER_INFO
            if (packet.header.type == MessageType.TEXT || packet.header.type == MessageType.SOS) {
                messageRepository.saveMessage(incomingMessage)
            }
            onMessageDeliveredLocally?.invoke(incomingMessage)

            // Return End-to-End ACK back to source if unicast
            if (destination != Message.BROADCAST_DESTINATION && packet.header.type != MessageType.PEER_INFO) {
                sendDeliveryAck(packet.header.sourceId, packet.header.messageId, packet.header.trekId)
            }

            // If broadcast packet, flood to other connected neighbors if TTL permits
            if (destination == Message.BROADCAST_DESTINATION) {
                val relayedPacket = packet.withDecrementedTtl()
                if (relayedPacket != null) {
                    val connectedPeers = peerManager.getConnectedPeers()
                    connectedPeers.forEach { peer ->
                        val addr = peer.bluetoothAddress
                        if (addr != null && addr != senderAddress && peer.peerId != packet.header.sourceId) {
                            bleManager?.sendPacket(addr, relayedPacket) {}
                        }
                    }
                }
            }

            return ForwardingResult.DELIVERED_LOCALLY
        } else {
            // Relay to next hop
            val relayedPacket = packet.withDecrementedTtl()
            if (relayedPacket == null) {
                Log.w(TAG, "[FWD] Dropped packet ${packet.header.messageId}: TTL expired upon decrement")
                return ForwardingResult.TTL_EXPIRED
            }

            val route = BfsRouter.findShortestRoute(graph, localNodeId, destination)
            if (route != null) {
                val nextHopId = route.nextHopAfter(localNodeId)
                val nextHopPeer = nextHopId?.let { peerManager.getPeer(it) }

                if (nextHopPeer != null && nextHopPeer.bluetoothAddress != null) {
                    bleManager?.sendPacket(nextHopPeer.bluetoothAddress, relayedPacket) { success ->
                        Log.d(TAG, "[FWD] Relayed packet ${packet.header.messageId} to $nextHopId: $success")
                    }
                    return ForwardingResult.RELAYED
                }
            }

            // Cannot forward immediately -> Buffer in Store-and-Forward
            Log.d(TAG, "[FWD] Intermediate relay broken. Buffering packet ${packet.header.messageId}")
            return ForwardingResult.QUEUED_FOR_ROUTE
        }
    }

    private fun sendDeliveryAck(destinationId: String, messageId: UUID, trekId: String) {
        val ackPayload = "E2E_DELIVERED".toByteArray(StandardCharsets.UTF_8)
        val ackPacket = MeshPacket.create(
            type = MessageType.ACK,
            messageId = messageId,
            sourceId = localNodeId,
            destinationId = destinationId,
            trekId = trekId,
            priority = PacketPriority.MEDIUM,
            payload = ackPayload
        )

        val directPeer = peerManager.getPeer(destinationId)
        val directAddress = directPeer?.bluetoothAddress
            ?: if (BluetoothAdapter.checkBluetoothAddress(destinationId)) destinationId else null

        if (directAddress != null) {
            bleManager?.sendPacket(directAddress, ackPacket) {}
        } else {
            val route = BfsRouter.findShortestRoute(graph, localNodeId, destinationId)
            val nextHop = route?.nextHopAfter(localNodeId)?.let { peerManager.getPeer(it) }
            val nextHopAddress = nextHop?.bluetoothAddress
            if (nextHopAddress != null) {
                bleManager?.sendPacket(nextHopAddress, ackPacket) {}
            }
        }
    }

    private fun updateStatus(messageId: String, status: MessageStatus) {
        messageRepository.updateMessageStatus(messageId, status)
        onMessageStatusUpdated?.invoke(messageId, status)
    }
}
