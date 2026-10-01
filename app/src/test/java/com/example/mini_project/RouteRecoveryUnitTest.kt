package com.example.mini_project

import com.example.mini_project.data.repository.MessageRepository
import com.example.mini_project.data.repository.RouteRepository
import com.example.mini_project.domain.model.Message
import com.example.mini_project.domain.model.MessageStatus
import com.example.mini_project.domain.model.MessageType
import com.example.mini_project.domain.model.PacketPriority
import com.example.mini_project.domain.model.Route
import com.example.mini_project.mesh.forwarding.DuplicatePacketFilter
import com.example.mini_project.mesh.forwarding.MessageForwarder
import com.example.mini_project.mesh.forwarding.StoreAndForwardEngine
import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.recovery.RouteRecoveryEngine
import com.example.mini_project.mesh.topology.TopologyGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class RouteRecoveryUnitTest {

    private lateinit var graph: TopologyGraph
    private lateinit var forwarder: MessageForwarder
    private lateinit var recoveryEngine: RouteRecoveryEngine
    private lateinit var storeAndForwardEngine: StoreAndForwardEngine

    private val memoryMessageRepo = object : MessageRepository(null) {
        val messages = mutableMapOf<String, Message>()
        override fun saveMessage(message: Message) { messages[message.messageId] = message }
        override fun getMessage(messageId: String): Message? = messages[messageId]
        override fun getQueuedMessages(): List<Message> = messages.values.filter { it.status == MessageStatus.QUEUED }
        override fun getPendingRetryMessages(maxRetries: Int): List<Message> =
            messages.values.filter { (it.status == MessageStatus.QUEUED || it.status == MessageStatus.RETRYING) && it.retryCount <= maxRetries }
        override fun updateMessageStatus(messageId: String, status: MessageStatus, retryIncrement: Boolean) {
            messages[messageId]?.let {
                messages[messageId] = it.copy(
                    status = status,
                    retryCount = if (retryIncrement) it.retryCount + 1 else it.retryCount
                )
            }
        }
    }

    private val memoryRouteRepo = object : RouteRepository(null) {

        val routes = mutableListOf<Route>()
        override fun saveRoute(route: Route) { routes.add(route) }
        override fun invalidateRoutesThrough(nodeId: String) {
            routes.replaceAll { if (it.path.contains(nodeId)) it.copy(isValid = false) else it }
        }
    }

    @Before
    fun setup() {
        graph = TopologyGraph()
        val peerManager = PeerManager("TM-A")
        val filter = DuplicatePacketFilter()

        forwarder = MessageForwarder(
            localNodeId = "TM-A",
            graph = graph,
            duplicateFilter = filter,
            messageRepository = memoryMessageRepo,
            peerManager = peerManager
        )

        recoveryEngine = RouteRecoveryEngine(
            localNodeId = "TM-A",
            graph = graph,
            routeRepository = memoryRouteRepo,
            messageRepository = memoryMessageRepo,
            messageForwarder = forwarder
        )

        storeAndForwardEngine = StoreAndForwardEngine(
            localNodeId = "TM-A",
            graph = graph,
            messageRepository = memoryMessageRepo,
            messageForwarder = forwarder
        )
    }

    @Test
    fun testAutomaticRouteRecoveryWhenRelayDrops() {
        // Topology: A - B - C - D
        // Alternate path: B - E - D
        graph.addEdge("TM-A", "TM-B")
        graph.addEdge("TM-B", "TM-C")
        graph.addEdge("TM-C", "TM-D")
        graph.addEdge("TM-B", "TM-E")
        graph.addEdge("TM-E", "TM-D")

        // Queued message awaiting delivery to TM-D
        val message = Message(
            messageId = "msg_recover_1",
            senderId = "TM-A",
            destinationId = "TM-D",
            trekId = "TRK-1",
            type = MessageType.TEXT,
            payload = "Trail report",
            status = MessageStatus.QUEUED
        )
        memoryMessageRepo.saveMessage(message)

        var recoveredRoute: Route? = null
        recoveryEngine.onRouteRecovered = { recoveredRoute = it }

        // Relay node TM-C disappears!
        recoveryEngine.onNodeLost("TM-C")

        assertNotNull("Alternate route should be discovered automatically", recoveredRoute)
        assertEquals(listOf("TM-A", "TM-B", "TM-E", "TM-D"), recoveredRoute?.path)
    }

    @Test
    fun testStoreAndForwardRetryExhaustionMarksFailed() {
        val failingMessage = Message(
            messageId = "msg_fail_1",
            senderId = "TM-A",
            destinationId = "TM-UNREACHABLE",
            trekId = "TRK-1",
            payload = "Hello?",
            status = MessageStatus.QUEUED,
            retryCount = 5 // Max retries reached
        )
        memoryMessageRepo.saveMessage(failingMessage)

        storeAndForwardEngine.processPendingRetries()

        val updated = memoryMessageRepo.getMessage("msg_fail_1")
        assertEquals(MessageStatus.FAILED, updated?.status)
    }
}
