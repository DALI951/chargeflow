package com.dali951.chargeflow.data.battery

import kotlin.math.abs
import kotlin.math.exp

/**
 * Produces accurate, self-calibrating 0.01% decimal battery percentage aligned with the
 * device's actual fuel gauge:
 *
 * 1. Uses the battery's real fuel-gauge implied capacity when available (handling battery wear
 *    such as an 89%-health cell automatically) and self-calibrates observed mAh-per-percent on
 *    every real integer percentage transition (separately for charging and discharging).
 * 2. Eliminates double-counting between hardware CHARGE_COUNTER updates and Coulomb integration:
 *    Coulomb integration only interpolates between hardware updates and is replaced (never stacked)
 *    when a fine-grained hardware CHARGE_COUNTER update arrives.
 * 3. Applies a smooth C1 asymptotic curve above 0.80 (charging) and below 0.20 (discharging)
 *    so the readout never races ahead and freezes at .99% waiting for the OS integer step.
 */
class DecimalPercentInterpolator {
    private var anchorLevel: Int = -1
    private var trackedFullStep: Boolean = false
    private var stepDirection: Int = 0
    private var stepIntegratedMah: Double = 0.0
    private var lastChargeUah: Long = 0L
    private var anchorFractionAtLastCc: Double = 0.0
    private var integratedSinceLastCcPct: Double = 0.0
    private var lastTimestampMs: Long = -1L
    private var rawFraction: Double = 0.0

    var learnedChargingMahPerPct: Double? = null
        private set
    var learnedDischargingMahPerPct: Double? = null
        private set

    fun restoreState(
        savedLevel: Int,
        savedRawFraction: Double,
        savedChargingMahPerPct: Double?,
        savedDischargingMahPerPct: Double?,
    ) {
        if (savedLevel in 0..100 && savedRawFraction in 0.0..0.97) {
            anchorLevel = savedLevel
            rawFraction = savedRawFraction
            anchorFractionAtLastCc = savedRawFraction
            integratedSinceLastCcPct = 0.0
            trackedFullStep = false
            stepIntegratedMah = 0.0
        }
        if (savedChargingMahPerPct != null && savedChargingMahPerPct in 5.0..500.0) {
            learnedChargingMahPerPct = savedChargingMahPerPct
        }
        if (savedDischargingMahPerPct != null && savedDischargingMahPerPct in 5.0..500.0) {
            learnedDischargingMahPerPct = savedDischargingMahPerPct
        }
    }

    fun currentRawFraction(): Double = rawFraction.coerceIn(0.0, MAX_DISPLAY_FRACTION)

    fun compute(
        level: Int,
        chargeCounterUah: Long,
        capacityMah: Int?,
        status: ChargeStatus,
        currentMa: Double = 0.0,
        nowMs: Long = System.nanoTime() / 1_000_000L,
    ): Double {
        val clampedLevel = level.coerceIn(0, 100)
        if (clampedLevel == 100 && (status == ChargeStatus.FULL || (status == ChargeStatus.CHARGING && currentMa >= 0.0))) {
            anchorLevel = 100
            trackedFullStep = false
            stepDirection = 0
            stepIntegratedMah = 0.0
            lastChargeUah = chargeCounterUah
            anchorFractionAtLastCc = 0.0
            integratedSinceLastCcPct = 0.0
            lastTimestampMs = nowMs
            rawFraction = 0.0
            return 100.0
        }

        val priorCapMah = resolvePriorCapacityMah(capacityMah, chargeCounterUah, clampedLevel)
        if (priorCapMah <= 0.0) {
            anchorLevel = clampedLevel
            lastTimestampMs = nowMs
            rawFraction = 0.0
            anchorFractionAtLastCc = 0.0
            integratedSinceLastCcPct = 0.0
            return clampedLevel.toDouble()
        }

        val priorMahPerPct = priorCapMah / 100.0

        // First observation or integer battery level stepped
        if (anchorLevel != clampedLevel) {
            // Self-calibrate mAh-per-percent from completed single-percent steps
            if (anchorLevel >= 0 && trackedFullStep && stepIntegratedMah > 0.0) {
                val minValid = priorMahPerPct * 0.35
                val maxValid = priorMahPerPct * 3.5
                if (stepIntegratedMah in minValid..maxValid) {
                    if (clampedLevel == anchorLevel + 1 && stepDirection >= 0) {
                        learnedChargingMahPerPct = learnedChargingMahPerPct
                            ?.let { it * 0.55 + stepIntegratedMah * 0.45 }
                            ?: stepIntegratedMah
                    } else if (clampedLevel == anchorLevel - 1 && stepDirection <= 0) {
                        learnedDischargingMahPerPct = learnedDischargingMahPerPct
                            ?.let { it * 0.55 + stepIntegratedMah * 0.45 }
                            ?: stepIntegratedMah
                    }
                }
            }

            rawFraction = when {
                clampedLevel == 100 -> 0.0
                anchorLevel == -1 -> seedInitialFraction(clampedLevel, chargeCounterUah, capacityMah, priorCapMah, status)
                clampedLevel > anchorLevel -> 0.0
                else -> STEP_DOWN_START_FRACTION
            }
            trackedFullStep = when {
                clampedLevel == 100 -> false
                anchorLevel == -1 -> false
                clampedLevel == anchorLevel + 1 -> true
                clampedLevel == anchorLevel - 1 -> true
                else -> false
            }
            stepDirection = when {
                anchorLevel == -1 -> if (status == ChargeStatus.DISCHARGING) -1 else 1
                clampedLevel > anchorLevel -> 1
                clampedLevel < anchorLevel -> -1
                else -> 0
            }
            anchorLevel = clampedLevel
            stepIntegratedMah = 0.0
            lastChargeUah = chargeCounterUah
            anchorFractionAtLastCc = rawFraction
            integratedSinceLastCcPct = 0.0
            lastTimestampMs = nowMs
            return (clampedLevel + compressFraction(rawFraction, status, currentMa)).coerceIn(0.0, 100.0)
        }

        val dtMs = if (lastTimestampMs >= 0L) (nowMs - lastTimestampMs).coerceIn(0L, 60_000L) else 0L
        lastTimestampMs = nowMs

        if (clampedLevel == 100) {
            if (chargeCounterUah > 0L) lastChargeUah = chargeCounterUah
            rawFraction = 0.0
            anchorFractionAtLastCc = 0.0
            integratedSinceLastCcPct = 0.0
            return 100.0
        }

        val isChargingDir = status == ChargeStatus.CHARGING || (status != ChargeStatus.DISCHARGING && currentMa > 0.0)
        val mahPerPct = resolveActiveMahPerPct(priorMahPerPct, isChargingDir)
        val uahPerPct = mahPerPct * 1000.0

        // Physics-based Coulomb integration for this tick
        val tickMah = if (dtMs > 0L && abs(currentMa) >= 5.0) {
            (currentMa * dtMs.toDouble()) / 3_600_000.0
        } else {
            0.0
        }

        // Accumulate clean step mAh for next self-calibration (ignore huge sleep jumps)
        if (dtMs in 1L..15_000L) {
            if (stepDirection >= 0 && tickMah > 0.0) {
                stepIntegratedMah += tickMah
            } else if (stepDirection <= 0 && tickMah < 0.0) {
                stepIntegratedMah += abs(tickMah)
            }
        }

        val tickDeltaPct = if (mahPerPct > 0.0) tickMah / mahPerPct else 0.0
        val guardedTickPct = when {
            status == ChargeStatus.CHARGING && currentMa > 0.0 -> tickDeltaPct.coerceAtLeast(0.0)
            status == ChargeStatus.DISCHARGING && currentMa < 0.0 -> tickDeltaPct.coerceAtMost(0.0)
            else -> tickDeltaPct
        }
        integratedSinceLastCcPct += guardedTickPct

        // Check hardware CHARGE_COUNTER: replace (never stack on top of) integratedSinceLastCcPct
        val stepCcDeltaUah = if (chargeCounterUah > 0L && lastChargeUah > 0L) {
            chargeCounterUah - lastChargeUah
        } else {
            0L
        }
        if (stepCcDeltaUah != 0L && uahPerPct > 0.0) {
            val ccDeltaPct = stepCcDeltaUah.toDouble() / uahPerPct
            val isFineStep = abs(ccDeltaPct) < MAX_FINE_CC_STEP_FRACTION
            val sameSign = abs(currentMa) < 5.0 || (ccDeltaPct * currentMa) > 0.0
            val refIntegrated = abs(integratedSinceLastCcPct)
            val consistentMagnitude = refIntegrated < 0.005 ||
                (abs(ccDeltaPct) in (refIntegrated * 0.25)..(refIntegrated * 3.0))

            if (isFineStep && sameSign && consistentMagnitude) {
                // Hardware is authoritative: snap anchor forward and zero out elapsed integration
                anchorFractionAtLastCc += ccDeltaPct
                integratedSinceLastCcPct = 0.0
            }
            // Always advance lastChargeUah so coarse multi-percent jumps aren't re-evaluated
            lastChargeUah = chargeCounterUah
        } else if (chargeCounterUah > 0L && lastChargeUah == 0L) {
            lastChargeUah = chargeCounterUah
        }

        // Keep rawFraction bounded cleanly against reversal without cutting off asymptotic headroom
        var combined = anchorFractionAtLastCc + integratedSinceLastCcPct
        if (status == ChargeStatus.CHARGING && currentMa > 0.0) {
            if (combined < 0.0) {
                combined = 0.0
                anchorFractionAtLastCc = 0.0
                integratedSinceLastCcPct = 0.0
            } else if (combined > 2.5) {
                combined = 2.5
                anchorFractionAtLastCc = 2.5
                integratedSinceLastCcPct = 0.0
            }
        } else if (status == ChargeStatus.DISCHARGING && currentMa < 0.0) {
            if (combined > MAX_DISPLAY_FRACTION) {
                combined = MAX_DISPLAY_FRACTION
                anchorFractionAtLastCc = MAX_DISPLAY_FRACTION
                integratedSinceLastCcPct = 0.0
            } else if (combined < -1.5) {
                combined = -1.5
                anchorFractionAtLastCc = -1.5
                integratedSinceLastCcPct = 0.0
            }
        } else {
            combined = combined.coerceIn(0.0, MAX_DISPLAY_FRACTION)
        }

        rawFraction = combined
        val displayFraction = compressFraction(rawFraction, status, currentMa)
        return (clampedLevel + displayFraction).coerceIn(0.0, 100.0)
    }

    fun reset() {
        anchorLevel = -1
        trackedFullStep = false
        stepDirection = 0
        stepIntegratedMah = 0.0
        lastChargeUah = 0L
        anchorFractionAtLastCc = 0.0
        integratedSinceLastCcPct = 0.0
        lastTimestampMs = -1L
        rawFraction = 0.0
        learnedChargingMahPerPct = null
        learnedDischargingMahPerPct = null
    }

    private fun resolvePriorCapacityMah(
        capacityMah: Int?,
        chargeCounterUah: Long,
        level: Int,
    ): Double {
        val validGiven = capacityMah?.takeIf { it in MIN_CAP_MAH..MAX_CAP_MAH }?.toDouble()
        val impliedFromFuelGauge = if (chargeCounterUah > 0L && level in 10..95) {
            ((chargeCounterUah / 1000.0) / (level / 100.0))
                .takeIf { it in MIN_CAP_MAH.toDouble()..MAX_CAP_MAH.toDouble() }
        } else {
            null
        }

        return when {
            // Prefer fuel-gauge implied full capacity when it reflects realistic cell health (45%-115% of design)
            validGiven != null && impliedFromFuelGauge != null &&
                impliedFromFuelGauge in (validGiven * 0.45)..(validGiven * 1.15) -> impliedFromFuelGauge
            validGiven != null -> validGiven
            chargeCounterUah > 0L && level in 5..100 ->
                ((chargeCounterUah / 1000.0) / (level / 100.0)).coerceIn(MIN_CAP_MAH.toDouble(), MAX_CAP_MAH.toDouble())
            else -> 0.0
        }
    }

    private fun resolveActiveMahPerPct(priorMahPerPct: Double, isChargingDir: Boolean): Double {
        val learned = if (isChargingDir) learnedChargingMahPerPct else learnedDischargingMahPerPct
        return learned?.coerceIn(priorMahPerPct * 0.35, priorMahPerPct * 3.5) ?: priorMahPerPct
    }

    private fun seedInitialFraction(
        level: Int,
        chargeCounterUah: Long,
        givenCapacityMah: Int?,
        priorCapMah: Double,
        status: ChargeStatus,
    ): Double {
        // Only derive an initial sub-percent from CHARGE_COUNTER when a known capacity aligns within 1%
        val refCap = givenCapacityMah?.takeIf { it in MIN_CAP_MAH..MAX_CAP_MAH }?.toDouble() ?: priorCapMah
        val ccFrac = if (chargeCounterUah > 0L && refCap > 0.0) {
            val ccPct = ((chargeCounterUah / 1000.0) / refCap) * 100.0
            val frac = ccPct - level
            if (frac in 0.01..0.95) frac else null
        } else {
            null
        }
        return when {
            ccFrac != null -> ccFrac
            // Never seed discharging at 0.99; start cleanly at unbiased midpoint 0.50 so it counts down smoothly
            status == ChargeStatus.DISCHARGING -> 0.50
            else -> 0.0
        }
    }

    private fun compressFraction(
        raw: Double,
        status: ChargeStatus,
        currentMa: Double,
    ): Double {
        val movingUp = status == ChargeStatus.CHARGING || (status != ChargeStatus.DISCHARGING && currentMa > 5.0)
        val movingDown = status == ChargeStatus.DISCHARGING || (status != ChargeStatus.CHARGING && currentMa < -5.0)

        return when {
            movingUp -> {
                if (raw <= UPPER_KNEE) {
                    raw.coerceIn(0.0, UPPER_KNEE)
                } else {
                    val headroom = MAX_DISPLAY_FRACTION - UPPER_KNEE
                    val excess = raw - UPPER_KNEE
                    UPPER_KNEE + headroom * (1.0 - exp(-excess / headroom))
                }
            }
            movingDown -> {
                if (raw >= LOWER_KNEE) {
                    raw.coerceIn(LOWER_KNEE, MAX_DISPLAY_FRACTION)
                } else {
                    val headroom = LOWER_KNEE - MIN_DISCHARGE_DISPLAY_FRACTION
                    val excess = LOWER_KNEE - raw
                    LOWER_KNEE - headroom * (1.0 - exp(-excess / headroom))
                }
            }
            else -> raw.coerceIn(0.0, MAX_DISPLAY_FRACTION)
        }
    }

    companion object {
        private const val MIN_CAP_MAH = 800
        private const val MAX_CAP_MAH = 25_000
        private const val MAX_FINE_CC_STEP_FRACTION = 0.75
        private const val UPPER_KNEE = 0.80
        private const val LOWER_KNEE = 0.20
        private const val MAX_DISPLAY_FRACTION = 0.97
        private const val MIN_DISCHARGE_DISPLAY_FRACTION = 0.02
        private const val STEP_DOWN_START_FRACTION = 0.96
    }
}
