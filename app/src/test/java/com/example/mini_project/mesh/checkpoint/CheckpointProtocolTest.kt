package com.example.mini_project.mesh.checkpoint

import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.model.CheckpointCheckIn
import com.example.mini_project.domain.model.TrekCheckpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckpointProtocolTest {

    @Test
    fun testCheckpointEncodeAndDecode() {
        val original = TrekCheckpoint(
            checkpointId = "cp-123-uuid",
            trekId = "TREK-KUDREMUKH",
            sequenceNumber = 1,
            name = "Water Stream Crossing",
            latitude = 13.1292,
            longitude = 75.2678,
            altitude = 1450.5,
            radiusMeters = 25.0f,
            creatorId = "LEADER-NODE-1",
            creatorName = "Ashish (Leader)",
            createdAt = 1730000000000L
        )

        val encoded = CheckpointProtocol.encodeCheckpoint(original)
        assertTrue(encoded.isNotEmpty())

        val decoded = CheckpointProtocol.decodeCheckpoint(encoded)
        assertNotNull(decoded)
        assertEquals(original.checkpointId, decoded!!.checkpointId)
        assertEquals(original.trekId, decoded.trekId)
        assertEquals(original.sequenceNumber, decoded.sequenceNumber)
        assertEquals(original.name, decoded.name)
        assertEquals(original.latitude, decoded.latitude, 0.00001)
        assertEquals(original.longitude, decoded.longitude, 0.00001)
        assertEquals(original.altitude, decoded.altitude, 0.1)
        assertEquals(original.radiusMeters, decoded.radiusMeters, 0.1f)
        assertEquals(original.creatorId, decoded.creatorId)
        assertEquals(original.creatorName, decoded.creatorName)
        assertEquals(original.createdAt, decoded.createdAt)
    }

    @Test
    fun testCheckInEncodeAndDecode() {
        val checkIn = CheckpointCheckIn(
            checkpointId = "cp-123-uuid",
            trekId = "TREK-KUDREMUKH",
            hikerId = "HIKER-NODE-2",
            hikerName = "Rohan",
            checkedInAt = 1730000050000L
        )

        val encoded = CheckpointProtocol.encodeCheckIn(checkIn)
        assertTrue(encoded.isNotEmpty())

        val decoded = CheckpointProtocol.decodeCheckIn(encoded)
        assertNotNull(decoded)
        assertEquals(checkIn.checkpointId, decoded!!.checkpointId)
        assertEquals(checkIn.trekId, decoded.trekId)
        assertEquals(checkIn.hikerId, decoded.hikerId)
        assertEquals(checkIn.hikerName, decoded.hikerName)
        assertEquals(checkIn.checkedInAt, decoded.checkedInAt)
    }

    @Test
    fun testGeofenceDistanceCalculation() {
        // CP at Kudremukh Peak: 13.1292, 75.2678
        val cpLat = 13.1292
        val cpLon = 75.2678

        // Hiker 10 meters away
        val nearLat = 13.12929
        val nearLon = 75.2678
        val distNear = GeoDistance.haversineMeters(nearLat, nearLon, cpLat, cpLon)
        assertTrue("Distance should be around 10 meters, got $distNear", distNear <= 20.0)

        // Hiker 1 km away
        val farLat = 13.1382
        val farLon = 75.2678
        val distFar = GeoDistance.haversineMeters(farLat, farLon, cpLat, cpLon)
        assertTrue("Distance should be around 1000m, got $distFar", distFar > 500.0)
    }
}
