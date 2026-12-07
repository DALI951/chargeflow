package com.dali951.chargeflow.data.battery

import kotlin.math.abs

/**
 * Normalizes OEM quirks in Android's BATTERY_PROPERTY_CURRENT_NOW / CURRENT_AVERAGE:
 * 1. Ignores Int.MIN_VALUE / Int.MAX_VALUE sentinel errors.
 * 2. Distinguishes microamps (spec) vs milliamps (some Samsung / legacy kernels)
 *    without turning a 450 mA reading into 0.45 mA.
 * 3. Standardizes polarity to positive (+) when charging and negative (-) when discharging,
 *    while preserving negative net current during heavy load while plugged in if charge counter drops.
 */
class OemCurrentNormalizer {

    enum class UnitScale { UNKNOWN, MICRO_AMPS, MILLI_AMPS }

    @Volatile
    var detectedScale: UnitScale = UnitScale.UNKNOWN
        private set

    fun normalize(
        rawCurrentNow: Int,
        rawCurrentAvg: Int = 0,
        status: ChargeStatus = ChargeStatus.UNKNOWN,
        chargeCounterDeltaUah: Long? = null,
    ): Double {
        val raw = selectValidRaw(rawCurrentNow, rawCurrentAvg) ?: return 0.0
        if (raw == 0) return 0.0

        val absNow = abs(raw.toLong())
        val absAvg = if (isValidRaw(rawCurrentAvg)) abs(rawCurrentAvg.toLong()) else 0L
        val maxAbs = maxOf(absNow, absAvg)

        // Lock unit scale once we observe an unambiguous magnitude.
        if (maxAbs >= 10_000L) {
            detectedScale = UnitScale.MICRO_AMPS
        } else if (detectedScale == UnitScale.UNKNOWN && maxAbs in 25L..9_999L) {
            // While actively charging or discharging with non-zero phone load, 25..9999 uA (0.025..9.99 mA)
            // is physically unrealistic unless kernel reports mA directly.
            if (status == ChargeStatus.CHARGING || status == ChargeStatus.DISCHARGING) {
                detectedScale = UnitScale.MILLI_AMPS
            }
        }

        val magnitudeMa = when (detectedScale) {
            UnitScale.MICRO_AMPS -> raw / 1000.0
            UnitScale.MILLI_AMPS -> raw.toDouble()
            UnitScale.UNKNOWN -> if (absNow >= 10_000L) raw / 1000.0 else raw.toDouble()
        }

        return normalizeSign(magnitudeMa, status, chargeCounterDeltaUah)
    }

    private fun normalizeSign(
        valueMa: Double,
        status: ChargeStatus,
        chargeCounterDeltaUah: Long?,
    ): Double {
        if (valueMa == 0.0) return 0.0
        val mag = abs(valueMa)
        return when (status) {
            ChargeStatus.DISCHARGING -> -mag
            ChargeStatus.CHARGING -> {
                // If hardware reports net negative AND Coulomb counter confirmed battery actually drained
                // under heavy load while plugged into a weak charger, preserve negative sign.
                if (valueMa < 0.0 && chargeCounterDeltaUah != null && chargeCounterDeltaUah < -500L) {
                    -mag
                } else {
                    mag
                }
            }
            ChargeStatus.FULL -> valueMa // trickle maintenance current may be near 0 / tiny +
            ChargeStatus.NOT_CHARGING, ChargeStatus.UNKNOWN -> valueMa
        }
    }

    fun reset() {
        detectedScale = UnitScale.UNKNOWN
    }

    private fun selectValidRaw(now: Int, avg: Int): Int? = when {
        isValidRaw(now) && now != 0 -> now
        isValidRaw(avg) && avg != 0 -> avg
        isValidRaw(now) -> now
        else -> null
    }

    private fun isValidRaw(value: Int): Boolean =
        value != Int.MIN_VALUE && value != Int.MAX_VALUE
}
