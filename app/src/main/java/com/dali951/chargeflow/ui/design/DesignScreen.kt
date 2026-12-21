package com.dali951.chargeflow.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.ChargeStatus
import com.dali951.chargeflow.data.db.BatterySessionEntity
import com.dali951.chargeflow.data.prefs.AodActivationMode
import com.dali951.chargeflow.data.prefs.AodMetric
import com.dali951.chargeflow.data.prefs.BatteryDetailsStyle
import com.dali951.chargeflow.data.prefs.ClockStyle
import com.dali951.chargeflow.data.prefs.DateFormatOption
import com.dali951.chargeflow.data.prefs.SpeedometerColor
import com.dali951.chargeflow.data.prefs.SpeedometerStyle
import com.dali951.chargeflow.data.prefs.UserPreferences
import com.dali951.chargeflow.data.prefs.UserPreferencesRepository
import com.dali951.chargeflow.service.AodNotificationItem
import com.dali951.chargeflow.service.MediaPlaybackState
import com.dali951.chargeflow.service.ScheduleWindow
import com.dali951.chargeflow.ui.components.CfMultiSelectDialog
import com.dali951.chargeflow.ui.components.CfRadioDialog
import com.dali951.chargeflow.ui.components.ExpressiveSlider
import com.dali951.chargeflow.ui.components.PermissionHelpers
import com.dali951.chargeflow.ui.components.aod.AodClockText
import com.dali951.chargeflow.ui.components.aod.AodMetricDisplay
import com.dali951.chargeflow.ui.components.aod.AodScreenContent
import com.dali951.chargeflow.ui.components.aod.BatteryDetailsBlock
import com.dali951.chargeflow.ui.components.aod.SpeedometerGauge
import com.dali951.chargeflow.ui.components.aod.SpeedometerPalette
import com.dali951.chargeflow.ui.components.aod.metricIcon
import com.dali951.chargeflow.ui.theme.cfColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesignScreen(
    snapshot: BatterySnapshot,
    prefs: UserPreferences,
    prefsRepo: UserPreferencesRepository,
    effectiveCapacityMah: Int?,
    activeSession: BatterySessionEntity?,
    notifications: List<AodNotificationItem>,
    mediaState: MediaPlaybackState?,
    onOpenWidgets: () -> Unit,
    onPreviewAod: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var permRefresh by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) permRefresh++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val overlayGranted = remember(permRefresh) { PermissionHelpers.canDrawOverlays(context) }
    val notifListenerGranted = remember(permRefresh) { PermissionHelpers.isNotificationListenerEnabled(context) }

    var showActivationDialog by remember { mutableStateOf(false) }
    var showMetricsDialog by remember { mutableStateOf(false) }
    var showPowerSavingDialog by remember { mutableStateOf(false) }
    var showDimDialog by remember { mutableStateOf(false) }
    var showHideDialog by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var pickingTimeFor by remember { mutableStateOf<String?>(null) } // "from" or "until"

    val nowMs = snapshot.timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis()
    val thumbTime = remember(nowMs / 30_000L, prefs.use24HourTime) {
        SimpleDateFormat(if (prefs.use24HourTime) "HH:mm" else "h:mm", Locale.US).format(Date(nowMs))
    }
    val etaMs = remember(snapshot, effectiveCapacityMah, activeSession) {
        val avgCur = activeSession?.takeIf { it.sampleCount >= 4 }?.let {
            if (it.isCharge) it.avgAbsCurrentMa else -it.avgAbsCurrentMa
        }
        BatteryFormatters.estimateRemainingMs(snapshot, effectiveCapacityMah, avgCur)
    }
    val chargeDurMs = activeSession?.takeIf { it.isCharge }?.durationMs(nowMs)
    val thumbMetrics = remember(snapshot, prefs.useFahrenheit, etaMs) {
        listOf(
            AodMetricDisplay(
                AodMetric.TEMP,
                "Temp",
                BatteryFormatters.formatTemp(snapshot.tempC, prefs.useFahrenheit),
                BatteryFormatters.formatTempValueOnly(snapshot.tempC, prefs.useFahrenheit),
                BatteryFormatters.tempUnitSymbol(prefs.useFahrenheit),
                metricIcon(AodMetric.TEMP),
            ),
            AodMetricDisplay(
                AodMetric.VOLTAGE,
                "Voltage",
                BatteryFormatters.formatVoltageV(snapshot.displayVoltageMv, 3),
                String.format(Locale.US, "%.3f", snapshot.displayVoltageMv / 1000.0),
                "V",
                metricIcon(AodMetric.VOLTAGE),
            ),
            AodMetricDisplay(
                AodMetric.ESTIMATE,
                "Estimate",
                etaMs?.let { BatteryFormatters.formatDurationShort(it) } ?: "-",
                etaMs?.let { BatteryFormatters.formatDurationColon(it) } ?: "--:--",
                "h:m",
                metricIcon(AodMetric.ESTIMATE),
            ),
        )
    }
    val thumbProgress = (snapshot.levelPrecise / 100.0).toFloat().coerceIn(0f, 1f)
    val thumbPreciseText = BatteryFormatters.formatPercentPrecise(snapshot.levelPrecise)
    val thumbIntText = "${snapshot.level}%"
    val thumbStatusText = when {
        snapshot.isFull || (snapshot.isPlugged && snapshot.level >= 100) -> "CHARGED"
        snapshot.isCharging -> "CHARGING"
        snapshot.status == ChargeStatus.DISCHARGING -> "DISCHARGING"
        else -> "READY"
    }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.bg),
    ) {
        // Upper live phone bezel preview stage with subtle ambient green radial glow
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                if (colors.isDark) Color(0xFF212D21) else colors.navPill.copy(alpha = 0.5f),
                                colors.bg,
                            ),
                            radius = 520f,
                        ),
                    )
                    .padding(top = 8.dp, bottom = 14.dp, start = 16.dp, end = 16.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Phone mockup frame
                    Box(
                        modifier = Modifier
                            .width(156.dp)
                            .aspectRatio(9f / 19.3f)
                            .clip(RoundedCornerShape(26.dp))
                            .border(3.5.dp, Color(0xFF333633), RoundedCornerShape(26.dp))
                            .background(Color.Black)
                            .clickable(onClick = onPreviewAod)
                            .padding(3.dp)
                            .clip(RoundedCornerShape(23.dp)),
                    ) {
                        AodScreenContent(
                            snapshot = snapshot,
                            prefs = prefs,
                            nowMs = nowMs,
                            estimateMs = etaMs,
                            chargingDurationMs = chargeDurMs,
                            notifications = notifications,
                            mediaState = mediaState,
                            animate = true,
                            isMiniMockup = true,
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Widgets & Preview pill buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StagePillButton(
                            icon = Icons.Rounded.Widgets,
                            label = stringResource(R.string.widgets_button),
                            onClick = onOpenWidgets,
                        )
                        StagePillButton(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            label = stringResource(R.string.preview_button),
                            onClick = onPreviewAod,
                        )
                    }
                }
            }
        }

        // Sheet header + Activation selector + style carousels & settings
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .background(colors.sheet)
                    .padding(bottom = 24.dp),
            ) {
                // Drag handle pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(colors.onSurfaceMuted.copy(alpha = 0.6f)),
                    )
                }

                // Always On Display Activation selector
                val activationSub = when (prefs.aodActivation) {
                    AodActivationMode.ALWAYS_WHEN_CHARGING -> stringResource(R.string.aod_mode_always)
                    AodActivationMode.LOCKED_AND_CHARGING -> stringResource(R.string.aod_mode_locked)
                    AodActivationMode.NEVER -> stringResource(R.string.aod_mode_never)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showActivationDialog = true }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(colors.cardElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PhoneAndroid, null, tint = colors.primary, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.aod_activation),
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp),
                            color = colors.onSurface,
                        )
                        Text(activationSub, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant)
                }

                // Inline permission prompt if auto-AOD is active without overlay permission
                if (prefs.aodActivation != AodActivationMode.NEVER && !overlayGranted) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.cardElevated)
                            .clickable { PermissionHelpers.openOverlaySettings(context) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Grant \"Display over other apps\" so AOD launches automatically on plug-in.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.tempAmber,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Grant", style = MaterialTheme.typography.labelLarge, color = colors.primary, fontWeight = FontWeight.SemiBold)
                    }
                }

                // STYLE section
                SheetSectionLabel(stringResource(R.string.section_style))

                // Clock Style (12 unlocked)
                CarouselTitle(stringResource(R.string.clock_style))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(ClockStyle.entries) { style ->
                        val selected = style == prefs.clockStyle
                        Box(
                            modifier = Modifier
                                .width(102.dp)
                                .height(62.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.Black)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) colors.primary else colors.outline.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable { scope.launch { prefsRepo.setClockStyle(style) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            AodClockText(
                                timeText = thumbTime,
                                style = style,
                                color = Color.White,
                                isThumbnail = true,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Speedometer Style (34 unlocked animated styles!)
                CarouselTitle(stringResource(R.string.speedometer_style))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(SpeedometerStyle.entries) { style ->
                        val selected = style == prefs.speedometerStyle
                        Box(
                            modifier = Modifier
                                .size(86.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) colors.primary else colors.outline.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(18.dp),
                                )
                                .clickable { scope.launch { prefsRepo.setSpeedometerStyle(style) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            SpeedometerGauge(
                                style = style,
                                progress = thumbProgress,
                                primaryText = if (style.ordinal <= 6) thumbPreciseText else thumbIntText,
                                statusText = thumbStatusText,
                                colorChoice = SpeedometerColor.WHITE,
                                brightness = 1f,
                                isCharging = false,
                                showBolt = false,
                                animate = false,
                                size = 76.dp,
                                isThumbnail = true,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Battery Details Style (11 unlocked)
                CarouselTitle(stringResource(R.string.battery_details_style))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(BatteryDetailsStyle.entries) { style ->
                        val selected = style == prefs.batteryDetailsStyle
                        Box(
                            modifier = Modifier
                                .width(176.dp)
                                .height(78.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) colors.primary else colors.outline.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(18.dp),
                                )
                                .clickable { scope.launch { prefsRepo.setBatteryDetailsStyle(style) } }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BatteryDetailsBlock(
                                style = style,
                                items = thumbMetrics,
                                accentColor = Color.White,
                                scale = 0.44f,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Speedometer Color (10 unlocked swatches including Dynamic Gradient!)
                CarouselTitle(stringResource(R.string.speedometer_color))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(SpeedometerColor.entries) { swatch ->
                        val selected = swatch == prefs.speedometerColor
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.cardElevated)
                                .then(
                                    if (selected) Modifier.border(2.5.dp, colors.primary, RoundedCornerShape(18.dp))
                                    else Modifier,
                                )
                                .clickable { scope.launch { prefsRepo.setSpeedometerColor(swatch) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SpeedometerPalette.swatchBrush(swatch)),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Brightness slider
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Brightness6, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.speedometer_brightness), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = colors.onSurface)
                        Text(stringResource(R.string.speedometer_brightness_sub), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        ExpressiveSlider(
                            value = prefs.speedometerBrightness,
                            onValueChange = { v -> scope.launch { prefsRepo.setSpeedometerBrightness(v) } },
                            valueRange = 0.2f..1.0f,
                        )
                    }
                }

                // WHAT APPEARS ON SCREEN
                SheetSectionLabel(stringResource(R.string.section_what_appears))

                val metricsSummary = if (prefs.aodMetrics.isEmpty()) "None"
                else prefs.aodMetrics.joinToString(", ") { metricDisplayName(it) }
                SheetClickRow(
                    icon = Icons.Rounded.ViewCarousel,
                    title = stringResource(R.string.battery_details_lock),
                    subtitle = "${stringResource(R.string.battery_details_lock_sub)}\n$metricsSummary",
                    onClick = { showMetricsDialog = true },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.Power,
                    title = stringResource(R.string.show_watts_title),
                    subtitle = stringResource(R.string.show_watts_sub),
                    checked = prefs.showWattsInsteadOfMa,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setShowWatts(v) } },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.Percent,
                    title = stringResource(R.string.percent_primary_title),
                    subtitle = stringResource(R.string.percent_primary_sub),
                    checked = prefs.percentAsPrimary,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setPercentPrimary(v) } },
                )
                SheetCheckRow(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    title = stringResource(R.string.show_more_info_title),
                    subtitle = stringResource(R.string.show_more_info_sub),
                    checked = prefs.showMoreInfoButton,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setShowMoreInfo(v) } },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.MusicNote,
                    title = stringResource(R.string.show_media_title),
                    subtitle = if (prefs.showMediaControls && !notifListenerGranted) {
                        "Tap to grant Notification Access for live playback controls"
                    } else stringResource(R.string.show_media_sub),
                    checked = prefs.showMediaControls,
                    onCheckedChange = { v ->
                        scope.launch { prefsRepo.setShowMediaControls(v) }
                        if (v && !notifListenerGranted) {
                            PermissionHelpers.openNotificationListenerSettings(context)
                        }
                    },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.ChatBubbleOutline,
                    title = stringResource(R.string.show_aod_notifs_title),
                    subtitle = if (prefs.showAodNotifications && !notifListenerGranted) {
                        "Tap to grant Notification Access for AOD notification icons"
                    } else stringResource(R.string.show_aod_notifs_sub),
                    checked = prefs.showAodNotifications,
                    onCheckedChange = { v ->
                        scope.launch { prefsRepo.setShowAodNotifications(v) }
                        if (v && !notifListenerGranted) {
                            PermissionHelpers.openNotificationListenerSettings(context)
                        }
                    },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.FlashlightOn,
                    title = stringResource(R.string.torch_title),
                    subtitle = stringResource(R.string.torch_sub),
                    checked = prefs.showTorchButton,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setShowTorch(v) } },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.CameraAlt,
                    title = stringResource(R.string.camera_title),
                    subtitle = stringResource(R.string.camera_sub),
                    checked = prefs.showCameraButton,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setShowCamera(v) } },
                )

                // BEHAVIOR
                SheetSectionLabel(stringResource(R.string.section_behavior))

                val psSub = if (prefs.powerSavingSeconds == 0) {
                    "Never pause animation"
                } else {
                    "The animation rests after ${formatTimeoutLabel(prefs.powerSavingSeconds)} without a touch. Tap the screen to wake it."
                }
                SheetClickRow(
                    icon = Icons.Rounded.Power,
                    title = stringResource(R.string.power_saving_title),
                    subtitle = psSub,
                    onClick = { showPowerSavingDialog = true },
                )
                SheetClickRow(
                    icon = Icons.Rounded.Brightness6,
                    title = stringResource(R.string.dim_after_title),
                    subtitle = formatTimeoutLabel(prefs.dimAfterSeconds),
                    onClick = { showDimDialog = true },
                )
                SheetClickRow(
                    icon = Icons.Rounded.CloseFullscreen,
                    title = stringResource(R.string.hide_after_title),
                    subtitle = formatTimeoutLabel(prefs.hideAfterSeconds),
                    onClick = { showHideDialog = true },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.Schedule,
                    title = stringResource(R.string.hide_schedule_title),
                    subtitle = stringResource(R.string.hide_schedule_sub),
                    checked = prefs.hideOnSchedule,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setHideOnSchedule(v) } },
                )
                SheetClickRow(
                    icon = Icons.Rounded.Schedule,
                    title = stringResource(R.string.hide_from),
                    subtitle = ScheduleWindow.formatMinute(prefs.hideFromMinute, prefs.use24HourTime),
                    enabled = prefs.hideOnSchedule,
                    onClick = { pickingTimeFor = "from" },
                )
                SheetClickRow(
                    icon = Icons.Rounded.Schedule,
                    title = stringResource(R.string.hide_until),
                    subtitle = ScheduleWindow.formatMinute(prefs.hideUntilMinute, prefs.use24HourTime),
                    enabled = prefs.hideOnSchedule,
                    onClick = { pickingTimeFor = "until" },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = stringResource(R.string.double_tap_title),
                    subtitle = stringResource(R.string.double_tap_sub),
                    checked = prefs.doubleTapToExit,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setDoubleTapToExit(v) } },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = stringResource(R.string.burn_in_title),
                    subtitle = stringResource(R.string.burn_in_sub),
                    checked = prefs.burnInProtection,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setBurnInProtection(v) } },
                )

                // FORMAT
                SheetSectionLabel(stringResource(R.string.section_format))

                SheetClickRow(
                    icon = Icons.Rounded.CalendarMonth,
                    title = stringResource(R.string.date_formatting),
                    subtitle = prefs.dateFormat.sampleLabel,
                    onClick = { showDateDialog = true },
                )
                SheetCheckRow(
                    icon = Icons.Rounded.Schedule,
                    title = stringResource(R.string.use_24h_title),
                    subtitle = stringResource(R.string.use_24h_sub),
                    checked = prefs.use24HourTime,
                    onCheckedChange = { v -> scope.launch { prefsRepo.setUse24HourTime(v) } },
                )
            }
        }
    }

    // Option & picker dialogs
    if (showActivationDialog) {
        CfRadioDialog(
            title = stringResource(R.string.aod_activation),
            options = listOf(
                AodActivationMode.ALWAYS_WHEN_CHARGING to stringResource(R.string.aod_mode_always),
                AodActivationMode.LOCKED_AND_CHARGING to stringResource(R.string.aod_mode_locked),
                AodActivationMode.NEVER to stringResource(R.string.aod_mode_never),
            ),
            selected = prefs.aodActivation,
            onSelect = { m -> scope.launch { prefsRepo.setAodActivation(m) } },
            onDismiss = { showActivationDialog = false },
        )
    }

    if (showMetricsDialog) {
        CfMultiSelectDialog(
            title = stringResource(R.string.battery_details_lock),
            options = AodMetric.entries.map { it to metricDisplayName(it) },
            initialSelected = prefs.aodMetrics,
            minSelected = 0,
            onConfirm = { list -> scope.launch { prefsRepo.setAodMetrics(list) } },
            onDismiss = { showMetricsDialog = false },
        )
    }

    if (showPowerSavingDialog) {
        val opts = listOf(0, 30, 60, 120, 300, 600).map { it to formatTimeoutLabel(it) }
        CfRadioDialog(
            title = stringResource(R.string.power_saving_title),
            options = opts,
            selected = prefs.powerSavingSeconds,
            onSelect = { s -> scope.launch { prefsRepo.setPowerSavingSeconds(s) } },
            onDismiss = { showPowerSavingDialog = false },
        )
    }

    if (showDimDialog) {
        val opts = listOf(0, 15, 30, 60, 120, 300, 600).map { it to formatTimeoutLabel(it) }
        CfRadioDialog(
            title = stringResource(R.string.dim_after_title),
            options = opts,
            selected = prefs.dimAfterSeconds,
            onSelect = { s -> scope.launch { prefsRepo.setDimAfterSeconds(s) } },
            onDismiss = { showDimDialog = false },
        )
    }

    if (showHideDialog) {
        val opts = listOf(0, 5, 10, 15, 30, 60, 120).map { it to formatTimeoutLabel(it) }
        CfRadioDialog(
            title = stringResource(R.string.hide_after_title),
            options = opts,
            selected = prefs.hideAfterSeconds,
            onSelect = { s -> scope.launch { prefsRepo.setHideAfterSeconds(s) } },
            onDismiss = { showHideDialog = false },
        )
    }

    if (showDateDialog) {
        CfRadioDialog(
            title = stringResource(R.string.date_formatting),
            options = DateFormatOption.entries.map { it to it.sampleLabel },
            selected = prefs.dateFormat,
            onSelect = { f -> scope.launch { prefsRepo.setDateFormat(f) } },
            onDismiss = { showDateDialog = false },
        )
    }

    pickingTimeFor?.let { which ->
        val initialMin = if (which == "from") prefs.hideFromMinute else prefs.hideUntilMinute
        val tpState = rememberTimePickerState(
            initialHour = initialMin / 60,
            initialMinute = initialMin % 60,
            is24Hour = prefs.use24HourTime,
        )
        Dialog(onDismissRequest = { pickingTimeFor = null }) {
            Surface(shape = RoundedCornerShape(28.dp), color = colors.dialog) {
                Column(modifier = Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (which == "from") stringResource(R.string.hide_from) else stringResource(R.string.hide_until),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    TimePicker(
                        state = tpState,
                        colors = TimePickerDefaults.colors(
                            selectorColor = colors.primary,
                            clockDialColor = colors.card,
                            timeSelectorSelectedContainerColor = colors.navPill,
                            timeSelectorSelectedContentColor = colors.primary,
                        ),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { pickingTimeFor = null }) {
                            Text(stringResource(R.string.cancel), color = colors.primary)
                        }
                        TextButton(onClick = {
                            val total = tpState.hour * 60 + tpState.minute
                            scope.launch {
                                if (which == "from") prefsRepo.setHideFromMinute(total)
                                else prefsRepo.setHideUntilMinute(total)
                            }
                            pickingTimeFor = null
                        }) {
                            Text(stringResource(R.string.ok), color = colors.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StagePillButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.cfColors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(colors.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = colors.onSurface, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
    }
}

@Composable
private fun SheetSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp, fontSize = 11.sp),
        color = MaterialTheme.cfColors.onSurfaceVariant,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun CarouselTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
        color = MaterialTheme.cfColors.onSurface,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
    )
}

@Composable
private fun SheetClickRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun SheetCheckRow(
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
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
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

private fun metricDisplayName(m: AodMetric): String = when (m) {
    AodMetric.TEMP -> "Temp"
    AodMetric.VOLTAGE -> "Voltage"
    AodMetric.WATTAGE -> "Wattage"
    AodMetric.CURRENT -> "Current"
    AodMetric.ESTIMATE -> "Estimate"
    AodMetric.CHARGING_TIME -> "Charging time"
}

private fun formatTimeoutLabel(sec: Int): String = when (sec) {
    0 -> "Never"
    5 -> "5 seconds"
    10 -> "10 seconds"
    15 -> "15 seconds"
    30 -> "30 seconds"
    60 -> "1 minute"
    else -> "${sec / 60} minutes"
}
