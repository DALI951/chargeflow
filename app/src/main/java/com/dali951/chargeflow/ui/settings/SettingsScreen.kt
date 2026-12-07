package com.dali951.chargeflow.ui.settings

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dali951.chargeflow.BuildConfig
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.DesignCapacityResult
import com.dali951.chargeflow.data.prefs.NotifMetric
import com.dali951.chargeflow.data.prefs.TempUnit
import com.dali951.chargeflow.data.prefs.ThemeMode
import com.dali951.chargeflow.data.prefs.UserPreferences
import com.dali951.chargeflow.data.prefs.UserPreferencesRepository
import com.dali951.chargeflow.service.AlarmPlayer
import com.dali951.chargeflow.service.BatteryMonitorService
import com.dali951.chargeflow.ui.components.CfMultiSelectDialog
import com.dali951.chargeflow.ui.components.CfRadioDialog
import com.dali951.chargeflow.ui.components.ExpressiveSlider
import com.dali951.chargeflow.ui.components.PermissionHelpers
import com.dali951.chargeflow.ui.theme.cfColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    prefsRepo: UserPreferencesRepository,
    autoDetectedDualCell: Boolean,
    isDualCellActive: Boolean,
    designCapacity: DesignCapacityResult,
    hasUsagePermission: () -> Boolean,
    updateStatusSubtitle: String?,
    onCheckUpdates: () -> Unit,
    onEditDesignCapacity: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val alarmPlaying by AlarmPlayer.isPlaying.collectAsState()

    var permRefresh by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) permRefresh++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val batteryOptIgnored = remember(permRefresh) { PermissionHelpers.isIgnoringBatteryOptimizations(context) }
    val overlayGranted = remember(permRefresh) { PermissionHelpers.canDrawOverlays(context) }
    val usageGranted = remember(permRefresh) { hasUsagePermission() }
    val notifListenerGranted = remember(permRefresh) { PermissionHelpers.isNotificationListenerEnabled(context) }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showLangDialog by remember { mutableStateOf(false) }
    var showTempUnitDialog by remember { mutableStateOf(false) }
    var showNotifFormatDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val ringtoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) {
                res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                res.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val uriStr = uri?.toString()
            val title = AlarmPlayer.resolveToneTitle(context, uriStr)
            scope.launch { prefsRepo.setAlarmTone(uriStr, title) }
        }
    }

    val languages = remember {
        listOf(
            "" to "System default",
            "en" to "English",
            "ar" to "العربية (Arabic)",
            "fr" to "Français (French)",
            "es" to "Español (Spanish)",
            "de" to "Deutsch (German)",
            "tr" to "Türkçe (Turkish)",
        )
    }
    val currentLangLabel = languages.firstOrNull { it.first == prefs.languageTag }?.second ?: "English"
    val toneTitle = remember(prefs.alarmToneUri, prefs.alarmToneTitle) {
        prefs.alarmToneTitle ?: AlarmPlayer.resolveToneTitle(context, prefs.alarmToneUri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.bg),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        // Updates section
        item { SectionHeader(stringResource(R.string.settings_updates)) }
        item {
            SettingsRow(
                icon = Icons.Rounded.SystemUpdate,
                title = stringResource(R.string.check_for_updates),
                subtitle = updateStatusSubtitle ?: "Version ${BuildConfig.VERSION_NAME} · Tap to check GitHub Releases",
                onClick = onCheckUpdates,
            )
        }
        item {
            SettingsSwitchRow(
                icon = Icons.Rounded.Schedule,
                title = stringResource(R.string.auto_check_updates),
                subtitle = stringResource(R.string.auto_check_updates_sub),
                checked = prefs.autoCheckUpdates,
                onCheckedChange = { v -> scope.launch { prefsRepo.setAutoCheckUpdates(v) } },
            )
        }
        item { SectionDivider() }

        // General
        item { SectionHeader(stringResource(R.string.settings_general)) }
        item {
            val themeLabel = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                ThemeMode.DARK -> stringResource(R.string.theme_dark)
                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
            }
            SettingsRow(
                icon = Icons.Rounded.Contrast,
                title = stringResource(R.string.theme_title),
                subtitle = themeLabel,
                onClick = { showThemeDialog = true },
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Language,
                title = stringResource(R.string.app_language),
                subtitle = currentLangLabel,
                onClick = { showLangDialog = true },
            )
        }
        item { SectionDivider() }

        // Units
        item { SectionHeader(stringResource(R.string.settings_units)) }
        item {
            SettingsRow(
                icon = Icons.Rounded.DeviceThermostat,
                title = stringResource(R.string.temp_unit_title),
                subtitle = if (prefs.useFahrenheit) stringResource(R.string.fahrenheit) else stringResource(R.string.celsius),
                onClick = { showTempUnitDialog = true },
            )
        }
        item {
            val sub = when {
                prefs.dualCellOverride == true -> "Enabled manually. Doubles single-cell voltage (2.8–4.9V) and wattage for series dual-cell packs."
                autoDetectedDualCell -> "Auto-detected series dual-cell battery on this device. Tap to override."
                else -> "Not detected on this phone. Tap to manually enable if your phone uses two cells in series."
            }
            SettingsCheckboxRow(
                icon = Icons.Rounded.BatteryStd,
                title = stringResource(R.string.dual_cell_title),
                subtitle = sub,
                checked = isDualCellActive,
                onCheckedChange = { checked ->
                    scope.launch {
                        prefsRepo.setDualCellOverride(if (checked == autoDetectedDualCell) null else checked)
                        if (prefs.monitoringEnabled) {
                            BatteryMonitorService.start(context, BatteryMonitorService.ACTION_REFRESH_NOW)
                        }
                    }
                },
            )
        }
        item { SectionDivider() }

        // Alerts
        item { SectionHeader(stringResource(R.string.settings_alerts)) }
        item {
            AlertSliderItem(
                icon = Icons.Rounded.BatteryChargingFull,
                title = stringResource(R.string.charge_limit_alert),
                subtitle = if (prefs.chargeLimitEnabled) "Alert at ${prefs.chargeLimitPercent}%" else stringResource(R.string.no_alert_set),
                enabled = prefs.chargeLimitEnabled,
                value = prefs.chargeLimitPercent.toFloat(),
                range = 50f..100f,
                onToggle = { on -> scope.launch { prefsRepo.setChargeLimit(on, prefs.chargeLimitPercent) } },
                onValueChange = { v -> scope.launch { prefsRepo.setChargeLimit(true, v.roundToInt()) } },
            )
        }
        item {
            AlertSliderItem(
                icon = Icons.Rounded.BatteryAlert,
                title = stringResource(R.string.low_battery_alert),
                subtitle = if (prefs.lowBatteryEnabled) "Alert at ${prefs.lowBatteryPercent}%" else stringResource(R.string.no_alert_set),
                enabled = prefs.lowBatteryEnabled,
                value = prefs.lowBatteryPercent.toFloat(),
                range = 5f..50f,
                onToggle = { on -> scope.launch { prefsRepo.setLowBattery(on, prefs.lowBatteryPercent) } },
                onValueChange = { v -> scope.launch { prefsRepo.setLowBattery(true, v.roundToInt()) } },
            )
        }
        item {
            val dispTemp = BatteryFormatters.formatTemp(prefs.tempLimitCelsius.toDouble(), prefs.useFahrenheit, 0)
            AlertSliderItem(
                icon = Icons.Rounded.DeviceThermostat,
                title = stringResource(R.string.temp_limit_alert),
                subtitle = if (prefs.tempLimitEnabled) "Alert at $dispTemp" else stringResource(R.string.no_alert_set),
                enabled = prefs.tempLimitEnabled,
                value = prefs.tempLimitCelsius.toFloat(),
                range = 35f..55f,
                onToggle = { on -> scope.launch { prefsRepo.setTempLimit(on, prefs.tempLimitCelsius) } },
                onValueChange = { v -> scope.launch { prefsRepo.setTempLimit(true, v.roundToInt()) } },
            )
        }
        item {
            SettingsSwitchRow(
                icon = Icons.Rounded.Alarm,
                title = stringResource(R.string.alarm_sound_title),
                subtitle = if (prefs.alarmSoundEnabled) stringResource(R.string.alarm_sound_on_sub) else stringResource(R.string.alarm_sound_off_sub),
                checked = prefs.alarmSoundEnabled,
                onCheckedChange = { on -> scope.launch { prefsRepo.setAlarmSoundEnabled(on) } },
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Alarm,
                title = stringResource(R.string.alarm_tone_title),
                subtitle = toneTitle,
                onClick = {
                    val existing = prefs.alarmToneUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, context.getString(R.string.alarm_tone_title))
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
                    }
                    runCatching { ringtoneLauncher.launch(intent) }
                },
            )
        }
        item {
            SettingsRow(
                icon = if (alarmPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                title = if (alarmPlaying) stringResource(R.string.stop_preview) else stringResource(R.string.preview_alarm),
                subtitle = if (alarmPlaying) "Playing selected alarm tone…" else null,
                onClick = {
                    if (alarmPlaying) AlarmPlayer.stop()
                    else AlarmPlayer.start(context, prefs.alarmToneUri, preview = true)
                },
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Notifications,
                title = stringResource(R.string.notif_format_title),
                subtitle = stringResource(R.string.notif_format_sub),
                onClick = { showNotifFormatDialog = true },
            )
        }
        item {
            SettingsCheckboxRow(
                icon = Icons.Rounded.Notifications,
                title = stringResource(R.string.show_lock_screen_title),
                subtitle = stringResource(R.string.show_lock_screen_sub),
                checked = prefs.showNotifOnLockScreen,
                onCheckedChange = { v ->
                    scope.launch {
                        prefsRepo.setShowNotifOnLockScreen(v)
                        if (prefs.monitoringEnabled) {
                            BatteryMonitorService.start(context, BatteryMonitorService.ACTION_REFRESH_NOW)
                        }
                    }
                },
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.NotificationsActive,
                title = stringResource(R.string.hide_show_notifs_title),
                subtitle = stringResource(R.string.hide_show_notifs_sub),
                onClick = { PermissionHelpers.openAppNotificationSettings(context) },
            )
        }
        item { SectionDivider() }

        // System & permissions
        item { SectionHeader(stringResource(R.string.settings_system)) }
        item {
            SettingsRow(
                icon = Icons.Rounded.BatterySaver,
                title = stringResource(R.string.disable_battery_opt_title),
                subtitle = if (batteryOptIgnored) stringResource(R.string.unrestricted) else stringResource(R.string.disable_battery_opt_sub),
                subtitleColor = if (batteryOptIgnored) colors.primary else colors.onSurfaceVariant,
                onClick = { PermissionHelpers.openBatteryOptimizationSettings(context) },
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.Layers,
                title = stringResource(R.string.overlay_perm_title),
                subtitle = if (overlayGranted) stringResource(R.string.granted) else "Not granted · Needed to auto-launch AOD when charging",
                subtitleColor = if (overlayGranted) colors.primary else colors.onSurfaceVariant,
                onClick = { PermissionHelpers.openOverlaySettings(context) },
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.QueryStats,
                title = stringResource(R.string.usage_access_title),
                subtitle = if (usageGranted) stringResource(R.string.granted) else "Not granted · Needed for Usage tab breakdown",
                subtitleColor = if (usageGranted) colors.primary else colors.onSurfaceVariant,
                onClick = { PermissionHelpers.openUsageAccessSettings(context) },
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.NotificationsActive,
                title = stringResource(R.string.notif_access_title),
                subtitle = if (notifListenerGranted) stringResource(R.string.granted) else "Not granted · Needed for AOD media controls & icons",
                subtitleColor = if (notifListenerGranted) colors.primary else colors.onSurfaceVariant,
                onClick = { PermissionHelpers.openNotificationListenerSettings(context) },
            )
        }
        item {
            val capSub = when (designCapacity) {
                is DesignCapacityResult.Known -> "${BatteryFormatters.formatMah(designCapacity.mah)} (${designCapacity.source.name.lowercase().replace('_', ' ')})"
                DesignCapacityResult.NeedsManualEntry -> "Not detected · Tap to enter rated mAh"
            }
            SettingsRow(
                icon = Icons.Rounded.BatteryStd,
                title = stringResource(R.string.design_capacity_setting),
                subtitle = capSub,
                onClick = onEditDesignCapacity,
            )
        }
        item {
            SettingsRow(
                icon = Icons.Rounded.DeleteOutline,
                title = stringResource(R.string.clear_history_title),
                subtitle = stringResource(R.string.clear_history_sub),
                onClick = { showClearConfirm = true },
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showThemeDialog) {
        CfRadioDialog(
            title = stringResource(R.string.theme_title),
            options = listOf(
                ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                ThemeMode.DARK to stringResource(R.string.theme_dark),
                ThemeMode.LIGHT to stringResource(R.string.theme_light),
            ),
            selected = prefs.themeMode,
            onSelect = { m -> scope.launch { prefsRepo.setThemeMode(m) } },
            onDismiss = { showThemeDialog = false },
        )
    }

    if (showLangDialog) {
        CfRadioDialog(
            title = stringResource(R.string.app_language),
            options = languages,
            selected = prefs.languageTag,
            onSelect = { tag ->
                scope.launch { prefsRepo.setLanguageTag(tag) }
                val locales = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                else LocaleListCompat.forLanguageTags(tag)
                AppCompatDelegate.setApplicationLocales(locales)
            },
            onDismiss = { showLangDialog = false },
        )
    }

    if (showTempUnitDialog) {
        CfRadioDialog(
            title = stringResource(R.string.temp_unit_title),
            options = listOf(
                TempUnit.CELSIUS to stringResource(R.string.celsius),
                TempUnit.FAHRENHEIT to stringResource(R.string.fahrenheit),
            ),
            selected = prefs.tempUnit,
            onSelect = { u -> scope.launch { prefsRepo.setTempUnit(u) } },
            onDismiss = { showTempUnitDialog = false },
        )
    }

    if (showNotifFormatDialog) {
        CfMultiSelectDialog(
            title = stringResource(R.string.notif_format_title),
            options = listOf(
                NotifMetric.PERCENT to "Battery percentage (%)",
                NotifMetric.STATUS to "Charge status",
                NotifMetric.WATTAGE to "Wattage (W)",
                NotifMetric.CURRENT to "Current (mA)",
                NotifMetric.VOLTAGE to "Voltage (V)",
                NotifMetric.TEMPERATURE to "Temperature",
                NotifMetric.ESTIMATE to "Time estimate",
            ),
            initialSelected = prefs.notifMetrics,
            minSelected = 1,
            onConfirm = { list ->
                scope.launch {
                    prefsRepo.setNotifMetrics(list)
                    if (prefs.monitoringEnabled) {
                        BatteryMonitorService.start(context, BatteryMonitorService.ACTION_REFRESH_NOW)
                    }
                }
            },
            onDismiss = { showNotifFormatDialog = false },
        )
    }

    if (showClearConfirm) {
        Dialog(onDismissRequest = { showClearConfirm = false }) {
            Surface(shape = RoundedCornerShape(28.dp), color = colors.dialog) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(stringResource(R.string.clear_history_title), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "This permanently deletes all completed charging sessions, power-by-level curves, charging profiles, and health measurements. Live monitoring keeps running.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showClearConfirm = false }) {
                            Text(stringResource(R.string.cancel), color = colors.onSurfaceVariant)
                        }
                        TextButton(onClick = {
                            onClearHistory()
                            showClearConfirm = false
                        }) {
                            Text(stringResource(R.string.delete), color = colors.discharging, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
        color = MaterialTheme.cfColors.onSurfaceVariant,
        modifier = Modifier.padding(start = 68.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(
        color = MaterialTheme.cfColors.outline.copy(alpha = 0.45f),
        thickness = 1.dp,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    subtitleColor: Color = MaterialTheme.cfColors.onSurfaceVariant,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(26.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = colors.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = subtitleColor)
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(26.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = colors.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0A240E),
                checkedTrackColor = colors.primary,
                uncheckedThumbColor = colors.onSurface,
                uncheckedTrackColor = colors.cardElevated,
            ),
        )
    }
}

@Composable
private fun SettingsCheckboxRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(26.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = colors.onSurface)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.primary,
                uncheckedColor = colors.onSurfaceVariant,
                checkmarkColor = Color(0xFF0A240E),
            ),
        )
    }
}

@Composable
private fun AlertSliderItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onToggle: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(26.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), color = colors.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = if (enabled) colors.primary else colors.onSurfaceVariant)
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF0A240E),
                    checkedTrackColor = colors.primary,
                    uncheckedThumbColor = colors.onSurface,
                    uncheckedTrackColor = colors.cardElevated,
                ),
            )
        }
        Spacer(Modifier.height(6.dp))
        ExpressiveSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.padding(start = 48.dp),
        )
    }
}
