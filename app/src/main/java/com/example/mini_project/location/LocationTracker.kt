package com.example.mini_project.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.mini_project.domain.model.SharedLocation

/**
 * Continuous, high-precision GPS tracker with dual-provider arbitration
 * and stationary jitter filtering.
 *
 * Designed to provide continuous 1 Hz updates without jumping back and forth.
 * Deliberately offline: does not require Google Play Services.
 */
class LocationTracker(
    context: Context,
    private val onLocation: (SharedLocation) -> Unit,
    private val onStatus: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var gpsListener: LocationListener? = null
    private var networkListener: LocationListener? = null
    private var started = false

    private var lastGpsFixTimeMs: Long = 0L
    private var lastEmittedLocation: SharedLocation? = null
    private var lastBearing: Float? = null

    companion object {
        // Continuous real-time GPS polling: 1 second interval for smooth map navigation
        private const val UPDATE_INTERVAL_MS = 1_000L
        private const val UPDATE_DISTANCE_METERS = 0f

        fun hasPermission(context: Context): Boolean {
            val fine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            return fine || coarse
        }

        fun hasFinePermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        /** True when the user has enabled the system location toggle. */
        fun isLocationEnabled(context: Context): Boolean {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return false
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    manager.isLocationEnabled
                } else {
                    manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                }
            } catch (e: Exception) {
                false
            }
        }
    }

    fun start() {
        if (started) return
        val manager = locationManager
        if (manager == null) {
            onStatus("Location services are not available on this device.")
            return
        }
        if (!hasPermission(appContext)) {
            onStatus("Location permission is off.")
            return
        }

        val fineGranted = hasFinePermission(appContext)
        val hasGps = fineGranted && isProviderEnabled(manager, LocationManager.GPS_PROVIDER)
        val hasNetwork = isProviderEnabled(manager, LocationManager.NETWORK_PROVIDER)

        if (!hasGps && !hasNetwork) {
            onStatus("Turn on device location in settings.")
            return
        }

        started = true

        // Best last-known fix to initialize map position immediately without jumping
        bestLastKnown(manager)?.let {
            processLocation(it, it.provider ?: LocationManager.NETWORK_PROVIDER)
        }

        try {
            // 1. Primary: Satellite GPS provider (Continuous 1 Hz updates)
            if (hasGps) {
                val gListener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (started) {
                            processLocation(location, LocationManager.GPS_PROVIDER)
                        }
                    }

                    override fun onProviderEnabled(provider: String) {
                        if (started) onStatus("GPS satellite lock acquiring…")
                    }

                    override fun onProviderDisabled(provider: String) {
                        if (started) onStatus("GPS disabled; relying on network fallback.")
                    }

                    @Deprecated("Deprecated in API 29")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                }
                gpsListener = gListener
                manager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    UPDATE_INTERVAL_MS,
                    UPDATE_DISTANCE_METERS,
                    gListener,
                    Looper.getMainLooper()
                )
            }

            // 2. Secondary: Network provider (Cold-start fallback, dropped once GPS fixes arrive)
            if (hasNetwork) {
                val nListener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (started) {
                            processLocation(location, LocationManager.NETWORK_PROVIDER)
                        }
                    }

                    override fun onProviderEnabled(provider: String) = Unit
                    override fun onProviderDisabled(provider: String) = Unit

                    @Deprecated("Deprecated in API 29")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                }
                networkListener = nListener
                manager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    UPDATE_INTERVAL_MS,
                    UPDATE_DISTANCE_METERS,
                    nListener,
                    Looper.getMainLooper()
                )
            }

            if (lastEmittedLocation == null) {
                onStatus("Acquiring GPS fix…")
            }
        } catch (e: SecurityException) {
            stop()
            onStatus("Location permission is off.")
        } catch (e: Exception) {
            stop()
            onStatus("Could not start location updates.")
        }
    }

    /** Re-evaluates providers after the user returns from system location settings. */
    fun restart() {
        stop()
        start()
    }

    fun stop() {
        if (!started) return
        val manager = locationManager
        if (manager != null) {
            gpsListener?.let {
                try { manager.removeUpdates(it) } catch (e: Exception) {}
            }
            networkListener?.let {
                try { manager.removeUpdates(it) } catch (e: Exception) {}
            }
        }
        gpsListener = null
        networkListener = null
        started = false
        lastEmittedLocation = null
        lastBearing = null
        lastGpsFixTimeMs = 0L
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnown(manager: LocationManager): Location? {
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        val candidates = providers.mapNotNull { prov ->
            try {
                manager.getLastKnownLocation(prov)
            } catch (e: Exception) {
                null
            }
        }

        // Prefer recent GPS fix (< 5 minutes)
        val freshGps = candidates.find {
            it.provider == LocationManager.GPS_PROVIDER &&
                (System.currentTimeMillis() - it.time) < 300_000L
        }
        if (freshGps != null) return freshGps

        // Otherwise return freshest known fix
        return candidates.maxByOrNull { it.time }
    }

    private fun isProviderEnabled(manager: LocationManager, provider: String): Boolean =
        try {
            manager.isProviderEnabled(provider)
        } catch (e: Exception) {
            false
        }

    private fun processLocation(location: Location, provider: String) {
        val now = System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else 999f

        // Check if update should be accepted (rejects cell tower jumps if GPS is active)
        if (!LocationFilter.shouldAcceptUpdate(
                provider = provider,
                accuracy = accuracy,
                currentLocation = lastEmittedLocation,
                lastGpsFixTimeMs = lastGpsFixTimeMs,
                now = now
            )
        ) {
            return
        }

        if (provider == LocationManager.GPS_PROVIDER) {
            lastGpsFixTimeMs = now
        }

        val rawBearing = if (location.hasBearing()) location.bearing else null
        val rawSpeed = if (location.hasSpeed()) location.speed else null
        val last = lastEmittedLocation

        // Apply jitter filtering and bearing smoothing
        val filterResult = LocationFilter.filterPositionAndBearing(
            rawLat = location.latitude,
            rawLon = location.longitude,
            rawBearing = rawBearing,
            rawSpeed = rawSpeed,
            lastLat = last?.latitude,
            lastLon = last?.longitude,
            lastBearing = lastBearing
        )

        lastBearing = filterResult.bearing

        val timestamp = if (location.time > 0L) location.time else now
        val shared = SharedLocation(
            latitude = filterResult.latitude,
            longitude = filterResult.longitude,
            accuracyMeters = accuracy,
            timestamp = timestamp,
            sharing = true,
            bearing = filterResult.bearing,
            speed = rawSpeed
        )

        lastEmittedLocation = shared
        onLocation(shared)
    }
}
