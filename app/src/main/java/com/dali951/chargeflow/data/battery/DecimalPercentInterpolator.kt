package com.dali951.chargeflow.data.battery

/**
 * Produces smooth 0.01% decimal battery percentage interpolation within the current integer
 * Android battery level using hardware CHARGE_COUNTER deltas since the last integer step.
 */
class DecimalPercentInterpolator {
    private var anchorLevel: Int = -1
    private var anchorChargeUah: Long = 0L

    fun compute(
        level: Int,
        chargeCounterUah: Long,
        capacityMah: Int?,
        status: ChargeStatus,
    ): Double {
        val clampedLevel = level.coerceIn(0, 100)
        if (clampedLevel == 100 && status == ChargeStatus.FULL) {
            anchorLevel = 100
            anchorChargeUah = chargeCounterUah
            return 100.0
        }
        if (chargeCounterUah <= 0L || capacityMah == null || capacityMah <= 0) {
            return clampedLevel.toDouble()
        }
        if (anchorLevel != clampedLevel || anchorChargeUah <= 0L) {
            anchorLevel = clampedLevel
            anchorChargeUah = chargeCounterUah
            return clampedLevel.toDouble()
        }
        val uahPerPercent = (capacityMah * 1000.0) / 100.0
        if (uahPerPercent <= 0.0) return clampedLevel.toDouble()

        val delta = (chargeCounterUah - anchorChargeUah).toDouble()
        val frac = (delta / uahPerPercent).coerceIn(0.0, 0.99)
        return (clampedLevel + frac).coerceAtMost(100.0)
    }

    fun reset() {
        anchorLevel = -1
        anchorChargeUah = 0L
    }
}
