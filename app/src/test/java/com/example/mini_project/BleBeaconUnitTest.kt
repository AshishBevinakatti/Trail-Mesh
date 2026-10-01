package com.example.mini_project

import com.example.mini_project.ble.BleConstants
import com.example.mini_project.ble.advertiser.BeaconPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleBeaconUnitTest {

    @Test
    fun testBleConstantsValidUuids() {
        assertNotNull(BleConstants.TRAILMESH_SERVICE_UUID)
        assertNotNull(BleConstants.CHAR_RX_UUID)
        assertNotNull(BleConstants.CHAR_TX_UUID)
        assertNotNull(BleConstants.CLIENT_CONFIG_DESCRIPTOR_UUID)
        assertEquals(0x544D, BleConstants.MANUFACTURER_ID)
    }

    @Test
    fun testBeaconPayloadSerializationRoundtrip() {
        val original = BeaconPayload(
            version = 1,
            nodeId = "TM-A4F",
            trekIdHash = 12345678,
            isSosActive = false,
            batteryLevel = 85
        )

        val bytes = original.toByteArray()
        assertEquals(13, bytes.size)

        val deserialized = BeaconPayload.fromByteArray(bytes)
        assertNotNull(deserialized)
        assertEquals(original.version, deserialized?.version)
        assertEquals(original.nodeId, deserialized?.nodeId)
        assertEquals(original.trekIdHash, deserialized?.trekIdHash)
        assertFalse(deserialized!!.isSosActive)
        assertEquals(85, deserialized.batteryLevel)
    }

    @Test
    fun testBeaconPayloadSosActive() {
        val sosBeacon = BeaconPayload(
            version = 1,
            nodeId = "TM-999",
            trekIdHash = 9999,
            isSosActive = true,
            batteryLevel = 42
        )

        val bytes = sosBeacon.toByteArray()
        val parsed = BeaconPayload.fromByteArray(bytes)

        assertNotNull(parsed)
        assertTrue(parsed!!.isSosActive)
        assertEquals(42, parsed.batteryLevel)
    }

    @Test
    fun testTrekHashConsistency() {
        val hash1 = BeaconPayload.computeTrekHash("TRK-HIMALAYA-2026")
        val hash2 = BeaconPayload.computeTrekHash("TRK-HIMALAYA-2026")
        val hashNull = BeaconPayload.computeTrekHash(null)

        assertEquals(hash1, hash2)
        assertEquals(0, hashNull)
    }
}
