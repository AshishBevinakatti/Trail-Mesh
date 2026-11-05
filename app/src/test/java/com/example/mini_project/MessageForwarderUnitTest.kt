package com.example.mini_project

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.data.database.TrailMeshDatabase
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Peer
import com.example.mini_project.mesh.forwarding.DuplicatePacketFilter
import com.example.mini_project.mesh.forwarding.ForwardingResult
import com.example.mini_project.mesh.forwarding.MessageForwarder
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.topology.TopologyGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.UUID

class MessageForwarderUnitTest {

    private lateinit var forwarder: MessageForwarder
    private lateinit var graph: TopologyGraph
    private lateinit var filter: DuplicatePacketFilter
    private lateinit var peerManager: PeerManager

    // In-memory mock repository for tests
    private val memoryRepo = object : MessageRepository(null) {

        val store = mutableMapOf<String, Message>()
        override fun saveMessage(message: Message) { store[message.messageId] = message }
        override fun getMessage(messageId: String): Message? = store[messageId]
        override fun updateMessageStatus(messageId: String, status: MessageStatus, retryIncrement: Boolean) {
            store[messageId]?.let { store[messageId] = it.copy(status = status) }
        }
    }

    @Before
    fun setup() {
        graph = TopologyGraph()
        filter = DuplicatePacketFilter()
        peerManager = PeerManager("TM-LOCAL")

        forwarder = MessageForwarder(
            localNodeId = "TM-LOCAL",
            graph = graph,
            duplicateFilter = filter,
            messageRepository = memoryRepo,
            peerManager = peerManager
        )
    }

    @Test
    fun testIncomingPacketDeliveredLocally() {
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-ALICE",
            destinationId = "TM-LOCAL",
            trekId = "TRK-1",
            payload = "Hello Local Node".toByteArray(StandardCharsets.UTF_8)
        )

        var deliveredMessage: Message? = null
        forwarder.onMessageDeliveredLocally = { deliveredMessage = it }

        val result = forwarder.processIncomingPacket(packet, "AA:BB:CC:01")
        assertEquals(ForwardingResult.DELIVERED_LOCALLY, result)
        assertNotNull(deliveredMessage)
        assertEquals("Hello Local Node", deliveredMessage?.payload)
        assertEquals(MessageStatus.DELIVERED, deliveredMessage?.status)
    }

    @Test
    fun testDuplicatePacketRejected() {
        val messageId = UUID.randomUUID()
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            messageId = messageId,
            sourceId = "TM-ALICE",
            destinationId = "TM-LOCAL",
            trekId = "TRK-1",
            payload = "Duplicate check".toByteArray(StandardCharsets.UTF_8)
        )

        val firstResult = forwarder.processIncomingPacket(packet, "AA:BB:CC:01")
        assertEquals(ForwardingResult.DELIVERED_LOCALLY, firstResult)

        // Same packet arriving again
        val secondResult = forwarder.processIncomingPacket(packet, "AA:BB:CC:01")
        assertEquals(ForwardingResult.DUPLICATE, secondResult)
    }

    @Test
    fun testImagePacketsSharingOneTransferIdAreAllDelivered() {
        val transferId = UUID.randomUUID()
        val delivered = mutableListOf<Message>()
        forwarder.onMessageDeliveredLocally = { delivered.add(it) }

        // One image transfer deliberately reuses the same UUID for START,
        // every CHUNK and END. Before image-aware dedupe only the first packet
        // reached local delivery; the rest were dropped as duplicates.
        val start = MeshPacket.create(
            type = MessageType.IMAGE_START,
            messageId = transferId,
            sourceId = "TM-ALICE",
            destinationId = "TM-LOCAL",
            trekId = "TRK-1",
            priority = PacketPriority.LOW,
            sequenceNumber = 0,
            totalChunks = 3,
            payload = "transfer|3|300|abc".toByteArray(StandardCharsets.UTF_8)
        )
        val chunk0 = MeshPacket.create(
            type = MessageType.IMAGE_CHUNK,
            messageId = transferId,
            sourceId = "TM-ALICE",
            destinationId = "TM-LOCAL",
            trekId = "TRK-1",
            priority = PacketPriority.LOW,
            sequenceNumber = 0,
            totalChunks = 3,
            payload = ByteArray(100) { 1 }
        )
        val chunk1 = MeshPacket.create(
            type = MessageType.IMAGE_CHUNK,
            messageId = transferId,
            sourceId = "TM-ALICE",
            destinationId = "TM-LOCAL",
            trekId = "TRK-1",
            priority = PacketPriority.LOW,
            sequenceNumber = 1,
            totalChunks = 3,
            payload = ByteArray(100) { 2 }
        )
        val chunk2 = MeshPacket.create(
            type = MessageType.IMAGE_CHUNK,
            messageId = transferId,
            sourceId = "TM-ALICE",
            destinationId = "TM-LOCAL",
            trekId = "TRK-1",
            priority = PacketPriority.LOW,
            sequenceNumber = 2,
            totalChunks = 3,
            payload = ByteArray(100) { 3 }
        )
        val end = MeshPacket.create(
            type = MessageType.IMAGE_END,
            messageId = transferId,
            sourceId = "TM-ALICE",
            destinationId = "TM-LOCAL",
            trekId = "TRK-1",
            priority = PacketPriority.LOW,
            sequenceNumber = 3,
            totalChunks = 3,
            payload = ByteArray(0)
        )

        listOf(start, chunk0, chunk1, chunk2, end).forEach { packet ->
            assertEquals(
                ForwardingResult.DELIVERED_LOCALLY,
                forwarder.processIncomingPacket(packet, "AA:BB:CC:01")
            )
        }

        assertEquals(5, delivered.size)

        // A retransmitted chunk must still be suppressed.
        assertEquals(
            ForwardingResult.DUPLICATE,
            forwarder.processIncomingPacket(chunk1, "AA:BB:CC:01")
        )
    }

    @Test
    fun testRelayPacketWhenDestinationIsNotMe() {
        // Topology: TM-ALICE -> TM-LOCAL (me) -> TM-BOB
        graph.addEdge("TM-LOCAL", "TM-BOB")

        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-ALICE",
            destinationId = "TM-BOB", // Destined for Bob, I am relay
            trekId = "TRK-1",
            ttl = 4,
            payload = "Relay test".toByteArray(StandardCharsets.UTF_8)
        )

        val result = forwarder.processIncomingPacket(packet, "AA:BB:CC:01")
        // Since Bob has no bluetooth address in peerManager mock, it queues for route/transfer
        assertEquals(ForwardingResult.QUEUED_FOR_ROUTE, result)
        assertEquals(1, forwarder.relayQueueSize)
    }

    @Test
    fun testFlushRelayQueueForwardsWhenRouteDiscovered() {
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-ALICE",
            destinationId = "TM-BOB",
            trekId = "TRK-1",
            ttl = 4,
            payload = "Relay test".toByteArray(StandardCharsets.UTF_8)
        )

        // Arrives when no route to Bob exists
        forwarder.processIncomingPacket(packet, "AA:BB:CC:01")
        assertEquals(1, forwarder.relayQueueSize)

        // Now Bob connects or route is discovered
        graph.addEdge("TM-LOCAL", "TM-BOB")
        peerManager.onBeaconReceived(
            com.example.mini_project.ble.scanner.DiscoveredBeacon(
                deviceAddress = "BB:BB:BB:02",
                deviceName = "Bob",
                rssi = -60,
                payload = com.example.mini_project.ble.advertiser.BeaconPayload(
                    version = 1,
                    nodeId = "TM-BOB",
                    trekIdHash = 0,
                    isSosActive = false,
                    batteryLevel = 90,
                    displayName = "Bob"
                )
            ),
            activeTrekId = "TRK-1"
        )

        var dispatchedTarget: String? = null
        var dispatchedPacket: MeshPacket? = null
        forwarder.packetDispatcher = { target, pkt, onComplete ->
            dispatchedTarget = target
            dispatchedPacket = pkt
            onComplete(true)
        }

        forwarder.flushRelayQueue()
        assertEquals(0, forwarder.relayQueueSize)
        assertEquals("BB:BB:BB:02", dispatchedTarget)
        assertEquals(packet.header.messageId, dispatchedPacket?.header?.messageId)
    }

    @Test
    fun testOutboundTrafficUsesPacketDispatcher() {
        peerManager.onBeaconReceived(
            com.example.mini_project.ble.scanner.DiscoveredBeacon(
                deviceAddress = "BB:BB:BB:02",
                deviceName = "Bob",
                rssi = -60,
                payload = com.example.mini_project.ble.advertiser.BeaconPayload(
                    version = 1,
                    nodeId = "TM-BOB",
                    trekIdHash = 0,
                    isSosActive = false,
                    batteryLevel = 90,
                    displayName = "Bob"
                )
            ),
            activeTrekId = "TRK-1"
        )

        var dispatchedTarget: String? = null
        var dispatchedPacket: MeshPacket? = null
        forwarder.packetDispatcher = { target, pkt, onComplete ->
            dispatchedTarget = target
            dispatchedPacket = pkt
            onComplete(true)
        }

        val msg = Message(
            messageId = UUID.randomUUID().toString(),
            senderId = "TM-LOCAL",
            destinationId = "TM-BOB",
            trekId = "TRK-1",
            type = MessageType.TEXT,
            payload = "Hello Dispatcher",
            status = MessageStatus.QUEUED
        )
        memoryRepo.saveMessage(msg)

        forwarder.sendOutgoingMessage(msg) {}

        assertEquals("BB:BB:BB:02", dispatchedTarget)
        assertNotNull(dispatchedPacket)
        assertEquals("TM-BOB", dispatchedPacket?.header?.destinationId)
    }

    @Test
    fun testTtlZeroExpiredDropped() {
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-ALICE",
            destinationId = "TM-BOB",
            trekId = "TRK-1",
            ttl = 0, // Exhausted
            payload = "Dead packet".toByteArray(StandardCharsets.UTF_8)
        )

        val result = forwarder.processIncomingPacket(packet, "AA:BB:CC:01")
        assertEquals(ForwardingResult.TTL_EXPIRED, result)
    }
}
