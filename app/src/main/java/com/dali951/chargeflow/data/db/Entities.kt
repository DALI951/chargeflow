package com.dali951.chargeflow.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Raw unscaled hardware telemetry point stored by BatteryMonitorService.
 * Dual-cell scaling and unit formatting are ALWAYS applied at read/display time.
 */
@Entity(
    tableName = "battery_samples",
    indices = [Index("timestampMs")],
)
data class BatterySampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val level: Int,
    val levelPrecise: Double,
    val rawVoltageMv: Int,
    val currentMa: Double,
    val tempTenthsC: Int,
    val isCharging: Boolean,
    val pluggedType: String,
    val foregroundPkg: String? = null,
) {
    val tempC: Double get() = tempTenthsC / 10.0
    fun displayVoltageMv(dualCell: Boolean): Int =
        if (dualCell && rawVoltageMv in 2800..4900) rawVoltageMv * 2 else rawVoltageMv

    fun displayWattageW(dualCell: Boolean): Double =
        (displayVoltageMv(dualCell).toDouble() * currentMa) / 1_000_000.0
}

@Entity(
    tableName = "battery_sessions",
    indices = [Index("startTimeMs"), Index("isComplete")],
)
data class BatterySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // "CHARGE" or "DISCHARGE"
    val startTimeMs: Long,
    val endTimeMs: Long? = null,
    val startLevel: Int,
    val endLevel: Int,
    val pluggedType: String,
    val sumRawWattageW: Double = 0.0,
    val sumAbsCurrentMa: Double = 0.0,
    val sumTempC: Double = 0.0,
    val sampleCount: Int = 0,
    val peakRawWattageW: Double = 0.0,
    val maxTempC: Double = 0.0,
    val minTempC: Double = 100.0,
    val peakRawVoltageMv: Int = 0,
    val startChargeCounterUah: Long = 0L,
    val endChargeCounterUah: Long = 0L,
    val integratedMah: Double = 0.0,
    val estimatedCapacityMah: Int? = null,
    val isComplete: Boolean = false,
) {
    val isCharge: Boolean get() = type == "CHARGE"
    val deltaLevel: Int get() = endLevel - startLevel
    val avgRawWattageW: Double get() = if (sampleCount > 0) sumRawWattageW / sampleCount else 0.0
    val avgAbsCurrentMa: Double get() = if (sampleCount > 0) sumAbsCurrentMa / sampleCount else 0.0
    val avgTempC: Double get() = if (sampleCount > 0) sumTempC / sampleCount else 0.0
    fun durationMs(nowMs: Long = System.currentTimeMillis()): Long =
        ((endTimeMs ?: nowMs) - startTimeMs).coerceAtLeast(0L)

    fun displayAvgWattageW(dualCell: Boolean): Double =
        if (dualCell && peakRawVoltageMv in 2800..4900) avgRawWattageW * 2.0 else avgRawWattageW

    fun displayPeakWattageW(dualCell: Boolean): Double =
        if (dualCell && peakRawVoltageMv in 2800..4900) peakRawWattageW * 2.0 else peakRawWattageW
}

@Entity(
    tableName = "power_level_buckets",
    primaryKeys = ["pluggedType", "bucketIndex"],
)
data class PowerLevelBucketEntity(
    val pluggedType: String, // "AC", "WIRELESS", "USB"
    val bucketIndex: Int, // 0..9 => 0-10% .. 90-100%
    val sumRawWattageW: Double,
    val sampleCount: Int,
    val peakRawWattageW: Double,
    val peakRawVoltageMv: Int = 4200,
) {
    val avgRawWattageW: Double get() = if (sampleCount > 0) sumRawWattageW / sampleCount else 0.0
    fun displayAvgW(dualCell: Boolean): Double =
        if (dualCell && peakRawVoltageMv in 2800..4900) avgRawWattageW * 2.0 else avgRawWattageW

    fun displayPeakW(dualCell: Boolean): Double =
        if (dualCell && peakRawVoltageMv in 2800..4900) peakRawWattageW * 2.0 else peakRawWattageW
}

@Entity(
    tableName = "charging_profile_points",
    primaryKeys = ["sessionId", "levelPercent"],
)
data class ChargingProfilePointEntity(
    val sessionId: Long,
    val levelPercent: Int, // 0..100
    val sumRawWattageW: Double,
    val sumTempC: Double,
    val sumRawVoltageMv: Long,
    val sumCurrentMa: Double,
    val sampleCount: Int,
) {
    val avgRawWattageW: Double get() = if (sampleCount > 0) sumRawWattageW / sampleCount else 0.0
    val avgTempC: Double get() = if (sampleCount > 0) sumTempC / sampleCount else 0.0
    val avgRawVoltageMv: Int get() = if (sampleCount > 0) (sumRawVoltageMv / sampleCount).toInt() else 0
    val avgCurrentMa: Double get() = if (sampleCount > 0) sumCurrentMa / sampleCount else 0.0
}

@Entity(
    tableName = "health_measurements",
    indices = [Index("timestampMs")],
)
data class HealthMeasurementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val sessionId: Long,
    val deltaPercent: Int,
    val deltaChargeMah: Double,
    val estimatedFullMah: Int,
    val designMahAtTime: Int?,
    val healthPercentAtTime: Int?,
)

@Entity(
    tableName = "app_drain_daily",
    primaryKeys = ["dateEpochDay", "packageName"],
)
data class AppDrainDailyEntity(
    val dateEpochDay: Long,
    val packageName: String,
    val measuredDrainMah: Double,
    val drainSampleMs: Long,
    val drainPercentDrop: Double,
)
