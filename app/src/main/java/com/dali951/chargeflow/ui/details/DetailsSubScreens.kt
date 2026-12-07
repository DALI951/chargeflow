package com.dali951.chargeflow.ui.details

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.battery.DesignCapacityResult
import com.dali951.chargeflow.data.db.AggregatedProfilePoint
import com.dali951.chargeflow.data.db.BatterySampleEntity
import com.dali951.chargeflow.data.db.BatterySessionEntity
import com.dali951.chargeflow.data.db.HealthMeasurementEntity
import com.dali951.chargeflow.data.db.PowerLevelBucketEntity
import com.dali951.chargeflow.data.prefs.UserPreferences
import com.dali951.chargeflow.ui.components.CfCard
import com.dali951.chargeflow.ui.components.CfSubTopBar
import com.dali951.chargeflow.ui.components.PermissionHelpers
import com.dali951.chargeflow.ui.theme.cfColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun LiveMetricDetailScreen(
    type: MetricDetailType,
    snapshot: BatterySnapshot,
    samples: List<BatterySampleEntity>,
    isDualCell: Boolean,
    useFahrenheit: Boolean,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val windows = listOf("1m" to 60_000L, "5m" to 300_000L, "15m" to 900_000L, "1h" to 3_600_000L, "24h" to 86_400_000L)
    var selectedWindowIdx by remember { mutableIntStateOf(1) }
    val cutoff = System.currentTimeMillis() - windows[selectedWindowIdx].second
    val filtered = remember(samples, cutoff) { samples.filter { it.timestampMs >= cutoff }.sortedBy { it.timestampMs } }

    val (title, currentText, accent, desc) = when (type) {
        MetricDetailType.VOLTAGE -> Quad(
            "Voltage",
            BatteryFormatters.formatVoltageMv(snapshot.displayVoltageMv),
            Color(0xFF8CC5D0),
            "Live battery terminal potential. Lithium-ion single cells typically operate between 3,400 mV (empty) and 4,350–4,450 mV (full).",
        )
        MetricDetailType.CURRENT -> Quad(
            "Current",
            BatteryFormatters.formatCurrentMa(snapshot.currentMa, signed = true),
            if (snapshot.currentMa >= 0) colors.primary else colors.discharging,
            "Instantaneous net charge flow normalized across OEM kernels. Positive (+) means energy enters the battery; negative (-) means drain.",
        )
        MetricDetailType.WATTAGE -> Quad(
            "Wattage",
            BatteryFormatters.formatWattage(snapshot.wattageW, 2, signed = true),
            if (snapshot.wattageW >= 0) colors.primary else colors.discharging,
            "Power calculated as Voltage × Current. Note that charger adapter rating includes conversion & screen losses before entering the cell.",
        )
        MetricDetailType.TEMPERATURE -> Quad(
            "Temperature",
            BatteryFormatters.formatTemp(snapshot.tempC, useFahrenheit),
            colors.tempAmber,
            "Internal thermistor reading. Ideal operating range is 20–35°C (68–95°F). Sustained heat above 40°C accelerates capacity loss.",
        )
    }

    val series = remember(filtered, type, isDualCell, useFahrenheit) {
        filtered.map { s ->
            when (type) {
                MetricDetailType.VOLTAGE -> s.displayVoltageMv(isDualCell).toFloat()
                MetricDetailType.CURRENT -> s.currentMa.toFloat()
                MetricDetailType.WATTAGE -> s.displayWattageW(isDualCell).toFloat()
                MetricDetailType.TEMPERATURE -> if (useFahrenheit) (s.tempC * 9.0 / 5.0 + 32.0).toFloat() else s.tempC.toFloat()
            }
        }
    }

    fun fmtVal(v: Float): String = when (type) {
        MetricDetailType.VOLTAGE -> String.format(Locale.US, "%d mV", v.roundToInt())
        MetricDetailType.CURRENT -> String.format(Locale.US, "%d mA", v.roundToInt())
        MetricDetailType.WATTAGE -> String.format(Locale.US, "%.2f W", v)
        MetricDetailType.TEMPERATURE -> String.format(Locale.US, "%.1f%s", v, BatteryFormatters.tempUnitSymbol(useFahrenheit))
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        CfSubTopBar(title = title, onBack = onBack)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                CfCard {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("LIVE READING", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = currentText,
                            style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                            color = accent,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            windows.forEachIndexed { idx, (lbl, _) ->
                                val sel = idx == selectedWindowIdx
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (sel) colors.onSurface else colors.cardElevated)
                                        .clickable { selectedWindowIdx = idx }
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(
                                        lbl,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (sel) colors.bg else colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        if (series.size < 2) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.bg.copy(alpha = 0.5f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Collecting live samples…", color = colors.onSurfaceMuted, style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(colors.bg.copy(alpha = 0.45f)),
                                ) {
                                    val pad = 12.dp.toPx()
                                    val w = (size.width - pad * 2f).coerceAtLeast(1f)
                                    val h = (size.height - pad * 2f).coerceAtLeast(1f)
                                    val minV = series.min()
                                    val maxV = series.max()
                                    val span = (maxV - minV).takeIf { it > 0.001f } ?: 1f
                                    val line = Path()
                                    val fill = Path()
                                    val stepX = w / (series.size - 1).coerceAtLeast(1)
                                    series.forEachIndexed { i, v ->
                                        val x = pad + i * stepX
                                        val norm = if (maxV == minV) 0.5f else (v - minV) / span
                                        val y = pad + h * (1f - norm)
                                        if (i == 0) {
                                            line.moveTo(x, y)
                                            fill.moveTo(x, size.height)
                                            fill.lineTo(x, y)
                                        } else {
                                            line.lineTo(x, y)
                                            fill.lineTo(x, y)
                                        }
                                        if (i == series.lastIndex) {
                                            fill.lineTo(x, size.height)
                                            fill.close()
                                        }
                                    }
                                    drawPath(
                                        fill,
                                        Brush.verticalGradient(listOf(accent.copy(alpha = 0.3f), Color.Transparent)),
                                    )
                                    drawPath(line, accent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                        }
                    }
                }
            }
            if (series.isNotEmpty()) {
                item {
                    CfCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            StatCol("MIN", fmtVal(series.min()))
                            StatCol("AVERAGE", fmtVal(series.average().toFloat()))
                            StatCol("MAX", fmtVal(series.max()))
                        }
                    }
                }
            }
            item {
                CfCard {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("About $title", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        Spacer(Modifier.height(6.dp))
                        Text(desc, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                        if (type == MetricDetailType.VOLTAGE && isDualCell) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Dual-cell series mode is active (raw single-cell reading: ${snapshot.rawVoltageMv} mV).",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BatteryHealthInsightsScreen(
    snapshot: BatterySnapshot,
    designCapacity: DesignCapacityResult,
    estimatedCapacityMah: Int?,
    healthPercent: Int?,
    measurements: List<HealthMeasurementEntity>,
    onEditDesignCapacity: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val df = remember { SimpleDateFormat("d MMM yyyy · HH:mm", Locale.US) }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        CfSubTopBar(
            title = stringResource(R.string.battery_health),
            onBack = onBack,
            actions = {
                IconButton(onClick = onEditDesignCapacity) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit design capacity", tint = colors.primary)
                }
            },
        )
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                CfCard {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("ESTIMATED HEALTH", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceMuted)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = healthPercent?.let { "$it%" } ?: "Calibrating",
                            style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
                            color = if ((healthPercent ?: 100) >= 80) colors.mintVivid else colors.tempAmber,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatCol("ESTIMATED", estimatedCapacityMah?.let { BatteryFormatters.formatMah(it) } ?: "—")
                            StatCol("DESIGN", designCapacity.mahOrNull?.let { BatteryFormatters.formatMah(it) } ?: "Not set")
                            StatCol("TECH", snapshot.technology)
                        }
                        Spacer(Modifier.height(12.dp))
                        val sourceNote = when (designCapacity) {
                            is DesignCapacityResult.Known -> when (designCapacity.source) {
                                DesignCapacityResult.Source.MANUAL -> "Design capacity: Manual override (tap pencil to edit)"
                                DesignCapacityResult.Source.POWER_PROFILE -> "Design capacity: Detected from system PowerProfile"
                                DesignCapacityResult.Source.DEVICE_TABLE -> "Design capacity: Matched from device database"
                            }
                            DesignCapacityResult.NeedsManualEntry -> "Tap the pencil icon to enter your rated design capacity (mAh)."
                        }
                        Text(sourceNote, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceMuted)
                        snapshot.hardwareCycleCount?.let { cycles ->
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Hardware cycle count (Android API): $cycles cycles",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = colors.primary,
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    "Qualifying Charge Sessions (+15% min)",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }
            if (measurements.isEmpty()) {
                item {
                    CfCard {
                        Text(
                            "No qualifying charge sessions recorded yet. Charge your phone continuously by at least +15% with monitoring active and ChargeFlow will compute your real cell capacity via Coulomb counting.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                items(measurements, key = { it.id }) { m ->
                    CfCard {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    BatteryFormatters.formatMah(m.estimatedFullMah),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    color = colors.onSurface,
                                )
                                Text(
                                    "+${m.deltaPercent}% (${String.format(Locale.US, "%.0f", m.deltaChargeMah)} mAh added) · ${df.format(Date(m.timestampMs))}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.onSurfaceMuted,
                                )
                            }
                            m.healthPercentAtTime?.let { pct ->
                                Text(
                                    "$pct%",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = colors.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BatteryLifeScreen(
    snapshot: BatterySnapshot,
    activeSession: BatterySessionEntity?,
    effectiveCapacityMah: Int?,
    completedSessions: List<BatterySessionEntity>,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val instantEta = BatteryFormatters.estimateRemainingMs(snapshot, effectiveCapacityMah)
    val sessionAvgCur = activeSession?.takeIf { it.sampleCount >= 3 }?.let {
        if (it.isCharge) it.avgAbsCurrentMa else -it.avgAbsCurrentMa
    }
    val sessionEta = BatteryFormatters.estimateRemainingMs(snapshot, effectiveCapacityMah, sessionAvgCur)

    val histDischargeRatePctPerHr = remember(completedSessions) {
        val dis = completedSessions.filter { !it.isCharge && it.durationMs() >= 600_000L && it.startLevel > it.endLevel }
        if (dis.isEmpty()) null else {
            val totalDrop = dis.sumOf { it.startLevel - it.endLevel }.toDouble()
            val totalHours = dis.sumOf { it.durationMs() } / 3_600_000.0
            if (totalHours > 0.1) totalDrop / totalHours else null
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        CfSubTopBar(title = stringResource(R.string.estimated_battery_life), onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                CfCard {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            if (snapshot.isCharging) "AT CURRENT CHARGE RATE" else "AT CURRENT DISCHARGE RATE",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceMuted,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when {
                                snapshot.isFull -> "Fully charged"
                                instantEta != null -> BatteryFormatters.formatDurationLong(instantEta)
                                else -> "Calculating…"
                            },
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = if (snapshot.isCharging || snapshot.isFull) colors.primary else colors.discharging,
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatCol("LEVEL", "${snapshot.level}%")
                            StatCol("CURRENT", BatteryFormatters.formatCurrentMa(snapshot.currentMa))
                            StatCol("POWER", BatteryFormatters.formatWattage(snapshot.wattageW))
                        }
                    }
                }
            }
            item {
                CfCard {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Estimate Breakdown", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        InfoRow("Session average estimate", sessionEta?.let { BatteryFormatters.formatDurationShort(it) } ?: "Need more samples")
                        InfoRow(
                            "System charge estimate",
                            snapshot.systemChargeTimeRemainingMs?.let { BatteryFormatters.formatDurationShort(it) }
                                ?: if (snapshot.isCharging) "Unavailable on device" else "Not charging",
                        )
                        InfoRow(
                            "Historical avg drain",
                            histDischargeRatePctPerHr?.let { String.format(Locale.US, "%.1f%%/h", it) } ?: "No completed sessions yet",
                        )
                        val combinedEta = histDischargeRatePctPerHr?.takeIf { !snapshot.isCharging && it > 0.2 }?.let { rate ->
                            ((snapshot.level / rate) * 3_600_000.0).toLong()
                        }
                        if (combinedEta != null) {
                            InfoRow("Combined typical remaining", BatteryFormatters.formatDurationShort(combinedEta))
                        }
                        InfoRow("Basis capacity", effectiveCapacityMah?.let { BatteryFormatters.formatMah(it) } ?: "Unknown")
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandedPowerByLevelScreen(
    buckets: List<PowerLevelBucketEntity>,
    isDualCell: Boolean,
    onResetBuckets: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    var tab by remember { mutableStateOf("AC") }
    val sources = listOf("AC", "WIRELESS", "USB")
    val filtered = remember(buckets, tab) { buckets.filter { it.pluggedType == tab }.associateBy { it.bucketIndex } }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        CfSubTopBar(
            title = stringResource(R.string.charging_power_by_level),
            onBack = onBack,
            actions = {
                IconButton(onClick = onResetBuckets) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset", tint = colors.onSurfaceVariant)
                }
            },
        )
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sources.forEach { s ->
                        val label = when (s) {
                            "WIRELESS" -> "Wireless"
                            else -> s
                        }
                        val sel = s == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) colors.onSurface else colors.card)
                                .clickable { tab = s }
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, color = if (sel) colors.bg else colors.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                CfCard {
                    Column(modifier = Modifier.padding(18.dp)) {
                        val label = if (tab == "WIRELESS") "Wireless" else tab
                        PowerBucketSection(title = "$label Charging (Avg / Peak / Samples)", map = filtered, isDualCell = isDualCell, showCounts = true)
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandedChargingProfileScreen(
    allTimePoints: List<AggregatedProfilePoint>,
    chargeSessions: List<BatterySessionEntity>,
    selectedSessionId: Long?,
    sessionPoints: List<AggregatedProfilePoint>,
    isDualCell: Boolean,
    useFahrenheit: Boolean,
    onSelectSession: (Long?) -> Unit,
    onBack: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val activePoints = if (selectedSessionId == null) allTimePoints else sessionPoints
    var scrubbedPercent by remember { mutableStateOf<Int?>(null) }
    var chartWidthPx by remember { mutableStateOf(1f) }
    val df = remember { SimpleDateFormat("d MMM HH:mm", Locale.US) }

    val nearestPoint = remember(activePoints, scrubbedPercent) {
        val pct = scrubbedPercent ?: return@remember null
        activePoints.minByOrNull { abs(it.levelPercent - pct) }
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        CfSubTopBar(title = stringResource(R.string.charging_profile), onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChipPill("All-time Avg", selected = selectedSessionId == null) { onSelectSession(null) }
                    }
                    items(chargeSessions, key = { it.id }) { s ->
                        FilterChipPill(
                            text = "${df.format(Date(s.startTimeMs))} (${s.startLevel}→${s.endLevel}%)",
                            selected = selectedSessionId == s.id,
                        ) { onSelectSession(s.id) }
                    }
                }
            }
            item {
                CfCard {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            LegendDot(colors.mintVivid, stringResource(R.string.charging_speed))
                            LegendDot(colors.tempAmber, stringResource(R.string.temperature_word))
                        }
                        Spacer(Modifier.height(10.dp))
                        if (nearestPoint != null) {
                            val mult = if (isDualCell && nearestPoint.avgRawVoltageMv in 2800.0..4900.0) 2.0 else 1.0
                            val w = nearestPoint.avgRawWattageW * mult
                            val v = (nearestPoint.avgRawVoltageMv * mult).roundToInt()
                            Text(
                                text = "${nearestPoint.levelPercent}%  ·  ${BatteryFormatters.formatWattage(w, 1, false)}  ·  ${BatteryFormatters.formatTemp(nearestPoint.avgTempC, useFahrenheit)}  ·  ${BatteryFormatters.formatVoltageV(v, 2)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = colors.primary,
                            )
                        } else {
                            Text("Touch or drag across the curve to inspect exact readings.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceMuted)
                        }
                        Spacer(Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .onSizeChanged { chartWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                                .pointerInput(activePoints) {
                                    detectTapGestures { off ->
                                        scrubbedPercent = ((off.x / chartWidthPx) * 100f).roundToInt().coerceIn(0, 100)
                                    }
                                }
                                .pointerInput(activePoints) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        scrubbedPercent = ((change.position.x / chartWidthPx) * 100f).roundToInt().coerceIn(0, 100)
                                    }
                                },
                        ) {
                            ChargingProfileCanvas(
                                points = activePoints,
                                isDualCell = isDualCell,
                                selectedPercent = scrubbedPercent,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
            if (activePoints.isNotEmpty()) {
                item {
                    val peakSpeed = activePoints.maxByOrNull { it.avgRawWattageW }!!
                    val peakTemp = activePoints.maxByOrNull { it.avgTempC }!!
                    val mult = if (isDualCell && peakSpeed.avgRawVoltageMv in 2800.0..4900.0) 2.0 else 1.0
                    CfCard {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            InfoRow("Peak charging speed", "${BatteryFormatters.formatWattage(peakSpeed.avgRawWattageW * mult, 1, false)} at ${peakSpeed.levelPercent}%")
                            InfoRow("Peak temperature", "${BatteryFormatters.formatTemp(peakTemp.avgTempC, useFahrenheit)} at ${peakTemp.levelPercent}%")
                            InfoRow("Level buckets covered", "${activePoints.size} / 101%")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BatteryCareGuideScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.cfColors
    val articles = remember {
        listOf(
            "Heat is the #1 accelerator of wear" to "Sustained temperatures above 38–40°C (100–104°F) permanently thicken the SEI layer inside lithium-ion cells, increasing internal resistance and shrinking capacity. Avoid gaming while fast charging, leaving your phone on a car dashboard, or charging under a pillow.",
            "The 20–80% comfort zone" to "Cells undergo the lowest chemical stress between 20% and 80%. You don't need to obsess daily—occasional 0–100% charges are normal—but enabling an 80–85% charging limit alert for routine desk charging noticeably reduces long-term degradation.",
            "High voltage dwell at 100%" to "Leaving a battery sitting at 100% (4.35–4.45V) for hours—especially when warm—causes more wear than the act of charging to 100% itself. Adaptive/scheduled overnight charging solves this by delaying the last 20% until just before wake-up.",
            "Fast charging vs. slow charging" to "Modern USB-PD PPS and OEM fast chargers taper power sharply past 50–70% and throttle when hot. Fast charging itself is safe; only the extra heat it generates wears the cell. If your phone stays under 37°C, fast charging impact is minimal.",
            "Wireless charging inefficiency" to "Inductive charging converts roughly 20–35% of energy into heat compared to ~5–10% on wired PPS. Misaligned coils and thick cases worsen heating. For overnight charging, wired or a cooled stand is gentler on the battery.",
            "Deep discharges below 5%" to "Running completely dead regularly puts copper-dissolution stress on the anode. Partial top-ups (e.g. 40% → 75%) do NOT harm lithium batteries—there is zero \"memory effect\" unlike legacy nickel cells.",
            "Cold charging precautions" to "Below 0°C (32°F), fast charging risks metallic lithium plating inside the cell. Modern BMS circuits block or heavily throttle charging when freezing. Let a cold phone warm indoors before plugging in.",
            "Long-term storage & calibration" to "If storing a spare phone for weeks or months, leave it around 50% charge in a cool, dry place. You never need to repeatedly drain to 0% to 'recondition' a cell—one full 10% → 100% continuous charge every few months only recalibrates the fuel gauge percentage.",
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        CfSubTopBar(title = stringResource(R.string.battery_care), onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(articles) { (title, body) ->
                CfCard {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.primary)
                        Spacer(Modifier.height(6.dp))
                        Text(body, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp), color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun PowerSourceDialog(
    snapshot: BatterySnapshot,
    activeSession: BatterySessionEntity?,
    isDualCell: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val absW = abs(snapshot.wattageW)
    val speedTier = when {
        !snapshot.isPlugged -> "On battery"
        snapshot.isFull -> "Maintenance / trickle"
        absW >= 35.0 -> "Ultra Fast Charging"
        absW >= 20.0 -> "Super Fast Charging"
        absW >= 11.0 -> "Fast Charging"
        absW >= 4.5 -> "Standard Charging"
        else -> "Slow / Trickle Charging"
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.dialog) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Power & Charge Status", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                Spacer(Modifier.height(4.dp))
                InfoRow("Status", PermissionHelpers.statusLabel(context, snapshot.status))
                InfoRow("Power source", PermissionHelpers.pluggedLabel(context, snapshot.plugged))
                InfoRow("Speed tier", speedTier)
                InfoRow("Voltage", BatteryFormatters.formatVoltageV(snapshot.displayVoltageMv, 3))
                InfoRow("Current", BatteryFormatters.formatCurrentMa(snapshot.currentMa))
                InfoRow("Wattage", BatteryFormatters.formatWattage(snapshot.wattageW, 2))
                activeSession?.let {
                    InfoRow("Session peak power", BatteryFormatters.formatWattage(it.displayPeakWattageW(isDualCell), 1, false))
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.close), color = colors.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.cfColors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.onSurface else colors.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.bg else colors.onSurfaceVariant)
    }
}

@Composable
private fun StatCol(label: String, value: String) {
    val colors = MaterialTheme.cfColors
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
        Spacer(Modifier.height(3.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = colors.onSurface)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = MaterialTheme.cfColors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = colors.onSurface)
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
