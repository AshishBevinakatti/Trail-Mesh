package com.example.mini_project.mesh.checkpoint

import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.model.TrekCheckpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckpointDescentTest {

    @Test
    fun testReturnToLastCheckpointSequence() {
        // CP 1: Base Camp (Sequence 1)
        val cp1 = TrekCheckpoint(
            checkpointId = "cp-1",
            trekId = "TREK-1",
            sequenceNumber = 1,
            name = "Base Camp / Trailhead",
            latitude = 13.0000,
            longitude = 75.0000,
            radiusMeters = 20f,
            creatorId = "leader-1",
            creatorName = "Leader"
        )

        // CP 2: Mid Ridge (Sequence 2)
        val cp2 = TrekCheckpoint(
            checkpointId = "cp-2",
            trekId = "TREK-1",
            sequenceNumber = 2,
            name = "Mid Ridge",
            latitude = 13.0100,
            longitude = 75.0000,
            radiusMeters = 20f,
            creatorId = "leader-1",
            creatorName = "Leader"
        )

        // CP 3: Peak Summit (Sequence 3)
        val cp3 = TrekCheckpoint(
            checkpointId = "cp-3",
            trekId = "TREK-1",
            sequenceNumber = 3,
            name = "Peak Summit",
            latitude = 13.0200,
            longitude = 75.0000,
            radiusMeters = 20f,
            creatorId = "leader-1",
            creatorName = "Leader"
        )

        val checkpoints = listOf(cp1, cp2, cp3)
        val lowestSeq = checkpoints.minOf { it.sequenceNumber }
        assertEquals(1, lowestSeq)

        // On the return journey, reaching CP 1 (lowest sequence) represents the final return destination
        val isFinal = (cp1.sequenceNumber == lowestSeq)
        assertTrue("CP 1 must be the final return checkpoint", isFinal)

        val isCp2Final = (cp2.sequenceNumber == lowestSeq)
        assertFalse("CP 2 is not the final return checkpoint", isCp2Final)

        // Descent list is reversed
        val descentOrder = checkpoints.sortedByDescending { it.sequenceNumber }
        assertEquals("Peak Summit", descentOrder.first().name)
        assertEquals("Base Camp / Trailhead", descentOrder.last().name)
    }

    @Test
    fun testGeofenceRadiusTrigger() {
        val baseLat = 13.0000
        val baseLon = 75.0000

        // Trekker within 12 meters of Base Camp
        val trekkerLat = 13.0001
        val trekkerLon = 75.0000
        val dist = GeoDistance.haversineMeters(trekkerLat, trekkerLon, baseLat, baseLon)

        val radiusMeters = 20f
        assertTrue("Hiker within 20m radius should trigger geofence", dist <= radiusMeters)
    }
}
