package com.dali951.chargeflow.data.battery

import kotlin.math.abs

/**
 * Normalizes OEM quirks in Android's BATTERY_PROPERTY_CURRENT_NOW / CURRENT_AVERAGE:
 * 1. Ignores Int.MIN_VALUE / Int.MAX_VALUE sentinel errors.
 * 2. Distinguishes microamps (Android spec) vs milliamps (Samsung / legacy kernels)
 *    using ONLY the selected channel's magnitude (never mixing CURRENT_NOW and CURRENT_AVERAGE
 *    into a single max), with bidirectional self-healing so a single glitch can never trap
 *    mA readings in MICRO_AMPS mode.
 * 3. Learns kernel current polarity authoritatively from DISCHARGING (and verified CHARGING),
 *    preserving true negative net drain when plugged into a weak charger under heavy load.
 */
class OemCurrentNormalizer {

    enum class UnitScale { UNKNOWN, MICRO_AMPS, MILLI_AMPS }

    @Volatile
    var detectedScale: UnitScale = UnitScale.UNKNOWN
        private set

    @Volatile
    private var avgDetectedScale: UnitScale = UnitScale.UNKNOWN

    @Volatile
    private var kernelSignInverted: Boolean? = null

    @Volatile
    private var signLearnedFromDischarge: Boolean = false

    private var lowStreakWhileMicroNow: Int = 0
    private var lowStreakWhileMicroAvg: Int = 0

    fun normalize(
        rawCurrentNow: Int,
        rawCurrentAvg: Int = 0,
        status: ChargeStatus = ChargeStatus.UNKNOWN,
        chargeCounterDeltaUah: Long? = null,
    ): Double {
        val useNow = isValidRaw(rawCurrentNow) && rawCurrentNow != 0
        val useAvg = !useNow && isValidRaw(rawCurrentAvg) && rawCurrentAvg != 0

        val raw = when {
            useNow -> rawCurrentNow
            useAvg -> rawCurrentAvg
            isValidRaw(rawCurrentNow) -> rawCurrentNow
            else -> return 0.0
        }
        if (raw == 0) return 0.0

        val absVal = abs(raw.toLong())
        val scale = if (useAvg) {
            resolveScaleForAvg(absVal, status)
        } else {
            resolveScaleForNow(absVal, status)
        }

        val magnitudeMa = when (scale) {
            UnitScale.MICRO_AMPS -> raw / 1000.0
            UnitScale.MILLI_AMPS -> raw.toDouble()
            UnitScale.UNKNOWN -> if (absVal >= 15_000L) raw / 1000.0 else raw.toDouble()
        }

        return normalizeSign(magnitudeMa, status, chargeCounterDeltaUah)
    }

    private fun resolveScaleForNow(absVal: Long, status: ChargeStatus): UnitScale {
        val isActive = status == ChargeStatus.CHARGING || status == ChargeStatus.DISCHARGING
        if (absVal >= 20_000L || (detectedScale == UnitScale.UNKNOWN && absVal >= 15_000L)) {
            detectedScale = UnitScale.MICRO_AMPS
            lowStreakWhileMicroNow = 0
        } else if (detectedScale == UnitScale.UNKNOWN && isActive && absVal in 150L..14_999L) {
            // 150..14,999 uA (0.15..14.99 mA) is physically unrealistic during active charge/discharge
            detectedScale = UnitScale.MILLI_AMPS
            lowStreakWhileMicroNow = 0
        } else if (detectedScale == UnitScale.MICRO_AMPS && isActive && absVal in 150L..12_000L) {
            // Self-heal if a single glitch/spike locked MICRO_AMPS on an mA-reporting kernel
            lowStreakWhileMicroNow++
            if (lowStreakWhileMicroNow >= 3) {
                detectedScale = UnitScale.MILLI_AMPS
                lowStreakWhileMicroNow = 0
            }
        } else {
            lowStreakWhileMicroNow = 0
        }
        return detectedScale
    }

    private fun resolveScaleForAvg(absVal: Long, status: ChargeStatus): UnitScale {
        val isActive = status == ChargeStatus.CHARGING || status == ChargeStatus.DISCHARGING
        if (absVal >= 20_000L || (avgDetectedScale == UnitScale.UNKNOWN && absVal >= 15_000L)) {
            avgDetectedScale = UnitScale.MICRO_AMPS
            lowStreakWhileMicroAvg = 0
        } else if (avgDetectedScale == UnitScale.UNKNOWN && isActive && absVal in 150L..14_999L) {
            avgDetectedScale = UnitScale.MILLI_AMPS
            lowStreakWhileMicroAvg = 0
        } else if (avgDetectedScale == UnitScale.MICRO_AMPS && isActive && absVal in 150L..12_000L) {
            lowStreakWhileMicroAvg++
            if (lowStreakWhileMicroAvg >= 3) {
                avgDetectedScale = UnitScale.MILLI_AMPS
                lowStreakWhileMicroAvg = 0
            }
        } else {
            lowStreakWhileMicroAvg = 0
        }
        // Mirror to detectedScale when CURRENT_NOW has never established a scale yet
        if (detectedScale == UnitScale.UNKNOWN && avgDetectedScale != UnitScale.UNKNOWN) {
            detectedScale = avgDetectedScale
        }
        return avgDetectedScale
    }

    private fun normalizeSign(
        valueMa: Double,
        status: ChargeStatus,
        chargeCounterDeltaUah: Long?,
    ): Double {
        if (valueMa == 0.0) return 0.0
        val mag = abs(valueMa)
        return when (status) {
            ChargeStatus.DISCHARGING -> {
                if (mag >= 20.0) {
                    kernelSignInverted = valueMa > 0.0
                    signLearnedFromDischarge = true
                }
                -mag
            }
            ChargeStatus.CHARGING -> {
                // If hardware polarity was already proven during DISCHARGING, trust the physical sign
                // directly so weak-charger net drain stays accurately negative (e.g. -350 mA on Samsung).
                if (signLearnedFromDischarge) {
                    val signed = if (kernelSignInverted == true) -valueMa else valueMa
                    signed
                } else if (valueMa < 0.0 && chargeCounterDeltaUah != null && chargeCounterDeltaUah < -500L) {
                    -mag
                } else {
                    if (mag >= 20.0 && (chargeCounterDeltaUah == null || chargeCounterDeltaUah >= 0L)) {
                        kernelSignInverted = valueMa < 0.0
                    }
                    mag
                }
            }
            ChargeStatus.FULL, ChargeStatus.NOT_CHARGING, ChargeStatus.UNKNOWN -> {
                if (kernelSignInverted == true) -valueMa else valueMa
            }
        }
    }

    fun reset() {
        detectedScale = UnitScale.UNKNOWN
        avgDetectedScale = UnitScale.UNKNOWN
        kernelSignInverted = null
        signLearnedFromDischarge = false
        lowStreakWhileMicroNow = 0
        lowStreakWhileMicroAvg = 0
    }

    private fun isValidRaw(value: Int): Boolean =
        value != Int.MIN_VALUE && value != Int.MAX_VALUE
}
