package com.example.mini_project.location

import com.example.mini_project.domain.geo.GeoDistance
import com.example.mini_project.domain.model.SharedLocation

/**
 * Intelligent GPS filtering, dual-provider arbitration, and jitter suppression
 * for smooth real-time map tracking without jumping back and forth.
 */
object LocationFilter {

    /** Maximum acceptable horizontal accuracy from GPS satellites (in meters) when settled. */
    const val MAX_GPS_ACCURACY_METERS = 65f

    /** How long (ms) a valid GPS fix suppresses inferior network provider updates. */
    const val GPS_FRESHNESS_WINDOW_MS = 20_000L

    /** Movement deadband (in meters) to eliminate stationary GPS wander / jitter. */
    const val STATIONARY_DEADBAND_METERS = 2.0

    /** Minimum distance (meters) between fixes to compute a reliable displacement bearing. */
    const val MIN_BEARING_DISPLACEMENT_METERS = 2.5

    data class FilterResult(
        val latitude: Double,
        val longitude: Double,
        val bearing: Float?,
        val isMoving: Boolean
    )

    /**
     * Determines whether an incoming location update should be accepted or dropped.
     * Prevents dual-provider ping-pong where cell tower fixes override accurate GPS fixes,
     * while guaranteeing that initial/indoor fixes are never blocked.
     */
    fun shouldAcceptUpdate(
        provider: String?,
        accuracy: Float,
        currentLocation: SharedLocation?,
        lastGpsFixTimeMs: Long,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        // Drop uncalibrated or invalid fixes
        if (!accuracy.isFinite() || accuracy <= 0f) return false

        // Rule 1: Cold start / no current location -> ALWAYS accept first fix!
        // Never leave user stuck on "Waiting for GPS fix"
        if (currentLocation == null) {
            return true
        }

        val prov = provider?.lowercase() ?: ""
        val isNetwork = prov.contains("network")
        val isGps = prov.contains("gps")
        val isCurrentStale = (now - currentLocation.timestamp) > GPS_FRESHNESS_WINDOW_MS

        // Rule 2: If current location is stale (> 20s), accept any provider
        if (isCurrentStale) {
            return true
        }

        // Rule 3: If update is from NETWORK_PROVIDER:
        // Do NOT overwrite if GPS has delivered a fresh fix within the freshness window!
        // Also do NOT overwrite if network accuracy is significantly worse than current accuracy
        if (isNetwork) {
            val hasRecentGpsFix = (now - lastGpsFixTimeMs) < GPS_FRESHNESS_WINDOW_MS
            if (hasRecentGpsFix) {
                // Drop cell tower update because active satellite GPS is tracking!
                return false
            }
            if (accuracy > currentLocation.accuracyMeters + 25f) {
                // Don't downgrade accuracy significantly
                return false
            }
        }

        // Rule 4: If update is from GPS_PROVIDER:
        // Accept as long as accuracy is reasonable. Don't degrade if current accuracy is already high precision.
        if (isGps && accuracy > MAX_GPS_ACCURACY_METERS) {
            if (currentLocation.accuracyMeters < 25f) {
                return false
            }
        }

        return true
    }

    /**
     * Filters coordinates and calculates heading/bearing to eliminate stationary jitter.
     */
    fun filterPositionAndBearing(
        rawLat: Double,
        rawLon: Double,
        rawBearing: Float?,
        rawSpeed: Float?,
        lastLat: Double?,
        lastLon: Double?,
        lastBearing: Float?
    ): FilterResult {
        val distance = if (lastLat != null && lastLon != null) {
            GeoDistance.haversineMeters(lastLat, lastLon, rawLat, rawLon)
        } else {
            Double.MAX_VALUE
        }

        val speed = rawSpeed ?: 0f
        val isMoving = (speed > 0.5f) || (lastLat == null) || (distance >= STATIONARY_DEADBAND_METERS)

        // 1. Coordinates: Smooth or lock when stationary
        val (finalLat, finalLon) = when {
            lastLat != null && lastLon != null && !isMoving -> {
                if (distance < 1.0) {
                    // Micro-jitter: freeze to exact stable position
                    Pair(lastLat, lastLon)
                } else {
                    // Soft exponential moving average to dampen small GPS drift
                    Pair(
                        lastLat * 0.8 + rawLat * 0.2,
                        lastLon * 0.8 + rawLon * 0.2
                    )
                }
            }
            else -> Pair(rawLat, rawLon)
        }

        // 2. Heading / Bearing determination
        val finalBearing: Float? = when {
            rawBearing != null && speed > 0.4f -> {
                rawBearing
            }
            distance >= MIN_BEARING_DISPLACEMENT_METERS && lastLat != null && lastLon != null -> {
                GeoDistance.bearingDegrees(lastLat, lastLon, rawLat, rawLon).toFloat()
            }
            else -> {
                // When stationary or moving very slowly, preserve previous heading
                lastBearing
            }
        }

        return FilterResult(
            latitude = finalLat,
            longitude = finalLon,
            bearing = finalBearing,
            isMoving = isMoving
        )
    }
}
