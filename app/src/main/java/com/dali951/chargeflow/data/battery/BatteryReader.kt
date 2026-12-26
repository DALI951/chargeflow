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
    private val sysfsCurrentNormalizer = OemCurrentNormalizer()
    private val decimalInterpolator = DecimalPercentInterpolator()
    private val sysfsProbe = SysfsBatteryProbe()
    private val calibrationPrefs by lazy {
        context.getSharedPreferences("decimal_percent_calibration", Context.MODE_PRIVATE)
    }
    private var lastChargeCounterUah: Long? = null
    private var lastPersistedMs: Long = 0L

    init {
        val savedTime = calibrationPrefs.getLong("ts", 0L)
        val savedLevel = calibrationPrefs.getInt("level", -1)
        val savedFrac = calibrationPrefs.getFloat("frac", -1f).toDouble()
        val savedChg = calibrationPrefs.getFloat("chg_mah_pct", -1f).toDouble().takeIf { it > 0.0 }
        val savedDis = calibrationPrefs.getFloat("dis_mah_pct", -1f).toDouble().takeIf { it > 0.0 }
        // Always restore learned mAh-per-percent calibration; restore sub-percent only if fresh (< 2 min)
        val isRecent = savedTime > 0L && (System.currentTimeMillis() - savedTime) in 0L..120_000L
        decimalInterpolator.restoreState(
            savedLevel = if (isRecent) savedLevel else -1,
            savedRawFraction = if (isRecent && savedFrac >= 0.0) savedFrac else 0.0,
            savedChargingMahPerPct = savedChg,
            savedDischargingMahPerPct = savedDis,
        )
    }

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
        val intentLevel = if (rawLevel >= 0 && scale > 0) {
            ((rawLevel * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            -1
        }
        val halCapacity = if (overrideIntent == null) {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        } else {
            Int.MIN_VALUE
        }
        val level = when {
            halCapacity in 1..100 -> halCapacity
            halCapacity == 0 && intentLevel == 0 -> 0
            intentLevel in 0..100 -> intentLevel
            else -> halCapacity.coerceIn(0, 100)
        }

        val rawVoltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        // Some legacy devices report voltage in microvolts (> 100_000) or volts (< 20)
        val intentVoltageMv = when {
            rawVoltage > 100_000 -> rawVoltage / 1000
            rawVoltage in 1..20 -> rawVoltage * 1000
            else -> rawVoltage
        }
        val sysfsVoltageMv = sysfsProbe.readVoltageMv()
        val rawVoltageMv = when {
            sysfsVoltageMv != null && (intentVoltageMv <= 0 || kotlin.math.abs(sysfsVoltageMv - intentVoltageMv) <= 500) ->
                sysfsVoltageMv
            else -> intentVoltageMv
        }
        val dualCellEnabled = dualCellResolver(rawVoltageMv)
        val voltageResolved = DualCellVoltage.resolve(rawVoltageMv, dualCellEnabled)

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val intentTempC = tempTenths / 10.0
        val sysfsTempC = sysfsProbe.readTempC()
        val tempC = when {
            sysfsTempC != null && (tempTenths == 0 || kotlin.math.abs(sysfsTempC - intentTempC) <= 15.0) -> sysfsTempC
            else -> intentTempC
        }

        val intentStatusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val halStatusInt = if (overrideIntent == null) {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS)
        } else {
            BatteryManager.BATTERY_STATUS_UNKNOWN
        }
        val statusInt = if (halStatusInt in listOf(
                BatteryManager.BATTERY_STATUS_CHARGING,
                BatteryManager.BATTERY_STATUS_DISCHARGING,
                BatteryManager.BATTERY_STATUS_FULL,
                BatteryManager.BATTERY_STATUS_NOT_CHARGING,
            )
        ) {
            halStatusInt
        } else {
            intentStatusInt
        }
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
        val bmCurrentAvg = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        val bmValid = (bmCurrentNow != Int.MIN_VALUE && bmCurrentNow != Int.MAX_VALUE && bmCurrentNow != 0) ||
            (bmCurrentAvg != Int.MIN_VALUE && bmCurrentAvg != Int.MAX_VALUE && bmCurrentAvg != 0)
        val currentMa = if (bmValid) {
            currentNormalizer.normalize(
                rawCurrentNow = bmCurrentNow,
                rawCurrentAvg = bmCurrentAvg,
                status = status,
                chargeCounterDeltaUah = chargeDelta,
            )
        } else {
            val sysfsRaw = sysfsProbe.readCurrentNowRaw()
            if (sysfsRaw != null && sysfsRaw != 0) {
                sysfsCurrentNormalizer.normalize(
                    rawCurrentNow = sysfsRaw,
                    rawCurrentAvg = 0,
                    status = status,
                    chargeCounterDeltaUah = chargeDelta,
                )
            } else {
                0.0
            }
        }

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

        val nowWallMs = System.currentTimeMillis()
        if (nowWallMs - lastPersistedMs >= 5_000L) {
            lastPersistedMs = nowWallMs
            calibrationPrefs.edit()
                .putLong("ts", nowWallMs)
                .putInt("level", level)
                .putFloat("frac", decimalInterpolator.currentRawFraction().toFloat())
                .apply {
                    decimalInterpolator.learnedChargingMahPerPct?.let { putFloat("chg_mah_pct", it.toFloat()) }
                    decimalInterpolator.learnedDischargingMahPerPct?.let { putFloat("dis_mah_pct", it.toFloat()) }
                }
                .apply()
        }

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
