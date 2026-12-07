package com.dali951.chargeflow.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmHysteresisTest {

    private val cfg = AlertConfig(
        chargeLimitEnabled = true,
        chargeLimitPercent = 80,
        lowBatteryEnabled = true,
        lowBatteryPercent = 20,
        tempLimitEnabled = true,
        tempLimitCelsius = 42,
    )

    @Test
    fun chargeLimitFiresOnceAndResetsBelowDeadbandOrUnplug() {
        val h = AlarmHysteresis()
        assertEquals(emptyList<AlertEvent>(), h.evaluate(79, true, 30.0, cfg))
        assertEquals(listOf(AlertEvent.CHARGE_LIMIT_REACHED), h.evaluate(80, true, 30.0, cfg))
        assertTrue(h.evaluate(81, true, 30.0, cfg).isEmpty())
        assertTrue(h.evaluate(78, true, 30.0, cfg).isEmpty()) // inside 3% deadband
        assertTrue(h.evaluate(80, true, 30.0, cfg).isEmpty()) // still suppressed
        assertTrue(h.evaluate(77, true, 30.0, cfg).isEmpty()) // resets at 80-3=77
        assertEquals(listOf(AlertEvent.CHARGE_LIMIT_REACHED), h.evaluate(80, true, 30.0, cfg))
        // Unplug resets immediately
        assertTrue(h.evaluate(80, false, 30.0, cfg).isEmpty())
        assertEquals(listOf(AlertEvent.CHARGE_LIMIT_REACHED), h.evaluate(80, true, 30.0, cfg))
    }

    @Test
    fun lowBatteryFiresOnceWhenDischargingAndResetsOnChargeOrRise() {
        val h = AlarmHysteresis()
        assertEquals(listOf(AlertEvent.LOW_BATTERY_REACHED), h.evaluate(20, false, 30.0, cfg))
        assertTrue(h.evaluate(19, false, 30.0, cfg).isEmpty())
        assertTrue(h.evaluate(22, false, 30.0, cfg).isEmpty()) // inside deadband
        assertTrue(h.evaluate(20, false, 30.0, cfg).isEmpty())
        assertTrue(h.evaluate(23, false, 30.0, cfg).isEmpty()) // resets at 20+3=23
        assertEquals(listOf(AlertEvent.LOW_BATTERY_REACHED), h.evaluate(20, false, 30.0, cfg))
    }

    @Test
    fun highTempFiresRegardlessOfChargingStateAndUses2CDdeadband() {
        val h = AlarmHysteresis()
        assertEquals(listOf(AlertEvent.HIGH_TEMPERATURE_REACHED), h.evaluate(50, false, 42.0, cfg))
        assertTrue(h.evaluate(50, false, 40.5, cfg).isEmpty())
        assertTrue(h.evaluate(50, false, 42.5, cfg).isEmpty())
        assertTrue(h.evaluate(50, false, 40.0, cfg).isEmpty()) // resets at 42-2=40
        assertEquals(listOf(AlertEvent.HIGH_TEMPERATURE_REACHED), h.evaluate(50, true, 42.1, cfg))
    }
}
