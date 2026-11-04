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
 * Small LocationManager wrapper used only while the user has opted in to
 * sharing a distance with the active trek.
 *
 * We deliberately avoid Google Play Services: TrailMesh has to keep working
 * offline and on devices without Play Services.
 */
class LocationTracker(
    context: Context,
    private val onLocation: (SharedLocation) -> Unit,
    private val onStatus: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val locationManager =
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private var listener: LocationListener? = null
    private var started = false

    companion object {
        // Distance is recomputed every 10-15 seconds while sharing is active.
        // A zero distance filter makes stationary phones keep producing fixes
        // instead of waiting until the hiker moves another 10 metres.
        private const val UPDATE_INTERVAL_MS = 12_000L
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

        val fineGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val providers = buildList {
            if (fineGranted && isProviderEnabled(manager, LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (isProviderEnabled(manager, LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        if (providers.isEmpty()) {
            onStatus("Turn on device location to share distance.")
            return
        }

        bestLastKnown(manager, providers)?.let { emit(it) }

        val newListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (started) emit(location)
            }

            override fun onProviderEnabled(provider: String) {
                if (started) onStatus("Location provider enabled.")
            }

            override fun onProviderDisabled(provider: String) {
                if (started) onStatus("Device location is off; distance may be stale.")
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }

        listener = newListener
        started = true
        try {
            providers.forEach { provider ->
                manager.requestLocationUpdates(
                    provider,
                    UPDATE_INTERVAL_MS,
                    UPDATE_DISTANCE_METERS,
                    newListener,
                    Looper.getMainLooper()
                )
            }
            onStatus("Waiting for a GPS fix…")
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
        val current = listener
        if (manager != null && current != null) {
            try {
                manager.removeUpdates(current)
            } catch (e: Exception) {
                // The provider may already be gone after a device reboot.
            }
        }
        listener = null
        started = false
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnown(manager: LocationManager, providers: List<String>): Location? {
        return providers
            .mapNotNull { provider ->
                try {
                    manager.getLastKnownLocation(provider)
                } catch (e: Exception) {
                    null
                }
            }
            .filter { System.currentTimeMillis() - it.time <= SharedLocation.MAX_AGE_MS }
            .maxWithOrNull(compareBy<Location> { it.time }.thenByDescending { it.accuracy })
    }

    private fun isProviderEnabled(manager: LocationManager, provider: String): Boolean =
        try {
            manager.isProviderEnabled(provider)
        } catch (e: Exception) {
            false
        }

    private fun emit(location: Location) {
        val timestamp = if (location.time > 0L) location.time else System.currentTimeMillis()
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f
        onLocation(
            SharedLocation(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = accuracy,
                timestamp = timestamp,
                sharing = true
            )
        )
    }
}
