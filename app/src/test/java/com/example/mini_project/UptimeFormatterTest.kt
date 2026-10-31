package com.example.mini_project

import com.example.mini_project.ui.screens.profile.formatUptime
import org.junit.Assert.assertEquals
import org.junit.Test

class UptimeFormatterTest {

    @Test
    fun formatsUnderOneHourInMinutes() {
        assertEquals("0m", formatUptime(0L))
        assertEquals("0m", formatUptime(59_999L))
        assertEquals("1m", formatUptime(60_000L))
        assertEquals("59m", formatUptime(59L * 60_000L + 59_999L))
    }

    @Test
    fun formatsHoursAndMinutes() {
        assertEquals("1h 0m", formatUptime(60L * 60_000L))
        assertEquals("1h 5m", formatUptime(65L * 60_000L))
        assertEquals("25h 30m", formatUptime((25L * 60L + 30L) * 60_000L))
    }

    @Test
    fun clampsNegativeDurationToZero() {
        assertEquals("0m", formatUptime(-1_000L))
    }
}
