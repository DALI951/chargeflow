package com.dali951.chargeflow.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.dali951.chargeflow.MainActivity
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.ChargeStatus
import com.dali951.chargeflow.data.prefs.NotifMetric
import com.dali951.chargeflow.data.prefs.UserPreferences

object NotificationHelper {

    const val CHANNEL_MONITORING = "chargeflow_monitoring_v2"
    private const val LEGACY_CHANNEL_MONITORING = "chargeflow_monitoring"
    const val CHANNEL_ALERTS = "chargeflow_alerts"

    const val NOTIF_ID_MONITORING = 1001
    const val NOTIF_ID_ALERT_CHARGE = 2001
    const val NOTIF_ID_ALERT_LOW = 2002
    const val NOTIF_ID_ALERT_TEMP = 2003

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // Remove legacy IMPORTANCE_LOW channel so upgrading users immediately get silent IMPORTANCE_MIN
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_MONITORING) }

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITORING,
            context.getString(R.string.notif_channel_monitoring),
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = context.getString(R.string.notif_channel_monitoring_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.notif_channel_alerts),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_channel_alerts_desc)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        nm.createNotificationChannel(monitorChannel)
        nm.createNotificationChannel(alertChannel)
    }

    fun buildMonitoringNotification(
        context: Context,
        snapshot: BatterySnapshot,
        prefs: UserPreferences,
        estimateMs: Long?,
    ): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val statusLabel = when (snapshot.status) {
            ChargeStatus.CHARGING -> context.getString(R.string.status_charging)
            ChargeStatus.FULL -> context.getString(R.string.status_full)
            ChargeStatus.DISCHARGING -> context.getString(R.string.status_discharging)
            ChargeStatus.NOT_CHARGING -> context.getString(R.string.status_not_charging)
            ChargeStatus.UNKNOWN -> context.getString(R.string.status_unknown)
        }

        val selected = prefs.notifMetrics
        val titleParts = mutableListOf<String>()
        if (NotifMetric.PERCENT in selected) titleParts += "${snapshot.level}%"
        if (NotifMetric.STATUS in selected) titleParts += statusLabel
        val title = titleParts.joinToString(" · ").ifEmpty { "${snapshot.level}% · $statusLabel" }

        val bodyParts = mutableListOf<String>()
        if (NotifMetric.WATTAGE in selected) bodyParts += BatteryFormatters.formatWattage(snapshot.wattageW, 1, signed = true)
        if (NotifMetric.CURRENT in selected) bodyParts += BatteryFormatters.formatCurrentMa(snapshot.currentMa, signed = true)
        if (NotifMetric.TEMPERATURE in selected) bodyParts += BatteryFormatters.formatTemp(snapshot.tempC, prefs.useFahrenheit)
        if (NotifMetric.VOLTAGE in selected) bodyParts += BatteryFormatters.formatVoltageV(snapshot.displayVoltageMv, 2)
        if (NotifMetric.ESTIMATE in selected && estimateMs != null) {
            bodyParts += BatteryFormatters.formatDurationShort(estimateMs)
        }
        val body = bodyParts.joinToString(" · ").ifEmpty {
            BatteryFormatters.formatWattage(snapshot.wattageW, 1, signed = true)
        }

        val visibility = if (prefs.showNotifOnLockScreen) {
            NotificationCompat.VISIBILITY_PUBLIC
        } else {
            NotificationCompat.VISIBILITY_SECRET
        }

        val dismissPi = PendingIntent.getBroadcast(
            context,
            NOTIF_ID_MONITORING + 5,
            Intent(BatteryMonitorService.ACTION_NOTIF_DISMISSED).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_stat_chargeflow)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pi)
            .setDeleteIntent(dismissPi)
            .setOngoing(false)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(visibility)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()
    }

    fun showAlertNotification(
        context: Context,
        event: AlertEvent,
        snapshot: BatterySnapshot,
        prefs: UserPreferences,
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val (notifId, title, text) = when (event) {
            AlertEvent.CHARGE_LIMIT_REACHED -> Triple(
                NOTIF_ID_ALERT_CHARGE,
                context.getString(R.string.alert_charge_limit_title, snapshot.level),
                context.getString(R.string.alert_charge_limit_body, prefs.chargeLimitPercent),
            )
            AlertEvent.LOW_BATTERY_REACHED -> Triple(
                NOTIF_ID_ALERT_LOW,
                context.getString(R.string.alert_low_battery_title, snapshot.level),
                context.getString(R.string.alert_low_battery_body, prefs.lowBatteryPercent),
            )
            AlertEvent.HIGH_TEMPERATURE_REACHED -> Triple(
                NOTIF_ID_ALERT_TEMP,
                context.getString(
                    R.string.alert_temp_limit_title,
                    BatteryFormatters.formatTemp(snapshot.tempC, prefs.useFahrenheit),
                ),
                context.getString(
                    R.string.alert_temp_limit_body,
                    BatteryFormatters.formatTemp(prefs.tempLimitCelsius.toDouble(), prefs.useFahrenheit, 0),
                ),
            )
        }

        val stopIntent = Intent(context, AlarmStopReceiver::class.java).apply {
            putExtra(AlarmStopReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val stopPi = PendingIntent.getBroadcast(
            context,
            notifId,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val openPi = PendingIntent.getActivity(
            context,
            notifId + 10,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_chargeflow)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openPi)
            .setDeleteIntent(stopPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (prefs.alarmSoundEnabled) {
            builder.addAction(0, context.getString(R.string.action_stop_alarm), stopPi)
        }

        nm.notify(notifId, builder.build())
    }

    fun cancelAlert(context: Context, notifId: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notifId)
    }
}
