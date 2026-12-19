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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class ForwardingResult {
    DELIVERED_LOCALLY,
    RELAYED,
    QUEUED_FOR_ROUTE,
    CORRUPTED,
    DUPLICATE,
    TTL_EXPIRED,
    DECRYPTION_FAILED,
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
        const val RELAY_QUEUE_TTL_MS = 5 * 60 * 1000L
        const val MAX_RELAY_QUEUE_CAPACITY = 256
    }

    /**
     * Unified packet dispatcher: when set (e.g. from MainViewModel), all
     * outgoing and relayed traffic is routed through the PriorityPacketScheduler
     * queue with anti-starvation and BLE pacing. Null falls back to direct BleManager.
     */
    var packetDispatcher: ((targetAddress: String?, packet: MeshPacket, onComplete: (Boolean) -> Unit) -> Unit)? = null

    data class QueuedRelayPacket(
        val packet: MeshPacket,
        val senderAddress: String,
        val receivedAt: Long = System.currentTimeMillis()
    )

    private val relayQueue = ConcurrentHashMap<String, QueuedRelayPacket>()
    val relayQueueSize: Int get() = relayQueue.size

    internal fun dispatchPacket(
        targetAddress: String,
        packet: MeshPacket,
        onComplete: (Boolean) -> Unit
    ) {
        val dispatcher = packetDispatcher
        if (dispatcher != null) {
            dispatcher(targetAddress, packet, onComplete)
        } else if (bleManager != null) {
            bleManager?.sendPacket(targetAddress, packet, onComplete)
        } else {
            onComplete(false)
        }
    }

    internal fun bufferRelayPacket(
        packet: MeshPacket,
        senderAddress: String,
        receivedAt: Long = System.currentTimeMillis()
    ) {
        if (relayQueue.size >= MAX_RELAY_QUEUE_CAPACITY) {
            val oldest = relayQueue.entries.minByOrNull { it.value.receivedAt }
            oldest?.let { relayQueue.remove(it.key) }
        }
        val key = dedupeKey(packet)
        relayQueue[key] = QueuedRelayPacket(packet, senderAddress, receivedAt)
        Log.d(TAG, "[FWD] Buffered packet $key in store-and-forward relay queue (queue size: ${relayQueue.size})")
    }

    fun flushRelayQueue(now: Long = System.currentTimeMillis()) {
        if (relayQueue.isEmpty()) return
        val iterator = relayQueue.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val queued = entry.value
            val packet = queued.packet

            if (now - queued.receivedAt > RELAY_QUEUE_TTL_MS) {
                iterator.remove()
                Log.d(TAG, "[FWD] Pruned expired relay packet ${entry.key}")
                continue
            }

            val destination = packet.header.destinationId.trim()
            val route = BfsRouter.findShortestRoute(graph, localNodeId, destination)
            if (route != null) {
                val nextHopId = route.nextHopAfter(localNodeId)
                val nextHopPeer = nextHopId?.let { peerManager.getPeer(it) }
                val nextHopAddress = nextHopPeer?.bluetoothAddress
                if (nextHopAddress != null) {
                    iterator.remove()
                    Log.d(TAG, "[FWD] Flushing buffered relay packet ${entry.key} to $nextHopId")
                    dispatchPacket(nextHopAddress, packet) { success ->
                        Log.d(TAG, "[FWD] Buffered relay flush result for ${entry.key}: success=$success")
                        if (success) {
                            sendHopAckToPreviousHop(queued.senderAddress, packet.header.messageId, packet.header.trekId)
                        } else if (System.currentTimeMillis() - queued.receivedAt <= RELAY_QUEUE_TTL_MS) {
                            bufferRelayPacket(packet, queued.senderAddress, receivedAt = queued.receivedAt)
                        } else {
                            Log.d(TAG, "[FWD] Dropped expired relay packet ${entry.key} after failed flush")
                        }
                    }
                }
            }
        }
    }

    /** Legacy/global crypto supplied by callers (null = plaintext, e.g. tests). */
    var cryptoProvider: (() -> CryptoManager?)? = null

    /**
     * Trek-aware crypto. When present it takes precedence so queued messages
     * from an archived trek are never encrypted/decrypted with the key of the
     * currently active trek. General chat explicitly returns a no-key manager.
     */
    var cryptoProviderForTrek: ((String) -> CryptoManager?)? = null

    private val directCooldownUntil = ConcurrentHashMap<String, Long>()

    private data class ReverseHop(val address: String, val seenAt: Long)

    /**
     * Reverse path learned from data traffic: for a relayed message, the BLE
     * address it arrived from is the link an End-to-End ACK must travel back
     * through. Relying only on beacon/gossip topology failed whenever the graph
     * had not yet learned the reverse route even though the data itself had
     * just traversed it.
     */
    private val reverseHops = ConcurrentHashMap<String, ReverseHop>()

    /** Upper bound so long-running relays cannot grow this cache forever. */
    private val maxReverseHops = 2048
    private val reverseHopTtlMs = 10 * 60 * 1000L

    private fun isDirectCoolingDown(peerKey: String): Boolean =
        (directCooldownUntil[peerKey.trim()] ?: 0L) > System.currentTimeMillis()

    private fun noteDirectFailure(peerKey: String) {
        directCooldownUntil[peerKey.trim()] = System.currentTimeMillis() + DIRECT_COOLDOWN_MS
        Log.d(TAG, "[FWD] Direct link to '$peerKey' cooling down for ${DIRECT_COOLDOWN_MS / 1000}s")
    }

    private fun clearDirectFailure(peerKey: String) {
        directCooldownUntil.remove(peerKey.trim())
    }

    /**
     * The address a unicast data packet just arrived from, keyed by message ID.
     * E2E ACK relay prefers this concrete reverse link over BFS/topology state.
     */
    internal fun rememberReverseHop(messageId: String, address: String) {
        val key = messageId.trim()
        val hop = address.trim()
        if (key.isEmpty() || hop.isEmpty()) return
        val now = System.currentTimeMillis()
        reverseHops[key] = ReverseHop(hop, now)
        if (reverseHops.size >= maxReverseHops) pruneReverseHops(now)
    }

    /** @return the live reverse-link address for [messageId], or null if unknown/expired. */
    internal fun reverseHopFor(messageId: String): String? {
        val key = messageId.trim()
        val hop = reverseHops[key] ?: return null
        if (System.currentTimeMillis() - hop.seenAt > reverseHopTtlMs) {
            reverseHops.remove(key, hop)
            return null
        }
        return hop.address
    }

    private fun pruneReverseHops(now: Long) {
        reverseHops.entries.forEach { (key, hop) ->
            if (now - hop.seenAt > reverseHopTtlMs) reverseHops.remove(key, hop)
        }
        if (reverseHops.size >= maxReverseHops) {
            val overflow = reverseHops.size - maxReverseHops + 1
            reverseHops.entries
                .sortedBy { it.value.seenAt }
                .take(overflow)
                .forEach { reverseHops.remove(it.key, it.value) }
        }
    }

    /**
     * End-to-end protection: TEXT/SOS payloads are encrypted with the trek
     * passkey when one is set. Relays forward opaque bytes and never decrypt —
     * only the final destination reveals the plaintext. Control packets
     * (ACK/PEER_INFO/...) stay plaintext so routing keeps working.
     */
    private fun cryptoFor(trekId: String): CryptoManager? = try {
        cryptoProviderForTrek?.invoke(trekId) ?: cryptoProvider?.invoke()
    } catch (e: Exception) {
        Log.w(TAG, "[FWD] Crypto provider failed: ${e.message}")
        null
    }

    private fun protectForSend(message: Message, raw: ByteArray): ByteArray? {
        if (message.type != MessageType.TEXT && message.type != MessageType.SOS) return raw
        val crypto = cryptoFor(message.trekId) ?: return raw
        if (!crypto.isEncryptionEnabled) return raw
        return try {
            crypto.encrypt(raw)
        } catch (e: Exception) {
            Log.e(TAG, "[FWD] Encrypt failed for ${message.messageId}; failing closed: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun revealOnDelivery(type: MessageType, raw: ByteArray, trekId: String): ByteArray? {
        if (type != MessageType.TEXT && type != MessageType.SOS) return raw
        val crypto = cryptoFor(trekId) ?: return raw
        if (!crypto.isEncryptionEnabled) return raw
        return try {
            crypto.decrypt(raw)
        } catch (e: Exception) {
            Log.w(TAG, "[FWD] Decrypt threw for trek '$trekId': ${e.javaClass.simpleName}")
            null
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

        // A stale recovery/retry callback may still hold this message after a
        // late E2E ACK arrived. Never re-send a message the peer already saved,
        // and never replay a message whose retry budget is already exhausted.
        // Manual resend goes through resetMessageForRetry() first (QUEUED).
        val currentStatus = try { messageRepository.getMessage(message.messageId)?.status } catch (e: Exception) { null }
        if (currentStatus?.isTerminal == true) {
            Log.d(TAG, "[FWD] ${message.messageId} is ${currentStatus}, skipping re-send")
            onComplete(currentStatus)
            return
        }

        if (message.isBroadcast) {
            sendBroadcast(message, isRetry = false, onComplete = onComplete)
            return
        }

        val messageIdUuid = try {
            UUID.fromString(message.messageId)
        } catch (e: Exception) {
            UUID.randomUUID()
        }
        duplicateFilter.markSeen(messageIdUuid)

        // Unicast Destination
        val destinationId = message.destinationId
        val directPeer = peerManager.getPeer(destinationId)
        val directAddress = directPeer?.bluetoothAddress
            ?: if (BluetoothAdapter.checkBluetoothAddress(destinationId)) destinationId else null

        // Stale-beacon trap: a far peer heard via beacons looks "direct" but
        // GATT cannot reach it (beacon range > GATT range). If direct writes to
        // this destination recently failed, prefer relay — unless a live GATT
        // link exists right now (the cooldown is stale), or no relay exists at
        // all (direct is then the only chance to make progress).
        val destKey = (directPeer?.peerId ?: destinationId).trim()
        val linkReady = directAddress != null && (
            bleManager?.isPeerReady(directAddress) == true ||
                bleManager?.isPeerConnected(directAddress) == true
            )
        val coolingDown = directAddress != null && !linkReady && isDirectCoolingDown(destKey)

        if (directAddress != null && !coolingDown) {
            sendDirect(
                message = message,
                messageIdUuid = messageIdUuid,
                directAddress = directAddress,
                packetDestinationId = directPeer?.peerId ?: destinationId,
                destKey = destKey,
                allowRelayFallback = true,
                onComplete = onComplete
            )
        } else {
            // No known address, or direct is cooling down: relay (possibly
            // excluding the stale direct first hop).
            val exclude = if (directAddress != null) destKey else null
            if (!sendViaRelay(message, messageIdUuid, excludeFirstHopTo = exclude, onComplete)) {
                if (directAddress != null) {
                    // No relay path exists, so honoring the cooldown would just
                    // strand the message. Retry direct as the last resort.
                    Log.d(TAG, "[FWD] No relay for $destinationId; retrying direct despite cooldown")
                    sendDirect(
                        message = message,
                        messageIdUuid = messageIdUuid,
                        directAddress = directAddress,
                        packetDestinationId = directPeer?.peerId ?: destinationId,
                        destKey = destKey,
                        allowRelayFallback = false,
                        onComplete = onComplete
                    )
                } else {
                    // No Route Available -> Store and Forward
                    Log.d(TAG, "[FWD] No route to $destinationId. Queuing for store-and-forward.")
                    updateStatus(message.messageId, MessageStatus.QUEUED)
                    onComplete(MessageStatus.QUEUED)
                }
            }
        }
    }

    private val activeBroadcasts = ConcurrentHashMap.newKeySet<String>()

    private fun broadcastTargets(): List<String> =
        peerManager.getAllPeers()
            .filter { it.isDirectlyConnected || it.isAlive }
            .mapNotNull { it.bluetoothAddress }
            .distinct()

    /** A group broadcast has next hops, but no node named BROADCAST. */
    internal fun retryGroupText(message: Message): Boolean {
        if (!message.isGroupText || message.messageId in activeBroadcasts) return false
        return sendBroadcast(message, isRetry = true) {}
    }

    private fun sendBroadcast(
        message: Message,
        isRetry: Boolean,
        onComplete: (MessageStatus) -> Unit
    ): Boolean {
        val id = message.messageId
        if (!activeBroadcasts.add(id)) return false

        val current = try { messageRepository.getMessage(id) } catch (e: Exception) { null } ?: message
        if (current.status.isTerminal) {
            activeBroadcasts.remove(id)
            onComplete(current.status)
            return false
        }
        if (isRetry && current.retryCount >= Message.MAX_RETRIES) {
            try {
                updateStatus(id, MessageStatus.FAILED)
            } finally {
                activeBroadcasts.remove(id)
            }
            onComplete(MessageStatus.FAILED)
            return false
        }

        val targets = broadcastTargets()
        if (targets.isEmpty()) {
            try {
                if (current.status != MessageStatus.QUEUED) updateStatus(id, MessageStatus.QUEUED)
            } finally {
                activeBroadcasts.remove(id)
            }
            if (!isRetry) onComplete(MessageStatus.QUEUED)
            return false
        }

        val packetId = try { UUID.fromString(id) } catch (e: IllegalArgumentException) {
            try {
                updateStatus(id, MessageStatus.FAILED)
            } finally {
                activeBroadcasts.remove(id)
            }
            onComplete(MessageStatus.FAILED)
            return false
        }
        val protectedPayload = protectForSend(message, message.payload.toByteArray(StandardCharsets.UTF_8))
        if (protectedPayload == null) {
            try {
                updateStatus(id, MessageStatus.FAILED)
            } finally {
                activeBroadcasts.remove(id)
            }
            onComplete(MessageStatus.FAILED)
            return false
        }
        val packet = try {
            val prepared = MeshPacket.create(
                type = message.type,
                messageId = packetId,
                sourceId = localNodeId,
                destinationId = Message.BROADCAST_DESTINATION,
                trekId = message.trekId,
                ttl = message.ttl,
                priority = message.priority,
                payload = protectedPayload
            )
            duplicateFilter.markSeen(prepared.header.messageId)
            messageRepository.updateMessageStatus(id, MessageStatus.SENDING, retryIncrement = isRetry)
            onMessageStatusUpdated?.invoke(id, MessageStatus.SENDING)
            prepared
        } catch (error: Exception) {
            activeBroadcasts.remove(id)
            throw error
        }

        val remaining = AtomicInteger(targets.size)
        val radioAccepted = AtomicBoolean(false)
        for (address in targets) {
            val callbackHandled = AtomicBoolean(false)
            val completeTarget: (Boolean) -> Unit = done@ { success ->
                if (!callbackHandled.compareAndSet(false, true)) return@done
                if (success) radioAccepted.set(true)
                if (remaining.decrementAndGet() == 0) {
                    val status = if (radioAccepted.get()) MessageStatus.BROADCAST_UNCONFIRMED
                        else MessageStatus.QUEUED
                    try {
                        updateStatus(id, status)
                    } finally {
                        activeBroadcasts.remove(id)
                    }
                    onComplete(status)
                }
            }
            try {
                dispatchPacket(address, packet, completeTarget)
            } catch (error: Exception) {
                Log.w(TAG, "[FWD] Broadcast radio send failed: ${error.message}")
                completeTarget(false)
            }
        }
        return true
    }

    /**
     * Direct GATT attempt. A successful write still means only "radio accepted
     * the bytes"; DELIVERED is set later by the destination's E2E ACK.
     */
    private fun sendDirect(
        message: Message,
        messageIdUuid: UUID,
        directAddress: String,
        packetDestinationId: String,
        destKey: String,
        allowRelayFallback: Boolean,
        onComplete: (MessageStatus) -> Unit
    ) {
        val protectedPayload = protectForSend(message, message.payload.toByteArray(StandardCharsets.UTF_8))
        if (protectedPayload == null) {
            updateStatus(message.messageId, MessageStatus.FAILED)
            onComplete(MessageStatus.FAILED)
            return
        }
        val packet = MeshPacket.create(
            type = message.type,
            messageId = messageIdUuid,
            sourceId = localNodeId,
            destinationId = packetDestinationId,
            trekId = message.trekId,
            ttl = message.ttl,
            priority = message.priority,
            payload = protectedPayload
        )

        updateStatus(message.messageId, MessageStatus.SENDING)
        val packetSize = try {
            com.example.mini_project.ble.protocol.PacketSerializer.serialize(packet).size
        } catch (e: Exception) { -1 }
        Log.d(TAG, "[FWD] Direct send ${message.messageId} -> $directAddress (${packet.payload.size}B payload, ${packetSize}B on wire, ttl=${packet.header.ttl})")
        if (bleManager == null && packetDispatcher == null) {
            updateStatus(message.messageId, MessageStatus.QUEUED)
            onComplete(MessageStatus.QUEUED)
            return
        }
        dispatchPacket(directAddress, packet) { success ->
            if (success) {
                clearDirectFailure(destKey)
                updateStatus(message.messageId, MessageStatus.SENDING)
                Log.d(TAG, "[FWD] Direct GATT result ${message.messageId} -> $directAddress: gattOk=true (awaiting E2E ACK)")
                onComplete(MessageStatus.SENDING)
            } else {
                // Direct failed: cool the edge down and relay around it.
                noteDirectFailure(destKey)
                Log.d(TAG, "[FWD] Direct GATT to $directAddress failed, falling back to relay")
                if (!allowRelayFallback ||
                    !sendViaRelay(message, messageIdUuid, excludeFirstHopTo = destKey, onComplete)
                ) {
                    updateStatus(message.messageId, MessageStatus.RETRYING)
                    onComplete(MessageStatus.RETRYING)
                }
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
        val protectedPayload = protectForSend(message, message.payload.toByteArray(StandardCharsets.UTF_8))
        if (protectedPayload == null) {
            updateStatus(message.messageId, MessageStatus.FAILED)
            onComplete(MessageStatus.FAILED)
            return true
        }
        val packet = MeshPacket.create(
            type = message.type,
            messageId = messageIdUuid,
            sourceId = localNodeId,
            destinationId = message.destinationId,
            trekId = message.trekId,
            ttl = message.ttl,
            priority = message.priority,
            payload = protectedPayload
        )
        updateStatus(message.messageId, MessageStatus.SENDING)
        Log.d(TAG, "[FWD] Relay send ${message.messageId} via $nextHopId (route ${route.path.joinToString(" -> ")})")
        dispatchPacket(nextHopAddress, packet) { success ->
            val finalStatus = if (success) MessageStatus.FORWARDED else MessageStatus.RETRYING
            updateStatus(message.messageId, finalStatus)
            onComplete(finalStatus)
        }
        return true
    }

    /**
     * ACK routing is split by kind:
     * - HOP_ACK is link-local; the relay sent it straight back to us.
     * - E2E ACK is addressed to the original sender and must traverse every
     *   relay on the reverse path. Consuming it at the first relay was the
     *   reason multi-hop messages delivered but never showed double ticks.
     */
    private fun handleAckPacket(packet: MeshPacket, senderAddress: String): ForwardingResult {
        val payloadStr = try {
            String(packet.payload, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
        val isHopAck = payloadStr.startsWith(ACK_HOP_PREFIX)
        val originalId = when {
            payloadStr.startsWith(ACK_E2E_PREFIX) -> payloadStr.removePrefix(ACK_E2E_PREFIX).trim()
            payloadStr.startsWith(ACK_HOP_PREFIX) -> payloadStr.removePrefix(ACK_HOP_PREFIX).trim()
            payloadStr == LEGACY_E2E_PAYLOAD -> packet.header.messageId.toString()
            else -> packet.header.messageId.toString()
        }
        val destination = packet.header.destinationId.trim()

        if (isHopAck) {
            duplicateFilter.markSeen(packet.header.messageId)
            applyAckStatus(originalId, MessageStatus.FORWARDED, senderAddress, isEndToEnd = false)
            return ForwardingResult.DELIVERED_LOCALLY
        }

        if (isDestinationForMe(destination)) {
            duplicateFilter.markSeen(packet.header.messageId)
            applyAckStatus(originalId, MessageStatus.DELIVERED, senderAddress, isEndToEnd = true)
            return ForwardingResult.DELIVERED_LOCALLY
        }

        // Not our ACK: deduplicate and relay it toward the original sender.
        // Dropping it here used to leave every multi-hop sender stuck on FORWARDED forever.
        if (!duplicateFilter.markSeen(packet.header.messageId)) {
            Log.d(TAG, "[FWD] Duplicate E2E ACK suppressed: ${packet.header.messageId}")
            return ForwardingResult.DUPLICATE
        }
        if (packet.header.ttl <= 0) {
            Log.w(TAG, "[FWD] E2E ACK ${packet.header.messageId} TTL exhausted before '$destination'")
            return ForwardingResult.TTL_EXPIRED
        }
        val relayed = packet.withDecrementedTtl() ?: return ForwardingResult.TTL_EXPIRED

        // Reverse path first (learned from the data packet's arrival link),
        // then a direct address, then the BFS next hop. The reverse path is the
        // only route guaranteed to have existed moments ago.
        val learnedAddress = reverseHopFor(originalId)
        val directAddress = peerManager.getPeer(destination)?.bluetoothAddress
            ?: if (BluetoothAdapter.checkBluetoothAddress(destination)) destination else null
        val route = BfsRouter.findShortestRoute(graph, localNodeId, destination)
        val nextHopId = route?.nextHopAfter(localNodeId)
        val relayAddress = nextHopId?.let { peerManager.getPeer(it)?.bluetoothAddress }
        val targets = ackTargetOrder(learnedAddress, directAddress, relayAddress)
        if (targets.isEmpty()) {
            Log.w(
                TAG,
                "[FWD] No route for E2E ACK ${packet.header.messageId} -> '$destination', " +
                    "dropping (sender retry will elicit another ACK)"
            )
            return ForwardingResult.QUEUED_FOR_ROUTE
        }

        if (bleManager == null && packetDispatcher == null) {
            Log.d(TAG, "[FWD] E2E ACK ${packet.header.messageId} -> '$destination' resolved to ${targets.first()} (no BLE/dispatcher in this context)")
            return ForwardingResult.RELAYED
        }

        fun tryTarget(index: Int) {
            if (index >= targets.size) {
                Log.w(TAG, "[FWD] All ${targets.size} E2E ACK path(s) failed for ${packet.header.messageId} -> '$destination'")
                return
            }
            val address = targets[index]
            Log.d(
                TAG,
                "[FWD] Relaying E2E ACK ${packet.header.messageId} -> '$destination' via $address " +
                    "(attempt ${index + 1}/${targets.size}, learned=$learnedAddress, bfs=${route?.path?.joinToString(" -> ")})"
            )
            dispatchPacket(address, relayed) { ok ->
                Log.d(TAG, "[FWD] E2E ACK relay ${packet.header.messageId} -> $address: gattOk=$ok")
                if (!ok) tryTarget(index + 1)
            }
        }
        tryTarget(0)
        return ForwardingResult.RELAYED
    }

    private fun applyAckStatus(
        originalId: String,
        targetStatus: MessageStatus,
        senderAddress: String,
        isEndToEnd: Boolean
    ) {
        if (originalId.isBlank()) {
            Log.w(TAG, "[FWD] ACK with blank original id from $senderAddress")
            return
        }
        val original = try { messageRepository.getMessage(originalId) } catch (e: Exception) { null }
        if (original == null) {
            Log.d(TAG, "[FWD] ${ackLabel(isEndToEnd)} ACK for $originalId has no local message (relayed traffic)")
            return
        }
        if (!original.isOutgoing || original.isBroadcast) {
            Log.d(TAG, "[FWD] Ignoring ${ackLabel(isEndToEnd)} ACK for incoming or broadcast message $originalId")
            return
        }
        if (!original.status.canTransitionTo(targetStatus)) {
            Log.d(TAG, "[FWD] ACK for $originalId ignored: ${original.status} cannot become $targetStatus")
            return
        }
        updateStatus(originalId, targetStatus)
        Log.d(
            TAG,
            "[FWD] ${ackLabel(isEndToEnd)} ACK for $originalId from $senderAddress " +
                "-> $targetStatus (was ${original.status})"
        )
    }

    private fun ackLabel(isEndToEnd: Boolean): String = if (isEndToEnd) "E2E" else "HOP"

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
        // HOP_ACK is link-local by design; E2E ACK is addressed to the original
        // sender and must be relayed like any other packet when it is not for us.
        if (packet.header.type == MessageType.ACK) {
            return handleAckPacket(packet, senderAddress)
        }

        val destination = packet.header.destinationId.trim()
        val sourceNorm = packet.header.sourceId.trim()
        val localTrimmed = localNodeId.trim()
        val isForMe = isDestinationForMe(destination)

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
                    sendDeliveryAck(
                        packet.header.sourceId,
                        packet.header.messageId,
                        packet.header.trekId,
                        replyToAddress = senderAddress
                    )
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
            val revealedBytes = revealOnDelivery(packet.header.type, packet.payload, packet.header.trekId)
            if (revealedBytes == null) {
                Log.w(
                    TAG,
                    "[FWD] Decryption failed for ${packet.header.type} ${packet.header.messageId} " +
                        "from '$sourceNorm' (trek='${packet.header.trekId}'); skipping save and ACK"
                )
                // For broadcast traffic, still relay the opaque packet so other
                // peers that hold the trek key can decrypt and deliver it.
                if (destination == Message.BROADCAST_DESTINATION) {
                    floodBroadcastToNeighbors(packet, senderAddress)
                }
                return ForwardingResult.DECRYPTION_FAILED
            }
            val payloadText = String(revealedBytes, StandardCharsets.UTF_8)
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
            // and repeat SOS pulses carrying [SOS_REF:<alertId>] (which correlate to an existing alert).
            val isSosRepeat = packet.header.type == MessageType.SOS &&
                com.example.mini_project.sos.SosManager.parseSosRef(payloadText).first != null
            if ((packet.header.type == MessageType.TEXT || packet.header.type == MessageType.SOS) && !isSosRepeat) {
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
                sendDeliveryAck(
                    packet.header.sourceId,
                    packet.header.messageId,
                    packet.header.trekId,
                    replyToAddress = senderAddress
                )
            }

            // If broadcast packet, flood to other connected neighbors if TTL permits
            if (destination == Message.BROADCAST_DESTINATION) {
                floodBroadcastToNeighbors(packet, senderAddress)
            }

            return ForwardingResult.DELIVERED_LOCALLY
        } else {
            // Relay to next hop
            // Remember which concrete link this data arrived on so the eventual
            // E2E ACK can be returned the same way even if topology bookkeeping
            // (beacons/gossip) has not caught up yet.
            rememberReverseHop(packet.header.messageId.toString(), senderAddress)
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
                    dispatchPacket(nextHopPeer.bluetoothAddress, relayedPacket) { success ->
                        Log.d(TAG, "[FWD] Relayed packet ${packet.header.messageId} to $nextHopId: success=$success")
                        if (success) {
                            sendHopAckToPreviousHop(senderAddress, packet.header.messageId, packet.header.trekId)
                        } else {
                            bufferRelayPacket(relayedPacket, senderAddress)
                        }
                    }
                    return ForwardingResult.RELAYED
                } else {
                    Log.w(TAG, "[FWD] Relay route exists to '$destination' via '$nextHopId' but no BT address. Buffering ${packet.header.messageId}")
                }
            }

            // Cannot forward immediately -> Buffer in Store-and-Forward
            Log.d(TAG, "[FWD] Intermediate relay broken. Buffering packet ${packet.header.messageId}")
            bufferRelayPacket(relayedPacket, senderAddress)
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

    private fun sendDeliveryAck(
        destinationId: String,
        messageId: UUID,
        trekId: String,
        replyToAddress: String? = null
    ) {
        val destination = destinationId.trim()
        if (destination.isBlank() || destination == Message.BROADCAST_DESTINATION) return

        // Fresh UUID so the sender's duplicate filter (which already contains the
        // data UUID marked at send time) does not drop this ACK as DUPLICATE.
        // Original data UUID is carried inside the payload.
        val ackPayload = "$ACK_E2E_PREFIX$messageId".toByteArray(StandardCharsets.UTF_8)
        val ackPacket = MeshPacket.create(
            type = MessageType.ACK,
            messageId = UUID.randomUUID(),
            sourceId = localNodeId,
            destinationId = destination,
            trekId = trekId,
            priority = PacketPriority.MEDIUM,
            payload = ackPayload
        )

        val directPeer = peerManager.getPeer(destination)
        val directAddress = directPeer?.bluetoothAddress
            ?: if (BluetoothAdapter.checkBluetoothAddress(destination)) destination else null
        val route = BfsRouter.findShortestRoute(graph, localNodeId, destination)
        val relayAddress = route?.nextHopAfter(localNodeId)?.let { peerManager.getPeer(it)?.bluetoothAddress }

        // Prefer the exact link the data arrived on: that is the reverse path
        // back to the sender and does not depend on peer/topology bookkeeping
        // having caught up yet. Then try a known direct address, then BFS.
        val targets = ackTargetOrder(
            replyToAddress = replyToAddress,
            directAddress = directAddress,
            relayAddress = relayAddress
        )
        if (targets.isEmpty()) {
            Log.w(TAG, "[FWD] No path for E2E ACK $messageId -> $destination, dropping ACK")
            return
        }

        if (bleManager == null && packetDispatcher == null) {
            Log.d(TAG, "[FWD] E2E ACK $messageId -> $destination resolved to ${targets.first()} (no BLE/dispatcher in this context)")
            return
        }

        fun tryTarget(index: Int) {
            if (index >= targets.size) {
                Log.w(TAG, "[FWD] All ${targets.size} ACK path(s) failed for $messageId -> $destination")
                return
            }
            val address = targets[index]
            dispatchPacket(address, ackPacket) { ok ->
                Log.d(
                    TAG,
                    "[FWD] E2E ACK $messageId -> $destination via $address " +
                        "(attempt ${index + 1}/${targets.size}): gattOk=$ok"
                )
                if (!ok) tryTarget(index + 1)
            }
        }
        tryTarget(0)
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
            // Send directly: BleManager.sendPacket/dispatcher routes by address;
            // destinationId inside is informational for hop-acks (original ID is in payload).
            dispatchPacket(previousHopAddress, ackPacket) { ok ->
                Log.d(TAG, "[FWD] HOP ACK $messageId -> $previousHopAddress: gattOk=$ok")
            }
        } catch (e: Exception) {
            Log.w(TAG, "[FWD] Failed to send HOP ACK: ${e.message}")
        }
    }

    internal fun updateStatus(messageId: String, status: MessageStatus) {
        val current = try { messageRepository.getMessage(messageId)?.status } catch (e: Exception) { null }
        if (current != null && !current.canTransitionTo(status)) {
            Log.d(TAG, "[FWD] Status update $messageId ${current} -> $status blocked (terminal state)")
            return
        }
        messageRepository.updateMessageStatus(messageId, status)
        onMessageStatusUpdated?.invoke(messageId, status)
    }

    private fun floodBroadcastToNeighbors(packet: MeshPacket, senderAddress: String) {
        val relayedPacket = packet.withDecrementedTtl() ?: return
        val connectedPeers = peerManager.getConnectedPeers()
        connectedPeers.forEach { peer ->
            val addr = peer.bluetoothAddress
            if (addr != null && addr != senderAddress && peer.peerId != packet.header.sourceId) {
                dispatchPacket(addr, relayedPacket) {}
            }
        }
    }

    private fun isDestinationForMe(destinationId: String): Boolean {
        val destination = destinationId.trim()
        if (destination == Message.BROADCAST_DESTINATION) return true
        val local = localNodeId.trim()
        if (destination.isBlank() || local.isBlank()) return false
        val destNorm = destination.uppercase()
        val localNorm = local.uppercase()
        return destNorm == localNorm ||
            destination.equals(local, ignoreCase = true) ||
            destNorm.startsWith(localNorm) ||
            localNorm.startsWith(destNorm)
    }
}

/**
 * Ordered ACK next hops. The reverse link a packet just arrived on is tried
 * first because it is the only path guaranteed to exist at that instant; the
 * peer-book address and BFS relay are fallbacks.
 */
internal fun ackTargetOrder(
    replyToAddress: String?,
    directAddress: String?,
    relayAddress: String?
): List<String> = listOfNotNull(replyToAddress, directAddress, relayAddress)
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .distinct()
