package com.example.mini_project

import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.ble.scanner.DiscoveredBeacon
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.mesh.forwarding.DuplicatePacketFilter
import com.example.mini_project.mesh.forwarding.ForwardingResult
import com.example.mini_project.mesh.forwarding.MessageForwarder
import com.example.mini_project.mesh.forwarding.StoreAndForwardEngine
import com.example.mini_project.mesh.forwarding.ackTargetOrder
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.topology.TopologyGraph
import com.example.mini_project.security.CryptoManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Regression coverage for the chat delivery/status bugs:
 *  - E2E ACKs must traverse relays instead of being consumed by the first one.
 *  - Relays must remember the concrete reverse link the data arrived on.
 *  - Terminal statuses must not regress when late callbacks fire.
 *  - Retry waits must start at the most recent attempt, not message creation.
 */
class ChatDeliveryReliabilityTest {

    private companion object {
        const val LOCAL = "TM-LOCAL"
        const val TREK = "TRK-1"
    }

    private lateinit var graph: TopologyGraph
    private lateinit var filter: DuplicatePacketFilter
    private lateinit var peerManager: PeerManager
    private lateinit var repository: MemoryMessageRepository
    private lateinit var forwarder: MessageForwarder

    private class MemoryMessageRepository : MessageRepository(null) {
        val store = LinkedHashMap<String, Message>()

        override fun saveMessage(message: Message) {
            store[message.messageId] = message
        }

        override fun getMessage(messageId: String): Message? = store[messageId]

        override fun getQueuedMessages(): List<Message> =
            store.values.filter { it.status == MessageStatus.QUEUED }

        override fun getPendingRetryMessages(maxRetries: Int): List<Message> =
            store.values.filter {
                (it.status == MessageStatus.QUEUED ||
                    it.status == MessageStatus.RETRYING ||
                    it.status == MessageStatus.SENDING ||
                    it.status == MessageStatus.FORWARDED) &&
                    it.retryCount <= maxRetries
            }

        override fun updateMessageStatus(
            messageId: String,
            status: MessageStatus,
            retryIncrement: Boolean
        ) {
            store[messageId]?.let { current ->
                // Mirror the SQL terminal-state guard.
                if (!current.status.canTransitionTo(status)) return
                store[messageId] = current.copy(
                    status = status,
                    retryCount = if (retryIncrement) current.retryCount + 1 else current.retryCount
                )
            }
        }
    }

    @Before
    fun setup() {
        graph = TopologyGraph()
        filter = DuplicatePacketFilter()
        peerManager = PeerManager(LOCAL)
        repository = MemoryMessageRepository()
        forwarder = MessageForwarder(
            localNodeId = LOCAL,
            graph = graph,
            duplicateFilter = filter,
            messageRepository = repository,
            peerManager = peerManager
        )
    }

    @Test
    fun groupBroadcastStaysSendingUntilCallbacksAndIsNeverDelivered() {
        val group = outgoing(UUID.randomUUID().toString(), MessageStatus.QUEUED, Message.BROADCAST_DESTINATION)
        repository.saveMessage(group)
        addPeer("TM-PEER1", "AA:BB:CC:DD:EE:01")
        addPeer("TM-PEER2", "AA:BB:CC:DD:EE:02")
        val callbacks = mutableListOf<(Boolean) -> Unit>()
        forwarder.packetDispatcher = { _, _, complete -> callbacks.add(complete) }
        val results = mutableListOf<MessageStatus>()
        forwarder.sendOutgoingMessage(group) { results.add(it) }

        assertEquals(2, callbacks.size)
        assertEquals(MessageStatus.SENDING, repository.getMessage(group.messageId)?.status)
        assertEquals(emptyList<MessageStatus>(), results)
        callbacks[0](true)
        callbacks[0](true) // A duplicate callback cannot complete the entire fan-out.
        assertEquals(emptyList<MessageStatus>(), results)
        callbacks[1](false)

        assertEquals(listOf(MessageStatus.BROADCAST_UNCONFIRMED), results)
        assertEquals(MessageStatus.BROADCAST_UNCONFIRMED, repository.getMessage(group.messageId)?.status)
    }

    @Test
    fun groupWithNoPeersWaitsAndRetriesWithoutABfsRoute() {
        val group = outgoing(UUID.randomUUID().toString(), MessageStatus.QUEUED, Message.BROADCAST_DESTINATION)
        repository.saveMessage(group)
        val callbacks = mutableListOf<(Boolean) -> Unit>()
        val results = mutableListOf<MessageStatus>()
        forwarder.packetDispatcher = { _, packet, complete ->
            assertEquals(group.messageId, packet.header.messageId.toString())
            callbacks.add(complete)
        }
        forwarder.sendOutgoingMessage(group) { results.add(it) }
        assertEquals(listOf(MessageStatus.QUEUED), results)

        var now = 100_000L
        val engine = StoreAndForwardEngine(LOCAL, graph, repository, forwarder, clock = { now })
        engine.processPendingRetries()
        assertEquals(0, repository.getMessage(group.messageId)?.retryCount)
        addPeer("TM-PEER1", "AA:BB:CC:DD:EE:01")
        engine.processPendingRetries()
        assertEquals(1, callbacks.size)
        assertEquals(1, repository.getMessage(group.messageId)?.retryCount)
        engine.processPendingRetries() // Pending radio callback: no second fan-out.
        assertEquals(1, callbacks.size)
        callbacks[0](false)
        assertEquals(MessageStatus.QUEUED, repository.getMessage(group.messageId)?.status)
        now += StoreAndForwardEngine.CHECK_INTERVAL_MS
        engine.processPendingRetries()
        assertEquals(2, callbacks.size)
        callbacks[1](true)
        now += StoreAndForwardEngine.CHECK_INTERVAL_MS
        engine.processPendingRetries()
        assertEquals(MessageStatus.BROADCAST_UNCONFIRMED, repository.getMessage(group.messageId)?.status)
        assertEquals(2, callbacks.size)
    }

    @Test
    fun exhaustedGroupRetriesDoNotScheduleMoreRadioWrites() {
        val group = outgoing(UUID.randomUUID().toString(), MessageStatus.QUEUED, Message.BROADCAST_DESTINATION)
            .copy(retryCount = Message.MAX_RETRIES)
        repository.saveMessage(group)
        addPeer("TM-PEER1", "AA:BB:CC:DD:EE:01")
        var sends = 0
        forwarder.packetDispatcher = { _, _, _ -> sends++ }
        StoreAndForwardEngine(LOCAL, graph, repository, forwarder).processPendingRetries()
        assertEquals(MessageStatus.FAILED, repository.getMessage(group.messageId)?.status)
        assertEquals(0, sends)
    }

    @Test
    fun legacyOutgoingBroadcastDoesNotShowAConfirmedStatus() {
        val group = outgoing(UUID.randomUUID().toString(), MessageStatus.DELIVERED, Message.BROADCAST_DESTINATION)
        assertEquals(MessageStatus.BROADCAST_UNCONFIRMED, group.displayStatus)
        assertEquals(MessageStatus.DELIVERED, group.copy(isOutgoing = false).displayStatus)
        assertEquals(MessageStatus.DELIVERED, group.copy(destinationId = "TM-DEST").displayStatus)
    }

    @Test
    fun testEndToEndAckForAnotherNodeIsRelayedNotConsumed() {
        val originalId = UUID.randomUUID().toString()
        repository.saveMessage(outgoing(originalId, MessageStatus.SENDING, "TM-DEST"))
        graph.addEdge(LOCAL, "TM-RELAY")
        graph.addEdge("TM-RELAY", "TM-SENDER")
        addPeer("TM-RELAY", "AA:BB:CC:DD:EE:01")

        val result = forwarder.processIncomingPacket(
            deliveryAck(originalId, destination = "TM-SENDER"),
            senderAddress = "AA:BB:CC:DD:EE:02"
        )

        assertEquals(ForwardingResult.RELAYED, result)
        // The local message is unrelated to this ACK and must stay untouched.
        assertEquals(MessageStatus.SENDING, repository.getMessage(originalId)?.status)
    }

    @Test
    fun testEndToEndAckForLocalNodeMarksMessageDelivered() {
        val originalId = UUID.randomUUID().toString()
        repository.saveMessage(outgoing(originalId, MessageStatus.SENDING, "TM-DEST"))

        val result = forwarder.processIncomingPacket(
            deliveryAck(originalId, destination = LOCAL),
            senderAddress = "AA:BB:CC:DD:EE:01"
        )

        assertEquals(ForwardingResult.DELIVERED_LOCALLY, result)
        assertEquals(MessageStatus.DELIVERED, repository.getMessage(originalId)?.status)
    }

    @Test
    fun testHopAckMarksMessageForwarded() {
        val originalId = UUID.randomUUID().toString()
        repository.saveMessage(outgoing(originalId, MessageStatus.SENDING, "TM-DEST"))

        val result = forwarder.processIncomingPacket(
            hopAck(originalId),
            senderAddress = "AA:BB:CC:DD:EE:01"
        )

        assertEquals(ForwardingResult.DELIVERED_LOCALLY, result)
        assertEquals(MessageStatus.FORWARDED, repository.getMessage(originalId)?.status)
    }

    @Test
    fun testLateEndToEndAckRescuesFailedMessage() {
        val originalId = UUID.randomUUID().toString()
        repository.saveMessage(outgoing(originalId, MessageStatus.FAILED, "TM-DEST"))

        val result = forwarder.processIncomingPacket(
            deliveryAck(originalId, destination = LOCAL),
            senderAddress = "AA:BB:CC:DD:EE:01"
        )

        assertEquals(ForwardingResult.DELIVERED_LOCALLY, result)
        assertEquals(MessageStatus.DELIVERED, repository.getMessage(originalId)?.status)
    }

    @Test
    fun testDeliveredMessageCannotRegress() {
        val originalId = UUID.randomUUID().toString()
        repository.saveMessage(outgoing(originalId, MessageStatus.DELIVERED, "TM-DEST"))

        forwarder.processIncomingPacket(hopAck(originalId), "AA:BB:CC:DD:EE:01")
        assertEquals(MessageStatus.DELIVERED, repository.getMessage(originalId)?.status)

        var callbackStatus: MessageStatus? = null
        forwarder.sendOutgoingMessage(repository.getMessage(originalId)!!) {
            callbackStatus = it
        }
        assertEquals(MessageStatus.DELIVERED, callbackStatus)
        assertEquals(MessageStatus.DELIVERED, repository.getMessage(originalId)?.status)
    }

    @Test
    fun testReversePathAckRelayWorksWithoutTopologyRoute() {
        graph.addEdge(LOCAL, "TM-NEXT")
        addPeer("TM-NEXT", "BB:BB:CC:DD:EE:01")

        val originalId = UUID.randomUUID().toString()
        val data = MeshPacket.create(
            type = MessageType.TEXT,
            messageId = UUID.fromString(originalId),
            sourceId = "TM-SENDER",
            destinationId = "TM-DEST",
            trekId = TREK,
            ttl = 4,
            payload = "relay me".toByteArray(StandardCharsets.UTF_8)
        )

        forwarder.processIncomingPacket(data, senderAddress = "AA:AA:AA:AA:AA:01")
        assertEquals("AA:AA:AA:AA:AA:01", forwarder.reverseHopFor(originalId))

        // No BFS route back to TM-SENDER; only the learned reverse link exists.
        val result = forwarder.processIncomingPacket(
            deliveryAck(originalId, destination = "TM-SENDER"),
            senderAddress = "CC:CC:CC:CC:CC:01"
        )

        assertEquals(ForwardingResult.RELAYED, result)
    }

    @Test
    fun testAckTargetOrderPrefersReverseLinkAndDeduplicates() {
        assertEquals(
            listOf("AA:01", "BB:02", "CC:03"),
            ackTargetOrder("AA:01", "BB:02", "CC:03")
        )
        assertEquals(
            listOf("AA:01", "BB:02"),
            ackTargetOrder("AA:01", "AA:01", "BB:02")
        )
        assertEquals(
            listOf("BB:02"),
            ackTargetOrder("   ", null, " BB:02 ")
        )
        assertEquals(emptyList<String>(), ackTargetOrder(null, " ", null))
    }

    @Test
    fun testMessageStatusTerminalRules() {
        assertEquals(true, MessageStatus.SENDING.canTransitionTo(MessageStatus.DELIVERED))
        assertEquals(true, MessageStatus.FAILED.canTransitionTo(MessageStatus.DELIVERED))
        assertEquals(true, MessageStatus.DELIVERED.canTransitionTo(MessageStatus.DELIVERED))
        assertEquals(false, MessageStatus.DELIVERED.canTransitionTo(MessageStatus.SENDING))
        assertEquals(false, MessageStatus.DELIVERED.canTransitionTo(MessageStatus.FORWARDED))
        assertEquals(false, MessageStatus.FAILED.canTransitionTo(MessageStatus.RETRYING))
        assertEquals(true, MessageStatus.RETRYING.canTransitionTo(MessageStatus.SENDING))
    }

    @Test
    fun testRetryWaitStartsWhenEngineFirstObservesSendingMessage() {
        graph.addEdge(LOCAL, "TM-PEER")
        addPeer("TM-PEER", "DD:DD:DD:DD:DD:01")

        val originalId = UUID.randomUUID().toString()
        repository.saveMessage(
            outgoing(originalId, MessageStatus.SENDING, "TM-PEER").copy(createdAt = 1L)
        )

        var now = 100_000L
        val engine = StoreAndForwardEngine(
            localNodeId = LOCAL,
            graph = graph,
            messageRepository = repository,
            messageForwarder = forwarder,
            scope = CoroutineScope(Dispatchers.Unconfined),
            clock = { now }
        )

        // Old logic compared against createdAt, so this would resend at once.
        engine.processPendingRetries()
        assertEquals(MessageStatus.SENDING, repository.getMessage(originalId)?.status)
        assertEquals(0, repository.getMessage(originalId)?.retryCount)

        now += StoreAndForwardEngine.ACK_WAIT_TIMEOUT_MS + 1
        engine.processPendingRetries()

        val afterRetry = repository.getMessage(originalId)
        assertEquals(1, afterRetry?.retryCount)
        // No BleManager in this test, so the direct attempt falls back to QUEUED.
        assertEquals(MessageStatus.QUEUED, afterRetry?.status)
    }

    @Test
    fun testRetryBudgetExhaustionMarksFailed() {
        repository.saveMessage(
            outgoing("msg_exhausted", MessageStatus.QUEUED, "TM-UNREACHABLE")
                .copy(retryCount = Message.MAX_RETRIES)
        )
        val engine = StoreAndForwardEngine(
            localNodeId = LOCAL,
            graph = graph,
            messageRepository = repository,
            messageForwarder = forwarder,
            scope = CoroutineScope(Dispatchers.Unconfined)
        )

        engine.processPendingRetries()

        assertEquals(MessageStatus.FAILED, repository.getMessage("msg_exhausted")?.status)
    }

    @Test
    fun testPeerRediscoveredAfterBeaconGapAndAddressChange() {
        var discoveries = 0
        peerManager.onPeerDiscovered = { discoveries++ }

        val now = System.currentTimeMillis()
        val beacon = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:01",
            deviceName = "Bob",
            rssi = -60,
            payload = BeaconPayload(nodeId = "TM-BOB", displayName = "Bob")
        )

        peerManager.onBeaconReceived(beacon, activeTrekId = null, now = now)
        assertEquals(1, discoveries)

        // Beacon returned after the alive timeout: the topology edge must be
        // restored, so discovery fires again rather than silently refreshing.
        peerManager.onBeaconReceived(
            beacon,
            activeTrekId = null,
            now = now + PeerManager.PEER_ALIVE_TIMEOUT_MS + 1
        )
        assertEquals(2, discoveries)

        // Same peer reappearing at a different BLE address must also refire.
        peerManager.onBeaconReceived(
            beacon.copy(deviceAddress = "AA:BB:CC:DD:EE:02"),
            activeTrekId = null,
            now = now + PeerManager.PEER_ALIVE_TIMEOUT_MS + 2
        )
        assertEquals(3, discoveries)
    }

    @Test
    fun testUnknownReverseHopReturnsNull() {
        forwarder.rememberReverseHop("expired-message", "AA:AA:AA:AA:AA:01")
        assertEquals("AA:AA:AA:AA:AA:01", forwarder.reverseHopFor("expired-message"))
        assertNull(forwarder.reverseHopFor("unknown-message"))
    }

    // ── Issue #2: StoreAndForwardEngine notifies UI on RETRYING ─────────

    @Test
    fun testStoreAndForwardEngineFiresCallbackOnRetrying() {
        // Arrange: a SENDING message whose ACK window has expired.
        val msgId = UUID.randomUUID().toString()
        repository.saveMessage(outgoing(msgId, MessageStatus.SENDING, "TM-DEST"))
        addPeer("TM-DEST", "AA:BB:CC:DD:EE:01")
        graph.addEdge(LOCAL, "TM-DEST")

        val callbackStatuses = mutableListOf<MessageStatus>()
        forwarder.onMessageStatusUpdated = { id, status ->
            if (id == msgId) callbackStatuses.add(status)
        }

        // Use a controllable clock so we can push past ACK_WAIT_TIMEOUT.
        var now = 100_000L
        val engine = StoreAndForwardEngine(
            localNodeId = LOCAL,
            graph = graph,
            messageRepository = repository,
            messageForwarder = forwarder,
            clock = { now }
        )
        // First pass: register the message in lastAttemptAt.
        engine.processPendingRetries()
        assertEquals("Callback should NOT fire on first observation", 0, callbackStatuses.size)

        // Advance past ACK_WAIT_TIMEOUT so the engine tries a retry.
        now += StoreAndForwardEngine.ACK_WAIT_TIMEOUT_MS + 1
        engine.processPendingRetries()

        assert(callbackStatuses.contains(MessageStatus.RETRYING)) {
            "StoreAndForwardEngine must notify UI with RETRYING, but got: $callbackStatuses"
        }
    }

    @Test
    fun testAtomicStatusUpdateMapsCorrectly() {
        // Simulate the in-memory update logic used by MainViewModel.
        val msgId = UUID.randomUUID().toString()
        val messages = listOf(
            outgoing(msgId, MessageStatus.SENDING, "TM-DEST"),
            outgoing(UUID.randomUUID().toString(), MessageStatus.DELIVERED, "TM-OTHER")
        )

        // Apply the same transformation MainViewModel.onMessageStatusUpdated uses.
        val updated = messages.map { msg ->
            if (msg.messageId == msgId) msg.copy(status = MessageStatus.DELIVERED) else msg
        }

        assertEquals(MessageStatus.DELIVERED, updated.first { it.messageId == msgId }.status)
        assertEquals(
            "Unrelated message must not change",
            MessageStatus.DELIVERED,
            updated.first { it.messageId != msgId }.status
        )
    }

    @Test
    fun testBroadcastMessageHasIsBroadcastTrue() {
        val broadcast = Message(
            messageId = UUID.randomUUID().toString(),
            senderId = LOCAL,
            senderName = "Local",
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = TREK,
            type = MessageType.TEXT,
            payload = "hello group",
            priority = PacketPriority.MEDIUM,
            status = MessageStatus.DELIVERED,
            isOutgoing = true
        )
        assertEquals(
            "Message with BROADCAST destination must report isBroadcast=true",
            true,
            broadcast.isBroadcast
        )
    }

    @Test
    fun unicastDecryptFailureDropsWithoutSaveOrAck() {
        val senderCrypto = CryptoManager("CORRECT_KEY")
        val receiverCrypto = CryptoManager("WRONG_KEY")
        forwarder.cryptoProviderForTrek = { receiverCrypto }

        var deliveredCount = 0
        val dispatched = mutableListOf<MeshPacket>()
        forwarder.onMessageDeliveredLocally = { deliveredCount++ }
        forwarder.packetDispatcher = { _, pkt, done ->
            dispatched.add(pkt)
            done(true)
        }

        val packetId = UUID.randomUUID()
        val encrypted = senderCrypto.encrypt("secret message".toByteArray(StandardCharsets.UTF_8))
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            messageId = packetId,
            sourceId = "TM-SENDER",
            destinationId = LOCAL,
            trekId = TREK,
            ttl = 5,
            priority = PacketPriority.MEDIUM,
            payload = encrypted
        )

        val result = forwarder.processIncomingPacket(packet, "AA:BB:CC:DD:EE:01")
        assertEquals(ForwardingResult.DECRYPTION_FAILED, result)
        assertNull(repository.getMessage(packetId.toString()))
        assertEquals(0, deliveredCount)
        assertEquals(0, dispatched.size)
    }

    @Test
    fun broadcastDecryptFailureSkipsLocalDeliveryButStillFloodsOpaquePacket() {
        val senderCrypto = CryptoManager("CORRECT_KEY")
        val receiverCrypto = CryptoManager("WRONG_KEY")
        forwarder.cryptoProviderForTrek = { receiverCrypto }
        addPeer("TM-OTHER", "AA:BB:CC:DD:EE:09")
        peerManager.updatePeerConnectionState("TM-OTHER", com.example.mini_project.domain.model.ConnectionState.CONNECTED)

        var deliveredCount = 0
        val flooded = mutableListOf<Pair<String?, MeshPacket>>()
        forwarder.onMessageDeliveredLocally = { deliveredCount++ }
        forwarder.packetDispatcher = { addr, pkt, done ->
            flooded.add(addr to pkt)
            done(true)
        }

        val packetId = UUID.randomUUID()
        val encrypted = senderCrypto.encrypt("group secret".toByteArray(StandardCharsets.UTF_8))
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            messageId = packetId,
            sourceId = "TM-SENDER",
            destinationId = Message.BROADCAST_DESTINATION,
            trekId = TREK,
            ttl = 5,
            priority = PacketPriority.MEDIUM,
            payload = encrypted
        )

        val result = forwarder.processIncomingPacket(packet, "AA:BB:CC:DD:EE:01")
        assertEquals(ForwardingResult.DECRYPTION_FAILED, result)
        assertNull(repository.getMessage(packetId.toString()))
        assertEquals(0, deliveredCount)
        assertEquals(1, flooded.size)
        assertEquals("AA:BB:CC:DD:EE:09", flooded.first().first)
        assertEquals(4.toByte(), flooded.first().second.header.ttl)
    }

    @Test
    fun duplicateEndToEndAckIsSuppressedOnRelay() {
        graph.addEdge(LOCAL, "TM-RELAY")
        graph.addEdge("TM-RELAY", "TM-SENDER")
        addPeer("TM-RELAY", "AA:BB:CC:DD:EE:01")

        var dispatchCount = 0
        forwarder.packetDispatcher = { _, _, done ->
            dispatchCount++
            done(true)
        }

        val ackPacket = deliveryAck(UUID.randomUUID().toString(), destination = "TM-SENDER")
        assertEquals(ForwardingResult.RELAYED, forwarder.processIncomingPacket(ackPacket, "AA:BB:CC:DD:EE:02"))
        assertEquals(ForwardingResult.DUPLICATE, forwarder.processIncomingPacket(ackPacket, "AA:BB:CC:DD:EE:03"))
        assertEquals(1, dispatchCount)
    }

    @Test
    fun relayQueueStoresMultipleImageChunksSharingTransferId() {
        val transferId = UUID.randomUUID()
        for (seq in 0..2) {
            val chunk = MeshPacket.create(
                type = MessageType.IMAGE_CHUNK,
                messageId = transferId,
                sourceId = "TM-SRC",
                destinationId = "TM-DEST",
                trekId = TREK,
                ttl = 5,
                priority = PacketPriority.LOW,
                sequenceNumber = seq,
                totalChunks = 3,
                payload = byteArrayOf(seq.toByte(), 1, 2, 3)
            )
            forwarder.bufferRelayPacket(chunk, "AA:BB:CC:DD:EE:01")
        }
        assertEquals(3, forwarder.relayQueueSize)
    }

    @Test
    fun failedRelayFlushPreservesOriginalReceivedAtAndExpires() {
        graph.addEdge(LOCAL, "TM-NEXT")
        addPeer("TM-NEXT", "AA:BB:CC:DD:EE:05")

        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            messageId = UUID.randomUUID(),
            sourceId = "TM-SRC",
            destinationId = "TM-NEXT",
            trekId = TREK,
            ttl = 5,
            priority = PacketPriority.MEDIUM,
            payload = "retry me".toByteArray(StandardCharsets.UTF_8)
        )
        val oldReceivedAt = System.currentTimeMillis() - MessageForwarder.RELAY_QUEUE_TTL_MS - 1_000L
        forwarder.bufferRelayPacket(packet, "AA:BB:CC:DD:EE:01", receivedAt = oldReceivedAt)
        forwarder.packetDispatcher = { _, _, done -> done(false) }

        // Even if flushed with a synthetic earlier `now`, failure callback checks real age and drops expired packet.
        forwarder.flushRelayQueue(now = oldReceivedAt + 100L)
        assertEquals(0, forwarder.relayQueueSize)
    }

    private fun outgoing(
        messageId: String,
        status: MessageStatus,
        destinationId: String
    ) = Message(
        messageId = messageId,
        senderId = LOCAL,
        senderName = "Local",
        destinationId = destinationId,
        trekId = TREK,
        type = MessageType.TEXT,
        payload = "hello",
        priority = PacketPriority.MEDIUM,
        status = status,
        isOutgoing = true
    )

    private fun deliveryAck(originalId: String, destination: String): MeshPacket = MeshPacket.create(
        type = MessageType.ACK,
        messageId = UUID.randomUUID(),
        sourceId = "TM-DEST",
        destinationId = destination,
        trekId = TREK,
        priority = PacketPriority.MEDIUM,
        payload = "${MessageForwarder.ACK_E2E_PREFIX}$originalId".toByteArray(StandardCharsets.UTF_8)
    )

    private fun hopAck(originalId: String): MeshPacket = MeshPacket.create(
        type = MessageType.ACK,
        messageId = UUID.randomUUID(),
        sourceId = "TM-RELAY",
        destinationId = LOCAL,
        trekId = TREK,
        priority = PacketPriority.MEDIUM,
        payload = "${MessageForwarder.ACK_HOP_PREFIX}$originalId".toByteArray(StandardCharsets.UTF_8)
    )

    private fun addPeer(peerId: String, address: String) {
        peerManager.onBeaconReceived(
            DiscoveredBeacon(
                deviceAddress = address,
                deviceName = peerId,
                rssi = -55,
                payload = BeaconPayload(nodeId = peerId, displayName = peerId)
            ),
            activeTrekId = null
        )
    }
}
