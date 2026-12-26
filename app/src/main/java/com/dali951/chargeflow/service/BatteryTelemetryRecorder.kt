package com.dali951.chargeflow.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.dali951.chargeflow.ChargeFlowApp
import com.dali951.chargeflow.data.battery.BatteryHealthEstimator
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.ChargeStatus
import com.dali951.chargeflow.data.battery.DesignCapacityResolver
import com.dali951.chargeflow.data.battery.PluggedType
import com.dali951.chargeflow.data.db.AppDrainDailyEntity
import com.dali951.chargeflow.data.db.BatterySampleEntity
import com.dali951.chargeflow.data.db.BatterySessionEntity
import com.dali951.chargeflow.data.db.ChargingProfilePointEntity
import com.dali951.chargeflow.data.db.HealthMeasurementEntity
import com.dali951.chargeflow.data.db.PowerLevelBucketEntity
import com.dali951.chargeflow.widget.WidgetUpdater
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlin.math.abs

/**
 * Shared thread-safe telemetry recorder used both by foreground UI screens (zero-notification
 * mode) and by [BatteryMonitorService] (optional 24/7 background mode), so live charts,
 * charging/discharging sessions, battery health, alerts, and widgets always record real data
 * without requiring a permanent stuck notification.
 */
class BatteryTelemetryRecorder(private val app: ChargeFlowApp) {

    private val mutex = Mutex()
    private val alarmHysteresis = AlarmHysteresis()

    private var lastSampleDbTimeMs = 0L
    private var lastWidgetUpdateMs = 0L
    private var lastPruneTimeMs = 0L
    private var lastTickTimeMs = 0L
    private var lastLevel = -1
    private var lastWasPlugged: Boolean? = null
    private var cachedForegroundPkg: String? = null
    private var lastForegroundQueryMs = 0L

    data class SampleOutcome(
        val snapshot: BatterySnapshot,
        val pluggedTransition: Boolean?, // true = connected, false = disconnected, null = unchanged
    )

    suspend fun sampleAndRecord(
        stickyIntent: Intent? = null,
        forceWidget: Boolean = false,
        evaluateAlerts: Boolean = true,
    ): SampleOutcome = mutex.withLock {
        val prefs = app.prefsRepo.preferences.value
        val now = System.currentTimeMillis()
        val snap = app.readCurrentSnapshot(stickyIntent)
        val dtMs = if (lastTickTimeMs > 0L) (now - lastTickTimeMs).coerceIn(0L, 60_000L) else 0L
        lastTickTimeMs = now

        val dao = app.database.dao()
        val pm = app.getSystemService(Context.POWER_SERVICE) as PowerManager
        val isInteractive = pm.isInteractive

        // Track foreground package occasionally while discharging with screen on (if Usage Access granted)
        val fgPkg = if (!snap.isPlugged && isInteractive) resolveForegroundPackage(now) else null

        // Persist raw time-series sample every 4s while screen on, or on level change, or every 30s when idle
        val levelChanged = lastLevel != snap.level
        val sampleInterval = if (isInteractive) 4_000L else 30_000L
        if (now - lastSampleDbTimeMs >= sampleInterval || levelChanged) {
            lastSampleDbTimeMs = now
            dao.insertSample(
                BatterySampleEntity(
                    timestampMs = now,
                    level = snap.level,
                    levelPrecise = snap.levelPrecise,
                    rawVoltageMv = snap.rawVoltageMv,
                    currentMa = snap.currentMa,
                    tempTenthsC = (snap.tempC * 10.0).toInt(),
                    isCharging = snap.isCharging,
                    pluggedType = snap.plugged.dbKey,
                    foregroundPkg = fgPkg,
                ),
            )
        }

        // Accumulate active CHARGE / DISCHARGE session
        updateSession(snap, dtMs, prefs.dualCellOverride)

        // Accumulate per-app drain correlation when discharging & screen on
        if (!snap.isPlugged && isInteractive && fgPkg != null && dtMs in 500L..30_000L && abs(snap.currentMa) >= 20.0) {
            val epochDay = LocalDate.now().toEpochDay()
            val drainMah = (abs(snap.currentMa) * dtMs) / 3_600_000.0
            val levelDrop = if (lastLevel > snap.level && lastLevel in 1..100) (lastLevel - snap.level).toDouble() else 0.0
            val existing = dao.getAppDrain(epochDay, fgPkg)
            dao.upsertAppDrain(
                AppDrainDailyEntity(
                    dateEpochDay = epochDay,
                    packageName = fgPkg,
                    measuredDrainMah = (existing?.measuredDrainMah ?: 0.0) + drainMah,
                    drainSampleMs = (existing?.drainSampleMs ?: 0L) + dtMs,
                    drainPercentDrop = (existing?.drainPercentDrop ?: 0.0) + levelDrop,
                ),
            )
        }
        lastLevel = snap.level

        val prevPlugged = lastWasPlugged
        lastWasPlugged = snap.isPlugged
        val transition = if (prevPlugged != null && prevPlugged != snap.isPlugged) snap.isPlugged else null

        if (evaluateAlerts) {
            val firedEvents = alarmHysteresis.evaluate(
                level = snap.level,
                isPluggedChargingOrFull = snap.isPlugged && (snap.isCharging || snap.isFull),
                tempC = snap.tempC,
                config = AlertConfig(
                    chargeLimitEnabled = prefs.chargeLimitEnabled,
                    chargeLimitPercent = prefs.chargeLimitPercent,
                    lowBatteryEnabled = prefs.lowBatteryEnabled,
                    lowBatteryPercent = prefs.lowBatteryPercent,
                    tempLimitEnabled = prefs.tempLimitEnabled,
                    tempLimitCelsius = prefs.tempLimitCelsius,
                ),
            )
            for (ev in firedEvents) {
                NotificationHelper.showAlertNotification(app, ev, snap, prefs)
                if (prefs.alarmSoundEnabled) {
                    AlarmPlayer.start(app, prefs.alarmToneUri, preview = false)
                }
            }
        }

        // Update active home-screen widgets (throttled to every 15s while screen on)
        if (forceWidget || (isInteractive && now - lastWidgetUpdateMs >= 15_000L) || levelChanged) {
            lastWidgetUpdateMs = now
            WidgetUpdater.updateAllActiveWidgets(app)
        }

        // Prune old time-series samples once per hour (keep 24h)
        if (now - lastPruneTimeMs >= 3_600_000L) {
            lastPruneTimeMs = now
            dao.pruneSamplesBefore(now - 86_400_000L)
            dao.pruneAppDrainBefore(LocalDate.now().minusDays(14).toEpochDay())
        }

        SampleOutcome(snapshot = snap, pluggedTransition = transition)
    }

    private suspend fun updateSession(
        snap: BatterySnapshot,
        dtMs: Long,
        dualCellOverride: Boolean?,
    ) {
        val dao = app.database.dao()
        val desiredType = if (snap.isPlugged) "CHARGE" else "DISCHARGE"
        val rawWattageAbs = abs((snap.rawVoltageMv.toDouble() * snap.currentMa) / 1_000_000.0)
        val currentAbs = abs(snap.currentMa)
        val isDualCell = dualCellOverride ?: app.capacityResolver.isLikelyDualCell(
            DesignCapacityResolver.currentModel(),
            snap.rawVoltageMv,
        )

        val active = dao.getActiveSession()
        if (active == null) {
            dao.insertSession(
                BatterySessionEntity(
                    type = desiredType,
                    startTimeMs = snap.timestampMs,
                    startLevel = snap.level,
                    endLevel = snap.level,
                    pluggedType = snap.plugged.dbKey,
                    sumRawWattageW = rawWattageAbs,
                    sumAbsCurrentMa = currentAbs,
                    sumTempC = snap.tempC,
                    sampleCount = 1,
                    peakRawWattageW = rawWattageAbs,
                    maxTempC = snap.tempC,
                    minTempC = snap.tempC,
                    peakRawVoltageMv = snap.rawVoltageMv,
                    startChargeCounterUah = snap.chargeCounterUah,
                    endChargeCounterUah = snap.chargeCounterUah,
                    isComplete = false,
                ),
            )
            return
        }

        if (active.type != desiredType) {
            val durationMs = (snap.timestampMs - active.startTimeMs).coerceAtLeast(0L)
            var healthEstMah: Int? = null
            if (active.isCharge) {
                val deltaLvl = active.endLevel - active.startLevel
                val deltaUah = if (active.endChargeCounterUah > active.startChargeCounterUah && active.startChargeCounterUah > 0L) {
                    active.endChargeCounterUah - active.startChargeCounterUah
                } else 0L
                val designMah = app.designCapacity.value.mahOrNull
                val est = BatteryHealthEstimator.evaluateSession(
                    deltaLevel = deltaLvl,
                    deltaChargeUah = deltaUah,
                    integratedMah = active.integratedMah,
                    designMah = designMah,
                    dualCellEnabled = isDualCell,
                )
                if (est != null) {
                    healthEstMah = est.estimatedFullMah
                    dao.insertHealthMeasurement(
                        HealthMeasurementEntity(
                            timestampMs = snap.timestampMs,
                            sessionId = active.id,
                            deltaPercent = est.deltaLevel,
                            deltaChargeMah = est.deltaChargeMah,
                            estimatedFullMah = est.estimatedFullMah,
                            designMahAtTime = designMah,
                            healthPercentAtTime = est.healthPercent,
                        ),
                    )
                }
            }

            if (durationMs >= 15_000L || abs(active.endLevel - active.startLevel) >= 1) {
                dao.updateSession(
                    active.copy(
                        endTimeMs = snap.timestampMs,
                        estimatedCapacityMah = healthEstMah,
                        isComplete = true,
                    ),
                )
            } else {
                dao.deleteSession(active.id)
            }

            dao.insertSession(
                BatterySessionEntity(
                    type = desiredType,
                    startTimeMs = snap.timestampMs,
                    startLevel = snap.level,
                    endLevel = snap.level,
                    pluggedType = snap.plugged.dbKey,
                    sumRawWattageW = rawWattageAbs,
                    sumAbsCurrentMa = currentAbs,
                    sumTempC = snap.tempC,
                    sampleCount = 1,
                    peakRawWattageW = rawWattageAbs,
                    maxTempC = snap.tempC,
                    minTempC = snap.tempC,
                    peakRawVoltageMv = snap.rawVoltageMv,
                    startChargeCounterUah = snap.chargeCounterUah,
                    endChargeCounterUah = snap.chargeCounterUah,
                    isComplete = false,
                ),
            )
            return
        }

        val addedMah = if (dtMs in 500L..60_000L) (currentAbs * dtMs) / 3_600_000.0 else 0.0
        val updated = active.copy(
            endLevel = snap.level,
            pluggedType = if (snap.plugged != PluggedType.NONE) snap.plugged.dbKey else active.pluggedType,
            sumRawWattageW = active.sumRawWattageW + rawWattageAbs,
            sumAbsCurrentMa = active.sumAbsCurrentMa + currentAbs,
            sumTempC = active.sumTempC + snap.tempC,
            sampleCount = active.sampleCount + 1,
            peakRawWattageW = maxOf(active.peakRawWattageW, rawWattageAbs),
            maxTempC = maxOf(active.maxTempC, snap.tempC),
            minTempC = minOf(active.minTempC, snap.tempC),
            peakRawVoltageMv = maxOf(active.peakRawVoltageMv, snap.rawVoltageMv),
            startChargeCounterUah = if (active.startChargeCounterUah == 0L) snap.chargeCounterUah else active.startChargeCounterUah,
            endChargeCounterUah = if (snap.chargeCounterUah > 0L) snap.chargeCounterUah else active.endChargeCounterUah,
            integratedMah = active.integratedMah + addedMah,
        )
        dao.updateSession(updated)

        if (snap.status == ChargeStatus.CHARGING && rawWattageAbs > 0.1 && snap.plugged in listOf(
                PluggedType.AC,
                PluggedType.WIRELESS,
                PluggedType.USB,
            )
        ) {
            val bucketIdx = (snap.level / 10).coerceIn(0, 9)
            val existingBucket = dao.getBucket(snap.plugged.dbKey, bucketIdx)
            dao.upsertBucket(
                PowerLevelBucketEntity(
                    pluggedType = snap.plugged.dbKey,
                    bucketIndex = bucketIdx,
                    sumRawWattageW = (existingBucket?.sumRawWattageW ?: 0.0) + rawWattageAbs,
                    sampleCount = (existingBucket?.sampleCount ?: 0) + 1,
                    peakRawWattageW = maxOf(existingBucket?.peakRawWattageW ?: 0.0, rawWattageAbs),
                    peakRawVoltageMv = maxOf(existingBucket?.peakRawVoltageMv ?: 0, snap.rawVoltageMv),
                ),
            )

            val lvl = snap.level.coerceIn(0, 100)
            val existingPt = dao.getProfilePoint(active.id, lvl)
            dao.upsertProfilePoint(
                ChargingProfilePointEntity(
                    sessionId = active.id,
                    levelPercent = lvl,
                    sumRawWattageW = (existingPt?.sumRawWattageW ?: 0.0) + rawWattageAbs,
                    sumTempC = (existingPt?.sumTempC ?: 0.0) + snap.tempC,
                    sumRawVoltageMv = (existingPt?.sumRawVoltageMv ?: 0L) + snap.rawVoltageMv.toLong(),
                    sumCurrentMa = (existingPt?.sumCurrentMa ?: 0.0) + currentAbs,
                    sampleCount = (existingPt?.sampleCount ?: 0) + 1,
                ),
            )
        }
    }

    private fun resolveForegroundPackage(nowMs: Long): String? {
        if (nowMs - lastForegroundQueryMs < 10_000L) return cachedForegroundPkg
        lastForegroundQueryMs = nowMs
        if (!app.usageRepo.hasUsagePermission()) {
            cachedForegroundPkg = null
            return null
        }
        return runCatching {
            val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val events = usm.queryEvents(nowMs - 60_000L, nowMs)
            val ev = UsageEvents.Event()
            var latestPkg = cachedForegroundPkg
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    latestPkg = ev.packageName
                }
            }
            cachedForegroundPkg = latestPkg
            latestPkg
        }.getOrNull()
    }
}
