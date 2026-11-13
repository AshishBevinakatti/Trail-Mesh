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

    @Test
    fun testDynamicTopologyEdgePruningOnUpdatedGossip() {
        val graph = TopologyGraph()
        graph.addEdge("TM-A", "TM-B")

        // 1. Initial gossip: B connects to C
        graph.updateExternalAdjacency("TM-B", listOf("TM-A", "TM-C"), "TM-A")
        val routeToC = BfsRouter.findShortestRoute(graph, "TM-A", "TM-C")
        assertNotNull(routeToC)
        assertEquals(listOf("TM-A", "TM-B", "TM-C"), routeToC?.path)

        // 2. Updated gossip: C disconnected from B, now D is connected to B
        graph.updateExternalAdjacency("TM-B", listOf("TM-A", "TM-D"), "TM-A")

        // C must no longer be reachable through B
        assertNull(BfsRouter.findShortestRoute(graph, "TM-A", "TM-C"))

        // D is now reachable through B
        val routeToD = BfsRouter.findShortestRoute(graph, "TM-A", "TM-D")
        assertNotNull(routeToD)
        assertEquals(listOf("TM-A", "TM-B", "TM-D"), routeToD?.path)

        // Direct edge between TM-A and TM-B must remain intact
        assertTrue(graph.getNeighbors("TM-A").contains("TM-B"))
    }

    @Test
    fun testDirectNeighborGossipFilterExcludesGossipedFarPeers() {
        val manager = PeerManager("TM-A")
        try {
            // Direct beacon peer
            manager.onBeaconReceived(
                com.example.mini_project.ble.scanner.DiscoveredBeacon(
                    deviceAddress = "BB:BB:BB:02",
                    deviceName = "Bob",
                    rssi = -65,
                    payload = com.example.mini_project.ble.advertiser.BeaconPayload(
                        version = 1,
                        nodeId = "TM-B",
                        trekIdHash = com.example.mini_project.ble.advertiser.BeaconPayload.computeTrekHash("TRK-1"),
                        isSosActive = false,
                        batteryLevel = 90,
                        displayName = "Bob"
                    )
                ),
                activeTrekId = "TRK-1"
            )

            // Gossiped far peer (never heard beacon, no Bluetooth MAC)
            manager.noteGossipedPeer("TM-C", "Charlie", "TRK-1")

            val directNeighbors = manager.getAllPeers()
                .filter {
                    !manager.isSelfNode(it.peerId) &&
                        it.trekId == "TRK-1" &&
                        it.bluetoothAddress != null &&
                        it.isAlive
                }
                .map { it.peerId.trim() }

            // Must include direct peer B and EXCLUDE far peer C
            assertEquals(listOf("TM-B"), directNeighbors)
        } finally {
            manager.destroy()
        }
    }
}
