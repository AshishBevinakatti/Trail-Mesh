package com.example.mini_project

import com.example.mini_project.ble.protocol.MeshPacket
import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.data.repository.RouteRepository
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.Route
import com.example.mini_project.mesh.forwarding.DuplicatePacketFilter
import com.example.mini_project.mesh.forwarding.ForwardingResult
import com.example.mini_project.mesh.forwarding.MessageForwarder
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.recovery.RouteRecoveryEngine
import com.example.mini_project.mesh.topology.TopologyGraph
import com.example.mini_project.security.CryptoManager
import com.example.mini_project.sos.SosManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets

class MultiHopRelayUnitTest {

    private lateinit var graph: TopologyGraph
    private lateinit var filter: DuplicatePacketFilter
    private lateinit var peerManager: PeerManager
    private lateinit var forwarder: MessageForwarder

    private val memoryRepo = object : MessageRepository(null) {
        val store = mutableMapOf<String, Message>()
        override fun saveMessage(message: Message) { store[message.messageId] = message }
        override fun getMessage(messageId: String): Message? = store[messageId]
        override fun getQueuedMessages(): List<Message> =
            store.values.filter { it.status == MessageStatus.QUEUED }
        override fun getPendingRetryMessages(maxRetries: Int): List<Message> =
            store.values.filter {
                (it.status == MessageStatus.QUEUED || it.status == MessageStatus.RETRYING) &&
                    it.retryCount <= maxRetries
            }
        override fun updateMessageStatus(messageId: String, status: MessageStatus, retryIncrement: Boolean) {
            store[messageId]?.let {
                store[messageId] = it.copy(
                    status = status,
                    retryCount = if (retryIncrement) it.retryCount + 1 else it.retryCount
                )
            }
        }
    }

    @Before
    fun setup() {
        graph = TopologyGraph()
        filter = DuplicatePacketFilter()
        peerManager = PeerManager("TM-A")
        forwarder = MessageForwarder(
            localNodeId = "TM-A",
            graph = graph,
            duplicateFilter = filter,
            messageRepository = memoryRepo,
            peerManager = peerManager
        )
    }

    @Test
    fun testDuplicateOfDeliveredMessageStillReturnsDuplicate() {
        // First arrival delivers; the retry arrives as DUPLICATE (and the
        // forwarder re-sends the E2E ACK internally — no GATT here to observe,
        // but the path must not crash and must stay idempotent).
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-B",
            destinationId = "TM-A",
            trekId = "TRK-1",
            payload = "via relay".toByteArray(StandardCharsets.UTF_8)
        )
        assertEquals(ForwardingResult.DELIVERED_LOCALLY, forwarder.processIncomingPacket(packet, "AA:BB:CC:01"))
        assertEquals(ForwardingResult.DUPLICATE, forwarder.processIncomingPacket(packet, "AA:BB:CC:01"))
        // Original delivery intact, exactly one stored copy.
        assertEquals(1, memoryRepo.store.size)
    }

    @Test
    fun testEncryptedPayloadRevealedOnlyAtDestination() {
        forwarder.cryptoProvider = { CryptoManager("trek-secret") }

        val cipher = CryptoManager("trek-secret").encrypt("meet at camp".toByteArray(StandardCharsets.UTF_8))
        // Ciphertext must differ from plaintext on the wire.
        assertEquals(false, cipher.contentEquals("meet at camp".toByteArray(StandardCharsets.UTF_8)))

        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-B",
            destinationId = "TM-A",
            trekId = "TRK-1",
            payload = cipher
        )
        var delivered: Message? = null
        forwarder.onMessageDeliveredLocally = { delivered = it }
        assertEquals(ForwardingResult.DELIVERED_LOCALLY, forwarder.processIncomingPacket(packet, "AA:BB:CC:01"))
        assertEquals("meet at camp", delivered?.payload)
    }

    @Test
    fun testWrongPasskeyFailsClosedWithoutDelivery() {
        // Receiver with a different passkey cannot authenticate: fail closed
        // instead of saving raw ciphertext or sending a false DELIVERED ACK.
        forwarder.cryptoProvider = { CryptoManager("wrong-secret") }
        val cipher = CryptoManager("trek-secret").encrypt("meet at camp".toByteArray(StandardCharsets.UTF_8))
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-B",
            destinationId = "TM-A",
            trekId = "TRK-1",
            payload = cipher
        )
        var delivered: Message? = null
        forwarder.onMessageDeliveredLocally = { delivered = it }
        assertEquals(ForwardingResult.DECRYPTION_FAILED, forwarder.processIncomingPacket(packet, "AA:BB:CC:01"))
        assertEquals(null, delivered)
        assertEquals(null, memoryRepo.getMessage(packet.header.messageId.toString()))
    }

    @Test
    fun testNoCryptoStaysPlaintext() {
        // Treks without a passkey behave exactly as before.
        val packet = MeshPacket.create(
            type = MessageType.TEXT,
            sourceId = "TM-B",
            destinationId = "TM-A",
            trekId = "TRK-1",
            payload = "plain hello".toByteArray(StandardCharsets.UTF_8)
        )
        var delivered: Message? = null
        forwarder.onMessageDeliveredLocally = { delivered = it }
        assertEquals(ForwardingResult.DELIVERED_LOCALLY, forwarder.processIncomingPacket(packet, "AA:BB:CC:01"))
        assertEquals("plain hello", delivered?.payload)
    }

    @Test
    fun testDirectLinkLossKeepsGossipEdges() {
        val routeRepo = object : RouteRepository(null) {
            val routes = mutableListOf<Route>()
            override fun saveRoute(route: Route) { routes.add(route) }
            override fun invalidateRoutesThrough(nodeId: String) {
                routes.replaceAll { if (it.path.contains(nodeId)) it.copy(isValid = false) else it }
            }
        }
        val recovery = RouteRecoveryEngine(
            localNodeId = "TM-A",
            graph = graph,
            routeRepository = routeRepo,
            messageRepository = memoryRepo,
            messageForwarder = forwarder
        )
        // A-B direct plus B-C learned via gossip.
        graph.addEdge("TM-A", "TM-B")
        graph.addEdge("TM-B", "TM-C")

        val message = Message(
            messageId = "msg_relay_1",
            senderId = "TM-A",
            destinationId = "TM-C",
            trekId = "TRK-1",
            type = MessageType.TEXT,
            payload = "hop test",
            status = MessageStatus.QUEUED
        )
        memoryRepo.saveMessage(message)

        // My direct beacon to C (stale) dies: only the A-C edge may go.
        graph.addEdge("TM-A", "TM-C")
        recovery.onDirectLinkLost("TM-C")

        // B-C gossip edge survives and the pending message reroutes via B.
        assertTrue(graph.getNeighbors("TM-B").contains("TM-C"))
        val recovered = routeRepo.routes.lastOrNull { it.destination == "TM-C" && it.isValid }
        assertNotNull(recovered)
        assertEquals(listOf("TM-A", "TM-B", "TM-C"), recovered?.path)
    }

    @Test
    fun testSosPayloadEncryptDecryptRoundtrip() {
        val crypto = CryptoManager("trek-secret")
        val sos = SosManager("TM-A", CoroutineScope(Dispatchers.Default)) {}
        try {
            sos.payloadEncrypt = { raw -> crypto.encrypt(raw) }
            sos.payloadDecrypt = { raw -> crypto.decrypt(raw) }
            val packet = sos.buildSosPacket(
                alertId = "123e4567-e89b-12d3-a456-426614174000",
                trekId = "TRK-1",
                alertText = "Need help at ridge",
                isResolved = false
            )
            // On the wire it is opaque…
            assertEquals(false, String(packet.payload, StandardCharsets.UTF_8).contains("ridge"))
            // …and the destination reveals it.
            val alert = sos.handleIncomingSosPacket(packet)
            assertNotNull(alert)
            assertEquals("Need help at ridge", alert?.messageText)
        } finally {
            sos.clear()
        }
    }
}
