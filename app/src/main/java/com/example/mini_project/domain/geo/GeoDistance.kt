package com.example.mini_project.domain.geo

import com.example.mini_project.domain.model.SharedLocation
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import java.util.Locale

/** Great-circle helpers used for GPS-based peer distance. */
object GeoDistance {

    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun haversineMeters(lat1Deg: Double, lon1Deg: Double, lat2Deg: Double, lon2Deg: Double): Double {
        val lat1 = Math.toRadians(lat1Deg)
        val lat2 = Math.toRadians(lat2Deg)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(lon2Deg - lon1Deg)
        val a = (sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLon / 2) * sin(dLon / 2))
            .coerceIn(0.0, 1.0)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(a), sqrt(1 - a))
    }

    fun haversineMeters(from: SharedLocation, to: SharedLocation): Double =
        haversineMeters(from.latitude, from.longitude, to.latitude, to.longitude)

    /** Initial bearing in degrees clockwise from true north (0..360). */
    fun bearingDegrees(lat1Deg: Double, lon1Deg: Double, lat2Deg: Double, lon2Deg: Double): Double {
        val lat1 = Math.toRadians(lat1Deg)
        val lat2 = Math.toRadians(lat2Deg)
        val dLon = Math.toRadians(lon2Deg - lon1Deg)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    fun bearingDegrees(from: SharedLocation, to: SharedLocation): Double =
        bearingDegrees(from.latitude, from.longitude, to.latitude, to.longitude)

    fun formatDistance(meters: Double): String {
        if (!meters.isFinite() || meters < 0.0) return "—"
        return if (meters < 1_000.0) {
            "${meters.roundToInt()} m"
        } else {
            String.format(Locale.US, "%.1f km", meters / 1_000.0)
        }
    }

    fun formatAge(ageMs: Long): String = when {
        ageMs < 5_000L -> "just now"
        ageMs < 60_000L -> "${ageMs / 1_000L}s ago"
        else -> "${ageMs / 60_000L}m ago"
    }
}
