package com.example.mini_project.resource.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Operating power modes tailored for wilderness battery conservation.
 */
enum class PowerMode {
    /** Normal trekking mode: balanced responsiveness and battery consumption. */
    ACTIVE_HIKING,

    /** Low power mode (<20% battery or manual): aggressive radio duty cycling. */
    LOW_POWER,

    /** Emergency mode (Active SOS): continuous radio duty cycle for life-safety. */
    EMERGENCY_SOS
}

/**
 * Timing configuration for BLE radio duty cycling.
 */
data class DutyCycleConfig(
    val scanDurationMs: Long,
    val scanRestDurationMs: Long,
    val heartbeatIntervalMs: Long,
    val allowImageTransfer: Boolean
)

/**
 * BatteryOptimizer manages battery monitoring and adjusts BLE radio scanning,
 * advertising intervals, and background sync to conserve device power in remote environments.
 */
class BatteryOptimizer(private val context: Context? = null) {

    companion object {
        const val LOW_BATTERY_THRESHOLD = 20

        val ACTIVE_CONFIG = DutyCycleConfig(
            scanDurationMs = 5_000L,
            scanRestDurationMs = 2_000L,
            heartbeatIntervalMs = 30_000L,
            allowImageTransfer = true
        )

        val LOW_POWER_CONFIG = DutyCycleConfig(
            scanDurationMs = 2_000L,
            scanRestDurationMs = 10_000L,
            heartbeatIntervalMs = 60_000L,
            allowImageTransfer = false // Suspend bulk image transfers to save battery
        )

        val SOS_CONFIG = DutyCycleConfig(
            scanDurationMs = 15_000L,
            scanRestDurationMs = 500L,
            heartbeatIntervalMs = 10_000L,
            allowImageTransfer = true
        )
    }

    private val _batteryLevel = MutableStateFlow(100)
    val batteryLevel: StateFlow<Int> = _batteryLevel.asStateFlow()

    private val _powerMode = MutableStateFlow(PowerMode.ACTIVE_HIKING)
    val powerMode: StateFlow<PowerMode> = _powerMode.asStateFlow()

    private var receiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                if (level >= 0 && scale > 0) {
                    val percent = (level * 100) / scale
                    updateBatteryLevel(percent)
                }
            }
        }
    }

    init {
        context?.let { ctx ->
            try {
                val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                ctx.registerReceiver(batteryReceiver, filter)
                receiverRegistered = true
            } catch (e: Exception) {
                // Ignore receiver registration failure in test environments
            }
        }
    }

    /**
     * Update battery level percentage and adapt power mode accordingly.
     */
    fun updateBatteryLevel(level: Int) {
        val clamped = level.coerceIn(0, 100)
        _batteryLevel.value = clamped

        // Do not downgrade power mode if currently in life-safety EMERGENCY_SOS
        if (_powerMode.value == PowerMode.EMERGENCY_SOS) return

        if (clamped <= LOW_BATTERY_THRESHOLD) {
            _powerMode.value = PowerMode.LOW_POWER
        } else if (_powerMode.value == PowerMode.LOW_POWER) {
            _powerMode.value = PowerMode.ACTIVE_HIKING
        }
    }

    /**
     * Manually set the power mode (e.g., triggered by user or SOS state change).
     */
    fun setPowerMode(mode: PowerMode) {
        _powerMode.value = mode
    }

    /**
     * Returns the duty cycle configuration for the active power mode.
     */
    fun getCurrentDutyCycle(): DutyCycleConfig {
        return when (_powerMode.value) {
            PowerMode.ACTIVE_HIKING -> ACTIVE_CONFIG
            PowerMode.LOW_POWER -> LOW_POWER_CONFIG
            PowerMode.EMERGENCY_SOS -> SOS_CONFIG
        }
    }

    /**
     * Whether bulk operations (e.g. image chunk transfers) are permitted.
     */
    fun isBulkTransferAllowed(): Boolean = getCurrentDutyCycle().allowImageTransfer

    fun unregister() {
        if (receiverRegistered && context != null) {
            try {
                context.unregisterReceiver(batteryReceiver)
            } catch (e: Exception) {
                // Ignore unregister issues
            }
            receiverRegistered = false
        }
    }
}
