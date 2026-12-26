package com.dali951.chargeflow.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dali951.chargeflow.ChargeFlowApp
import com.dali951.chargeflow.ui.aod.ChargingActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PowerConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? ChargeFlowApp ?: return
        val pending = goAsync()
        app.appScope.launch(Dispatchers.IO) {
            try {
                val prefs = app.prefsRepo.awaitPreferences()
                if (prefs.monitoringEnabled) {
                    when (action) {
                        Intent.ACTION_POWER_CONNECTED ->
                            BatteryMonitorService.start(context, BatteryMonitorService.ACTION_POWER_CONNECTED_EVENT)
                        Intent.ACTION_POWER_DISCONNECTED ->
                            BatteryMonitorService.start(context, BatteryMonitorService.ACTION_POWER_DISCONNECTED_EVENT)
                    }
                } else {
                    when (action) {
                        Intent.ACTION_POWER_CONNECTED -> {
                            app.telemetryRecorder.sampleAndRecord(forceWidget = true)
                        }
                        Intent.ACTION_POWER_DISCONNECTED -> {
                            AlarmPlayer.stop()
                            NotificationHelper.cancelAlert(context, NotificationHelper.NOTIF_ID_ALERT_CHARGE)
                            context.sendBroadcast(Intent(ChargingActivity.ACTION_DISMISS_AOD).setPackage(context.packageName))
                            app.telemetryRecorder.sampleAndRecord(forceWidget = true)
                            ChargingTriggerJobService.schedule(context)
                        }
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action !in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val app = context.applicationContext as? ChargeFlowApp ?: return
        val pending = goAsync()
        app.appScope.launch(Dispatchers.IO) {
            try {
                if (app.prefsRepo.awaitPreferences().monitoringEnabled) {
                    BatteryMonitorService.start(context)
                } else {
                    BatteryMonitorService.stop(context)
                    ChargingTriggerJobService.schedule(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
