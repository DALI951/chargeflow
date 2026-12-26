package com.dali951.chargeflow.service

import android.app.KeyguardManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.dali951.chargeflow.ChargeFlowApp
import com.dali951.chargeflow.data.prefs.AodActivationMode
import com.dali951.chargeflow.ui.aod.ChargingActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Zero-notification charging trigger powered by Android's built-in [JobScheduler]
 * (`setRequiresCharging(true)`). Wakes ChargeFlow when the user plugs in their charger
 * to auto-launch the OLED AOD screen and refresh widgets without needing a permanent
 * stuck foreground-service notification.
 */
class ChargingTriggerJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = application as? ChargeFlowApp ?: return false
        app.appScope.launch(Dispatchers.IO) {
            try {
                val prefs = app.prefsRepo.awaitPreferences()
                val outcome = app.telemetryRecorder.sampleAndRecord(forceWidget = true)
                val snap = outcome.snapshot

                if (snap.isPlugged && !ChargingActivity.isForeground) {
                    val inQuiet = ScheduleWindow.isHiddenAt(
                        ScheduleWindow.currentMinuteOfDay(),
                        prefs.hideFromMinute,
                        prefs.hideUntilMinute,
                        prefs.hideOnSchedule,
                    )
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                    val lockedOrOff = km.isKeyguardLocked || !pm.isInteractive
                    val shouldLaunch = !inQuiet && when (prefs.aodActivation) {
                        AodActivationMode.ALWAYS_WHEN_CHARGING -> true
                        AodActivationMode.LOCKED_AND_CHARGING -> lockedOrOff
                        AodActivationMode.NEVER -> false
                    }
                    val canOverlay = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this@ChargingTriggerJobService)
                    if (shouldLaunch && canOverlay) {
                        runCatching {
                            startActivity(
                                Intent(this@ChargingTriggerJobService, ChargingActivity::class.java).apply {
                                    addFlags(
                                        Intent.FLAG_ACTIVITY_NEW_TASK or
                                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                                    )
                                    putExtra(ChargingActivity.EXTRA_PREVIEW_MODE, false)
                                },
                            )
                        }
                    }
                }
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = false

    companion object {
        private const val JOB_ID_CHARGING_TRIGGER = 4201

        fun schedule(context: Context) {
            val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val existing = js.getPendingJob(JOB_ID_CHARGING_TRIGGER)
            if (existing != null) return
            val info = JobInfo.Builder(
                JOB_ID_CHARGING_TRIGGER,
                ComponentName(context, ChargingTriggerJobService::class.java),
            )
                .setRequiresCharging(true)
                .setPersisted(true)
                .build()
            runCatching { js.schedule(info) }
        }

        fun cancel(context: Context) {
            val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            runCatching { js.cancel(JOB_ID_CHARGING_TRIGGER) }
        }
    }
}
