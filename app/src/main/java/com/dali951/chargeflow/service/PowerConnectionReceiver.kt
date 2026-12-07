package com.dali951.chargeflow.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dali951.chargeflow.ChargeFlowApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PowerConnectionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? ChargeFlowApp ?: return
        val pending = goAsync()
        app.appScope.launch(Dispatchers.IO) {
            try {
                if (!app.prefsRepo.awaitPreferences().monitoringEnabled) return@launch
                when (action) {
                    Intent.ACTION_POWER_CONNECTED ->
                        BatteryMonitorService.start(context, BatteryMonitorService.ACTION_POWER_CONNECTED_EVENT)
                    Intent.ACTION_POWER_DISCONNECTED ->
                        BatteryMonitorService.start(context, BatteryMonitorService.ACTION_POWER_DISCONNECTED_EVENT)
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
                }
            } finally {
                pending.finish()
            }
        }
    }
}
