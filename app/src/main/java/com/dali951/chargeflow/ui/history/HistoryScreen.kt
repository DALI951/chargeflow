package com.dali951.chargeflow.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.battery.BatterySnapshot
import com.dali951.chargeflow.data.db.BatterySessionEntity
import com.dali951.chargeflow.data.prefs.UserPreferences
import com.dali951.chargeflow.ui.components.CfCard
import com.dali951.chargeflow.ui.theme.cfColors
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private data class DailyChargeBar(
    val date: LocalDate,
    val label: String,
    val chargedPct: Int,
    val sessions: Int,
    val isToday: Boolean,
)

@Composable
fun HistoryScreen(
    snapshot: BatterySnapshot,
    prefs: UserPreferences,
    isDualCell: Boolean,
    activeSession: BatterySessionEntity?,
    completedSessions: List<BatterySessionEntity>,
    onDeleteSession: (Long) -> Unit,
) {
    val colors = MaterialTheme.cfColors
    var rangeDays by remember { mutableStateOf(7) } // 7 = 7D, 30 = 1M
    var selectedBar by remember { mutableStateOf<DailyChargeBar?>(null) }
    var inspectedSession by remember { mutableStateOf<BatterySessionEntity?>(null) }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val cutoffMs = remember(rangeDays, today) {
        today.minusDays((rangeDays - 1).toLong()).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    val chargeInWindow = remember(completedSessions, activeSession, cutoffMs) {
        val list = completedSessions.filter { it.isCharge && it.startTimeMs >= cutoffMs }.toMutableList()
        if (activeSession != null && activeSession.isCharge && activeSession.startTimeMs >= cutoffMs) {
            list += activeSession
        }
        list
    }

    val totalChargedPct = remember(chargeInWindow) { chargeInWindow.sumOf { (it.endLevel - it.startLevel).coerceAtLeast(0) } }
    val estCycles = totalChargedPct / 100.0
    val totalPluggedMs = remember(chargeInWindow) { chargeInWindow.sumOf { it.durationMs() } }
    val avgSpeedPctPerHr = remember(totalChargedPct, totalPluggedMs) {
        val hrs = totalPluggedMs / 3_600_000.0
        if (hrs >= 0.02) (totalChargedPct / hrs).roundToInt() else 0
    }

    val dailyBars = remember(chargeInWindow, rangeDays, today) {
        val grouped = chargeInWindow.groupBy {
            Instant.ofEpochMilli(it.startTimeMs).atZone(zone).toLocalDate()
        }
        ((rangeDays - 1) downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val daySessions = grouped[d].orEmpty()
            val lbl = if (rangeDays == 7) {
                d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US).take(3)
            } else {
                d.dayOfMonth.toString()
            }
            DailyChargeBar(
                date = d,
                label = lbl,
                chargedPct = daySessions.sumOf { (it.endLevel - it.startLevel).coerceAtLeast(0) },
                sessions = daySessions.size,
                isToday = offset == 0,
            )
        }
    }

    val timePattern = if (prefs.use24HourTime) "HH:mm" else "h:mm a"
    val timeFmt = remember(timePattern) { SimpleDateFormat(timePattern, Locale.US) }
    val dateTimeFmt = remember(timePattern) { SimpleDateFormat("$timePattern · d MMM yyyy", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Period Summary Card
        item {
            CfCard {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (rangeDays == 7) stringResource(R.string.this_week) else stringResource(R.string.this_month),
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
                            color = colors.onSurfaceVariant,
                        )
                        val count = chargeInWindow.size
                        Text(
                            text = if (count == 1) "1 SESSION" else "$count SESSIONS",
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp, fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = String.format(Locale.US, "%.1f", estCycles),
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 46.sp, fontFeatureSettings = "tnum"),
                            color = colors.mintVivid,
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = stringResource(R.string.estimated_charge_cycles),
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.0.sp, lineHeight = 16.sp),
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SummaryStat(stringResource(R.string.label_charged), "+$totalChargedPct%")
                        SummaryStat(stringResource(R.string.label_plugged_in), formatHoursMin(totalPluggedMs))
                        SummaryStat(stringResource(R.string.label_avg_speed), "$avgSpeedPctPerHr%/h")
                    }
                }
            }
        }

        // 2. Daily Charging Bar Chart Card (7D / 1M toggle)
        item {
            CfCard {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.daily_charging),
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
                                color = colors.onSurface,
                            )
                            Text(
                                text = selectedBar?.let {
                                    "${it.date.dayOfMonth} ${it.date.month.getDisplayName(TextStyle.SHORT, Locale.US)}: +${it.chargedPct}% (${it.sessions} sessions)"
                                } ?: stringResource(R.string.daily_charging_sub),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = if (selectedBar != null) colors.mintVivid else colors.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RangeTogglePill("7D", selected = rangeDays == 7) {
                                rangeDays = 7; selectedBar = null
                            }
                            RangeTogglePill("1M", selected = rangeDays == 30) {
                                rangeDays = 30; selectedBar = null
                            }
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    val maxPct = (dailyBars.maxOfOrNull { it.chargedPct } ?: 100).coerceAtLeast(10)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(136.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (rangeDays == 7) 10.dp else 2.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            dailyBars.forEachIndexed { idx, bar ->
                                val isSel = selectedBar?.date == bar.date
                                val barColor = when {
                                    isSel || bar.isToday -> colors.mintVivid
                                    bar.chargedPct > 0 -> colors.chartBarMuted
                                    else -> colors.cardElevated
                                }
                                val frac = if (bar.chargedPct > 0) (bar.chargedPct.toFloat() / maxPct).coerceIn(0.16f, 1f) else 0.08f
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable { selectedBar = if (isSel) null else bar },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(if (rangeDays == 7) 20.dp else 6.dp)
                                                .fillMaxHeight(frac)
                                                .clip(RoundedCornerShape(50))
                                                .background(barColor),
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    val showLbl = rangeDays == 7 || idx == 0 || idx == 9 || idx == 19 || idx == 29
                                    Text(
                                        text = if (showLbl) bar.label else "",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = if (bar.isToday || isSel) colors.mintVivid else colors.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Sessions Heading
        item {
            Text(
                text = stringResource(R.string.sessions_heading),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                color = colors.onSurface,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp),
            )
        }

        // 4. Live Active Session Card
        if (activeSession != null) {
            item(key = "active_${activeSession.id}") {
                val isCharge = activeSession.isCharge
                val heroColor = if (isCharge) colors.mintVivid else colors.dischargingPeach
                val delta = snapshot.level - activeSession.startLevel
                val deltaText = if (delta > 0) "+$delta%" else "$delta%"
                CfCard {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (isCharge) stringResource(R.string.charging_now) else stringResource(R.string.discharging_now),
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = "SINCE ${timeFmt.format(Date(activeSession.startTimeMs))}",
                                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.0.sp, fontFeatureSettings = "tnum"),
                                color = colors.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = BatteryFormatters.formatDurationShort(activeSession.durationMs()),
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 44.sp, fontFeatureSettings = "tnum"),
                            color = heroColor,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(deltaText, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontFeatureSettings = "tnum"), color = heroColor)
                                Text(
                                    if (isCharge) stringResource(R.string.gained_label) else stringResource(R.string.lost_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceMuted,
                                )
                            }
                            Column {
                                Text(
                                    "${activeSession.startLevel}% → ${snapshot.level}%",
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontFeatureSettings = "tnum"),
                                    color = colors.onSurface,
                                )
                                Text(stringResource(R.string.battery_level_label), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            }
                            Column {
                                Text(
                                    BatteryFormatters.formatWattage(abs(snapshot.wattageW), 1, signed = false),
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontFeatureSettings = "tnum"),
                                    color = colors.onSurface,
                                )
                                Text(stringResource(R.string.wattage_label), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            }
                        }
                    }
                }
            }
        }

        // 5. Historical Session Cards
        if (completedSessions.isEmpty()) {
            item {
                CfCard {
                    Text(
                        text = "No completed sessions recorded yet. ChargeFlow automatically logs each charging and discharging cycle while monitoring is active.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            items(completedSessions, key = { it.id }) { session ->
                HistoricalSessionCard(
                    session = session,
                    dateTimeFmt = dateTimeFmt,
                    onClick = { inspectedSession = session },
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    inspectedSession?.let { s ->
        SessionDetailDialog(
            session = s,
            isDualCell = isDualCell,
            useFahrenheit = prefs.useFahrenheit,
            dateTimeFmt = dateTimeFmt,
            onDelete = {
                onDeleteSession(s.id)
                inspectedSession = null
            },
            onDismiss = { inspectedSession = null },
        )
    }
}

@Composable
private fun HistoricalSessionCard(
    session: BatterySessionEntity,
    dateTimeFmt: SimpleDateFormat,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val durText = BatteryFormatters.formatDurationLong(session.durationMs())
    val title = if (session.isCharge) "Charged for $durText" else "Discharged in $durText"
    val delta = session.endLevel - session.startLevel
    val deltaLabel = if (delta >= 0) "+$delta%" else "$delta%"
    val barColor = if (session.isCharge) colors.primary else colors.discharging
    val minPct = minOf(session.startLevel, session.endLevel).coerceIn(0, 100) / 100f
    val maxPct = maxOf(session.startLevel, session.endLevel).coerceIn(0, 100) / 100f

    CfCard(onClick = onClick) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.5.sp),
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = deltaLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = colors.primary,
                )
            }
            Spacer(Modifier.height(14.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${session.startLevel}%",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.width(42.dp),
                    )
                    Canvas(modifier = Modifier.weight(1f).height(18.dp)) {
                        val r = size.height / 2f
                        // Full base track
                        drawRoundRect(
                            color = colors.cardElevated,
                            cornerRadius = CornerRadius(r, r),
                        )
                        // Subtle left charge fill up to maxPct
                        if (minPct > 0f) {
                            drawRoundRect(
                                color = colors.navPill,
                                size = Size((size.width * maxPct).coerceAtLeast(size.height), size.height),
                                cornerRadius = CornerRadius(r, r),
                            )
                        }
                        // Highlighted proportional range pill
                        val sx = size.width * minPct
                        val sw = (size.width * (maxPct - minPct)).coerceAtLeast(size.height)
                        val clampedX = sx.coerceAtMost((size.width - sw).coerceAtLeast(0f))
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(clampedX, 0f),
                            size = Size(sw, size.height),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                    Text(
                        text = "${session.endLevel}%",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(42.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        text = if (session.isCharge) stringResource(R.string.plug_in) else stringResource(R.string.plug_out),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = dateTimeFmt.format(Date(session.startTimeMs)),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceMuted,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (session.isCharge) stringResource(R.string.plug_out) else stringResource(R.string.plug_in),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = dateTimeFmt.format(Date(session.endTimeMs ?: session.startTimeMs)),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionDetailDialog(
    session: BatterySessionEntity,
    isDualCell: Boolean,
    useFahrenheit: Boolean,
    dateTimeFmt: SimpleDateFormat,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.cfColors
    val peakV = if (isDualCell && session.peakRawVoltageMv in 2800..4900) session.peakRawVoltageMv * 2 else session.peakRawVoltageMv
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = colors.dialog) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (session.isCharge) "Charging Session" else "Discharging Session",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                DetailRow("Duration", BatteryFormatters.formatDurationLong(session.durationMs()))
                DetailRow("Battery range", "${session.startLevel}% → ${session.endLevel}% (${if (session.deltaLevel >= 0) "+" else ""}${session.deltaLevel}%)")
                DetailRow("Source", if (session.isCharge) session.pluggedType else "Battery")
                DetailRow("Start", dateTimeFmt.format(Date(session.startTimeMs)))
                DetailRow("End", dateTimeFmt.format(Date(session.endTimeMs ?: session.startTimeMs)))
                DetailRow("Avg power", BatteryFormatters.formatWattage(session.displayAvgWattageW(isDualCell), 1, false))
                DetailRow("Peak power", BatteryFormatters.formatWattage(session.displayPeakWattageW(isDualCell), 1, false))
                DetailRow("Peak voltage", BatteryFormatters.formatVoltageV(peakV, 3))
                DetailRow("Temp (avg / max)", "${BatteryFormatters.formatTemp(session.avgTempC, useFahrenheit)} / ${BatteryFormatters.formatTemp(session.maxTempC, useFahrenheit)}")
                if (session.integratedMah > 1.0) {
                    DetailRow("Energy moved", String.format(Locale.US, "%.0f mAh", session.integratedMah))
                }
                session.estimatedCapacityMah?.let { est ->
                    DetailRow("Health estimate", BatteryFormatters.formatMah(est))
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.delete), color = colors.discharging)
                    }
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.close), color = colors.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun RangeTogglePill(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.cfColors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.onSurface else colors.bg.copy(alpha = 0.25f))
            .then(if (!selected) Modifier.border(1.dp, colors.outline, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) colors.bg else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    val colors = MaterialTheme.cfColors
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp), color = colors.onSurfaceMuted)
        Spacer(Modifier.height(3.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = colors.onSurface)
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = MaterialTheme.cfColors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), color = colors.onSurface)
    }
}

private fun formatHoursMin(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0L)
    val h = totalMin / 60L
    val m = totalMin % 60L
    return if (h > 0) String.format(Locale.US, "%d hr %d min", h, m) else String.format(Locale.US, "%d min", m)
}
