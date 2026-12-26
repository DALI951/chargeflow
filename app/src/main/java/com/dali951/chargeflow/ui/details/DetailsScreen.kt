package com.dali951.chargeflow.ui.details

import android.os.Build
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.ChargeStatus
import com.dali951.chargeflow.data.battery.DesignCapacityResult
import com.dali951.chargeflow.data.db.AggregatedProfilePoint
import com.dali951.chargeflow.data.db.BatterySampleEntity
import com.dali951.chargeflow.data.db.BatterySessionEntity
import com.dali951.chargeflow.data.db.PowerLevelBucketEntity
import com.dali951.chargeflow.data.prefs.UserPreferences
import com.dali951.chargeflow.ui.components.CfCard
import com.dali951.chargeflow.ui.components.PermissionHelpers
import com.dali951.chargeflow.ui.theme.cfColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MetricDetailType { VOLTAGE, CURRENT, WATTAGE, TEMPERATURE }

@Composable
fun DetailsScreen(
    snapshot: BatterySnapshot,
    prefs: UserPreferences,
    isDualCell: Boolean,
    isServiceRunning: Boolean,
    recentSamples: List<BatterySampleEntity>,
    activeSession: BatterySessionEntity?,
    designCapacity: DesignCapacityResult,
    estimatedCapacityMah: Int?,
    healthPercent: Int?,
    powerBuckets: List<PowerLevelBucketEntity>,
    profilePoints: List<AggregatedProfilePoint>,
    onToggleMonitoring: (Boolean) -> Unit,
    onOpenMetricDetail: (MetricDetailType) -> Unit,
    onOpenHealthInsights: () -> Unit,
    onOpenBatteryLife: () -> Unit,
    onOpenPowerByLevel: () -> Unit,
    onOpenChargingProfile: () -> Unit,
    onOpenBatteryCare: () -> Unit,
    onEditDesignCapacity: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    var showPowerSourceSheet by remember { mutableStateOf(false) }

    val orderedSamples = remember(recentSamples) { recentSamples.sortedBy { it.timestampMs }.takeLast(40) }
    val voltSeries = remember(orderedSamples, isDualCell) { orderedSamples.map { it.displayVoltageMv(isDualCell).toFloat() } }
    val currSeries = remember(orderedSamples) { orderedSamples.map { it.currentMa.toFloat() } }
    val wattSeries = remember(orderedSamples, isDualCell) { orderedSamples.map { it.displayWattageW(isDualCell).toFloat() } }
    val tempSeries = remember(orderedSamples) { orderedSamples.map { it.tempC.toFloat() } }

    val isChargingPositive = snapshot.isCharging || snapshot.isFull
    val accentColor = if (isChargingPositive) colors.primary else colors.discharging
    val pillBg = if (isChargingPositive) colors.navPill.copy(alpha = 0.7f) else colors.dischargingPillBg

    val effectiveCap = estimatedCapacityMah ?: designCapacity.mahOrNull
    val etaMs = remember(snapshot, effectiveCap, activeSession) {
        val avgCur = activeSession?.takeIf { it.sampleCount >= 5 }?.let {
            if (it.isCharge) it.avgAbsCurrentMa else -it.avgAbsCurrentMa
        }
        BatteryFormatters.estimateRemainingMs(snapshot, effectiveCap, avgCur)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 1. Hero radial battery arc
        item {
            HeroBatteryArc(
                levelPrecise = snapshot.levelPrecise,
                statusText = PermissionHelpers.statusLabel(context, snapshot.status).uppercase(Locale.getDefault()),
                milliwattsText = BatteryFormatters.formatMilliwatts(snapshot.wattageW),
                arcColor = accentColor,
                pillBg = pillBg,
            )
        }

        // 2. Monitoring Active banner
        item {
            MonitoringBannerCard(
                active = prefs.monitoringEnabled && isServiceRunning,
                onToggle = { onToggleMonitoring(!(prefs.monitoringEnabled && isServiceRunning)) },
            )
        }

        // 3. 2x4 Live Metric Cards (top 4 with background mini sparklines)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Bolt,
                        iconTint = Color(0xFF8CC5D0),
                        label = stringResource(R.string.label_voltage),
                        value = BatteryFormatters.formatVoltageMv(snapshot.displayVoltageMv),
                        valueColor = colors.onSurface,
                        sparkline = voltSeries,
                        sparkColor = Color(0xFF8CC5D0),
                        onClick = { onOpenMetricDetail(MetricDetailType.VOLTAGE) },
                    )
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Waves,
                        iconTint = colors.onSurfaceVariant,
                        label = stringResource(R.string.label_current),
                        value = BatteryFormatters.formatCurrentMa(snapshot.currentMa, signed = true),
                        valueColor = if (snapshot.currentMa >= 0) colors.primary else colors.discharging,
                        sparkline = currSeries,
                        sparkColor = if (snapshot.currentMa >= 0) colors.primary else colors.discharging,
                        onClick = { onOpenMetricDetail(MetricDetailType.CURRENT) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.BatteryChargingFull,
                        iconTint = colors.onSurfaceVariant,
                        label = stringResource(R.string.label_wattage),
                        value = BatteryFormatters.formatWattage(snapshot.wattageW, decimals = 1, signed = true),
                        valueColor = if (snapshot.wattageW >= 0) colors.primary else colors.discharging,
                        sparkline = wattSeries,
                        sparkColor = if (snapshot.wattageW >= 0) colors.primary else colors.discharging,
                        onClick = { onOpenMetricDetail(MetricDetailType.WATTAGE) },
                    )
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.DeviceThermostat,
                        iconTint = colors.discharging,
                        label = stringResource(R.string.label_temperature),
                        value = BatteryFormatters.formatTemp(snapshot.tempC, prefs.useFahrenheit),
                        valueColor = if (snapshot.tempC >= 40.0) colors.discharging else colors.onSurface,
                        sparkline = tempSeries,
                        sparkColor = colors.tempAmber,
                        onClick = { onOpenMetricDetail(MetricDetailType.TEMPERATURE) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val healthTileVal = when {
                        healthPercent != null -> "$healthPercent%"
                        designCapacity is DesignCapacityResult.NeedsManualEntry -> stringResource(R.string.set_capacity)
                        else -> PermissionHelpers.systemHealthLabel(snapshot.systemHealthCode)
                    }
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Favorite,
                        iconTint = colors.primary,
                        label = stringResource(R.string.label_health),
                        value = healthTileVal,
                        valueColor = if (healthPercent != null) Color(0xFFD5E1A3) else colors.primary,
                        onClick = onOpenHealthInsights,
                    )
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Power,
                        iconTint = colors.onSurfaceVariant,
                        label = stringResource(R.string.label_plugged),
                        value = PermissionHelpers.pluggedLabel(context, snapshot.plugged),
                        valueColor = colors.onSurface,
                        onClick = { showPowerSourceSheet = true },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val capVal = estimatedCapacityMah?.let { BatteryFormatters.formatMah(it) }
                        ?: designCapacity.mahOrNull?.let { BatteryFormatters.formatMah(it) }
                        ?: stringResource(R.string.measuring)
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.BatteryFull,
                        iconTint = colors.onSurfaceVariant,
                        label = stringResource(R.string.label_max_capacity),
                        value = capVal,
                        valueColor = colors.onSurface,
                        onClick = onOpenHealthInsights,
                    )
                    MetricGridCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.AutoMirrored.Rounded.ShowChart,
                        iconTint = colors.onSurfaceVariant,
                        label = stringResource(R.string.label_charge_status),
                        value = PermissionHelpers.statusLabel(context, snapshot.status),
                        valueColor = accentColor,
                        onClick = { showPowerSourceSheet = true },
                    )
                }
            }
        }

        // 4. Estimated Battery Life Card
        item {
            CfCard(onClick = onOpenBatteryLife) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (snapshot.isCharging) stringResource(R.string.estimated_time_to_full)
                            else stringResource(R.string.estimated_battery_life),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    val mainText = when {
                        snapshot.isFull -> "Fully charged"
                        etaMs != null && snapshot.isCharging -> "${BatteryFormatters.formatDurationShort(etaMs)} to full"
                        etaMs != null -> "${BatteryFormatters.formatDurationShort(etaMs)} left"
                        else -> stringResource(R.string.calculating)
                    }
                    Text(
                        text = mainText,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = accentColor,
                    )
                    Spacer(Modifier.height(4.dp))
                    val durText = activeSession?.let { BatteryFormatters.formatDurationShort(it.durationMs()) } ?: "0m"
                    val sub = if (snapshot.isPlugged) "Plugged in for $durText · At current speed"
                    else "On battery for $durText · At the current usage"
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceMuted)
                }
            }
        }

        // 5. Battery Health Card (Unlocked)
        item {
            BatteryHealthCard(
                designCapacity = designCapacity,
                estimatedCapacityMah = estimatedCapacityMah,
                healthPercent = healthPercent,
                onClick = {
                    if (designCapacity is DesignCapacityResult.NeedsManualEntry) onEditDesignCapacity()
                    else onOpenHealthInsights()
                },
            )
        }

        // 6. Charging Power by Level Card (FULLY UNLOCKED, NO BLUR, NO LOCK)
        item {
            ChargingPowerByLevelCard(
                buckets = powerBuckets,
                isDualCell = isDualCell,
                onClick = onOpenPowerByLevel,
            )
        }

        // 7. Charging Profile Card (FULLY UNLOCKED, NO BLUR, NO LOCK)
        item {
            ChargingProfileCard(
                points = profilePoints,
                isDualCell = isDualCell,
                useFahrenheit = prefs.useFahrenheit,
                onClick = onOpenChargingProfile,
            )
        }

        // 8. Battery Care Card
        item {
            CfCard(onClick = onOpenBatteryCare) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.battery_care),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.battery_care_sub),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        }

        // 9. Device Profile Card
        item {
            CfCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.device_profile),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceMuted,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Rounded.PhoneAndroid, null, tint = Color(0xFF8CC5D0), modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = Build.MODEL.orEmpty().ifBlank { "Android Device" },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onSurface,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.manufacturer), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            Spacer(Modifier.height(2.dp))
                            Text(Build.MANUFACTURER.orEmpty(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = colors.onSurface)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.board), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            Spacer(Modifier.height(2.dp))
                            Text(Build.BOARD.orEmpty(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = colors.onSurface)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showPowerSourceSheet) {
        PowerSourceDialog(
            snapshot = snapshot,
            activeSession = activeSession,
            isDualCell = isDualCell,
            onDismiss = { showPowerSourceSheet = false },
        )
    }
}

@Composable
private fun HeroBatteryArc(
    levelPrecise: Double,
    statusText: String,
    milliwattsText: String,
    arcColor: Color,
    pillBg: Color,
) {
    val colors = MaterialTheme.cfColors
    val clamped = levelPrecise.coerceIn(0.0, 100.0)
    val animatedSweep by animateFloatAsState(
        targetValue = (clamped.toFloat() / 100f) * 260f,
        animationSpec = tween(450),
        label = "heroArc",
    )
    val formatted = String.format(Locale.US, "%.2f", clamped)
    val dotIdx = formatted.indexOf('.')
    val wholePart = if (dotIdx >= 0) formatted.substring(0, dotIdx) else formatted
    val fracPart = if (dotIdx >= 0) formatted.substring(dotIdx) else ".00"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.size(218.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 14.dp.toPx()
                val inset = strokePx / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                drawArc(
                    color = colors.cardElevated.copy(alpha = 0.7f),
                    startAngle = 140f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                drawArc(
                    color = arcColor,
                    startAngle = 140f,
                    sweepAngle = animatedSweep.coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = colors.onSurface, fontSize = 42.sp, fontWeight = FontWeight.Bold)) {
                            append(wholePart)
                        }
                        withStyle(SpanStyle(color = colors.onSurface.copy(alpha = 0.82f), fontSize = 22.sp, fontWeight = FontWeight.SemiBold)) {
                            append(fracPart)
                        }
                        withStyle(SpanStyle(color = arcColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)) {
                            append("%")
                        }
                    },
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.8.sp, fontSize = 11.sp),
                    color = colors.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(pillBg)
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = milliwattsText,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = arcColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonitoringBannerCard(
    active: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val pulse = rememberInfiniteTransition(label = "pulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "dotAlpha",
    )

    CfCard {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = alpha)),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (active) "24/7 Background Active" else "Live Monitoring Active",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (active) {
                        "Continuous background logging · Swipe notification to hide"
                    } else {
                        "No persistent notification · Plug-in AOD & live stats active"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceMuted,
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (active) stringResource(R.string.turn_off) else "24/7",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun MetricGridCard(
    modifier: Modifier,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color,
    sparkline: List<Float> = emptyList(),
    sparkColor: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(92.dp)
            .clip(shape)
            .background(colors.card)
            .clickable(onClick = onClick),
    ) {
        if (sparkline.size >= 2) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 34.dp, bottom = 10.dp),
                ) {
                    val minV = sparkline.min()
                    val maxV = sparkline.max()
                    val range = (maxV - minV).takeIf { it > 0.001f } ?: 1f
                    val path = Path()
                    val stepX = size.width / (sparkline.size - 1).coerceAtLeast(1)
                    sparkline.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val norm = if (maxV == minV) 0.5f else (v - minV) / range
                        val y = size.height * (1f - norm.coerceIn(0.05f, 0.95f))
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = sparkColor.copy(alpha = 0.28f),
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = iconTint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.weight(1f))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.7.sp),
                    color = colors.onSurfaceMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = colors.onSurfaceMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun BatteryHealthCard(
    designCapacity: DesignCapacityResult,
    estimatedCapacityMah: Int?,
    healthPercent: Int?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val rating = when {
        healthPercent == null && designCapacity is DesignCapacityResult.NeedsManualEntry ->
            stringResource(R.string.set_capacity)
        healthPercent == null -> stringResource(R.string.health_calibrating)
        healthPercent >= 90 -> stringResource(R.string.health_excellent)
        healthPercent >= 80 -> stringResource(R.string.health_good)
        healthPercent >= 70 -> stringResource(R.string.health_fair)
        else -> stringResource(R.string.health_degraded)
    }
    val ratingColor = when {
        healthPercent == null -> colors.onSurfaceVariant
        healthPercent >= 90 -> colors.mintVivid
        healthPercent >= 80 -> Color(0xFFD5E1A3)
        healthPercent >= 70 -> colors.tempAmber
        else -> colors.discharging
    }

    CfCard(onClick = onClick) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Favorite, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.battery_health),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = healthPercent?.let { "$it%" } ?: "—",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = ratingColor,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = rating,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = ratingColor,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            val sub = when {
                designCapacity is DesignCapacityResult.NeedsManualEntry -> stringResource(R.string.health_needs_design)
                estimatedCapacityMah != null -> stringResource(R.string.health_measured_sub)
                else -> stringResource(R.string.health_calibrating_sub)
            }
            Text(sub, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceMuted)
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.cardElevated)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.label_estimated), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = estimatedCapacityMah?.let { BatteryFormatters.formatMah(it) } ?: "—",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurface,
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(colors.outline),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.label_design), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = designCapacity.mahOrNull?.let { BatteryFormatters.formatMah(it) } ?: stringResource(R.string.set_capacity),
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (designCapacity is DesignCapacityResult.NeedsManualEntry) colors.primary else colors.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun ChargingPowerByLevelCard(
    buckets: List<PowerLevelBucketEntity>,
    isDualCell: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val acMap = remember(buckets) { buckets.filter { it.pluggedType == "AC" }.associateBy { it.bucketIndex } }
    val wirelessMap = remember(buckets) { buckets.filter { it.pluggedType == "WIRELESS" }.associateBy { it.bucketIndex } }
    val usbMap = remember(buckets) { buckets.filter { it.pluggedType == "USB" }.associateBy { it.bucketIndex } }

    CfCard(onClick = onClick) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.BatteryChargingFull, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.charging_power_by_level),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(14.dp))

            PowerBucketSection(title = "AC", map = acMap, isDualCell = isDualCell)
            Spacer(Modifier.height(18.dp))
            PowerBucketSection(title = "Wireless", map = wirelessMap, isDualCell = isDualCell)
            if (usbMap.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                PowerBucketSection(title = "USB", map = usbMap, isDualCell = isDualCell)
            }
            if (acMap.isEmpty() && wirelessMap.isEmpty() && usbMap.isEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Plug in with monitoring active to build your real power-by-level curves.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceMuted,
                )
            }
        }
    }
}

@Composable
fun PowerBucketSection(
    title: String,
    map: Map<Int, PowerLevelBucketEntity>,
    isDualCell: Boolean,
    showCounts: Boolean = false,
) {
    val colors = MaterialTheme.cfColors
    val maxPeak = remember(map, isDualCell) {
        map.values.maxOfOrNull { it.displayPeakW(isDualCell) }?.coerceAtLeast(1.0) ?: 1.0
    }

    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.onSurface)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LegendDot(color = colors.primary, text = stringResource(R.string.legend_avg))
        LegendDot(color = colors.navPill, text = stringResource(R.string.legend_peak))
    }
    Spacer(Modifier.height(10.dp))

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (idx in 0..9) {
                val low = idx * 10
                val high = (idx + 1) * 10
                val b = map[idx]
                val avgW = b?.displayAvgW(isDualCell) ?: 0.0
                val peakW = b?.displayPeakW(isDualCell) ?: 0.0
                val peakFrac = (peakW / maxPeak).toFloat().coerceIn(0f, 1f)
                val avgFrac = (avgW / maxPeak).toFloat().coerceIn(0f, 1f)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = String.format(Locale.US, "%d-%d%%", low, high),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceMuted,
                        modifier = Modifier.width(48.dp),
                    )
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(12.dp),
                    ) {
                        val r = size.height / 2f
                        drawRoundRect(
                            color = colors.cardElevated.copy(alpha = 0.45f),
                            cornerRadius = CornerRadius(r, r),
                        )
                        if (b != null && peakFrac > 0.01f) {
                            drawRoundRect(
                                color = colors.navPill,
                                size = Size((size.width * peakFrac).coerceAtLeast(size.height), size.height),
                                cornerRadius = CornerRadius(r, r),
                            )
                            drawRoundRect(
                                color = colors.primary,
                                size = Size((size.width * avgFrac).coerceAtLeast(size.height * 0.8f), size.height),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    val valueText = if (b != null) {
                        if (showCounts) {
                            String.format(Locale.US, "%.1f / %.1fW (%d)", avgW, peakW, b.sampleCount)
                        } else {
                            String.format(Locale.US, "%.0fW / %.0fW", avgW, peakW)
                        }
                    } else "—"
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (b != null) colors.onSurfaceVariant else colors.onSurfaceMuted,
                        modifier = Modifier.width(if (showCounts) 96.dp else 64.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ChargingProfileCard(
    points: List<AggregatedProfilePoint>,
    isDualCell: Boolean,
    useFahrenheit: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val peakTempPt = remember(points) { points.maxByOrNull { it.avgTempC } }

    CfCard(onClick = onClick) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.ShowChart, null, tint = colors.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.charging_profile),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.Rounded.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendDot(color = colors.mintVivid, text = stringResource(R.string.charging_speed))
                LegendDot(color = colors.tempAmber, text = stringResource(R.string.temperature_word))
            }
            Spacer(Modifier.height(12.dp))

            if (points.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.bg.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Charge with monitoring active to map your speed & temperature profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceMuted,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            } else {
                ChargingProfileCanvas(
                    points = points,
                    isDualCell = isDualCell,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(165.dp),
                )
            }

            if (peakTempPt != null) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.DeviceThermostat,
                        null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Peaks around ${BatteryFormatters.formatTemp(peakTempPt.avgTempC, useFahrenheit)} at ${peakTempPt.levelPercent}% charge",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun ChargingProfileCanvas(
    points: List<AggregatedProfilePoint>,
    isDualCell: Boolean,
    selectedPercent: Int? = null,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.cfColors
    val sorted = remember(points) { points.sortedBy { it.levelPercent } }
    val speedVals = remember(sorted, isDualCell) {
        sorted.map { pt ->
            val mult = if (isDualCell && pt.avgRawVoltageMv in 2800.0..4900.0) 2.0 else 1.0
            (pt.avgRawWattageW * mult).toFloat()
        }
    }
    val tempVals = remember(sorted) { sorted.map { it.avgTempC.toFloat() } }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.bg.copy(alpha = 0.4f)),
            ) {
                val padX = 10.dp.toPx()
                val padY = 14.dp.toPx()
                val w = (size.width - padX * 2f).coerceAtLeast(1f)
                val h = (size.height - padY * 2f).coerceAtLeast(1f)

                // Vertical grid lines at 0, 25, 50, 75, 100
                listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                    val gx = padX + frac * w
                    drawLine(
                        color = colors.outline.copy(alpha = 0.35f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                if (sorted.size < 2) return@Canvas
                val maxSpeed = (speedVals.maxOrNull() ?: 1f).coerceAtLeast(1f) * 1.12f
                val minTemp = ((tempVals.minOrNull() ?: 20f) - 2f)
                val maxTemp = ((tempVals.maxOrNull() ?: 40f) + 2f).coerceAtLeast(minTemp + 2f)

                val speedPath = Path()
                val areaPath = Path()
                val tempPath = Path()

                sorted.forEachIndexed { idx, pt ->
                    val x = padX + (pt.levelPercent / 100f) * w
                    val sy = padY + h * (1f - (speedVals[idx] / maxSpeed).coerceIn(0f, 1f))
                    val ty = padY + h * (1f - ((tempVals[idx] - minTemp) / (maxTemp - minTemp)).coerceIn(0f, 1f))
                    if (idx == 0) {
                        speedPath.moveTo(x, sy)
                        areaPath.moveTo(x, size.height)
                        areaPath.lineTo(x, sy)
                        tempPath.moveTo(x, ty)
                    } else {
                        speedPath.lineTo(x, sy)
                        areaPath.lineTo(x, sy)
                        tempPath.lineTo(x, ty)
                    }
                    if (idx == sorted.lastIndex) {
                        areaPath.lineTo(x, size.height)
                        areaPath.close()
                    }
                }

                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(
                        listOf(colors.mintVivid.copy(alpha = 0.30f), Color.Transparent),
                    ),
                )
                drawPath(
                    path = speedPath,
                    color = colors.mintVivid,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                drawPath(
                    path = tempPath,
                    color = colors.tempAmber,
                    style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                if (selectedPercent != null) {
                    val sx = padX + (selectedPercent.coerceIn(0, 100) / 100f) * w
                    drawLine(
                        color = colors.onSurface.copy(alpha = 0.55f),
                        start = Offset(sx, 0f),
                        end = Offset(sx, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("0%", "25%", "50%", "75%", "100%").forEach { lbl ->
                    Text(lbl, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                }
            }
        }
    }
}

@Composable
fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.cfColors.onSurfaceVariant)
    }
}
