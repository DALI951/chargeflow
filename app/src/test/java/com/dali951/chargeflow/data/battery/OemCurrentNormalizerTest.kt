package com.dali951.chargeflow.data.battery

import org.junit.Assert.assertEquals
import org.junit.Test

class OemCurrentNormalizerTest {

    @Test
    fun standardMicroAmpsDischargingNormalizedToNegativeMa() {
        val norm = OemCurrentNormalizer()
        val result = norm.normalize(
            rawCurrentNow = -1_319_000,
            status = ChargeStatus.DISCHARGING,
        )
        assertEquals(-1319.0, result, 0.01)
        assertEquals(OemCurrentNormalizer.UnitScale.MICRO_AMPS, norm.detectedScale)
    }

    @Test
    fun invertedPolarityDischargingPositiveRawFlippedToNegative() {
        val norm = OemCurrentNormalizer()
        val result = norm.normalize(
            rawCurrentNow = 850_000,
            status = ChargeStatus.DISCHARGING,
        )
        assertEquals(-850.0, result, 0.01)
    }

    @Test
    fun samsungMilliAmpKernelNotDividedByThousand() {
        val norm = OemCurrentNormalizer()
        val result = norm.normalize(
            rawCurrentNow = 450,
            rawCurrentAvg = 440,
            status = ChargeStatus.CHARGING,
        )
        assertEquals(450.0, result, 0.01)
        assertEquals(OemCurrentNormalizer.UnitScale.MILLI_AMPS, norm.detectedScale)
    }

    @Test
    fun samsungMilliAmpKernelDoesNotFlipToMicroAmpsDuringSuperFastCharging() {
        val norm = OemCurrentNormalizer()
        // First reading establishes mA kernel (typical discharge on Samsung S23 Ultra)
        assertEquals(-1319.0, norm.normalize(-1319, -1300, ChargeStatus.DISCHARGING), 0.01)
        assertEquals(OemCurrentNormalizer.UnitScale.MILLI_AMPS, norm.detectedScale)

        // 45W super-fast charge peak at 10,500 mA must stay in mA, NOT become 10.5 mA!
        val fastCharge = norm.normalize(10_500, 9_800, ChargeStatus.CHARGING)
        assertEquals(10_500.0, fastCharge, 0.01)
        assertEquals(OemCurrentNormalizer.UnitScale.MILLI_AMPS, norm.detectedScale)
    }

    @Test
    fun sentinelIntMinValueFallsBackToAverageOrZero() {
        val norm = OemCurrentNormalizer()
        assertEquals(0.0, norm.normalize(Int.MIN_VALUE, Int.MIN_VALUE, ChargeStatus.DISCHARGING), 0.001)
        assertEquals(-620.0, norm.normalize(Int.MIN_VALUE, 620_000, ChargeStatus.DISCHARGING), 0.01)
    }

    @Test
    fun heavyLoadDischargeWhilePluggedPreservesNegativeWhenChargeCounterDrops() {
        val norm = OemCurrentNormalizer()
        val result = norm.normalize(
            rawCurrentNow = -320_000,
            status = ChargeStatus.CHARGING,
            chargeCounterDeltaUah = -2_000L,
        )
        assertEquals(-320.0, result, 0.01)
    }

    @Test
    fun invertedChargingKernelFlippedPositiveWhenChargeCounterRising() {
        val norm = OemCurrentNormalizer()
        val result = norm.normalize(
            rawCurrentNow = -2_400_000,
            status = ChargeStatus.CHARGING,
            chargeCounterDeltaUah = 1_500L,
        )
        assertEquals(2400.0, result, 0.01)
    }

    @Test
    fun tinyMicroAmpTrickleDoesNotLockMilliAmpsAndRecoversToMicroAmps() {
        val norm = OemCurrentNormalizer()
        // Tiny 40 uA noise near full should not prematurely lock MILLI_AMPS
        norm.normalize(rawCurrentNow = 40, status = ChargeStatus.CHARGING)
        assertEquals(OemCurrentNormalizer.UnitScale.UNKNOWN, norm.detectedScale)

        // Normal 220 mA (220,000 uA) locks MICRO_AMPS cleanly
        val real = norm.normalize(rawCurrentNow = 220_000, status = ChargeStatus.CHARGING)
        assertEquals(220.0, real, 0.01)
        assertEquals(OemCurrentNormalizer.UnitScale.MICRO_AMPS, norm.detectedScale)
    }

    @Test
    fun invertedPolarityLearnedDuringDischargeAppliesToFullAndNotCharging() {
        val norm = OemCurrentNormalizer()
        // Inverted kernel reports positive while discharging
        assertEquals(-500.0, norm.normalize(500_000, status = ChargeStatus.DISCHARGING), 0.01)
        // When FULL, negative raw from an inverted kernel means small positive trickle charge
        assertEquals(50.0, norm.normalize(-50_000, status = ChargeStatus.FULL), 0.01)
    }

    @Test
    fun currentAvgMicroAmpsDoesNotPoisonCurrentNowMilliAmps() {
        val norm = OemCurrentNormalizer()
        // CURRENT_NOW is in mA (-1319 mA) while CURRENT_AVERAGE is in uA (-1,319,000 uA)
        val result = norm.normalize(
            rawCurrentNow = -1319,
            rawCurrentAvg = -1_319_000,
            status = ChargeStatus.DISCHARGING,
        )
        assertEquals(-1319.0, result, 0.01)
        assertEquals(OemCurrentNormalizer.UnitScale.MILLI_AMPS, norm.detectedScale)
    }

    @Test
    fun selfHealsFromGlitchMicroAmpLockBackToMilliAmps() {
        val norm = OemCurrentNormalizer()
        // Single glitch spike locks MICRO_AMPS
        norm.normalize(rawCurrentNow = 99_999, status = ChargeStatus.CHARGING)
        assertEquals(OemCurrentNormalizer.UnitScale.MICRO_AMPS, norm.detectedScale)

        // 3 consecutive real Samsung mA readings self-heal back to MILLI_AMPS
        norm.normalize(rawCurrentNow = 2400, status = ChargeStatus.CHARGING)
        norm.normalize(rawCurrentNow = 2450, status = ChargeStatus.CHARGING)
        val healed = norm.normalize(rawCurrentNow = 2500, status = ChargeStatus.CHARGING)
        assertEquals(2500.0, healed, 0.01)
        assertEquals(OemCurrentNormalizer.UnitScale.MILLI_AMPS, norm.detectedScale)
    }

    @Test
    fun learnedStandardPolarityPreservesNegativeWeakChargerDrainWithoutChargeCounterDelta() {
        val norm = OemCurrentNormalizer()
        // Discharging proves standard polarity (negative = drain)
        assertEquals(-1200.0, norm.normalize(-1200, status = ChargeStatus.DISCHARGING), 0.01)
        // Plugged into weak USB port while gaming: battery still drains (-350 mA), CC delta is 0 on Samsung
        val netDrain = norm.normalize(-350, status = ChargeStatus.CHARGING, chargeCounterDeltaUah = 0L)
        assertEquals(-350.0, netDrain, 0.01)
    }

    @Test
    fun dualCellVoltageDoublesSingleCellOnly() {
        val doubled = DualCellVoltage.resolve(4150, dualCellEnabled = true)
        assertEquals(8300, doubled.displayVoltageMv)
        assertEquals(true, doubled.multiplied)

        val already2s = DualCellVoltage.resolve(8420, dualCellEnabled = true)
        assertEquals(8420, already2s.displayVoltageMv)
        assertEquals(false, already2s.multiplied)

        val disabled = DualCellVoltage.resolve(4150, dualCellEnabled = false)
        assertEquals(4150, disabled.displayVoltageMv)
        assertEquals(false, disabled.multiplied)
    }
}
