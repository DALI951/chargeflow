package com.dali951.chargeflow.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
        assertEquals(60.04, p1, 0.02)
    }

    @Test
    fun neverDoubleCountsBetweenPollingTicksAndFineChargeCounterUpdates() {
        val interp = DecimalPercentInterpolator()
        val t0 = 10_000L
        // 40%, 2,000,000 uAh, 5000 mAh, 3600 mA (0.02%/sec -> 0.10% in 5s = 5,000 uAh)
        interp.compute(40, 2_000_000L, 5000, ChargeStatus.CHARGING, 3600.0, t0)

        // Poll every 1s for 4s while hardware CHARGE_COUNTER hasn't ticked yet
        for (sec in 1..4) {
            interp.compute(40, 2_000_000L, 5000, ChargeStatus.CHARGING, 3600.0, t0 + sec * 1_000L)
        }
        // At t+5s, hardware CHARGE_COUNTER delivers +5,000 uAh (= +0.10%)
        val p5 = interp.compute(40, 2_005_000L, 5000, ChargeStatus.CHARGING, 3600.0, t0 + 5_000L)
        // Must be 40.10%, NOT double-counted ~40.18%!
        assertEquals(40.10, p5, 0.01)
    }

    @Test
    fun neverGetsStuckAtPoint99WhenChargingTakesLongerThanNominal() {
        val interp = DecimalPercentInterpolator()
        val t0 = 0L
        interp.compute(50, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t0)
        // Even after 2x nominal time (100s at 0.02%/s -> raw = 2.00) without OS integer step,
        // asymptotic compression keeps it smoothly below 50.98% (never slams and sticks at .99!)
        val p60 = interp.compute(50, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t0 + 60_000L)
        val p100 = interp.compute(50, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t0 + 100_000L)
        assertTrue("Expected smooth asymptotic value < 50.98, got $p60", p60 in 50.90..50.975)
        assertTrue("Expected value never to reach .99, got $p100", p100 < 50.98)

        // When integer level ticks up to 51, starts cleanly at 51.00%
        val stepped = interp.compute(51, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t0 + 101_000L)
        assertEquals(51.00, stepped, 0.001)
    }

    @Test
    fun selfCalibratesMahPerPercentAfterObservedIntegerStep() {
        val interp = DecimalPercentInterpolator()
        var t = 1_000L
        // Enter 70% cleanly via an integer step (69 -> 70) so trackedFullStep = true
        interp.compute(69, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t)
        t += 1_000L
        interp.compute(70, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t)

        // Suppose real battery takes 75 mAh (75 seconds at 3600 mA = 1 mAh/s) to go 70% -> 71%
        for (i in 1..75) {
            t += 1_000L
            interp.compute(70, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t)
        }
        // OS steps to 71% -> interpolator learns ~75 mAh/%
        t += 1_000L
        interp.compute(71, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t)
        assertNotNull(interp.learnedChargingMahPerPct)
        assertEquals(75.0, interp.learnedChargingMahPerPct!!, 2.0)

        // On 71% -> 72%, after 37.5s (37.5 mAh), should now be ~71.50% instead of 71.75%!
        t += 37_500L
        val mid = interp.compute(71, 0L, 5000, ChargeStatus.CHARGING, 3600.0, t)
        assertEquals(71.50, mid, 0.03)
    }

    @Test
    fun dischargingNeverSeedsAtPoint99AndCountsDownSmoothly() {
        val interp = DecimalPercentInterpolator()
        val t0 = 50_000L
        // Cold start on degraded battery (89% health: 3,296,000 uAh at 80% vs 5000 mAh design)
        val p0 = interp.compute(
            level = 80,
            chargeCounterUah = 3_296_000L,
            capacityMah = 5000,
            status = ChargeStatus.DISCHARGING,
            currentMa = -1800.0,
            nowMs = t0,
        )
        // Must NOT start at 80.99%! Starts cleanly at midpoint 80.50%
        assertEquals(80.50, p0, 0.01)

        // 10s later at -1800 mA (5 mAh). Implied capacity is 4,120 mAh -> 5 / 41.2 = 0.121%
        val p1 = interp.compute(
            level = 80,
            chargeCounterUah = 3_296_000L,
            capacityMah = 5000,
            status = ChargeStatus.DISCHARGING,
            currentMa = -1800.0,
            nowMs = t0 + 10_000L,
        )
        assertTrue("Expected precise level to decrease ($p0 -> $p1)", p1 < p0)
        assertEquals(80.50 - (5.0 / 41.2), p1, 0.02)

        // When integer level drops 80 -> 79, starts at 79.96 (never .99) and counts down
        val pDrop = interp.compute(
            level = 79,
            chargeCounterUah = 3_254_800L,
            capacityMah = 5000,
            status = ChargeStatus.DISCHARGING,
            currentMa = -1800.0,
            nowMs = t0 + 11_000L,
        )
        assertEquals(79.96, pDrop, 0.005)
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
