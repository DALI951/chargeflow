package com.dali951.chargeflow.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DecimalPercentInterpolatorTest {

    @Test
    fun integratesSmoothlyWhenChargeCounterIsStuckOnSamsung() {
        val interp = DecimalPercentInterpolator()
        // Initial read at 55%, charging at 3600 mA on a 5000 mAh battery
        // 1% = 50 mAh -> at 3600 mA (1 mAh/s), 1 second = 0.02%
        val t0 = 10_000L
        val p0 = interp.compute(
            level = 55,
            chargeCounterUah = 2_750_000L,
            capacityMah = 5000,
            status = ChargeStatus.CHARGING,
            currentMa = 3600.0,
            nowMs = t0,
        )
        assertEquals(55.00, p0, 0.001)

        // 5 seconds later, CHARGE_COUNTER has NOT moved (simulating coarse 5% Samsung fuel gauge)
        val p1 = interp.compute(
            level = 55,
            chargeCounterUah = 2_750_000L,
            capacityMah = 5000,
            status = ChargeStatus.CHARGING,
            currentMa = 3600.0,
            nowMs = t0 + 5_000L,
        )
        // Expected: 55.00 + (3600 * 5 / 3600) / 5000 * 100 = 55.00 + 0.10 = 55.10%
        assertEquals(55.10, p1, 0.01)

        // 20 more seconds later, CHARGE_COUNTER still stuck
        val p2 = interp.compute(
            level = 55,
            chargeCounterUah = 2_750_000L,
            capacityMah = 5000,
            status = ChargeStatus.CHARGING,
            currentMa = 3600.0,
            nowMs = t0 + 25_000L,
        )
        assertEquals(55.50, p2, 0.01)
    }

    @Test
    fun ignoresCoarseFivePercentChargeCounterJumpAndStaysContinuous() {
        val interp = DecimalPercentInterpolator()
        val t0 = 100_000L
        interp.compute(
            level = 60,
            chargeCounterUah = 3_000_000L,
            capacityMah = 5000,
            status = ChargeStatus.CHARGING,
            currentMa = 3600.0,
            nowMs = t0,
        )
        // 2 seconds later, CHARGE_COUNTER jumps by 250,000 uAh (a coarse 5% step!) while level is still 60
        val p1 = interp.compute(
            level = 60,
            chargeCounterUah = 3_250_000L,
            capacityMah = 5000,
            status = ChargeStatus.CHARGING,
            currentMa = 3600.0,
            nowMs = t0 + 2_000L,
        )
        // Must NOT jump straight to 60.99%; should follow real current integration (~60.04%)
        assertEquals(60.04, p1, 0.02)
    }

    @Test
    fun countsDownSmoothlyWhenDischargingInsteadOfClampingToZeroFraction() {
        val interp = DecimalPercentInterpolator()
        val t0 = 50_000L
        // First read at 80% discharging
        val p0 = interp.compute(
            level = 80,
            chargeCounterUah = 4_000_000L,
            capacityMah = 5000,
            status = ChargeStatus.DISCHARGING,
            currentMa = -1800.0,
            nowMs = t0,
        )
        // 10 seconds later at -1800 mA (0.5 mAh/s -> 5 mAh = 0.10%)
        val p1 = interp.compute(
            level = 80,
            chargeCounterUah = 4_000_000L,
            capacityMah = 5000,
            status = ChargeStatus.DISCHARGING,
            currentMa = -1800.0,
            nowMs = t0 + 10_000L,
        )
        assertTrue("Expected precise level to decrease when discharging ($p0 -> $p1)", p1 < p0)
        assertEquals(p0 - 0.10, p1, 0.01)

        // When integer level drops from 80 -> 79 while discharging, starts near 79.99 and counts down
        val pDrop = interp.compute(
            level = 79,
            chargeCounterUah = 3_950_000L,
            capacityMah = 5000,
            status = ChargeStatus.DISCHARGING,
            currentMa = -1800.0,
            nowMs = t0 + 11_000L,
        )
        assertEquals(79.99, pDrop, 0.005)

        val pAfterDrop = interp.compute(
            level = 79,
            chargeCounterUah = 3_950_000L,
            capacityMah = 5000,
            status = ChargeStatus.DISCHARGING,
            currentMa = -1800.0,
            nowMs = t0 + 21_000L,
        )
        assertEquals(79.89, pAfterDrop, 0.01)
    }

    @Test
    fun resetsCleanlyOnUpwardIntegerStepAndClampsWithinLevel() {
        val interp = DecimalPercentInterpolator()
        val t0 = 0L
        interp.compute(50, 0L, 5000, ChargeStatus.CHARGING, 5000.0, t0)
        // Even after a very long time without integer step, never exceeds 50.99%
        val clamped = interp.compute(50, 0L, 5000, ChargeStatus.CHARGING, 5000.0, t0 + 120_000L)
        assertEquals(50.99, clamped, 0.001)

        // When integer level ticks up to 51, starts cleanly at 51.00%
        val stepped = interp.compute(51, 0L, 5000, ChargeStatus.CHARGING, 5000.0, t0 + 121_000L)
        assertEquals(51.00, stepped, 0.001)
    }

    @Test
    fun usesFineGrainedHardwareChargeCounterWhenSmoothAndConsistent() {
        val interp = DecimalPercentInterpolator()
        val t0 = 1_000L
        interp.compute(40, 2_000_000L, 5000, ChargeStatus.CHARGING, 3000.0, t0)
        // Hardware reports +10,000 uAh (10 mAh = 0.20% of 5000 mAh) in 12s (consistent with ~3000 mA)
        val p1 = interp.compute(40, 2_010_000L, 5000, ChargeStatus.CHARGING, 3000.0, t0 + 12_000L)
        assertEquals(40.20, p1, 0.02)
    }

    @Test
    fun infersCapacityFromChargeCounterWhenCapacityIsNull() {
        val interp = DecimalPercentInterpolator()
        val t0 = 5_000L
        // 50% and 2,500,000 uAh -> inferred capacity = 5000 mAh
        interp.compute(50, 2_500_000L, null, ChargeStatus.CHARGING, 3600.0, t0)
        val p1 = interp.compute(50, 2_500_000L, null, ChargeStatus.CHARGING, 3600.0, t0 + 10_000L)
        assertEquals(50.20, p1, 0.01)
    }

    @Test
    fun returns100WhenFullOrChargingAt100() {
        val interp = DecimalPercentInterpolator()
        val full = interp.compute(100, 5_000_000L, 5000, ChargeStatus.FULL, 120.0, 1000L)
        assertEquals(100.0, full, 0.0001)
    }
}
