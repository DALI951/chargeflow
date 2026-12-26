package com.dali951.chargeflow.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dali951.chargeflow.BuildConfig
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.ChargeStatus
import com.dali951.chargeflow.data.battery.PluggedType
import com.dali951.chargeflow.service.ChargeFlowNotificationListener
import com.dali951.chargeflow.ui.theme.cfColors

@Composable
fun CfCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.cfColors.card,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val mod = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(containerColor)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    Column(modifier = mod, content = content)
}

@Composable
fun CfTopBar(
    title: String,
    onWidgetsClick: () -> Unit,
    onPreviewAodClick: () -> Unit,
    onCheckUpdatesClick: () -> Unit,
    onExportCsvClick: () -> Unit,
    onAboutClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg)
            .padding(start = 20.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, fontWeight = FontWeight.SemiBold),
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Menu",
                    tint = colors.onSurface,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = colors.sheet,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_widgets), color = colors.onSurface) },
                    onClick = { menuExpanded = false; onWidgetsClick() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_preview_aod), color = colors.onSurface) },
                    onClick = { menuExpanded = false; onPreviewAodClick() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_check_updates), color = colors.onSurface) },
                    onClick = { menuExpanded = false; onCheckUpdatesClick() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_export_csv), color = colors.onSurface) },
                    onClick = { menuExpanded = false; onExportCsvClick() },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_about), color = colors.onSurface) },
                    onClick = { menuExpanded = false; onAboutClick() },
                )
            }
        }
    }
}

@Composable
fun CfSubTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.cfColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bg)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = colors.onSurface,
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
            color = colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/**
 * Material 3 expressive thick-track slider with crisp vertical pill handle and end stop dot,
 * matching the Design brightness and Settings alert sliders.
 */
@Composable
fun ExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.cfColors
    val activeColor = if (enabled) colors.primary else colors.onSurfaceMuted.copy(alpha = 0.45f)
    val trackColor = if (enabled) colors.navPill else colors.cardElevated.copy(alpha = 0.7f)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var widthPx by remember { mutableFloatStateOf(1f) }

    fun updateFromX(x: Float) {
        if (!enabled) return
        val pad = 8f
        val usable = (widthPx - pad * 2f).coerceAtLeast(1f)
        val frac = ((x - pad) / usable).coerceIn(0f, 1f)
        onValueChange(valueRange.start + frac * span)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    updateFromX(offset.x)
                    onValueChangeFinished?.invoke()
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = { onValueChangeFinished?.invoke() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        updateFromX(change.position.x)
                    },
                )
            },
    ) {
        val cy = size.height / 2f
        val trackH = 14.dp.toPx()
        val gap = 6.dp.toPx()
        val handleW = 4.dp.toPx()
        val handleH = 30.dp.toPx()
        val pad = handleW / 2f + 2.dp.toPx()
        val handleX = pad + fraction * (size.width - pad * 2f)
        val r = trackH / 2f

        // Left active segment
        val activeEnd = (handleX - gap).coerceAtLeast(0f)
        if (activeEnd > 2f) {
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, cy - r),
                size = Size(activeEnd, trackH),
                cornerRadius = CornerRadius(r, r),
            )
        }

        // Right inactive segment
        val inactiveStart = (handleX + gap).coerceAtMost(size.width)
        val inactiveW = (size.width - inactiveStart).coerceAtLeast(0f)
        if (inactiveW > 2f) {
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(inactiveStart, cy - r),
                size = Size(inactiveW, trackH),
                cornerRadius = CornerRadius(r, r),
            )
            // Small stop indicator dot at right end
            if (inactiveW > 14.dp.toPx()) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.85f),
                    radius = 2.dp.toPx(),
                    center = Offset(size.width - 7.dp.toPx(), cy),
                )
            }
        }

        // Vertical handle bar
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(handleX - handleW / 2f, cy - handleH / 2f),
            size = Size(handleW, handleH),
            cornerRadius = CornerRadius(handleW / 2f, handleW / 2f),
        )
    }
}

@Composable
fun <T> CfRadioDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.dialog,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(top = 24.dp, bottom = 14.dp, start = 20.dp, end = 20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, fontWeight = FontWeight.Normal),
                    color = colors.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    options.forEach { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onSelect(value)
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = value == selected,
                                onClick = {
                                    onSelect(value)
                                    onDismiss()
                                },
                                colors = RadioButtonDefaults.colors(
                                    selectedColor = colors.primary,
                                    unselectedColor = colors.onSurfaceVariant,
                                ),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurface,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel), color = colors.primary, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
fun <T> CfMultiSelectDialog(
    title: String,
    options: List<Pair<T, String>>,
    initialSelected: List<T>,
    minSelected: Int = 0,
    onConfirm: (List<T>) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    var current by remember(initialSelected) { mutableStateOf(initialSelected.toSet()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colors.dialog,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(top = 24.dp, bottom = 14.dp, start = 20.dp, end = 20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 21.sp, fontWeight = FontWeight.Normal),
                    color = colors.onSurface,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    options.forEach { (value, label) ->
                        val checked = value in current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    current = if (checked) {
                                        if (current.size > minSelected) current - value else current
                                    } else {
                                        current + value
                                    }
                                }
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    current = if (!isChecked) {
                                        if (current.size > minSelected) current - value else current
                                    } else {
                                        current + value
                                    }
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = colors.primary,
                                    uncheckedColor = colors.onSurfaceVariant,
                                    checkmarkColor = Color(0xFF0A240E),
                                ),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel), color = colors.primary)
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(
                        onClick = {
                            val ordered = options.map { it.first }.filter { it in current }
                            onConfirm(ordered)
                            onDismiss()
                        },
                    ) {
                        Text(stringResource(R.string.ok), color = colors.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun DesignCapacityDialog(
    currentMah: Int?,
    isManual: Boolean,
    onSave: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    var input by remember { mutableStateOf(currentMah?.toString() ?: "") }
    val parsed = input.trim().toIntOrNull()
    val valid = parsed != null && parsed in 800..25_000

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.dialog) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = stringResource(R.string.design_capacity_setting),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Enter your phone's factory rated battery capacity in mAh (800 – 25,000) for accurate health percentage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { s -> input = s.filter { it.isDigit() }.take(5) },
                    label = { Text("Rated capacity (mAh)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (isManual) {
                        TextButton(onClick = { onSave(null); onDismiss() }) {
                            Text("Auto", color = colors.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel), color = colors.primary)
                    }
                    TextButton(
                        enabled = valid,
                        onClick = { onSave(parsed); onDismiss() },
                    ) {
                        Text(stringResource(R.string.save), color = if (valid) colors.primary else colors.onSurfaceMuted)
                    }
                }
            }
        }
    }
}

@Composable
fun AboutDialog(
    repoUrl: String,
    onOpenRepo: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.dialog) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("ChargeFlow", style = MaterialTheme.typography.headlineMedium, color = colors.onSurface)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.primary,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Free, open-source, ad-free battery telemetry, OLED Always-On Display charging screen, health analyzer, and home-screen widget suite. Every feature is unlocked with zero tracking.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = repoUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primary,
                    modifier = Modifier.clickable(onClick = onOpenRepo),
                )
                Spacer(Modifier.height(6.dp))
                Text("License: MIT · Bundled fonts: SIL OFL", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceMuted)
                Spacer(Modifier.height(18.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { onDismiss(); onCheckUpdates() }) {
                        Text(stringResource(R.string.check_for_updates), color = colors.primary)
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.close), color = colors.primary)
                    }
                }
            }
        }
    }
}

object PermissionHelpers {
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?: return false
        val expected = ComponentName(context, ChargeFlowNotificationListener::class.java).flattenToString()
        return flat.split(":").any { it.equals(expected, ignoreCase = true) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    fun openOverlaySettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun openUsageAccessSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun openAppNotificationSettings(context: Context) {
        val channelIntent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, com.dali951.chargeflow.service.NotificationHelper.CHANNEL_MONITORING)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(channelIntent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }

    fun systemHealthLabel(code: Int): String = when (code) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
        BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
        BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
        else -> "Unknown"
    }

    fun pluggedLabel(context: Context, plugged: PluggedType): String = when (plugged) {
        PluggedType.NONE -> context.getString(R.string.plugged_none)
        PluggedType.AC -> context.getString(R.string.plugged_ac)
        PluggedType.USB -> context.getString(R.string.plugged_usb)
        PluggedType.WIRELESS -> context.getString(R.string.plugged_wireless)
        PluggedType.DOCK -> context.getString(R.string.plugged_dock)
    }

    fun statusLabel(context: Context, status: ChargeStatus): String = when (status) {
        ChargeStatus.CHARGING -> context.getString(R.string.status_charging)
        ChargeStatus.DISCHARGING -> context.getString(R.string.status_discharging)
        ChargeStatus.FULL -> context.getString(R.string.status_full)
        ChargeStatus.NOT_CHARGING -> context.getString(R.string.status_not_charging)
        ChargeStatus.UNKNOWN -> context.getString(R.string.status_unknown)
    }

    fun needsPostNotifPermission(): Boolean = Build.VERSION.SDK_INT >= 33
}
