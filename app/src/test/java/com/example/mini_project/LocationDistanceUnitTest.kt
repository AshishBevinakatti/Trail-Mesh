package com.example.mini_project

import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.geo.PeerDistance
import com.example.mini_project.domain.model.ProximityLevel
import com.example.mini_project.domain.model.SharedLocation
import com.example.mini_project.mesh.presence.LocationProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationDistanceUnitTest {

    @Test
    fun testHaversineDistanceAndBearing() {
        val origin = SharedLocation(0.0, 0.0, 5f, 1_000L)
        val east = SharedLocation(0.0, 0.001, 5f, 1_000L)
        val north = SharedLocation(0.001, 0.0, 5f, 1_000L)

        assertEquals(111.2, GeoDistance.haversineMeters(origin, east), 1.0)
        assertEquals(111.2, GeoDistance.haversineMeters(origin, north), 1.0)
        assertEquals(90.0, GeoDistance.bearingDegrees(origin, east), 0.5)
        assertEquals(0.0, GeoDistance.bearingDegrees(origin, north), 0.5)
    }

    @Test
    fun testDistanceFormatting() {
        assertEquals("230 m", GeoDistance.formatDistance(230.4))
        assertEquals("1.2 km", GeoDistance.formatDistance(1_234.0))
        assertEquals("—", GeoDistance.formatDistance(-1.0))
        assertEquals("just now", GeoDistance.formatAge(2_000L))
        assertEquals("42s ago", GeoDistance.formatAge(42_000L))
        assertEquals("3m ago", GeoDistance.formatAge(180_000L))
    }

    @Test
    fun testPeerDistanceUsesGpsOnlyWhenBothSidesAreFresh() {
        val now = 1_000_000L
        val local = SharedLocation(12.9000, 77.5000, 6f, now - 2_000L)
        val peer = SharedLocation(12.9010, 77.5000, 8f, now - 3_000L)

        val gps = PeerDistance.resolve(local, peer, ProximityLevel.FAR, now)
        assertTrue(gps.isGps)
        assertEquals("111 m", gps.label)
        assertTrue(gps.detail?.contains("±8 m") == true)

        val noLocal = PeerDistance.resolve(null, peer, ProximityLevel.FAR, now)
        assertFalse(noLocal.isGps)
        assertEquals("Distant", noLocal.label)

        val stalePeer = peer.copy(timestamp = now - SharedLocation.MAX_AGE_MS - 1L)
        val stale = PeerDistance.resolve(local, stalePeer, ProximityLevel.FAR, now)
        assertFalse(stale.isGps)
        assertTrue(stale.isStale)
        assertEquals("Distant", stale.label)
    }

    @Test
    fun testSharedLocationValidation() {
        val now = System.currentTimeMillis()
        val location = SharedLocation(12.9, 77.5, 10f, now)
        assertTrue(location.isValid())
        assertTrue(location.isFresh(now))
        assertTrue(location.copy(sharing = false).isValid())
        assertFalse(location.copy(sharing = false).canBeUsedForDistance())
        assertFalse(location.copy(sharing = false).isFresh(now))
        assertFalse(location.copy(latitude = 91.0).isValid())
        assertFalse(location.copy(longitude = -181.0).isValid())
        assertFalse(location.copy(accuracyMeters = Float.NaN).isValid())
    }

    @Test
    fun testLocationProtocolRoundTrip() {
        val location = SharedLocation(12.9716, 77.5946, 7.5f, 123456789L)
        val decoded = LocationProtocol.decode(LocationProtocol.encode(location))
        assertNotNull(decoded)
        assertEquals(location.latitude, decoded!!.latitude, 0.0)
        assertEquals(location.longitude, decoded.longitude, 0.0)
        assertEquals(location.accuracyMeters, decoded.accuracyMeters, 0.0f)
        assertEquals(location.timestamp, decoded.timestamp)
        assertTrue(decoded.sharing)

        val clear = SharedLocation(0.0, 0.0, 0f, 123456789L, sharing = false)
        val decodedClear = LocationProtocol.decode(LocationProtocol.encode(clear))
        assertNotNull(decodedClear)
        assertFalse(decodedClear!!.sharing)

        assertNull(LocationProtocol.decode(byteArrayOf(1, 2, 3)))
        assertNull(
            LocationProtocol.decode(
                LocationProtocol.encode(location.copy(latitude = 91.0))
            )
        )
    }
}
