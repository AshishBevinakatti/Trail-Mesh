package com.example.mini_project.domain.geo

import com.example.mini_project.domain.model.SharedLocation
import kotlin.math.roundToInt

/**
 * GPS distance for one relay hop (fromNode -> toNode).
 *
 * [meters] is null when either end has no fresh shared position. We never
 * substitute an RSSI guess here: the UI shows "GPS off" instead of pretending
 * a radio signal is a real distance.
 */
data class HopDistanceLeg(
    val fromNodeId: String,
    val toNodeId: String,
    val meters: Double? = null,
    val accuracyMeters: Int? = null,
    val ageMs: Long? = null
) {
    val hasGps: Boolean get() = meters != null
}

/**
 * Distances along a BFS mesh path: [source, relay1, relay2, ..., destination].
 *
 * [totalMeters] is only set when every leg has a fresh GPS fix. When some
 * relays do not share location, [knownMeters] is the sum of the legs we do
 * know and the UI labels the total as partial.
 */
data class MeshPathDistance(
    val legs: List<HopDistanceLeg>,
    val totalMeters: Double?,
    val knownMeters: Double,
    val straightLineMeters: Double? = null,
    val straightLineAccuracyMeters: Int? = null
) {
    val hopCount: Int get() = legs.size
    val knownLegCount: Int get() = legs.count { it.hasGps }
    val isComplete: Boolean get() = legs.isNotEmpty() && knownLegCount == legs.size
    val hasAnyGps: Boolean get() = knownLegCount > 0

    /** Worst per-leg GPS accuracy, used as a conservative path uncertainty. */
    val worstAccuracyMeters: Int?
        get() = legs.mapNotNull { it.accuracyMeters }.maxOrNull()

    /** Short, honest summary for a list row or route header. */
    fun summaryLabel(): String = when {
        legs.isEmpty() -> "Direct"
        isComplete -> "${GeoDistance.formatDistance(totalMeters!!)} via mesh"
        knownLegCount > 0 ->
            "$knownLegCount/${legs.size} legs • ${GeoDistance.formatDistance(knownMeters)} known"
        else -> "GPS off on relays"
    }

    /** Detail line with the direct line-of-sight distance, when available. */
    fun straightLineLabel(): String? = straightLineMeters?.let {
        "${GeoDistance.formatDistance(it)} straight line"
    }
}

object HopDistanceCalculator {

    /**
     * Computes each consecutive leg of [path] using the freshest shared GPS
     * positions. Both endpoints of a leg must have a fresh fix; a stale relay
     * position is treated as unknown rather than plotted as current.
     */
    fun calculate(
        path: List<String>,
        locations: Map<String, SharedLocation?>,
        now: Long = System.currentTimeMillis()
    ): MeshPathDistance {
        fun fresh(nodeId: String): SharedLocation? =
            locations[nodeId]?.takeIf { it.isFresh(now) }

        val legs = path.zipWithNext().map { (from, to) ->
            val fromLocation = fresh(from)
            val toLocation = fresh(to)
            if (fromLocation != null && toLocation != null) {
                HopDistanceLeg(
                    fromNodeId = from,
                    toNodeId = to,
                    meters = GeoDistance.haversineMeters(fromLocation, toLocation),
                    accuracyMeters = maxOf(
                        fromLocation.accuracyMeters,
                        toLocation.accuracyMeters
                    ).roundToInt().coerceAtLeast(1),
                    ageMs = maxOf(
                        fromLocation.ageMs(now),
                        toLocation.ageMs(now)
                    )
                )
            } else {
                HopDistanceLeg(fromNodeId = from, toNodeId = to)
            }
        }

        val knownLegs = legs.mapNotNull { it.meters }
        val start = path.firstOrNull()?.let(::fresh)
        val end = path.lastOrNull()?.let(::fresh)
        val straightLine = if (path.size > 1 && start != null && end != null) {
            GeoDistance.haversineMeters(start, end)
        } else {
            null
        }

        return MeshPathDistance(
            legs = legs,
            totalMeters = if (legs.isNotEmpty() && knownLegs.size == legs.size) {
                knownLegs.sum()
            } else {
                null
            },
            knownMeters = knownLegs.sum(),
            straightLineMeters = straightLine,
            straightLineAccuracyMeters = if (start != null && end != null) {
                maxOf(start.accuracyMeters, end.accuracyMeters)
                    .roundToInt()
                    .coerceAtLeast(1)
            } else {
                null
            }
        )
    }
}
