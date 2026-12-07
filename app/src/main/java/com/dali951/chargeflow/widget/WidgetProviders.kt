package com.dali951.chargeflow.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dali951.chargeflow.ChargeFlowApp
import com.dali951.chargeflow.MainActivity
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

abstract class BaseChargeFlowWidget(val kind: WidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val pending = goAsync()
        val app = context.applicationContext as? ChargeFlowApp
        if (app == null) {
            pending.finish()
            return
        }
        app.appScope.launch(Dispatchers.IO) {
            try {
                WidgetUpdater.updateProvider(context, appWidgetManager, appWidgetIds, kind)
            } finally {
                pending.finish()
            }
        }
    }
}

class BatteryQuickWidget : BaseChargeFlowWidget(WidgetKind.BATTERY_QUICK)
class BatteryStatsWidget : BaseChargeFlowWidget(WidgetKind.BATTERY_STATS)
class BatteryFullWidget : BaseChargeFlowWidget(WidgetKind.BATTERY_FULL)
class TempWidget : BaseChargeFlowWidget(WidgetKind.TEMPERATURE)
class VoltageWidget : BaseChargeFlowWidget(WidgetKind.VOLTAGE)
class CurrentWidget : BaseChargeFlowWidget(WidgetKind.CURRENT)
class PowerWidget : BaseChargeFlowWidget(WidgetKind.POWER)
class HealthWidget : BaseChargeFlowWidget(WidgetKind.HEALTH)
class CurrentGraphWidget : BaseChargeFlowWidget(WidgetKind.CURRENT_GRAPH)
class PowerGraphWidget : BaseChargeFlowWidget(WidgetKind.POWER_GRAPH)
class TempGraphWidget : BaseChargeFlowWidget(WidgetKind.TEMP_GRAPH)
class CurrentVoltageWidget : BaseChargeFlowWidget(WidgetKind.CURRENT_VOLTAGE)
class WattageVoltageWidget : BaseChargeFlowWidget(WidgetKind.WATTAGE_VOLTAGE)

object WidgetUpdater {

    val allProviders: List<Pair<WidgetKind, Class<out AppWidgetProvider>>> = listOf(
        WidgetKind.BATTERY_QUICK to BatteryQuickWidget::class.java,
        WidgetKind.BATTERY_STATS to BatteryStatsWidget::class.java,
        WidgetKind.BATTERY_FULL to BatteryFullWidget::class.java,
        WidgetKind.TEMPERATURE to TempWidget::class.java,
        WidgetKind.VOLTAGE to VoltageWidget::class.java,
        WidgetKind.CURRENT to CurrentWidget::class.java,
        WidgetKind.POWER to PowerWidget::class.java,
        WidgetKind.HEALTH to HealthWidget::class.java,
        WidgetKind.CURRENT_GRAPH to CurrentGraphWidget::class.java,
        WidgetKind.POWER_GRAPH to PowerGraphWidget::class.java,
        WidgetKind.TEMP_GRAPH to TempGraphWidget::class.java,
        WidgetKind.CURRENT_VOLTAGE to CurrentVoltageWidget::class.java,
        WidgetKind.WATTAGE_VOLTAGE to WattageVoltageWidget::class.java,
    )

    fun providerClassFor(kind: WidgetKind): Class<out AppWidgetProvider> =
        allProviders.first { it.first == kind }.second

    suspend fun updateAllActiveWidgets(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for ((kind, clazz) in allProviders) {
            val ids = manager.getAppWidgetIds(ComponentName(context, clazz))
            if (ids.isNotEmpty()) {
                updateProvider(context, manager, ids, kind)
            }
        }
    }

    suspend fun updateProvider(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        kind: WidgetKind,
    ) {
        val app = context.applicationContext as? ChargeFlowApp ?: return
        val prefs = app.prefsRepo.preferences.value
        val snap = app.liveSnapshot.value.takeIf { it.rawVoltageMv > 0 } ?: app.readCurrentSnapshot()
        val isDual = app.isDualCellActive(snap.rawVoltageMv)
        val healthPct = app.healthPercent.value
        val etaMs = BatteryFormatters.estimateRemainingMs(snap, app.effectiveCapacityMah.value)
        val samples = if (kind.name.contains("GRAPH") || kind == WidgetKind.CURRENT_VOLTAGE || kind == WidgetKind.WATTAGE_VOLTAGE) {
            app.database.dao().getRecentSamples(40)
        } else emptyList()

        val bmp = WidgetBitmapRenderer.render(
            context = context,
            kind = kind,
            snapshot = snap,
            samples = samples,
            useFahrenheit = prefs.useFahrenheit,
            isDualCell = isDual,
            healthPercent = healthPct,
            etaMs = etaMs,
            forRemoteViews = true,
        )

        val clickPi = PendingIntent.getActivity(
            context,
            kind.ordinal + 500,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val views = RemoteViews(context.packageName, R.layout.widget_bitmap).apply {
            setImageViewBitmap(R.id.widget_image, bmp)
            setOnClickPendingIntent(R.id.widget_root, clickPi)
        }

        try {
            for (id in ids) {
                runCatching { manager.updateAppWidget(id, views) }
            }
        } finally {
            bmp.recycle()
        }
    }

    fun requestPin(context: Context, kind: WidgetKind): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val cn = ComponentName(context, providerClassFor(kind))
        return runCatching { manager.requestPinAppWidget(cn, null, null) }.getOrDefault(false)
    }
}
