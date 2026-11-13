package com.example.mini_project

import com.example.mini_project.ble.advertiser.BeaconPayload
import com.example.mini_project.ble.scanner.DiscoveredBeacon
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.mesh.peer.PeerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeerLocationUnitTest {

    @Test
    fun testPeerLocationIsStoredAtRuntimeAndCanBeCleared() {
        val manager = PeerManager(localNodeId = "TM-LOCAL", scope = CoroutineScope(Dispatchers.Default))
        val beacon = DiscoveredBeacon(
            deviceAddress = "AA:BB:CC:DD:EE:10",
            deviceName = "Alice",
            rssi = -60,
            payload = BeaconPayload(nodeId = "TM-ALICE")
        )
        manager.onBeaconReceived(beacon, activeTrekId = "TRK-1")

        val location = SharedLocation(12.9, 77.5, 8f, System.currentTimeMillis())
        manager.updatePeerLocation("TM-ALICE", location)
        assertEquals(location, manager.getPeer("TM-ALICE")?.location)

        manager.clearPeerLocations()
        assertNull(manager.getPeer("TM-ALICE")?.location)

        manager.updatePeerLocation("TM-ALICE", location)
        manager.updatePeerLocation("TM-ALICE", null)
        assertNull(manager.getPeer("TM-ALICE")?.location)
    }
}
