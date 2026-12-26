package com.dali951.chargeflow.service

import android.app.KeyguardManager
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
import com.dali951.chargeflow.ui.aod.ChargingActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class BatteryMonitorService : LifecycleService() {

    private val app by lazy { application as ChargeFlowApp }
    private val statePrefs by lazy { getSharedPreferences("aod_state_machine", Context.MODE_PRIVATE) }
    private val aodLock = Any()
    private lateinit var aodStateMachine: AodStateMachine

    private var pollJob: Job? = null
    @Volatile
    private var notificationDismissedByUser = false
    private var lastNotifUpdateMs = 0L
    private var lastNotifKey = ""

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
                ACTION_NOTIF_DISMISSED -> {
                    // User swiped away the monitoring notification — never re-post it while running
                    notificationDismissedByUser = true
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
            addAction(ACTION_NOTIF_DISMISSED)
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

        ChargingTriggerJobService.cancel(this)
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
                lastNotifKey = ""
                lifecycleScope.launch(Dispatchers.IO) { sampleOnce(null, forceWidget = true) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pollJob?.cancel()
        runCatching { unregisterReceiver(systemReceiver) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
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

    private suspend fun sampleOnce(stickyIntent: Intent?, forceWidget: Boolean = false) {
        val prefs = app.prefsRepo.preferences.value
        val outcome = app.telemetryRecorder.sampleAndRecord(
            stickyIntent = stickyIntent,
            forceWidget = forceWidget,
            evaluateAlerts = true,
        )
        val snap = outcome.snapshot

        // Handle plug-in / unplug transitions
        when (outcome.pluggedTransition) {
            true -> handlePowerConnected()
            false -> handlePowerDisconnected()
            null -> Unit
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

        // Only update notification if the user hasn't swiped it away, and throttle to avoid spam
        if (!notificationDismissedByUser) {
            val now = System.currentTimeMillis()
            val notifKey = "${snap.level}|${snap.status}|${(snap.wattageW * 10).toInt()}|${(snap.tempC * 10).toInt()}|${snap.displayVoltageMv / 10}"
            if (forceWidget || (notifKey != lastNotifKey && now - lastNotifUpdateMs >= 5_000L)) {
                lastNotifKey = notifKey
                lastNotifUpdateMs = now
                val capMah = app.effectiveCapacityMah.value
                val etaMs = BatteryFormatters.estimateRemainingMs(snap, capMah)
                val notif = NotificationHelper.buildMonitoringNotification(this, snap, prefs, etaMs)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                nm.notify(NotificationHelper.NOTIF_ID_MONITORING, notif)
            }
        }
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
        const val ACTION_NOTIF_DISMISSED = "com.dali951.chargeflow.NOTIF_DISMISSED"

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
