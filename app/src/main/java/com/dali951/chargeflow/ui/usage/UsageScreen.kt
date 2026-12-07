package com.dali951.chargeflow.ui.usage

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dali951.chargeflow.R
import com.dali951.chargeflow.data.battery.BatteryFormatters
import com.dali951.chargeflow.data.usage.AppUsageItem
import com.dali951.chargeflow.data.usage.UsageStatsRepository
import com.dali951.chargeflow.data.usage.WeeklyUsageData
import com.dali951.chargeflow.ui.components.CfCard
import com.dali951.chargeflow.ui.components.PermissionHelpers
import com.dali951.chargeflow.ui.theme.UsageCoral
import com.dali951.chargeflow.ui.theme.UsagePink
import com.dali951.chargeflow.ui.theme.cfColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun UsageScreen(
    usageRepo: UsageStatsRepository,
    effectiveCapacityMah: Int?,
) {
    val colors = MaterialTheme.cfColors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPerm by remember { mutableStateOf(usageRepo.hasUsagePermission()) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var data by remember { mutableStateOf<WeeklyUsageData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var selectedDayIndex by remember { mutableIntStateOf(6) } // 6 = today

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowPerm = usageRepo.hasUsagePermission()
                if (nowPerm != hasPerm || nowPerm) {
                    hasPerm = nowPerm
                    refreshTrigger++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(hasPerm, refreshTrigger, effectiveCapacityMah) {
        if (hasPerm) {
            loading = data == null
            data = usageRepo.loadLast7Days(effectiveCapacityMah)
            loading = false
        }
    }

    if (!hasPerm) {
        Box(
            modifier = Modifier.fillMaxSize().background(colors.bg).padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            CfCard {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.QueryStats, null, tint = colors.primary, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.usage_perm_title), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.usage_perm_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { PermissionHelpers.openUsageAccessSettings(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = Color(0xFF0A240E)),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(stringResource(R.string.grant_access), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        return
    }

    if (loading || data == null) {
        Box(modifier = Modifier.fillMaxSize().background(colors.bg), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = colors.primary)
        }
        return
    }

    val weekly = data!!
    val activeDay = weekly.days.getOrElse(selectedDayIndex) { weekly.today }
    val isShowingToday = selectedDayIndex == weekly.days.lastIndex
    val dayTitle = if (isShowingToday) {
        stringResource(R.string.today_label)
    } else {
        activeDay.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US).uppercase(Locale.US)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Today Summary Card
        item {
            CfCard {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(dayTitle, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp), color = colors.onSurfaceVariant)
                        Text(
                            text = if (activeDay.appCount == 1) "1 APP" else "${activeDay.appCount} APPS",
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp, fontFeatureSettings = "tnum"),
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = BatteryFormatters.formatDurationShort(activeDay.totalScreenMs),
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 44.sp, fontFeatureSettings = "tnum"),
                            color = colors.mintVivid,
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = stringResource(R.string.total_screen_time),
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.0.sp, lineHeight = 16.sp),
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1.2f)) {
                            Text(stringResource(R.string.most_used), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = activeDay.apps.firstOrNull()?.label ?: "—",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.yesterday), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = BatteryFormatters.formatDurationShort(weekly.yesterdayMs),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = colors.onSurface,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.daily_avg), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceMuted)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = BatteryFormatters.formatDurationShort(weekly.dailyAvgMs),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                color = colors.onSurface,
                            )
                        }
                    }
                }
            }
        }

        // 2. 7-Day Screen Time Bar Chart Card
        item {
            CfCard {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.screen_time), style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp), color = colors.onSurface)
                    Text(stringResource(R.string.screen_time_sub), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(22.dp))
                    val maxMs = (weekly.days.maxOfOrNull { it.totalScreenMs } ?: 60_000L).coerceAtLeast(60_000L)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(136.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            weekly.days.forEachIndexed { idx, day ->
                                val selected = idx == selectedDayIndex
                                val frac = if (day.totalScreenMs > 0L) (day.totalScreenMs.toFloat() / maxMs).coerceIn(0.14f, 1f) else 0.08f
                                val barColor = when {
                                    selected -> colors.mintVivid
                                    day.totalScreenMs > 0L -> colors.chartBarMuted
                                    else -> colors.cardElevated
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clickable { selectedDayIndex = idx },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                ) {
                                    Box(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        contentAlignment = Alignment.BottomCenter,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(20.dp)
                                                .fillMaxHeight(frac)
                                                .clip(RoundedCornerShape(50))
                                                .background(barColor),
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US).take(3),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = if (selected) colors.mintVivid else colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. App Breakdown Heading
        item {
            Text(
                text = stringResource(R.string.app_breakdown),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                color = colors.onSurface,
                modifier = Modifier.padding(top = 6.dp, start = 2.dp),
            )
        }

        if (activeDay.apps.isEmpty()) {
            item {
                CfCard {
                    Text(
                        text = "No foreground app activity recorded for this day.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            items(activeDay.apps, key = { it.packageName }) { appItem ->
                AppUsageRowCard(item = appItem, usageRepo = usageRepo)
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun AppUsageRowCard(
    item: AppUsageItem,
    usageRepo: UsageStatsRepository,
) {
    val colors = MaterialTheme.cfColors
    var iconBitmap by remember(item.packageName) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.packageName) {
        iconBitmap = withContext(Dispatchers.IO) {
            usageRepo.getAppIcon(item.packageName)?.toSmallImageBitmap(96)
        }
    }

    val severityColor = when {
        item.sharePercent >= 30.0 -> UsagePink
        item.percentPerHourWhileInUse != null && item.percentPerHourWhileInUse >= 22 -> UsageCoral
        item.sharePercent >= 10.0 -> colors.dischargingPeach
        else -> colors.primary
    }

    CfCard {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(colors.cardElevated),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = iconBitmap
                if (bmp != null) {
                    Image(bitmap = bmp, contentDescription = item.label, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.Android, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = String.format(
                        Locale.US,
                        "Active for %s · %.1f%%",
                        BatteryFormatters.formatDurationLong(item.activeMs),
                        item.sharePercent,
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                item.percentPerHourWhileInUse?.let { rate ->
                    Text(
                        text = "$rate%/h while in use",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.onSurfaceMuted,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                val mahText = if (item.estimatedDrainMah >= 0.5) {
                    String.format(Locale.US, "≈%d mAh", item.estimatedDrainMah.roundToInt())
                } else {
                    String.format(Locale.US, "%.1f%%", item.sharePercent)
                }
                Text(
                    text = mahText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                    color = severityColor,
                )
                Spacer(Modifier.height(8.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val frac = (item.sharePercent / 100.0).toFloat().coerceIn(0.06f, 1f)
                    Canvas(modifier = Modifier.width(68.dp).height(5.dp)) {
                        val r = size.height / 2f
                        drawRoundRect(
                            color = severityColor.copy(alpha = 0.25f),
                            cornerRadius = CornerRadius(r, r),
                        )
                        val fillW = (size.width * frac).coerceAtLeast(size.height)
                        drawRoundRect(
                            color = severityColor,
                            size = Size(fillW, size.height),
                            cornerRadius = CornerRadius(r, r),
                        )
                        // Trailing end dot
                        drawCircle(
                            color = severityColor,
                            radius = r,
                            center = Offset(size.width - r, r),
                        )
                    }
                }
            }
        }
    }
}

private fun Drawable.toSmallImageBitmap(sizePx: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val c = AndroidCanvas(bmp)
    setBounds(0, 0, sizePx, sizePx)
    draw(c)
    return bmp.asImageBitmap()
}
