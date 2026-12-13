package com.dali951.chargeflow.data.battery

import kotlin.math.abs

/**
 * Produces smooth, physically accurate 0.01% decimal battery percentage interpolation within
 * the current integer Android battery level.
 *
 * Uses a hybrid approach so it works accurately on every OEM (including Samsung fuel gauges
 * where BATTERY_PROPERTY_CHARGE_COUNTER updates only in coarse 1–5% steps):
 * 1. Integrates real live current (mA * dt / capacity) continuously every tick.
 * 2. Accepts hardware CHARGE_COUNTER increments only when they are fine-grained (< 0.85% per step)
 *    and physically consistent with the measured current, ignoring coarse multi-percent jumps.
 * 3. Counts smoothly upward while charging and downward while discharging, always staying
 *    aligned within [level.00, level.99] (or 100.00 at full).
 */
class DecimalPercentInterpolator {
    private var anchorLevel: Int = -1
    private var anchorChargeUah: Long = 0L
    private var lastChargeUah: Long = 0L
    private var lastTimestampMs: Long = -1L
    private var currentFraction: Double = 0.0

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
            anchorChargeUah = chargeCounterUah
            lastChargeUah = chargeCounterUah
            lastTimestampMs = nowMs
            currentFraction = 0.0
            return 100.0
        }

        val effectiveCapMah = resolveCapacityMah(capacityMah, chargeCounterUah, clampedLevel)
        if (effectiveCapMah <= 0.0) {
            anchorLevel = clampedLevel
            lastTimestampMs = nowMs
            currentFraction = 0.0
            return clampedLevel.toDouble()
        }

        val uahPerPercent = (effectiveCapMah * 1000.0) / 100.0

        // First observation or integer battery level stepped
        if (anchorLevel != clampedLevel) {
            currentFraction = when {
                clampedLevel == 100 -> 0.0
                anchorLevel == -1 -> seedInitialFraction(clampedLevel, chargeCounterUah, effectiveCapMah, status)
                clampedLevel > anchorLevel -> 0.0
                else -> 0.99
            }
            anchorLevel = clampedLevel
            anchorChargeUah = chargeCounterUah
            lastChargeUah = chargeCounterUah
            lastTimestampMs = nowMs
            return (clampedLevel + currentFraction).coerceIn(0.0, 100.0)
        }

        val dtMs = if (lastTimestampMs >= 0L) (nowMs - lastTimestampMs).coerceIn(0L, 60_000L) else 0L
        lastTimestampMs = nowMs

        if (clampedLevel == 100) {
            if (chargeCounterUah > 0L) lastChargeUah = chargeCounterUah
            currentFraction = 0.0
            return 100.0
        }

        // Physics-based Coulomb integration over elapsed time
        val integratedDeltaPct = if (dtMs > 0L && abs(currentMa) >= 5.0) {
            ((currentMa * dtMs.toDouble()) / 3_600_000.0) / effectiveCapMah * 100.0
        } else {
            0.0
        }

        // Check whether hardware CHARGE_COUNTER delivered a fine-grained, physically consistent delta
        val stepCcDeltaUah = if (chargeCounterUah > 0L && lastChargeUah > 0L) {
            chargeCounterUah - lastChargeUah
        } else {
            0L
        }
        if (chargeCounterUah > 0L) lastChargeUah = chargeCounterUah

        val rawDeltaPct = selectDeltaPercent(
            stepCcDeltaUah = stepCcDeltaUah,
            uahPerPercent = uahPerPercent,
            integratedDeltaPct = integratedDeltaPct,
            currentMa = currentMa,
        )

        // Guard monotonicity within the same integer percentage step
        val guardedDeltaPct = when {
            status == ChargeStatus.CHARGING && currentMa > 0.0 -> rawDeltaPct.coerceAtLeast(0.0)
            status == ChargeStatus.DISCHARGING && currentMa < 0.0 -> rawDeltaPct.coerceAtMost(0.0)
            else -> rawDeltaPct
        }

        currentFraction = (currentFraction + guardedDeltaPct).coerceIn(0.0, 0.99)
        return (clampedLevel + currentFraction).coerceIn(0.0, 100.0)
    }

    fun reset() {
        anchorLevel = -1
        anchorChargeUah = 0L
        lastChargeUah = 0L
        lastTimestampMs = -1L
        currentFraction = 0.0
    }

    private fun resolveCapacityMah(
        capacityMah: Int?,
        chargeCounterUah: Long,
        level: Int,
    ): Double = when {
        capacityMah != null && capacityMah in MIN_CAP_MAH..MAX_CAP_MAH -> capacityMah.toDouble()
        chargeCounterUah > 0L && level in 5..100 ->
            ((chargeCounterUah / 1000.0) / (level / 100.0)).coerceIn(MIN_CAP_MAH.toDouble(), MAX_CAP_MAH.toDouble())
        else -> 0.0
    }

    private fun seedInitialFraction(
        level: Int,
        chargeCounterUah: Long,
        capacityMah: Double,
        status: ChargeStatus,
    ): Double {
        val ccFrac = if (chargeCounterUah > 0L) {
            val ccPct = ((chargeCounterUah / 1000.0) / capacityMah) * 100.0
            val frac = ccPct - level
            if (frac in 0.01..0.99) frac else null
        } else {
            null
        }
        return when {
            ccFrac != null -> ccFrac
            status == ChargeStatus.DISCHARGING -> 0.99
            else -> 0.0
        }
    }

    private fun selectDeltaPercent(
        stepCcDeltaUah: Long,
        uahPerPercent: Double,
        integratedDeltaPct: Double,
        currentMa: Double,
    ): Double {
        if (stepCcDeltaUah != 0L && uahPerPercent > 0.0) {
            val absCcUah = abs(stepCcDeltaUah).toDouble()
            // Reject coarse multi-percent or single-percent hardware steps (e.g., Samsung 5% jumps)
            if (absCcUah < uahPerPercent * MAX_FINE_CC_STEP_FRACTION) {
                val ccDeltaPct = stepCcDeltaUah.toDouble() / uahPerPercent
                val sameSign = abs(currentMa) < 5.0 || (ccDeltaPct * currentMa) > 0.0
                val consistentMagnitude = abs(integratedDeltaPct) < 0.005 ||
                    (abs(ccDeltaPct) in (abs(integratedDeltaPct) * 0.25)..(abs(integratedDeltaPct) * 3.0))
                if (sameSign && consistentMagnitude) {
                    return ccDeltaPct
                }
            }
        }
        return integratedDeltaPct
    }

    companion object {
        private const val MIN_CAP_MAH = 800
        private const val MAX_CAP_MAH = 25_000
        private const val MAX_FINE_CC_STEP_FRACTION = 0.85
    }
}
