package com.dali951.chargeflow.data.battery

import kotlin.math.roundToInt

/**
 * Estimates real battery full charge capacity using Coulomb counting across qualifying
 * continuous charging sessions (deltaLevel >= 15%).
 */
object BatteryHealthEstimator {

    const val MIN_DELTA_LEVEL = 15
    private const val MIN_HEALTH_RATIO = 0.35
    private const val MAX_HEALTH_RATIO = 1.15
    private const val DUAL_CELL_LOW_RATIO = 0.35
    private const val DUAL_CELL_HIGH_RATIO = 0.60

    fun evaluateSession(
        deltaLevel: Int,
        deltaChargeUah: Long,
        integratedMah: Double,
        designMah: Int?,
        dualCellEnabled: Boolean,
    ): SessionHealthEstimate? {
        if (deltaLevel < MIN_DELTA_LEVEL) return null

        val rawDeltaMah = when {
            deltaChargeUah > 50_000L -> deltaChargeUah / 1000.0
            integratedMah > 50.0 -> integratedMah
            else -> return null
        }

        var estimatedFull = (rawDeltaMah * 100.0) / deltaLevel.toDouble()
        var normalized2s = false

        if (designMah != null && designMah > 0) {
            val ratio = estimatedFull / designMah.toDouble()
            if (dualCellEnabled && ratio in DUAL_CELL_LOW_RATIO..DUAL_CELL_HIGH_RATIO) {
                estimatedFull *= 2.0
                normalized2s = true
            }
            val finalRatio = estimatedFull / designMah.toDouble()
            if (finalRatio < MIN_HEALTH_RATIO || finalRatio > MAX_HEALTH_RATIO) {
                return null
            }
        } else {
            if (estimatedFull < 800.0 || estimatedFull > 25_000.0) return null
        }

        val fullInt = estimatedFull.roundToInt()
        val healthPct = designMah?.takeIf { it > 0 }?.let { d ->
            ((fullInt.toDouble() / d.toDouble()) * 100.0).roundToInt().coerceIn(1, 115)
        }

        return SessionHealthEstimate(
            deltaLevel = deltaLevel,
            deltaChargeMah = if (normalized2s) rawDeltaMah * 2.0 else rawDeltaMah,
            estimatedFullMah = fullInt,
            healthPercent = healthPct,
            normalized2s = normalized2s,
        )
    }

    /**
     * Computes a recency- and charge-span-weighted trimmed mean across the latest 10 qualifying sessions.
     */
    fun weightedCapacity(samples: List<WeightedHealthSample>): Int? {
        if (samples.isEmpty()) return null
        val recent = samples.sortedByDescending { it.timestampMs }.take(10)
        val filtered = if (recent.size >= 5) {
            val sortedVals = recent.sortedBy { it.estimatedFullMah }
            sortedVals.subList(1, sortedVals.size - 1)
        } else {
            recent
        }
        var weightSum = 0.0
        var valueSum = 0.0
        val byRecency = filtered.sortedByDescending { it.timestampMs }
        byRecency.forEachIndexed { index, sample ->
            val recencyFactor = 1.0 / (1.0 + index * 0.15)
            val spanFactor = sample.deltaLevel.coerceAtLeast(MIN_DELTA_LEVEL).toDouble()
            val w = recencyFactor * spanFactor
            weightSum += w
            valueSum += sample.estimatedFullMah * w
        }
        if (weightSum <= 0.0) return null
        return (valueSum / weightSum).roundToInt()
    }

    fun healthPercent(estimatedMah: Int?, designMah: Int?): Int? {
        if (estimatedMah == null || designMah == null || designMah <= 0 || estimatedMah <= 0) return null
        return ((estimatedMah.toDouble() / designMah.toDouble()) * 100.0).roundToInt().coerceIn(1, 100)
    }
}
