package com.example.mini_project

import com.example.mini_project.mesh.peer.PeerManager
import com.example.mini_project.mesh.peer.TopologyGossip
import com.example.mini_project.mesh.routing.BfsRouter
import com.example.mini_project.mesh.topology.TopologyGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopologyGossipUnitTest {

    @Test
    fun testGossipBuildParseRoundtrip() {
        val bytes = TopologyGossip.build("Ash", listOf("TM-A4F", "TM-B11"))
        val parsed = TopologyGossip.parse(bytes)
        assertNotNull(parsed)
        assertEquals("Ash", parsed?.displayName)
        assertEquals(listOf("TM-A4F", "TM-B11"), parsed?.neighbors)
    }

    @Test
    fun testGossipLegacyPlainNameFallsBack() {
        // v1 senders transmit a bare display name: parser must decline
        // so the receiver uses the legacy plain-name path.
        val legacy = "Ash".toByteArray(Charsets.UTF_8)
        assertNull(TopologyGossip.parse(legacy))
        assertNull(TopologyGossip.parse("not json at all".toByteArray(Charsets.UTF_8)))
        assertNull(TopologyGossip.parse(ByteArray(0)))
    }

    @Test
    fun testGossipEmptyNeighbors() {
        val parsed = TopologyGossip.parse(TopologyGossip.build("Solo", emptyList()))
        assertNotNull(parsed)
        assertTrue(parsed?.neighbors?.isEmpty() == true)
    }

    @Test
    fun testGossipMergeMakesFarPeerRoutable() {
        // A hears only B; B reports [A, C]. After merging, A can route to C.
        val graph = TopologyGraph()
        graph.addEdge("TM-A", "TM-B")

        assertNull(BfsRouter.findShortestRoute(graph, "TM-A", "TM-C"))

        val gossipBytes = TopologyGossip.build("Bee", listOf("TM-A", "TM-C"))
        val gossip = TopologyGossip.parse(gossipBytes)
        assertNotNull(gossip)
        graph.mergeExternalAdjacency("TM-B", gossip!!.neighbors)

        val route = BfsRouter.findShortestRoute(graph, "TM-A", "TM-C")
        assertNotNull(route)
        assertEquals(listOf("TM-A", "TM-B", "TM-C"), route?.path)
    }

    @Test
    fun testBfsSkipsStaleDirectFirstHop() {
        // A still lists far C from an old beacon, but GATT cannot reach it.
        // Ignoring the stale first hop must reveal the relay path via B.
        val graph = TopologyGraph()
        graph.addEdge("TM-A", "TM-B")
        graph.addEdge("TM-A", "TM-C") // stale direct edge
        graph.addEdge("TM-B", "TM-C")

        val direct = BfsRouter.findShortestRoute(graph, "TM-A", "TM-C")
        assertEquals(listOf("TM-A", "TM-C"), direct?.path)

        val relay = BfsRouter.findShortestRoute(graph, "TM-A", "TM-C", ignoreFirstHopTo = "TM-C")
        assertEquals(listOf("TM-A", "TM-B", "TM-C"), relay?.path)
    }

    @Test
    fun testBfsIgnoreIsCaseInsensitive() {
        val graph = TopologyGraph()
        graph.addEdge("TM-A", "TM-B")
        graph.addEdge("TM-A", "TM-C")
        graph.addEdge("TM-B", "TM-C")

        val relay = BfsRouter.findShortestRoute(graph, "TM-A", "TM-C", ignoreFirstHopTo = "tm-c")
        assertEquals(listOf("TM-A", "TM-B", "TM-C"), relay?.path)
    }

    @Test
    fun testGossipedPeerNotedWithoutDirectEdge() {
        val manager = PeerManager("TM-A")
        try {
            manager.noteGossipedPeer("TM-C", "Cee", "TRK-1")
            val peer = manager.getPeer("TM-C")
            assertNotNull(peer)
            // Address-less and not connected: relayable, never "direct".
            assertEquals(null, peer?.bluetoothAddress)
            assertEquals(false, peer?.isDirectlyConnected)
            assertTrue(manager.isGossipFresh("TM-C"))
        } finally {
            manager.destroy()
        }
    }

    @Test
    fun testSelfNeverNotedAsGossiped() {
        val manager = PeerManager("TM-A")
        try {
            manager.noteGossipedPeer("TM-A", "Me", "TRK-1")
            assertNull(manager.getPeer("TM-A"))
        } finally {
            manager.destroy()
        }
    }
}
