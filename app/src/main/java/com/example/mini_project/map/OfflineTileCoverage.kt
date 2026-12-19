package com.example.mini_project.map

/** Coverage is based on the actual cache rows, not a saved completion flag. */
internal object OfflineTileCoverage {
    const val MAX_REGION_TILES = 15_000
    private const val QUERY_BATCH_SIZE = 256

    fun isComplete(requiredKeys: List<Long>, countCached: (List<Long>) -> Int): Boolean {
        if (requiredKeys.isEmpty() || requiredKeys.size > MAX_REGION_TILES) return false
        return requiredKeys.chunked(QUERY_BATCH_SIZE).all { keys ->
            countCached(keys) == keys.size
        }
    }
}
