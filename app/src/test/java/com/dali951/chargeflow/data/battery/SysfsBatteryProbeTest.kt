package com.dali951.chargeflow.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SysfsBatteryProbeTest {

    @Test
    fun normalizesVoltageAcrossMicrovoltsMillivoltsAndVolts() {
        assertEquals(4123, SysfsBatteryProbe.normalizeVoltageToMv(4_123_000L))
        assertEquals(4123, SysfsBatteryProbe.normalizeVoltageToMv(4123L))
        assertEquals(4000, SysfsBatteryProbe.normalizeVoltageToMv(4L))
        assertEquals(8450, SysfsBatteryProbe.normalizeVoltageToMv(8_450_000L))
        assertNull(SysfsBatteryProbe.normalizeVoltageToMv(0L))
        assertNull(SysfsBatteryProbe.normalizeVoltageToMv(-500L))
    }

    @Test
    fun normalizesTemperatureAcrossTenthsMillidegreesAndWholeCelsius() {
        assertEquals(32.4, SysfsBatteryProbe.normalizeTempToC(324L)!!, 0.001)
        assertEquals(32.4, SysfsBatteryProbe.normalizeTempToC(32_400L)!!, 0.001)
        assertEquals(32.0, SysfsBatteryProbe.normalizeTempToC(32L)!!, 0.001)
        assertNull(SysfsBatteryProbe.normalizeTempToC(999_999L))
    }

    @Test
    fun normalizesChargeCounterAndChargeFull() {
        assertEquals(3_450_000L, SysfsBatteryProbe.normalizeChargeCounterToUah(3_450_000L))
        assertEquals(3_450_000L, SysfsBatteryProbe.normalizeChargeCounterToUah(3_450L))
        assertNull(SysfsBatteryProbe.normalizeChargeCounterToUah(0L))

        assertEquals(4850, SysfsBatteryProbe.normalizeChargeFullToMah(4_850_000L))
        assertEquals(4850, SysfsBatteryProbe.normalizeChargeFullToMah(4850L))
        assertNull(SysfsBatteryProbe.normalizeChargeFullToMah(100L))
    }
}
