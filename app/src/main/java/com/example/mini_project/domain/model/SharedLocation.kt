package com.example.mini_project.domain.model

/**
 * Location deliberately shared with the active trek.
 *
 * This is a runtime-only value: it is never written to the peers table. The
 * timestamp comes from the GPS fix (not from the packet) so receivers can
 * decide whether the reported position is still useful.
 */
data class SharedLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestamp: Long,
    val sharing: Boolean = true,
    val bearing: Float? = null,
    val speed: Float? = null
) {
    companion object {
        /** Positions older than this are shown as stale instead of as a distance. */
        const val MAX_AGE_MS = 60_000L
    }

    fun isValid(): Boolean =
        timestamp > 0L &&
            latitude.isFinite() && latitude in -90.0..90.0 &&
            longitude.isFinite() && longitude in -180.0..180.0 &&
            accuracyMeters.isFinite() && accuracyMeters >= 0f

    fun canBeUsedForDistance(): Boolean = sharing && isValid()

    fun ageMs(now: Long = System.currentTimeMillis()): Long =
        (now - timestamp).coerceAtLeast(0L)

    fun isFresh(now: Long = System.currentTimeMillis(), maxAgeMs: Long = MAX_AGE_MS): Boolean =
        canBeUsedForDistance() && ageMs(now) <= maxAgeMs
}
