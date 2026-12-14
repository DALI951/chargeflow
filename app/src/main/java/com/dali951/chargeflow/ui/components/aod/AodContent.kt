package com.dali951.chargeflow.ui.components.aod

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.ChargeStatus
import com.dali951.chargeflow.data.prefs.AodMetric
import com.dali951.chargeflow.data.prefs.ClockStyle
import com.dali951.chargeflow.data.prefs.UserPreferences
import com.dali951.chargeflow.service.AodNotificationItem
import com.dali951.chargeflow.service.MediaPlaybackState
import com.dali951.chargeflow.ui.theme.OutfitFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared pure-black OLED AOD screen layout rendered in full-screen ChargingActivity
 * (portrait vertical stack AND responsive 2-column landscape charging-stand mode)
 * as well as scaled inside the Design tab's live phone bezel preview.
 */
@Composable
fun AodScreenContent(
    snapshot: BatterySnapshot,
    prefs: UserPreferences,
    nowMs: Long,
    estimateMs: Long?,
    chargingDurationMs: Long?,
    notifications: List<AodNotificationItem>,
    mediaState: MediaPlaybackState?,
    isTorchOn: Boolean = false,
    animate: Boolean = true,
    isMiniMockup: Boolean = false,
    isPreviewBanner: Boolean = false,
    onMoreInfo: () -> Unit = {},
    onToggleTorch: () -> Unit = {},
    onLaunchCamera: () -> Unit = {},
    onMediaPrev: () -> Unit = {},
    onMediaToggle: () -> Unit = {},
    onMediaNext: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val timePattern = if (prefs.use24HourTime) "HH:mm" else "h:mm"
    val timeText = remember(nowMs / 15_000L, timePattern) {
        SimpleDateFormat(timePattern, Locale.US).format(Date(nowMs))
    }
    val dateText = remember(nowMs / 60_000L, prefs.dateFormat) {
        val formatted = SimpleDateFormat(prefs.dateFormat.pattern, Locale.US).format(Date(nowMs))
        if (isMiniMockup) formatted.uppercase(Locale.US) else formatted
    }

    val progress = (snapshot.levelPrecise / 100.0).toFloat().coerceIn(0f, 1f)
    val accent = SpeedometerPalette.primaryColor(prefs.speedometerColor, prefs.speedometerBrightness, progress)

    val bottomReadout = if (prefs.showWattsInsteadOfMa) {
        if (snapshot.isCharging || snapshot.isFull) BatteryFormatters.formatWattage(abs(snapshot.wattageW), 2, signed = false)
        else BatteryFormatters.formatWattage(snapshot.wattageW, 2, signed = true)
    } else {
        BatteryFormatters.formatCurrentMa(snapshot.currentMa, signed = !snapshot.isCharging)
    }

    val primaryText = if (prefs.percentAsPrimary) {
        BatteryFormatters.formatPercentPrecise(snapshot.levelPrecise)
    } else {
        if (prefs.showWattsInsteadOfMa) BatteryFormatters.formatWattage(abs(snapshot.wattageW), 1, signed = false)
        else "${abs(snapshot.currentMa).roundToInt()} mA"
    }

    val statusText = when {
        snapshot.isFull || (snapshot.isPlugged && snapshot.level >= 100) -> "CHARGED"
        snapshot.isCharging -> when {
            abs(snapshot.wattageW) >= 25.0 -> "SUPER FAST"
            abs(snapshot.wattageW) >= 12.0 -> "FAST CHARGING"
            else -> "CHARGING"
        }
        snapshot.status == ChargeStatus.DISCHARGING -> "DISCHARGING"
        else -> "READY"
    }

    val metricItems = remember(snapshot, prefs.aodMetrics, prefs.useFahrenheit, estimateMs, chargingDurationMs) {
        prefs.aodMetrics.map { m ->
            when (m) {
                AodMetric.TEMP -> AodMetricDisplay(
                    metric = m,
                    label = "Temp",
                    value = BatteryFormatters.formatTemp(snapshot.tempC, prefs.useFahrenheit),
                    rawValue = BatteryFormatters.formatTempValueOnly(snapshot.tempC, prefs.useFahrenheit),
                    unit = BatteryFormatters.tempUnitSymbol(prefs.useFahrenheit),
                    icon = metricIcon(m),
                )
                AodMetric.VOLTAGE -> AodMetricDisplay(
                    metric = m,
                    label = "Voltage",
                    value = BatteryFormatters.formatVoltageV(snapshot.displayVoltageMv, 3),
                    rawValue = String.format(Locale.US, "%.3f", snapshot.displayVoltageMv / 1000.0),
                    unit = "V",
                    icon = metricIcon(m),
                )
                AodMetric.WATTAGE -> AodMetricDisplay(
                    metric = m,
                    label = "Wattage",
                    value = BatteryFormatters.formatWattage(abs(snapshot.wattageW), 1, signed = false),
                    rawValue = String.format(Locale.US, "%.1f", abs(snapshot.wattageW)),
                    unit = "W",
                    icon = metricIcon(m),
                )
                AodMetric.CURRENT -> AodMetricDisplay(
                    metric = m,
                    label = "Current",
                    value = BatteryFormatters.formatCurrentMa(snapshot.currentMa, signed = false),
                    rawValue = "${abs(snapshot.currentMa).roundToInt()}",
                    unit = "mA",
                    icon = metricIcon(m),
                )
                AodMetric.ESTIMATE -> AodMetricDisplay(
                    metric = m,
                    label = "Estimate",
                    value = estimateMs?.let { BatteryFormatters.formatDurationShort(it) } ?: "-",
                    rawValue = estimateMs?.let { BatteryFormatters.formatDurationColon(it) } ?: "--:--",
                    unit = "h:m",
                    icon = metricIcon(m),
                )
                AodMetric.CHARGING_TIME -> AodMetricDisplay(
                    metric = m,
                    label = "Duration",
                    value = chargingDurationMs?.let { BatteryFormatters.formatDurationShort(it) } ?: "-",
                    rawValue = chargingDurationMs?.let { BatteryFormatters.formatDurationColon(it) } ?: "--:--",
                    unit = "h:m",
                    icon = metricIcon(m),
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val boxMaxWidth = maxWidth
        val isLandscape = !isMiniMockup && boxMaxWidth > maxHeight
        val scale = if (isMiniMockup) (boxMaxWidth.value / 380f).coerceIn(0.32f, 0.55f) else 1f

        if (isLandscape) {
            // Responsive 2-column charging-stand layout
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 18.dp),
            ) {
                if (isPreviewBanner) {
                    Text(
                        text = "Preview · Double tap to exit",
                        color = Color(0xFF6E6E6E),
                        fontFamily = OutfitFamily,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    // Left column: Clock, Date, Notification icons, Media controls
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        if (prefs.clockStyle != ClockStyle.OFF) {
                            AodClockText(timeText = timeText, style = prefs.clockStyle, scale = 0.85f)
                            Spacer(Modifier.height(6.dp))
                            Text(dateText, fontFamily = OutfitFamily, fontSize = 15.sp, color = Color(0xFFD0D0D0))
                        }
                        if (prefs.showAodNotifications && notifications.isNotEmpty()) {
                            Spacer(Modifier.height(14.dp))
                            AodNotificationStrip(notifications = notifications, scale = 0.9f)
                        }
                        if (prefs.showMediaControls && mediaState != null) {
                            Spacer(Modifier.height(16.dp))
                            AodMediaControlsBar(
                                state = mediaState,
                                accent = accent,
                                onPrev = onMediaPrev,
                                onToggle = onMediaToggle,
                                onNext = onMediaNext,
                            )
                        }
                    }
                    // Right column: Speedometer, Details, More Info
                    Column(
                        modifier = Modifier.weight(1.1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        SpeedometerGauge(
                            style = prefs.speedometerStyle,
                            progress = progress,
                            primaryText = primaryText,
                            statusText = statusText,
                            colorChoice = prefs.speedometerColor,
                            brightness = prefs.speedometerBrightness,
                            isCharging = snapshot.isCharging || snapshot.isFull || snapshot.isPlugged,
                            isPreviewOrMockup = isPreviewBanner || isMiniMockup,
                            animate = animate,
                            size = 185.dp,
                        )
                        if (metricItems.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            BatteryDetailsBlock(
                                style = prefs.batteryDetailsStyle,
                                items = metricItems,
                                accentColor = accent,
                                scale = 0.78f,
                            )
                        }
                        if (prefs.showMoreInfoButton) {
                            Spacer(Modifier.height(8.dp))
                            MoreInfoRow(scale = 0.9f, onClick = onMoreInfo)
                        }
                    }
                }
                AodBottomShortcutBar(
                    showTorch = prefs.showTorchButton,
                    showCamera = prefs.showCameraButton,
                    isTorchOn = isTorchOn,
                    centerText = bottomReadout,
                    accent = accent,
                    onToggleTorch = onToggleTorch,
                    onLaunchCamera = onLaunchCamera,
                )
            }
        } else {
            // Portrait vertical OLED layout
            val hPad = if (isMiniMockup) 10.dp else 22.dp
            val vPad = if (isMiniMockup) 12.dp else 24.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = hPad, vertical = vPad),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (isPreviewBanner && !isMiniMockup) {
                    Text(
                        text = "Preview · Double tap to exit",
                        color = Color(0xFF666666),
                        fontFamily = OutfitFamily,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.weight(if (isMiniMockup) 0.5f else 0.9f))

                if (prefs.clockStyle != ClockStyle.OFF) {
                    AodClockText(
                        timeText = timeText,
                        style = prefs.clockStyle,
                        scale = if (isMiniMockup) scale * 0.98f else 1f,
                    )
                    Spacer(Modifier.height(if (isMiniMockup) 3.dp else 8.dp))
                    Text(
                        text = dateText,
                        fontFamily = OutfitFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = if (isMiniMockup) 6.5.sp else 16.sp,
                        letterSpacing = if (isMiniMockup) 0.4.sp else 0.2.sp,
                        color = Color(0xFFD2D2D2),
                    )
                }

                if (prefs.showAodNotifications && (notifications.isNotEmpty() || isMiniMockup)) {
                    Spacer(Modifier.height(if (isMiniMockup) 4.dp else 14.dp))
                    if (notifications.isNotEmpty()) {
                        AodNotificationStrip(notifications = notifications, scale = scale)
                    } else if (isMiniMockup) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(2) {
                                Icon(Icons.Rounded.Notifications, null, tint = Color(0xFFB0B0B0), modifier = Modifier.size(8.dp))
                            }
                        }
                    }
                }

                Spacer(Modifier.weight(if (isMiniMockup) 0.45f else 0.8f))

                val gaugeSize = if (isMiniMockup) (boxMaxWidth * 0.78f).coerceAtMost(112.dp) else 264.dp
                SpeedometerGauge(
                    style = prefs.speedometerStyle,
                    progress = progress,
                    primaryText = primaryText,
                    statusText = statusText,
                    colorChoice = prefs.speedometerColor,
                    brightness = prefs.speedometerBrightness,
                    isCharging = snapshot.isCharging || snapshot.isFull || snapshot.isPlugged,
                    isPreviewOrMockup = isPreviewBanner || isMiniMockup,
                    showBolt = !isMiniMockup && (snapshot.isCharging || snapshot.isFull),
                    animate = animate,
                    size = gaugeSize,
                )

                if (metricItems.isNotEmpty()) {
                    Spacer(Modifier.height(if (isMiniMockup) 8.dp else 18.dp))
                    BatteryDetailsBlock(
                        style = prefs.batteryDetailsStyle,
                        items = metricItems,
                        accentColor = accent,
                        scale = if (isMiniMockup) scale * 0.95f else 1f,
                    )
                }

                if (prefs.showMediaControls && mediaState != null && !isMiniMockup) {
                    Spacer(Modifier.height(16.dp))
                    AodMediaControlsBar(
                        state = mediaState,
                        accent = accent,
                        onPrev = onMediaPrev,
                        onToggle = onMediaToggle,
                        onNext = onMediaNext,
                    )
                } else if (prefs.showMediaControls && isMiniMockup) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF141414))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(7.dp))
                        Icon(Icons.Rounded.Pause, null, tint = accent, modifier = Modifier.size(7.dp))
                        Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(7.dp))
                    }
                }

                if (prefs.showMoreInfoButton && !isMiniMockup) {
                    Spacer(Modifier.height(18.dp))
                    MoreInfoRow(scale = 1f, onClick = onMoreInfo)
                }

                Spacer(Modifier.weight(if (isMiniMockup) 0.5f else 1.2f))

                if (isMiniMockup) {
                    Text(
                        text = bottomReadout,
                        fontFamily = OutfitFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 7.sp,
                        color = Color.White,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                } else {
                    AodBottomShortcutBar(
                        showTorch = prefs.showTorchButton,
                        showCamera = prefs.showCameraButton,
                        isTorchOn = isTorchOn,
                        centerText = bottomReadout,
                        accent = accent,
                        onToggleTorch = onToggleTorch,
                        onLaunchCamera = onLaunchCamera,
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreInfoRow(scale: Float, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "More Info",
            fontFamily = OutfitFamily,
            fontSize = (13.5f * scale).sp,
            color = Color(0xFFB2B2B2),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = Color(0xFFB2B2B2),
            modifier = Modifier.size((14f * scale).dp),
        )
    }
}

@Composable
private fun AodNotificationStrip(
    notifications: List<AodNotificationItem>,
    scale: Float,
) {
    val context = LocalContext.current
    val visible = notifications.take(6)
    val overflow = (notifications.size - 6).coerceAtLeast(0)
    Row(
        horizontalArrangement = Arrangement.spacedBy((10f * scale).coerceAtLeast(3f).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        visible.forEach { item ->
            var bmp by remember(item.packageName) { mutableStateOf<ImageBitmap?>(null) }
            LaunchedEffect(item.packageName) {
                bmp = withContext(Dispatchers.IO) {
                    runCatching { context.packageManager.getApplicationIcon(item.packageName).toAodIcon(56) }.getOrNull()
                }
            }
            val iconSize = (22f * scale).coerceAtLeast(8f).dp
            if (bmp != null) {
                Image(
                    bitmap = bmp!!,
                    contentDescription = item.packageName,
                    colorFilter = ColorFilter.tint(Color(0xFFDADADA)),
                    modifier = Modifier.size(iconSize).clip(CircleShape),
                )
            } else {
                Icon(Icons.Rounded.Notifications, null, tint = Color(0xFFDADADA), modifier = Modifier.size(iconSize))
            }
        }
        if (overflow > 0) {
            Text(
                text = "+$overflow",
                fontFamily = OutfitFamily,
                fontSize = (11f * scale).coerceAtLeast(6f).sp,
                color = Color(0xFFB0B0B0),
            )
        }
    }
}

@Composable
private fun AodMediaControlsBar(
    state: MediaPlaybackState,
    accent: Color,
    onPrev: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0E0E0E))
            .border(1.dp, Color(0xFF282828), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1F1F1F)),
            contentAlignment = Alignment.Center,
        ) {
            val art = state.artwork
            if (art != null) {
                Image(bitmap = art.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(state.title, fontFamily = OutfitFamily, fontWeight = FontWeight.Medium, fontSize = 13.5.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state.artist.isNotBlank()) {
                Text(state.artist, fontFamily = OutfitFamily, fontSize = 11.5.sp, color = Color(0xFF9A9A9A), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onPrev, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White)
        }
        IconButton(onClick = onToggle, modifier = Modifier.size(36.dp)) {
            Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", tint = accent)
        }
        IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White)
        }
    }
}

@Composable
private fun AodBottomShortcutBar(
    showTorch: Boolean,
    showCamera: Boolean,
    isTorchOn: Boolean,
    centerText: String,
    accent: Color,
    onToggleTorch: () -> Unit,
    onLaunchCamera: () -> Unit,
) {
    // Keep Torch on left and Camera on right consistently (matches hardware muscle memory & spec RTL rule)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (showTorch) {
                HoldActionCircle(
                    icon = Icons.Rounded.FlashlightOn,
                    active = isTorchOn,
                    accent = accent,
                    contentDescription = "Hold for torch",
                    onTriggered = onToggleTorch,
                )
            } else {
                Spacer(Modifier.size(54.dp))
            }

            Text(
                text = centerText,
                fontFamily = OutfitFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                color = Color.White,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )

            if (showCamera) {
                HoldActionCircle(
                    icon = Icons.Rounded.CameraAlt,
                    active = false,
                    accent = accent,
                    contentDescription = "Hold for camera",
                    onTriggered = onLaunchCamera,
                )
            } else {
                Spacer(Modifier.size(54.dp))
            }
        }
    }
}

@Composable
private fun HoldActionCircle(
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    contentDescription: String,
    onTriggered: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val holdProgress = remember { Animatable(0f) }

    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(if (active) accent.copy(alpha = 0.28f) else Color(0xFF1F1F1F))
            .pointerInput(Unit) {
                while (true) {
                    awaitPointerEventScope { awaitFirstDown(requireUnconsumed = false) }
                    val job = scope.launch {
                        holdProgress.snapTo(0f)
                        holdProgress.animateTo(1f, tween(380, easing = LinearEasing))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onTriggered()
                        holdProgress.snapTo(0f)
                    }
                    awaitPointerEventScope { waitForUpOrCancellation() }
                    if (job.isActive) {
                        job.cancel()
                        scope.launch { holdProgress.snapTo(0f) }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (holdProgress.value > 0.02f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress.value,
                    useCenter = false,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) accent else Color.White,
            modifier = Modifier.size(23.dp),
        )
    }
}

private fun Drawable.toAodIcon(sizePx: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    setBounds(0, 0, sizePx, sizePx)
    draw(c)
    return bmp.asImageBitmap()
}
