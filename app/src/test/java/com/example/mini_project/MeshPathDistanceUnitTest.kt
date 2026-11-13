package com.example.mini_project

import com.example.mini_project.domain.geo.HopDistanceCalculator
import com.example.mini_project.domain.model.SharedLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshPathDistanceUnitTest {

    private val now = 1_000_000L

    private fun location(lat: Double, lon: Double, accuracy: Float = 5f, ageMs: Long = 2_000L) =
        SharedLocation(
            latitude = lat,
            longitude = lon,
            accuracyMeters = accuracy,
            timestamp = now - ageMs
        )

    @Test
    fun completeRouteSumsEveryGpsLeg() {
        val locations = mapOf(
            "TM-A" to location(12.9000, 77.5000, accuracy = 6f),
            "TM-B" to location(12.9010, 77.5000, accuracy = 8f),
            "TM-C" to location(12.9020, 77.5000, accuracy = 10f)
        )

        val path = HopDistanceCalculator.calculate(
            path = listOf("TM-A", "TM-B", "TM-C"),
            locations = locations,
            now = now
        )

        assertEquals(2, path.hopCount)
        assertEquals(2, path.knownLegCount)
        assertTrue(path.isComplete)
        assertTrue(path.hasAnyGps)
        assertEquals(111.2, path.legs[0].meters!!, 1.0)
        assertEquals(111.2, path.legs[1].meters!!, 1.0)
        assertEquals(222.4, path.totalMeters!!, 1.5)
        assertEquals(222.4, path.straightLineMeters!!, 1.5)
        assertEquals(10, path.worstAccuracyMeters)
        assertEquals("222 m via mesh", path.summaryLabel())
        assertEquals("222 m straight line", path.straightLineLabel())
    }

    @Test
    fun missingDestinationKeepsKnownLegButMarksTotalPartial() {
        val locations = mapOf(
            "TM-A" to location(12.9000, 77.5000),
            "TM-B" to location(12.9010, 77.5000),
            "TM-C" to null
        )

        val path = HopDistanceCalculator.calculate(
            path = listOf("TM-A", "TM-B", "TM-C"),
            locations = locations,
            now = now
        )

        assertEquals(2, path.hopCount)
        assertEquals(1, path.knownLegCount)
        assertFalse(path.isComplete)
        assertTrue(path.hasAnyGps)
        assertNull(path.totalMeters)
        assertEquals(111.2, path.knownMeters, 1.0)
        // The final position is unknown, so the direct line to C is unknown too.
        assertNull(path.straightLineMeters)
        assertEquals("1/2 legs • 111 m known", path.summaryLabel())
    }

    @Test
    fun missingRelayMakesBothTouchingLegsUnknownButStraightLineRemains() {
        val locations = mapOf(
            "TM-A" to location(12.9000, 77.5000),
            "TM-B" to null,
            "TM-C" to location(12.9020, 77.5000)
        )

        val path = HopDistanceCalculator.calculate(
            path = listOf("TM-A", "TM-B", "TM-C"),
            locations = locations,
            now = now
        )

        assertEquals(2, path.hopCount)
        assertEquals(0, path.knownLegCount)
        assertFalse(path.isComplete)
        assertFalse(path.hasAnyGps)
        assertNull(path.totalMeters)
        // A and C still share GPS, so their direct line-of-sight is known.
        assertEquals(222.4, path.straightLineMeters!!, 1.5)
        assertEquals("GPS off on relays", path.summaryLabel())
    }

    @Test
    fun staleRelayPositionIsTreatedAsUnknown() {
        val locations = mapOf(
            "TM-A" to location(12.9000, 77.5000),
            "TM-B" to location(12.9010, 77.5000, ageMs = SharedLocation.MAX_AGE_MS + 1L),
            "TM-C" to location(12.9020, 77.5000)
        )

        val path = HopDistanceCalculator.calculate(
            path = listOf("TM-A", "TM-B", "TM-C"),
            locations = locations,
            now = now
        )

        assertEquals(0, path.knownLegCount)
        assertFalse(path.hasAnyGps)
        assertNull(path.totalMeters)
        // A and C are still fresh, so their direct line-of-sight distance is known.
        assertEquals(222.4, path.straightLineMeters!!, 1.5)
        assertEquals("GPS off on relays", path.summaryLabel())
    }

    @Test
    fun noLocationsNeverInventsMetres() {
        val path = HopDistanceCalculator.calculate(
            path = listOf("TM-A", "TM-B"),
            locations = emptyMap(),
            now = now
        )

        assertEquals(1, path.hopCount)
        assertFalse(path.hasAnyGps)
        assertNull(path.totalMeters)
        assertEquals(0.0, path.knownMeters, 0.0)
        assertNull(path.straightLineMeters)
        assertNull(path.worstAccuracyMeters)
    }

    @Test
    fun directRouteHasOneLegAndNoPathAddition() {
        val locations = mapOf(
            "TM-A" to location(12.9000, 77.5000),
            "TM-B" to location(12.9010, 77.5000)
        )

        val path = HopDistanceCalculator.calculate(
            path = listOf("TM-A", "TM-B"),
            locations = locations,
            now = now
        )

        assertEquals(1, path.hopCount)
        assertTrue(path.isComplete)
        assertEquals(111.2, path.totalMeters!!, 1.0)
        assertEquals(path.totalMeters!!, path.straightLineMeters!!, 0.0)
        assertEquals("111 m via mesh", path.summaryLabel())
    }
}
