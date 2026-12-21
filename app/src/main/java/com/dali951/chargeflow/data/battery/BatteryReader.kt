package com.dali951.chargeflow.data.battery

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlin.math.roundToInt

class BatteryReader(private val context: Context) {

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val currentNormalizer = OemCurrentNormalizer()
    private val decimalInterpolator = DecimalPercentInterpolator()
    private val sysfsProbe = SysfsBatteryProbe()
    private var lastChargeCounterUah: Long? = null

    @Synchronized
    fun read(
        dualCellEnabled: Boolean,
        knownCapacityMah: Int?,
        overrideIntent: Intent? = null,
    ): BatterySnapshot = read(
        dualCellResolver = { dualCellEnabled },
        knownCapacityMah = knownCapacityMah,
        overrideIntent = overrideIntent,
    )

    @Synchronized
    fun read(
        dualCellResolver: (rawVoltageMv: Int) -> Boolean,
        knownCapacityMah: Int?,
        overrideIntent: Intent? = null,
    ): BatterySnapshot {
        val intent = overrideIntent
            ?: context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val level = if (rawLevel >= 0 && scale > 0) {
            ((rawLevel * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
        }

        val rawVoltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        // Some legacy devices report voltage in microvolts (> 100_000) or volts (< 20)
        val intentVoltageMv = when {
            rawVoltage > 100_000 -> rawVoltage / 1000
            rawVoltage in 1..20 -> rawVoltage * 1000
            else -> rawVoltage
        }
        val rawVoltageMv = sysfsProbe.readVoltageMv() ?: intentVoltageMv
        val dualCellEnabled = dualCellResolver(rawVoltageMv)
        val voltageResolved = DualCellVoltage.resolve(rawVoltageMv, dualCellEnabled)

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = sysfsProbe.readTempC() ?: (tempTenths / 10.0)

        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val status = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> ChargeStatus.CHARGING
            BatteryManager.BATTERY_STATUS_DISCHARGING -> ChargeStatus.DISCHARGING
            BatteryManager.BATTERY_STATUS_FULL -> ChargeStatus.FULL
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> ChargeStatus.NOT_CHARGING
            else -> ChargeStatus.UNKNOWN
        }

        val pluggedInt = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugged = when {
            (pluggedInt and BatteryManager.BATTERY_PLUGGED_AC) != 0 -> PluggedType.AC
            (pluggedInt and BatteryManager.BATTERY_PLUGGED_USB) != 0 -> PluggedType.USB
            (pluggedInt and BatteryManager.BATTERY_PLUGGED_WIRELESS) != 0 -> PluggedType.WIRELESS
            Build.VERSION.SDK_INT >= 33 && (pluggedInt and BatteryManager.BATTERY_PLUGGED_DOCK) != 0 -> PluggedType.DOCK
            else -> PluggedType.NONE
        }

        val healthCode = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() }
            ?: "Li-ion"

        val chargeCounterLong = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeCounterInt = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val chargeCounterUah = when {
            chargeCounterLong in 1L..Long.MAX_VALUE - 1 -> chargeCounterLong
            chargeCounterInt in 1..Int.MAX_VALUE - 1 -> chargeCounterInt.toLong()
            else -> sysfsProbe.readChargeCounterUah() ?: 0L
        }
        val chargeDelta = if (chargeCounterUah > 0L && lastChargeCounterUah != null && lastChargeCounterUah!! > 0L) {
            chargeCounterUah - lastChargeCounterUah!!
        } else null
        if (chargeCounterUah > 0L) lastChargeCounterUah = chargeCounterUah

        val bmCurrentNow = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawCurrentNow = if (bmCurrentNow != Int.MIN_VALUE && bmCurrentNow != Int.MAX_VALUE && bmCurrentNow != 0) {
            bmCurrentNow
        } else {
            sysfsProbe.readCurrentNowRaw() ?: bmCurrentNow
        }
        val rawCurrentAvg = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val currentMa = currentNormalizer.normalize(
            rawCurrentNow = rawCurrentNow,
            rawCurrentAvg = rawCurrentAvg,
            status = status,
            chargeCounterDeltaUah = chargeDelta,
        )

        val wattageW = (voltageResolved.displayVoltageMv.toDouble() * currentMa) / 1_000_000.0

        val effectiveCapacityForInterp = knownCapacityMah ?: sysfsProbe.readChargeFullMah()
        val preciseLevel = decimalInterpolator.compute(
            level = level,
            chargeCounterUah = chargeCounterUah,
            capacityMah = effectiveCapacityForInterp,
            status = status,
            currentMa = currentMa,
            nowMs = System.nanoTime() / 1_000_000L,
        )

        val cycleCount = if (Build.VERSION.SDK_INT >= 34) {
            intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else null

        val chargeTimeRemainingMs = if (Build.VERSION.SDK_INT >= 28 && status == ChargeStatus.CHARGING) {
            runCatching { batteryManager.computeChargeTimeRemaining() }
                .getOrNull()
                ?.takeIf { it > 0L }
        } else null

        return BatterySnapshot(
            timestampMs = System.currentTimeMillis(),
            level = level,
            levelPrecise = preciseLevel,
            rawVoltageMv = rawVoltageMv,
            displayVoltageMv = voltageResolved.displayVoltageMv,
            currentMa = currentMa,
            wattageW = wattageW,
            tempC = tempC,
            status = status,
            plugged = plugged,
            systemHealthCode = healthCode,
            technology = technology,
            chargeCounterUah = chargeCounterUah,
            hardwareCycleCount = cycleCount,
            systemChargeTimeRemainingMs = chargeTimeRemainingMs,
            isDualCellActive = voltageResolved.multiplied || rawVoltageMv > 6000,
        )
    }
}
