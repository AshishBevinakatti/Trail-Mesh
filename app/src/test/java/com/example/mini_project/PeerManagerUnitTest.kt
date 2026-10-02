package com.example.mini_project

import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.scanner.DiscoveredBeacon
import com.example.mini_project.domain.model.ConnectionState
import com.example.mini_project.domain.model.ProximityLevel
import com.example.mini_project.mesh.peer.PeerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PeerManagerUnitTest {

    private lateinit var peerManager: PeerManager

    @Before
    fun setup() {
        peerManager = PeerManager(localNodeId = "TM-LOCAL", scope = CoroutineScope(Dispatchers.Default))
    }

    @Test
    fun testIgnoreLocalNodeBeacons() {
        val selfBeacon = DiscoveredBeacon(
            deviceAddress = "00:11:22:33:44:55",
            deviceName = "My Self",
            rssi = -40,
            payload = BeaconPayload(nodeId = "TM-LOCAL")
        )

        peerManager.onBeaconReceived(selfBeacon, activeTrekId = "TREK-1")
        assertEquals(0, peerManager.getAllPeers().size)
    }

    @Test
    fun testPeerDiscoveryAndRssiSmoothing() {
        val trekId = "TRK-ROOPKUND"
        val trekHash = BeaconPayload.computeTrekHash(trekId)

        val beacon1 = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:01",
            deviceName = "Alice Phone",
            rssi = -50,
            payload = BeaconPayload(nodeId = "TM-ALICE", trekIdHash = trekHash)
        )

        peerManager.onBeaconReceived(beacon1, activeTrekId = trekId)
        val peerAfterFirst = peerManager.getPeer("TM-ALICE")
        assertNotNull(peerAfterFirst)
        assertEquals("TM-ALICE", peerAfterFirst?.peerId)
        assertEquals(-50, peerAfterFirst?.rssi)
        assertEquals(trekId, peerAfterFirst?.trekId)
        assertEquals(ProximityLevel.NEAR, peerAfterFirst?.proximity)

        // Second beacon with weaker signal (-80 dBm)
        // Smoothed = (0.3 * -80 + 0.7 * -50) = -24 + -35 = -59 dBm
        val beacon2 = beacon1.copy(rssi = -80)
        peerManager.onBeaconReceived(beacon2, activeTrekId = trekId)
        val peerAfterSecond = peerManager.getPeer("TM-ALICE")
        assertEquals(-59, peerAfterSecond?.rssi)
    }

    @Test
    fun testConnectionStateUpdate() {
        val beacon = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:02",
            deviceName = "Bob",
            rssi = -60,
            payload = BeaconPayload(nodeId = "TM-BOB")
        )

        peerManager.onBeaconReceived(beacon, null)
        assertEquals(ConnectionState.DISCONNECTED, peerManager.getPeer("TM-BOB")?.connectionState)

        peerManager.updatePeerConnectionState("TM-BOB", ConnectionState.CONNECTED)
        assertEquals(ConnectionState.CONNECTED, peerManager.getPeer("TM-BOB")?.connectionState)
        assertTrue(peerManager.getConnectedPeers().any { it.peerId == "TM-BOB" })
    }

    @Test
    fun testPruneStalePeers() {
        val beacon = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:03",
            deviceName = "Charlie",
            rssi = -65,
            payload = BeaconPayload(nodeId = "TM-CHARLIE")
        )

        peerManager.onBeaconReceived(beacon, null)
        peerManager.updatePeerConnectionState("TM-CHARLIE", ConnectionState.CONNECTED)

        // Simulate time passing (50 seconds: past disconnect timeout)
        val peer = peerManager.getPeer("TM-CHARLIE")
        val stalePeer = peer?.copy(lastSeen = System.currentTimeMillis() - 50_000L)

        assertFalse(stalePeer!!.isAlive)
    }

    @Test
    fun testBeaconPayloadDisplayNameSerialization() {
        val payload = BeaconPayload(
            nodeId = "TM-001",
            displayName = "Alice"
        )
        val bytes = payload.toByteArray()
        val parsed = BeaconPayload.fromByteArray(bytes)
        assertNotNull(parsed)
        assertEquals("TM-001", parsed?.nodeId)
        assertEquals("Alice", parsed?.displayName)
    }

    @Test
    fun testPeerDisplayNameUpdatedFromBeacon() {
        var notifiedPeer: com.example.mini_project.domain.model.Peer? = null
        peerManager.onPeerDiscovered = { notifiedPeer = it }

        // Initial beacon with default/first name
        val beacon1 = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:04",
            deviceName = "OldName",
            rssi = -60,
            payload = BeaconPayload(nodeId = "TM-DAVE", displayName = "DaveOld")
        )
        peerManager.onBeaconReceived(beacon1, null)
        assertEquals("DaveOld", peerManager.getPeer("TM-DAVE")?.displayName)
        assertEquals("DaveOld", notifiedPeer?.displayName)

        // Updated beacon with changed profile name
        val beacon2 = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:04",
            deviceName = "OldName",
            rssi = -55,
            payload = BeaconPayload(nodeId = "TM-DAVE", displayName = "DaveNew")
        )
        peerManager.onBeaconReceived(beacon2, null)
        assertEquals("DaveNew", peerManager.getPeer("TM-DAVE")?.displayName)
        assertEquals("DaveNew", notifiedPeer?.displayName)
    }

    @Test
    fun testPeerDisplayNameUpdatedDirectly() {
        var notified = false
        peerManager.onPeerDiscovered = { notified = true }

        val beacon = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:05",
            deviceName = "Eve",
            rssi = -50,
            payload = BeaconPayload(nodeId = "TM-EVE", displayName = "Eve")
        )
        peerManager.onBeaconReceived(beacon, null)
        assertEquals("Eve", peerManager.getPeer("TM-EVE")?.displayName)

        notified = false
        peerManager.updatePeerDisplayName("TM-EVE", "Eve Trailmaster")
        assertEquals("Eve Trailmaster", peerManager.getPeer("TM-EVE")?.displayName)
        assertTrue(notified)
    }
}
