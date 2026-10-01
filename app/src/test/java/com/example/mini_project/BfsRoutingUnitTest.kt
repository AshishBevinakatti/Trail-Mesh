package com.example.mini_project

import com.example.mini_project.mesh.forwarding.DuplicatePacketFilter
import com.example.mini_project.mesh.routing.BfsRouter
import com.example.mini_project.mesh.topology.TopologyGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class BfsRoutingUnitTest {

    private lateinit var graph: TopologyGraph
    private lateinit var duplicateFilter: DuplicatePacketFilter

    @Before
    fun setup() {
        graph = TopologyGraph()
        duplicateFilter = DuplicatePacketFilter()
    }

    @Test
    fun testDirectHopRouting() {
        graph.addEdge("A", "B")
        val route = BfsRouter.findShortestRoute(graph, "A", "B")

        assertNotNull(route)
        assertEquals(listOf("A", "B"), route?.path)
        assertEquals(1, route?.hopCount)
        assertTrue(route!!.isDirect)
    }

    @Test
    fun testFourNodeLinearMultiHop() {
        // Topology: A - B - C - D
        graph.addEdge("A", "B")
        graph.addEdge("B", "C")
        graph.addEdge("C", "D")

        val route = BfsRouter.findShortestRoute(graph, "A", "D")

        assertNotNull(route)
        assertEquals(listOf("A", "B", "C", "D"), route?.path)
        assertEquals(3, route?.hopCount)
        assertFalse(route!!.isDirect)
        assertEquals("B", route.nextHopAfter("A"))
        assertEquals("C", route.nextHopAfter("B"))
        assertEquals("D", route.nextHopAfter("C"))
    }

    @Test
    fun testShortestPathChosenOverLongerPath() {
        // Topology:
        // A - B - C - D (3 hops)
        // A - E - D     (2 hops)
        graph.addEdge("A", "B")
        graph.addEdge("B", "C")
        graph.addEdge("C", "D")

        graph.addEdge("A", "E")
        graph.addEdge("E", "D")

        val route = BfsRouter.findShortestRoute(graph, "A", "D")

        assertNotNull(route)
        assertEquals("BFS must choose shortest hop path", listOf("A", "E", "D"), route?.path)
        assertEquals(2, route?.hopCount)
    }

    @Test
    fun testCycleDoesNotCauseInfiniteLoop() {
        // Triangular cycle: A - B - C - A
        graph.addEdge("A", "B")
        graph.addEdge("B", "C")
        graph.addEdge("C", "A")

        val route = BfsRouter.findShortestRoute(graph, "A", "C")
        assertNotNull(route)
        assertEquals(listOf("A", "C"), route?.path)
        assertEquals(1, route?.hopCount)
    }

    @Test
    fun testUnreachableNodeReturnsNull() {
        graph.addEdge("A", "B")
        graph.addNode("Z") // Disconnected island node

        val route = BfsRouter.findShortestRoute(graph, "A", "Z")
        assertNull("Unreachable node must return null", route)
    }

    @Test
    fun testDynamicRouteRecoveryOnRelayLoss() {
        // Initial Network: A -> B -> C -> D
        // Alternate route via E: B -> E -> D
        graph.addEdge("A", "B")
        graph.addEdge("B", "C")
        graph.addEdge("C", "D")
        graph.addEdge("B", "E")
        graph.addEdge("E", "D")

        // First route should be A -> B -> C -> D or A -> B -> E -> D (both 3 hops)
        val initialRoute = BfsRouter.findShortestRoute(graph, "A", "D")
        assertNotNull(initialRoute)
        assertEquals(3, initialRoute?.hopCount)

        // Relay C fails and disappears!
        graph.removeNode("C")

        // Invalidate and re-run route discovery
        val recoveredRoute = BfsRouter.findShortestRoute(graph, "A", "D")
        assertNotNull(recoveredRoute)
        assertEquals(listOf("A", "B", "E", "D"), recoveredRoute?.path)
        assertEquals(3, recoveredRoute?.hopCount)
        assertFalse(recoveredRoute!!.path.contains("C"))
    }

    @Test
    fun testDuplicatePacketLoopPrevention() {
        val messageId = UUID.randomUUID()

        // First time processing this packet ID
        assertFalse(duplicateFilter.isDuplicate(messageId))
        val firstProcessed = duplicateFilter.markSeen(messageId)
        assertTrue("First packet should be processed", firstProcessed)

        // Second time arriving at the node
        assertTrue(duplicateFilter.isDuplicate(messageId))
        val secondProcessed = duplicateFilter.markSeen(messageId)
        assertFalse("Duplicate packet must be rejected", secondProcessed)
    }
}
