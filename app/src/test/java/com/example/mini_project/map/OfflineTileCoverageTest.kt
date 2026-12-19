package com.example.mini_project.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineTileCoverageTest {
    @Test
    fun cacheLossInvalidatesTheSameRegionWithoutChangingItsMetadata() {
        val required = (1L..600L).toList()
        val cached = required.toMutableSet()
        val count = { keys: List<Long> -> keys.count(cached::contains) }

        assertTrue(OfflineTileCoverage.isComplete(required, count))
        cached.remove(599L)
        cached += 700L
        assertFalse(OfflineTileCoverage.isComplete(required, count))
        cached.clear()
        assertFalse(OfflineTileCoverage.isComplete(required, count))
    }

    @Test
    fun lookupsAreBoundedAndStopAfterTheFirstMissingBatch() {
        val required = (1L..800L).toList()
        var queried = 0
        assertFalse(OfflineTileCoverage.isComplete(required) { keys ->
            assertEquals(256, keys.size)
            queried++
            keys.size - 1
        })
        assertEquals(1, queried)
    }

    @Test
    fun emptyAndOversizedCoverageNeverCountAsComplete() {
        assertFalse(OfflineTileCoverage.isComplete(emptyList()) { error("Unexpected lookup") })
        assertFalse(OfflineTileCoverage.isComplete((1L..15_001L).toList()) { error("Unexpected lookup") })
    }
}
