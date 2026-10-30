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
import com.example.mini_project.security.CryptoManager
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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
        const val ACK_E2E_PREFIX = "E2E_DELIVERED:"
        const val ACK_HOP_PREFIX = "HOP_ACK:"
        // Legacy payload from older builds that reused the data UUID for ACK
        private const val LEGACY_E2E_PAYLOAD = "E2E_DELIVERED"
        // Beacon range exceeds GATT range: after a direct-write failure the
        // "direct" edge is distrusted for this long so traffic relays instead.
        const val DIRECT_COOLDOWN_MS = 60_000L
    }

    /** Trek crypto supplied by the ViewModel (null = plaintext, e.g. tests). */
    var cryptoProvider: (() -> CryptoManager?)? = null

    private val directCooldownUntil = ConcurrentHashMap<String, Long>()

    private fun isDirectCoolingDown(peerKey: String): Boolean =
        (directCooldownUntil[peerKey.trim()] ?: 0L) > System.currentTimeMillis()

    private fun noteDirectFailure(peerKey: String) {
        directCooldownUntil[peerKey.trim()] = System.currentTimeMillis() + DIRECT_COOLDOWN_MS
        Log.d(TAG, "[FWD] Direct link to '$peerKey' cooling down for ${DIRECT_COOLDOWN_MS / 1000}s")
    }

    /**
     * End-to-end protection: TEXT/SOS payloads are encrypted with the trek
     * passkey when one is set. Relays forward opaque bytes and never decrypt —
     * only the final destination reveals the plaintext. Control packets
     * (ACK/PEER_INFO/...) stay plaintext so routing keeps working.
     */
    private fun protectForSend(message: Message, raw: ByteArray): ByteArray {
        if (message.type != MessageType.TEXT && message.type != MessageType.SOS) return raw
        return try {
            cryptoProvider?.invoke()?.takeIf { it.isEncryptionEnabled }?.encrypt(raw) ?: raw
        } catch (e: Exception) {
            Log.w(TAG, "[FWD] Encrypt failed, sending plaintext: ${e.message}")
            raw
        }
    }

    private fun revealOnDelivery(type: MessageType, raw: ByteArray): ByteArray {
        if (type != MessageType.TEXT && type != MessageType.SOS) return raw
        return try {
            cryptoProvider?.invoke()?.decrypt(raw) ?: raw
        } catch (e: Exception) {
            raw
        }
    }

    private fun isImagePacket(type: MessageType): Boolean =
        type == MessageType.IMAGE_START || type == MessageType.IMAGE_CHUNK || type == MessageType.IMAGE_END

    /**
     * One image transfer reuses the same transfer UUID for START, every CHUNK
     * and END. Dedupe must therefore include the packet type and chunk index,
     * otherwise the receiver drops the whole image after the first packet.
     */
    private fun dedupeKey(packet: MeshPacket): String {
        val type = packet.header.type
        return if (isImagePacket(type)) {
            "${packet.header.messageId}:${type.ordinal}:${packet.header.sequenceNumber}"
        } else {
            packet.header.messageId.toString()
        }
    }

    var onMessageDeliveredLocally: ((Message) -> Unit)? = null
    var onMessageStatusUpdated: ((String, MessageStatus) -> Unit)? = null

    fun sendOutgoingMessage(message: Message, onComplete: (MessageStatus) -> Unit) {
        // Image content is chunked and scheduled separately; sending its local
        // file-path payload as a TEXT packet would corrupt the transfer.
        if (isImagePacket(message.type)) {
            Log.w(TAG, "[FWD] sendOutgoingMessage() called for image packet type ${message.type}, ignoring")
            onComplete(MessageStatus.FAILED)
            return
        }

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
                payload = protectForSend(message, message.payload.toByteArray(StandardCharsets.UTF_8))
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

        // Stale-beacon trap: a far peer heard via beacons looks "direct" but
        // GATT cannot reach it (beacon range > GATT range). If direct writes to
        // this destination recently failed, skip straight to relay.
        val destKey = (directPeer?.peerId ?: destinationId).trim()
        if (directAddress != null && !isDirectCoolingDown(destKey)) {
            // Direct Link Available (or can connect on-demand via GATT)
            val packet = MeshPacket.create(
                type = message.type,
                messageId = messageIdUuid,
                sourceId = localNodeId,
                destinationId = directPeer?.peerId ?: destinationId,
                trekId = message.trekId,
                ttl = message.ttl,
                priority = message.priority,
                payload = protectForSend(message, message.payload.toByteArray(StandardCharsets.UTF_8))
            )

            updateStatus(message.messageId, MessageStatus.SENDING)
            val packetSize = try { com.example.mini_project.ble.protocol.PacketSerializer.serialize(packet).size } catch (e: Exception) { -1 }
            Log.d(TAG, "[FWD] Direct send ${message.messageId} -> $directAddress (${packet.payload.size}B payload, ${packetSize}B on wire, ttl=${packet.header.ttl})")
            bleManager?.sendPacket(directAddress, packet) { success ->
                // GATT write success only means the radio accepted the bytes.
                // True DELIVERED comes later via E2E ACK from the destination.
                // Keep SENDING so Store-and-Forward retries until ACK or timeout.
                if (success) {
                    updateStatus(message.messageId, MessageStatus.SENDING)
                    Log.d(TAG, "[FWD] Direct GATT result ${message.messageId} -> $directAddress: gattOk=true (awaiting E2E ACK)")
                    onComplete(MessageStatus.SENDING)
                } else {
                    // Direct failed: cool the edge down and relay around it.
                    noteDirectFailure(destKey)
                    Log.d(TAG, "[FWD] Direct GATT to $directAddress failed, falling back to relay")
                    if (!sendViaRelay(message, messageIdUuid, excludeFirstHopTo = destKey, onComplete)) {
                        updateStatus(message.messageId, MessageStatus.RETRYING)
                        onComplete(MessageStatus.RETRYING)
                    }
                }
            } ?: run {
                updateStatus(message.messageId, MessageStatus.QUEUED)
                onComplete(MessageStatus.QUEUED)
            }
        } else {
            // No known address, or direct is cooling down: relay (possibly
            // excluding the stale direct first hop).
            val exclude = if (directAddress != null) destKey else null
            if (!sendViaRelay(message, messageIdUuid, excludeFirstHopTo = exclude, onComplete)) {
                // No Route Available -> Store and Forward
                Log.d(TAG, "[FWD] No route to $destinationId. Queuing for store-and-forward.")
                updateStatus(message.messageId, MessageStatus.QUEUED)
                onComplete(MessageStatus.QUEUED)
            }
        }
    }

    /**
     * Multi-hop send through the BFS next hop, optionally ignoring a first
     * hop known to be a stale direct edge. Returns false when no relay path
     * exists or has no usable address (caller queues instead).
     */
    private fun sendViaRelay(
        message: Message,
        messageIdUuid: UUID,
        excludeFirstHopTo: String?,
        onComplete: (MessageStatus) -> Unit
    ): Boolean {
        val route = BfsRouter.findShortestRoute(graph, localNodeId, message.destinationId, excludeFirstHopTo)
        if (route == null) return false
        val nextHopId = route.nextHopAfter(localNodeId)
        val nextHopPeer = nextHopId?.let { peerManager.getPeer(it) }
        val nextHopAddress = nextHopPeer?.bluetoothAddress
        if (nextHopAddress == null) {
            Log.d(TAG, "[FWD] Relay route ${route.path.joinToString(" -> ")} has no BT address, queuing")
            return false
        }
        val packet = MeshPacket.create(
            type = message.type,
            messageId = messageIdUuid,
            sourceId = localNodeId,
            destinationId = message.destinationId,
            trekId = message.trekId,
            ttl = message.ttl,
            priority = message.priority,
            payload = protectForSend(message, message.payload.toByteArray(StandardCharsets.UTF_8))
        )
        updateStatus(message.messageId, MessageStatus.SENDING)
        Log.d(TAG, "[FWD] Relay send ${message.messageId} via $nextHopId (route ${route.path.joinToString(" -> ")})")
        bleManager?.sendPacket(nextHopAddress, packet) { success ->
            val finalStatus = if (success) MessageStatus.FORWARDED else MessageStatus.RETRYING
            updateStatus(message.messageId, finalStatus)
            onComplete(finalStatus)
        }
        return true
    }

    fun processIncomingPacket(packet: MeshPacket, senderAddress: String): ForwardingResult {
        // 1. Integrity check
        if (!packet.isChecksumValid()) {
            Log.w(TAG, "[FWD] Dropping CORRUPTED packet from $senderAddress type=${packet.header.type} id=${packet.header.messageId} dest='${packet.header.destinationId}'")
            return ForwardingResult.CORRUPTED
        }

        // 2. ACK handling BEFORE duplicate filter.
        // Old builds reused the data UUID for ACK, which the sender had already
        // marked seen at send time -> ACK was always dropped as DUPLICATE.
        // New ACKs use a fresh UUID with payload "E2E_DELIVERED:<originalUuid>".
        if (packet.header.type == MessageType.ACK) {
            duplicateFilter.markSeen(packet.header.messageId)
            val payloadStr = try { String(packet.payload, StandardCharsets.UTF_8) } catch (e: Exception) { "" }
            val originalId: String? = when {
                payloadStr.startsWith(ACK_E2E_PREFIX) -> payloadStr.removePrefix(ACK_E2E_PREFIX).trim()
                payloadStr.startsWith(ACK_HOP_PREFIX) -> payloadStr.removePrefix(ACK_HOP_PREFIX).trim()
                payloadStr == LEGACY_E2E_PAYLOAD -> packet.header.messageId.toString()
                else -> packet.header.messageId.toString()
            }
            val isE2E = payloadStr.startsWith(ACK_E2E_PREFIX) || payloadStr == LEGACY_E2E_PAYLOAD
            val targetStatus = if (isE2E) MessageStatus.DELIVERED else MessageStatus.FORWARDED
            if (originalId != null && originalId.isNotBlank()) {
                // Only transition forward: never downgrade DELIVERED back to FORWARDED
                val current = try { messageRepository.getMessage(originalId)?.status } catch (e: Exception) { null }
                if (current != MessageStatus.DELIVERED) {
                    updateStatus(originalId, targetStatus)
                }
                Log.d(TAG, "[FWD] ACK ${if (isE2E) "E2E" else "HOP"} for $originalId from $senderAddress -> $targetStatus (was $current)")
            } else {
                Log.w(TAG, "[FWD] ACK with unparsable payload from $senderAddress: '$payloadStr'")
            }
            return ForwardingResult.DELIVERED_LOCALLY
        }

        val destination = packet.header.destinationId.trim()
        val sourceNorm = packet.header.sourceId.trim()
        val localTrimmed = localNodeId.trim()
        val destNorm = destination.uppercase()
        val localNorm = localTrimmed.uppercase()
        val isForMe = destNorm == localNorm ||
                destination.equals(localTrimmed, ignoreCase = true) ||
                destNorm.startsWith(localNorm) ||
                localNorm.startsWith(destNorm) ||
                destination == Message.BROADCAST_DESTINATION

        // 3. Loop prevention & duplicate filter (data packets only).
        // Idempotent receipts: a duplicate of a message we already delivered means
        // our original E2E ACK was lost (link flap) and the sender is retrying —
        // so re-send the ACK instead of silently dropping. This is what finally
        // flips the sender's hourglass to double-tick.
        if (!duplicateFilter.markSeen(dedupeKey(packet))) {
            if (isForMe && (packet.header.type == MessageType.TEXT || packet.header.type == MessageType.SOS) &&
                destination != Message.BROADCAST_DESTINATION
            ) {
                val alreadySaved = try {
                    messageRepository.getMessage(packet.header.messageId.toString())
                } catch (e: Exception) { null }
                if (alreadySaved != null) {
                    Log.d(TAG, "[FWD] Re-ACKing duplicate ${packet.header.messageId} to '$sourceNorm' (orig ACK lost)")
                    sendDeliveryAck(packet.header.sourceId, packet.header.messageId, packet.header.trekId)
                }
            } else {
                Log.d(TAG, "[FWD] Duplicate packet suppressed: ${packet.header.messageId} type=${packet.header.type}")
            }
            return ForwardingResult.DUPLICATE
        }

        // 4. TTL check
        if (packet.header.ttl <= 0) {
            Log.w(TAG, "[FWD] Dropping packet ${packet.header.messageId}: TTL exhausted")
            return ForwardingResult.TTL_EXPIRED
        }
        if (!isForMe) {
            Log.d(TAG, "[FWD] Not for me: dest='$destination' local='$localTrimmed' src='$sourceNorm' -> will relay")
        }

        if (isForMe) {
            // Local Delivery. Final destination reveals the E2E-encrypted
            // payload; relays never reach this branch for others' traffic.
            val payloadText = String(revealOnDelivery(packet.header.type, packet.payload), StandardCharsets.UTF_8)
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
                Log.d(TAG, "[FWD] Saved incoming ${packet.header.type} ${packet.header.messageId} from '$sourceNorm' (Rx TTL=${packet.header.ttl})")
            }
            onMessageDeliveredLocally?.invoke(incomingMessage)

            // Return End-to-End ACK back to source if unicast.
            // Image packets are acknowledged only once, after the whole image
            // has been reassembled and SHA-256 verified (see sendImageDeliveredAck).
            if (destination != Message.BROADCAST_DESTINATION &&
                packet.header.type != MessageType.PEER_INFO &&
                !isImagePacket(packet.header.type)
            ) {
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
                        Log.d(TAG, "[FWD] Relayed packet ${packet.header.messageId} to $nextHopId: gattOk=$success")
                        if (success) sendHopAckToPreviousHop(senderAddress, packet.header.messageId, packet.header.trekId)
                    }
                    return ForwardingResult.RELAYED
                } else {
                    Log.w(TAG, "[FWD] Relay route exists to '$destination' via '$nextHopId' but no BT address. Buffering ${packet.header.messageId}")
                }
            }

            // Cannot forward immediately -> Buffer in Store-and-Forward
            Log.d(TAG, "[FWD] Intermediate relay broken. Buffering packet ${packet.header.messageId}")
            return ForwardingResult.QUEUED_FOR_ROUTE
        }
    }

    /**
     * Called by the image layer after a full image was reassembled and its
     * SHA-256 verified. This is the only ACK for an image transfer; per-chunk
     * ACKs are intentionally not sent (they would flood the MEDIUM queue and
     * starve the LOW-priority chunks).
     */
    fun sendImageDeliveredAck(destinationId: String, transferId: UUID, trekId: String) {
        if (destinationId.isBlank() || destinationId == Message.BROADCAST_DESTINATION) return
        sendDeliveryAck(destinationId, transferId, trekId)
    }

    private fun sendDeliveryAck(destinationId: String, messageId: UUID, trekId: String) {
        // Fresh UUID so the sender's duplicate filter (which already contains the
        // data UUID marked at send time) does not drop this ACK as DUPLICATE.
        // Original data UUID is carried inside the payload.
        val ackPayload = "$ACK_E2E_PREFIX$messageId".toByteArray(StandardCharsets.UTF_8)
        val ackPacket = MeshPacket.create(
            type = MessageType.ACK,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = destinationId,
            trekId = trekId,
            priority = PacketPriority.MEDIUM,
            payload = ackPayload
        )

        val directPeer = peerManager.getPeer(destinationId)
        val directAddress = directPeer?.bluetoothAddress
            ?: if (BluetoothAdapter.checkBluetoothAddress(destinationId)) destinationId else null

        // Second attempt via the alternate GATT path: BleManager prefers client
        // write, so if direct fails, retry explicitly through the server-notify
        // path when the peer is also connected there (covers link flaps where
        // one direction of the link is stale).
        fun sendViaRelayFallback() {
            val route = BfsRouter.findShortestRoute(graph, localNodeId, destinationId)
            val nextHop = route?.nextHopAfter(localNodeId)?.let { peerManager.getPeer(it) }
            val nextHopAddress = nextHop?.bluetoothAddress
            if (nextHopAddress != null && nextHopAddress != directAddress) {
                bleManager?.sendPacket(nextHopAddress, ackPacket) { ok ->
                    Log.d(TAG, "[FWD] E2E ACK retry $messageId -> $destinationId via $nextHopAddress: gattOk=$ok")
                }
            } else if (nextHopAddress == null) {
                Log.w(TAG, "[FWD] No path for E2E ACK $messageId -> $destinationId, dropping ACK")
            }
        }

        if (directAddress != null) {
            bleManager?.sendPacket(directAddress, ackPacket) { ok ->
                Log.d(TAG, "[FWD] E2E ACK $messageId -> $destinationId via direct $directAddress: gattOk=$ok")
                if (!ok) sendViaRelayFallback()
            } ?: sendViaRelayFallback()
        } else {
            sendViaRelayFallback()
        }
    }

    private fun sendHopAckToPreviousHop(previousHopAddress: String, messageId: UUID, trekId: String) {
        // Hop-ACK goes straight back over the same BLE link, addressed to the
        // previous hop's node is unknown here (we only have its MAC), so send
        // directly by address with a fresh ACK UUID.
        if (!BluetoothAdapter.checkBluetoothAddress(previousHopAddress)) return
        val payload = "$ACK_HOP_PREFIX$messageId".toByteArray(StandardCharsets.UTF_8)
        // Destination field needs a valid node id; use source of relayed packet
        // routing is bypassed because we send directly by MAC via bleManager.
        val ackPacket = MeshPacket.create(
            type = MessageType.ACK,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = localNodeId,
            trekId = trekId,
            priority = PacketPriority.MEDIUM,
            payload = payload
        )
        try {
            // Send directly: BleManager.sendPacket routes by address; destinationId
            // inside is informational for hop-acks (original ID is in payload).
            bleManager?.sendPacket(previousHopAddress, ackPacket) { ok ->
                Log.d(TAG, "[FWD] HOP ACK $messageId -> $previousHopAddress: gattOk=$ok")
            }
        } catch (e: Exception) {
            Log.w(TAG, "[FWD] Failed to send HOP ACK: ${e.message}")
        }
    }

    private fun updateStatus(messageId: String, status: MessageStatus) {
        messageRepository.updateMessageStatus(messageId, status)
        onMessageStatusUpdated?.invoke(messageId, status)
    }
}
