package com.dali951.chargeflow.service

import android.app.KeyguardManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.dali951.chargeflow.ChargeFlowApp
import com.dali951.chargeflow.data.battery.BatteryFormatters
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
import com.dali951.chargeflow.ui.aod.ChargingActivity
import com.dali951.chargeflow.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlin.math.abs

class BatteryMonitorService : LifecycleService() {

    private val app by lazy { application as ChargeFlowApp }
    private val alarmHysteresis = AlarmHysteresis()
    private val statePrefs by lazy { getSharedPreferences("aod_state_machine", Context.MODE_PRIVATE) }
    private val sampleMutex = Mutex()
    private val aodLock = Any()
    private lateinit var aodStateMachine: AodStateMachine

    private var pollJob: Job? = null
    private var lastSampleDbTimeMs = 0L
    private var lastWidgetUpdateMs = 0L
    private var lastPruneTimeMs = 0L
    private var lastTickTimeMs = 0L
    private var lastLevel = -1
    private var lastWasPlugged: Boolean? = null
    private var cachedForegroundPkg: String? = null
    private var lastForegroundQueryMs = 0L

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    lifecycleScope.launch(Dispatchers.IO) { sampleOnce(intent) }
                }
                Intent.ACTION_POWER_CONNECTED -> handlePowerConnected()
                Intent.ACTION_POWER_DISCONNECTED -> handlePowerDisconnected()
                Intent.ACTION_SCREEN_ON -> startPollingLoop()
                Intent.ACTION_SCREEN_OFF -> handleScreenOff()
                Intent.ACTION_USER_PRESENT -> synchronized(aodLock) {
                    aodStateMachine.onUserPresent()
                    persistAodState()
                }
                ACTION_AOD_USER_DISMISSED -> synchronized(aodLock) {
                    aodStateMachine.onUserDismissed()
                    persistAodState()
                }
                ACTION_AOD_AUTO_HIDDEN -> synchronized(aodLock) {
                    aodStateMachine.onAutoHidden()
                    persistAodState()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        aodStateMachine = AodStateMachine(loadAodState())
        NotificationHelper.ensureChannels(this)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(ACTION_AOD_USER_DISMISSED)
            addAction(ACTION_AOD_AUTO_HIDDEN)
        }
        ContextCompat.registerReceiver(this, systemReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        val initialSnap = app.readCurrentSnapshot()
        val notif = NotificationHelper.buildMonitoringNotification(
            this,
            initialSnap,
            app.prefsRepo.preferences.value,
            null,
        )
        if (Build.VERSION.SDK_INT >= 34) {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIF_ID_MONITORING,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NotificationHelper.NOTIF_ID_MONITORING, notif)
        }

        app.setServiceRunning(true)
        startPollingLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_POWER_CONNECTED_EVENT -> handlePowerConnected()
            ACTION_POWER_DISCONNECTED_EVENT -> handlePowerDisconnected()
            ACTION_STOP_SERVICE -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_NOW -> {
                lifecycleScope.launch(Dispatchers.IO) { sampleOnce(null, forceWidget = true) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pollJob?.cancel()
        runCatching { unregisterReceiver(systemReceiver) }
        app.setServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? = super.onBind(intent)

    private fun startPollingLoop() {
        pollJob?.cancel()
        pollJob = lifecycleScope.launch(Dispatchers.IO) {
            while (isActive) {
                sampleOnce(null)
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                val intervalMs = if (pm.isInteractive) 1_000L else 10_000L
                delay(intervalMs)
            }
        }
    }

    private suspend fun sampleOnce(stickyIntent: Intent?, forceWidget: Boolean = false) = sampleMutex.withLock {
        val prefs = app.prefsRepo.preferences.value
        val now = System.currentTimeMillis()
        val snap = app.readCurrentSnapshot(stickyIntent)
        val dtMs = if (lastTickTimeMs > 0L) (now - lastTickTimeMs).coerceIn(0L, 60_000L) else 0L
        lastTickTimeMs = now

        val dao = app.database.dao()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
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

        // Detect power edge transitions even if implicit broadcast was delayed
        val prevPlugged = lastWasPlugged
        lastWasPlugged = snap.isPlugged
        if (prevPlugged != null && prevPlugged != snap.isPlugged) {
            if (snap.isPlugged) handlePowerConnected() else handlePowerDisconnected()
        }

        // Schedule tick check (actively dismiss open non-preview AOD entering Hide From)
        val inQuiet = ScheduleWindow.isHiddenAt(
            ScheduleWindow.currentMinuteOfDay(),
            prefs.hideFromMinute,
            prefs.hideUntilMinute,
            prefs.hideOnSchedule,
        )
        val schedAction = synchronized(aodLock) {
            aodStateMachine.onScheduleTick(inQuiet, ChargingActivity.isForeground, ChargingActivity.isCurrentPreview)
        }
        if (schedAction == AodAction.DISMISS) {
            sendBroadcast(Intent(ChargingActivity.ACTION_DISMISS_AOD).setPackage(packageName))
        }

        // Battery limit / low battery / high temperature alarm evaluation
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
            NotificationHelper.showAlertNotification(this, ev, snap, prefs)
            if (prefs.alarmSoundEnabled) {
                AlarmPlayer.start(this, prefs.alarmToneUri, preview = false)
            }
        }

        // Update persistent monitoring notification
        val capMah = app.effectiveCapacityMah.value
        val etaMs = BatteryFormatters.estimateRemainingMs(snap, capMah)
        val notif = NotificationHelper.buildMonitoringNotification(this, snap, prefs, etaMs)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        nm.notify(NotificationHelper.NOTIF_ID_MONITORING, notif)

        // Update active home-screen widgets (throttled to every 15s while screen on)
        if (forceWidget || (isInteractive && now - lastWidgetUpdateMs >= 15_000L) || levelChanged) {
            lastWidgetUpdateMs = now
            WidgetUpdater.updateAllActiveWidgets(this)
        }

        // Prune old time-series samples once per hour (keep 24h)
        if (now - lastPruneTimeMs >= 3_600_000L) {
            lastPruneTimeMs = now
            dao.pruneSamplesBefore(now - 86_400_000L)
            dao.pruneAppDrainBefore(LocalDate.now().minusDays(14).toEpochDay())
        }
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
            // Finalize previous session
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
                // Ignore <15s cable bounce with 0% change
                dao.deleteSession(active.id)
            }

            // Start new session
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

        // Accumulate into existing active session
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

        // Update Power by Level buckets & Charging Profile curve when actively charging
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
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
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

    private fun handlePowerConnected() {
        val prefs = app.prefsRepo.preferences.value
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val lockedOrOff = km.isKeyguardLocked || !pm.isInteractive
        val inQuiet = ScheduleWindow.isHiddenAt(
            ScheduleWindow.currentMinuteOfDay(),
            prefs.hideFromMinute,
            prefs.hideUntilMinute,
            prefs.hideOnSchedule,
        )
        val action = synchronized(aodLock) {
            aodStateMachine.onPowerConnected(prefs.aodActivation, lockedOrOff, inQuiet).also { persistAodState() }
        }
        if (action == AodAction.LAUNCH) {
            launchAodIfAllowed()
        }
    }

    private fun handlePowerDisconnected() {
        AlarmPlayer.stop()
        NotificationHelper.cancelAlert(this, NotificationHelper.NOTIF_ID_ALERT_CHARGE)
        synchronized(aodLock) {
            aodStateMachine.onPowerDisconnected()
            persistAodState()
        }
        sendBroadcast(Intent(ChargingActivity.ACTION_DISMISS_AOD).setPackage(packageName))
    }

    private fun handleScreenOff() {
        val prefs = app.prefsRepo.preferences.value
        val snap = app.liveSnapshot.value
        val inQuiet = ScheduleWindow.isHiddenAt(
            ScheduleWindow.currentMinuteOfDay(),
            prefs.hideFromMinute,
            prefs.hideUntilMinute,
            prefs.hideOnSchedule,
        )
        val action = synchronized(aodLock) {
            aodStateMachine.onScreenOff(
                isPlugged = snap.isPlugged,
                mode = prefs.aodActivation,
                aodInForeground = ChargingActivity.isActiveOrJustPausedForScreenOff(),
                inQuietSchedule = inQuiet,
            ).also { persistAodState() }
        }
        when (action) {
            AodAction.LAUNCH -> launchAodIfAllowed()
            AodAction.DISMISS -> sendBroadcast(Intent(ChargingActivity.ACTION_DISMISS_AOD).setPackage(packageName))
            AodAction.NONE -> Unit
        }
    }

    private fun launchAodIfAllowed() {
        if (ChargingActivity.isForeground) return
        if (Build.VERSION.SDK_INT >= 29 && !Settings.canDrawOverlays(this)) {
            return
        }
        runCatching {
            val intent = Intent(this, ChargingActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION,
                )
                putExtra(ChargingActivity.EXTRA_PREVIEW_MODE, false)
            }
            startActivity(intent)
        }
    }

    private fun loadAodState(): AodSuppressionState = AodSuppressionState(
        userPressedPowerOnAod = statePrefs.getBoolean("power_btn", false),
        userDismissedUnlocked = statePrefs.getBoolean("dismissed", false),
        autoHiddenForWake = statePrefs.getBoolean("auto_hidden", false),
    )

    private fun persistAodState() {
        val s = aodStateMachine.state
        statePrefs.edit()
            .putBoolean("power_btn", s.userPressedPowerOnAod)
            .putBoolean("dismissed", s.userDismissedUnlocked)
            .putBoolean("auto_hidden", s.autoHiddenForWake)
            .apply()
    }

    companion object {
        const val ACTION_POWER_CONNECTED_EVENT = "com.dali951.chargeflow.POWER_CONNECTED"
        const val ACTION_POWER_DISCONNECTED_EVENT = "com.dali951.chargeflow.POWER_DISCONNECTED"
        const val ACTION_STOP_SERVICE = "com.dali951.chargeflow.STOP_MONITOR"
        const val ACTION_REFRESH_NOW = "com.dali951.chargeflow.REFRESH_NOW"
        const val ACTION_AOD_USER_DISMISSED = "com.dali951.chargeflow.AOD_USER_DISMISSED"
        const val ACTION_AOD_AUTO_HIDDEN = "com.dali951.chargeflow.AOD_AUTO_HIDDEN"

        fun start(context: Context, action: String? = null) {
            val i = Intent(context, BatteryMonitorService::class.java).apply {
                if (action != null) this.action = action
            }
            runCatching { ContextCompat.startForegroundService(context, i) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BatteryMonitorService::class.java))
        }
    }
}
