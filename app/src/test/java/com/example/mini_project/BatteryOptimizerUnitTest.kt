package com.example.mini_project

import com.example.mini_project.resource.battery.BatteryOptimizer
import com.example.mini_project.resource.battery.PowerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BatteryOptimizerUnitTest {

    private lateinit var batteryOptimizer: BatteryOptimizer

    @Before
    fun setup() {
        batteryOptimizer = BatteryOptimizer(context = null)
    }

    @Test
    fun testDefaultPowerState() {
        assertEquals(100, batteryOptimizer.batteryLevel.value)
        assertEquals(PowerMode.ACTIVE_HIKING, batteryOptimizer.powerMode.value)
        assertTrue(batteryOptimizer.isBulkTransferAllowed())

        val config = batteryOptimizer.getCurrentDutyCycle()
        assertEquals(5_000L, config.scanDurationMs)
        assertEquals(2_000L, config.scanRestDurationMs)
    }

    @Test
    fun testAutomaticTransitionToLowPower() {
        // Battery drops to 18%
        batteryOptimizer.updateBatteryLevel(18)

        assertEquals(18, batteryOptimizer.batteryLevel.value)
        assertEquals(PowerMode.LOW_POWER, batteryOptimizer.powerMode.value)
        assertFalse(batteryOptimizer.isBulkTransferAllowed())

        val config = batteryOptimizer.getCurrentDutyCycle()
        assertEquals(2_000L, config.scanDurationMs)
        assertEquals(10_000L, config.scanRestDurationMs)
    }

    @Test
    fun testRecoveryFromLowPowerWhenCharged() {
        // Drop to 15%
        batteryOptimizer.updateBatteryLevel(15)
        assertEquals(PowerMode.LOW_POWER, batteryOptimizer.powerMode.value)

        // Recharge to 60%
        batteryOptimizer.updateBatteryLevel(60)
        assertEquals(PowerMode.ACTIVE_HIKING, batteryOptimizer.powerMode.value)
        assertTrue(batteryOptimizer.isBulkTransferAllowed())
    }

    @Test
    fun testEmergencySosOverridesLowPower() {
        // Battery is critically low (10%)
        batteryOptimizer.updateBatteryLevel(10)
        assertEquals(PowerMode.LOW_POWER, batteryOptimizer.powerMode.value)

        // Trekker activates SOS
        batteryOptimizer.setPowerMode(PowerMode.EMERGENCY_SOS)
        assertEquals(PowerMode.EMERGENCY_SOS, batteryOptimizer.powerMode.value)

        // Even if battery updates, SOS mode persists for safety
        batteryOptimizer.updateBatteryLevel(8)
        assertEquals(PowerMode.EMERGENCY_SOS, batteryOptimizer.powerMode.value)

        val config = batteryOptimizer.getCurrentDutyCycle()
        assertEquals(15_000L, config.scanDurationMs)
        assertEquals(500L, config.scanRestDurationMs)
    }

    @Test
    fun testBatteryClamping() {
        batteryOptimizer.updateBatteryLevel(150)
        assertEquals(100, batteryOptimizer.batteryLevel.value)

        batteryOptimizer.updateBatteryLevel(-25)
        assertEquals(0, batteryOptimizer.batteryLevel.value)
    }
}
