package com.example.mini_project.ui.screens.profile

import java.util.concurrent.TimeUnit

/**
 * Formats an uptime duration as "Xh Ym" or "Ym".
 * Negative values (clock anomalies) are clamped to zero.
 */
internal fun formatUptime(uptimeMillis: Long): String {
    val totalMinutes = TimeUnit.MILLISECONDS.toMinutes(uptimeMillis.coerceAtLeast(0L))
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}
