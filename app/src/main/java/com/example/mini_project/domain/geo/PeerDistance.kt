package com.example.mini_project.domain.geo

import com.example.mini_project.domain.model.ProximityLevel
import com.example.mini_project.domain.model.SharedLocation
import kotlin.math.roundToInt

/**
 * What the UI should show for one peer.
 *
 * GPS is only used when both sides have a fresh location. Otherwise the label
 * is an honest RSSI band — never a made-up number of metres.
 */
data class PeerDistanceDisplay(
    val label: String,
    val detail: String?,
    val meters: Double? = null,
    val bearingDegrees: Double? = null,
    val isGps: Boolean = false,
    val isStale: Boolean = false
)

object PeerDistance {

    fun resolve(
        myLocation: SharedLocation?,
        peerLocation: SharedLocation?,
        fallback: ProximityLevel,
        now: Long = System.currentTimeMillis()
    ): PeerDistanceDisplay {
        val local = myLocation?.takeIf { it.isFresh(now) }
        val peer = peerLocation?.takeIf { it.canBeUsedForDistance() }

        if (local != null && peer != null && peer.isFresh(now)) {
            val meters = GeoDistance.haversineMeters(local, peer)
            // Be conservative: the combined uncertainty is at least the worse
            // of the two fixes, never just the receiver's claimed accuracy.
            val accuracy = maxOf(local.accuracyMeters, peer.accuracyMeters)
                .roundToInt()
                .coerceAtLeast(1)
            return PeerDistanceDisplay(
                label = GeoDistance.formatDistance(meters),
                detail = "±${accuracy} m • ${GeoDistance.formatAge(peer.ageMs(now))}",
                meters = meters,
                bearingDegrees = GeoDistance.bearingDegrees(local, peer),
                isGps = true
            )
        }

        if (peer != null && !peer.isFresh(now)) {
            return PeerDistanceDisplay(
                label = fallback.label,
                detail = "Shared location is stale",
                isStale = true
            )
        }

        return PeerDistanceDisplay(
            label = fallback.label,
            detail = when {
                peer == null -> null
                myLocation == null -> "Turn on location sharing to see distance"
                else -> "Waiting for a fresh GPS fix"
            }
        )
    }
}
