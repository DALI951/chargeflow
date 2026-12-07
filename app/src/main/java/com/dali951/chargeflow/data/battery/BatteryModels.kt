package com.dali951.chargeflow.data.battery

enum class PluggedType(val dbKey: String) {
    NONE("NONE"),
    AC("AC"),
    USB("USB"),
    WIRELESS("WIRELESS"),
    DOCK("DOCK");

    companion object {
        fun fromKey(key: String): PluggedType = entries.firstOrNull { it.dbKey == key } ?: NONE
    }
}

enum class ChargeStatus(val dbKey: String) {
    CHARGING("CHARGING"),
    DISCHARGING("DISCHARGING"),
    FULL("FULL"),
    NOT_CHARGING("NOT_CHARGING"),
    UNKNOWN("UNKNOWN");

    val isPluggedActive: Boolean get() = this == CHARGING || this == FULL
}

data class BatterySnapshot(
    val timestampMs: Long = System.currentTimeMillis(),
    val level: Int = 0,
    val levelPrecise: Double = 0.0,
    val rawVoltageMv: Int = 0,
    val displayVoltageMv: Int = 0,
    val currentMa: Double = 0.0,
    val wattageW: Double = 0.0,
    val tempC: Double = 0.0,
    val status: ChargeStatus = ChargeStatus.UNKNOWN,
    val plugged: PluggedType = PluggedType.NONE,
    val systemHealthCode: Int = 2, // BatteryManager.BATTERY_HEALTH_GOOD
    val technology: String = "Li-ion",
    val chargeCounterUah: Long = 0L,
    val hardwareCycleCount: Int? = null,
    val systemChargeTimeRemainingMs: Long? = null,
    val isDualCellActive: Boolean = false,
) {
    val isCharging: Boolean get() = status == ChargeStatus.CHARGING
    val isFull: Boolean get() = status == ChargeStatus.FULL
    val isPlugged: Boolean get() = plugged != PluggedType.NONE
    val milliwatts: Int get() = (wattageW * 1000.0).toInt()
}

sealed class DesignCapacityResult {
    enum class Source { MANUAL, POWER_PROFILE, DEVICE_TABLE }

    data class Known(val mah: Int, val source: Source) : DesignCapacityResult()
    data object NeedsManualEntry : DesignCapacityResult()

    val mahOrNull: Int? get() = (this as? Known)?.mah
}

data class DualCellVoltage(
    val displayVoltageMv: Int,
    val multiplied: Boolean,
) {
    companion object {
        fun resolve(rawVoltageMv: Int, dualCellEnabled: Boolean): DualCellVoltage {
            if (rawVoltageMv <= 0) return DualCellVoltage(0, false)
            if (dualCellEnabled && rawVoltageMv in 2800..4900) {
                return DualCellVoltage(rawVoltageMv * 2, true)
            }
            return DualCellVoltage(rawVoltageMv, false)
        }
    }
}

data class SessionHealthEstimate(
    val deltaLevel: Int,
    val deltaChargeMah: Double,
    val estimatedFullMah: Int,
    val healthPercent: Int?,
    val normalized2s: Boolean,
)

data class WeightedHealthSample(
    val estimatedFullMah: Int,
    val deltaLevel: Int,
    val timestampMs: Long,
)
