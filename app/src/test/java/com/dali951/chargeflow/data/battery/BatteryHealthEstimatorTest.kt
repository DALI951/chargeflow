package com.dali951.chargeflow.data.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHealthEstimatorTest {

    @Test
    fun rejectsShortSessionsUnder15Percent() {
        val res = BatteryHealthEstimator.evaluateSession(
            deltaLevel = 14,
            deltaChargeUah = 600_000L,
            integratedMah = 0.0,
            designMah = 5000,
            dualCellEnabled = false,
        )
        assertNull(res)
    }

    @Test
    fun calculatesAccurateCoulombCountedCapacity() {
        // +50% added 2,225 mAh => 4,450 mAh full => 89% of 5,000 mAh
        val res = BatteryHealthEstimator.evaluateSession(
            deltaLevel = 50,
            deltaChargeUah = 2_225_000L,
            integratedMah = 0.0,
            designMah = 5000,
            dualCellEnabled = false,
        )
        assertNotNull(res)
        assertEquals(4450, res!!.estimatedFullMah)
        assertEquals(89, res.healthPercent)
        assertEquals(false, res.normalized2s)
    }

    @Test
    fun normalizes2sChargeCounterOnlyWhenDualCellEnabled() {
        // 50% charge recorded 1,150 mAh on 2S pack against 5,000 mAh 1S-equivalent design => 2,300 raw -> 4,600 (92%)
        val res = BatteryHealthEstimator.evaluateSession(
            deltaLevel = 50,
            deltaChargeUah = 1_150_000L,
            integratedMah = 0.0,
            designMah = 5000,
            dualCellEnabled = true,
        )
        assertNotNull(res)
        assertEquals(4600, res!!.estimatedFullMah)
        assertEquals(92, res.healthPercent)
        assertTrue(res.normalized2s)

        val single = BatteryHealthEstimator.evaluateSession(
            deltaLevel = 50,
            deltaChargeUah = 1_150_000L,
            integratedMah = 0.0,
            designMah = 5000,
            dualCellEnabled = false,
        )
        assertNotNull(single)
        assertEquals(2300, single!!.estimatedFullMah)
        assertEquals(false, single.normalized2s)
    }

    @Test
    fun rejectsWildOutliersAbove115Percent() {
        val res = BatteryHealthEstimator.evaluateSession(
            deltaLevel = 20,
            deltaChargeUah = 1_500_000L, // 7500 mAh on 5000 design => 150%
            integratedMah = 0.0,
            designMah = 5000,
            dualCellEnabled = false,
        )
        assertNull(res)
    }

    @Test
    fun weightedCapacityTrimsMinAndMaxOutliersWhenAtLeastFiveSamples() {
        val samples = listOf(
            WeightedHealthSample(3100, 20, 1L), // low outlier trimmed
            WeightedHealthSample(4400, 60, 2L),
            WeightedHealthSample(4450, 70, 3L),
            WeightedHealthSample(4500, 80, 4L),
            WeightedHealthSample(5400, 20, 5L), // high outlier trimmed
        )
        val cap = BatteryHealthEstimator.weightedCapacity(samples)
        assertNotNull(cap)
        assertTrue("Expected ~4455, got $cap", cap!! in 4430..4480)
    }
}
