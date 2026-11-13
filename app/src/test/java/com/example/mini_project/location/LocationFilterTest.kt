package com.example.mini_project.location

import com.example.mini_project.domain.model.SharedLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFilterTest {

    @Test
    fun testRejectsInvalidAccuracy() {
        assertFalse(LocationFilter.shouldAcceptUpdate("gps", 0f, null, 0L))
        assertFalse(LocationFilter.shouldAcceptUpdate("gps", -5f, null, 0L))
        assertFalse(LocationFilter.shouldAcceptUpdate("network", Float.NaN, null, 0L))
    }

    @Test
    fun testColdStartAcceptsFirstLocationFixImmediately() {
        // When there is no current location (currentLocation == null),
        // ANY valid fix (even coarse network fix indoors) is accepted immediately
        // so the user is never stuck on "Waiting for GPS fix..."
        val acceptInitialNetwork = LocationFilter.shouldAcceptUpdate(
            provider = "network",
            accuracy = 80f,
            currentLocation = null,
            lastGpsFixTimeMs = 0L
        )
        assertTrue("Cold start must accept first fix immediately", acceptInitialNetwork)

        val acceptInitialGps = LocationFilter.shouldAcceptUpdate(
            provider = "gps",
            accuracy = 45f,
            currentLocation = null,
            lastGpsFixTimeMs = 0L
        )
        assertTrue("Cold start must accept initial GPS fix immediately", acceptInitialGps)
    }

    @Test
    fun testGpsSuppressesNetworkTowerPingPong() {
        val now = 100_000L
        val recentGpsTime = now - 2_000L // GPS fix 2 seconds ago
        val currentGpsLocation = SharedLocation(
            latitude = 12.9716,
            longitude = 77.5946,
            accuracyMeters = 5f,
            timestamp = recentGpsTime
        )

        // While GPS is active, network cell tower updates must be DROPPED to avoid ping-pong
        val acceptNetwork = LocationFilter.shouldAcceptUpdate(
            provider = "network",
            accuracy = 250f,
            currentLocation = currentGpsLocation,
            lastGpsFixTimeMs = recentGpsTime,
            now = now
        )
        assertFalse("Network tower updates must be rejected when satellite GPS is actively tracking", acceptNetwork)

        // Next GPS satellite update is accepted
        val acceptGps = LocationFilter.shouldAcceptUpdate(
            provider = "gps",
            accuracy = 4f,
            currentLocation = currentGpsLocation,
            lastGpsFixTimeMs = recentGpsTime,
            now = now
        )
        assertTrue("Accurate GPS updates must be accepted", acceptGps)
    }

    @Test
    fun testNetworkAllowedWhenGpsIsLostOrStale() {
        val now = 100_000L
        val oldGpsTime = now - 35_000L // GPS fix 35 seconds ago (e.g. entered building/tunnel)
        val staleGpsLocation = SharedLocation(
            latitude = 12.9716,
            longitude = 77.5946,
            accuracyMeters = 8f,
            timestamp = oldGpsTime
        )

        // If GPS signal is lost (> 20s stale), fallback network fix is accepted
        val acceptNetworkFallback = LocationFilter.shouldAcceptUpdate(
            provider = "network",
            accuracy = 40f,
            currentLocation = staleGpsLocation,
            lastGpsFixTimeMs = oldGpsTime,
            now = now
        )
        assertTrue("Network fallback should be accepted if GPS signal is lost", acceptNetworkFallback)
    }

    @Test
    fun testStationaryMicroJitterElimination() {
        val baseLat = 12.971600
        val baseLon = 77.594600

        // Jitter by ~0.5 meters while stationary (speed = 0)
        val jitterLat = 12.971604
        val jitterLon = 77.594603

        val result = LocationFilter.filterPositionAndBearing(
            rawLat = jitterLat,
            rawLon = jitterLon,
            rawBearing = null,
            rawSpeed = 0.1f,
            lastLat = baseLat,
            lastLon = baseLon,
            lastBearing = 45f
        )

        // Should freeze to base coordinate, eliminating micro-jitter
        assertEquals(baseLat, result.latitude, 0.0000001)
        assertEquals(baseLon, result.longitude, 0.0000001)
        assertFalse(result.isMoving)
        assertEquals(45f, result.bearing) // Preserved heading
    }

    @Test
    fun testWalkingUpdatesPositionAndHeading() {
        val baseLat = 12.971600
        val baseLon = 77.594600

        // Moved ~10 meters north while walking at 1.2 m/s
        val movedLat = 12.971690
        val movedLon = 77.594600

        val result = LocationFilter.filterPositionAndBearing(
            rawLat = movedLat,
            rawLon = movedLon,
            rawBearing = 0f, // Walking North
            rawSpeed = 1.2f,
            lastLat = baseLat,
            lastLon = baseLon,
            lastBearing = null
        )

        assertEquals(movedLat, result.latitude, 0.0000001)
        assertEquals(movedLon, result.longitude, 0.0000001)
        assertTrue(result.isMoving)
        assertEquals(0f, result.bearing)
    }

    @Test
    fun testComputesBearingFromDisplacementWhenHardwareLacksBearing() {
        val startLat = 12.0000
        val startLon = 77.0000

        // Move East (~100m)
        val endLat = 12.0000
        val endLon = 77.0010

        val result = LocationFilter.filterPositionAndBearing(
            rawLat = endLat,
            rawLon = endLon,
            rawBearing = null, // Hardware bearing absent
            rawSpeed = 1.5f,
            lastLat = startLat,
            lastLon = startLon,
            lastBearing = null
        )

        assertTrue(result.isMoving)
        assertNotNull(result.bearing)
        // Moving due East should produce bearing close to 90 degrees
        assertEquals(90.0, result.bearing!!.toDouble(), 2.0)
    }
}
