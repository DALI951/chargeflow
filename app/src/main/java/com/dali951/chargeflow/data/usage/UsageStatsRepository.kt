package com.dali951.chargeflow.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import com.dali951.chargeflow.data.db.ChargeFlowDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

data class AppUsageItem(
    val packageName: String,
    val label: String,
    val activeMs: Long,
    val sharePercent: Double,
    val estimatedDrainMah: Double,
    val percentPerHourWhileInUse: Int?,
)

data class DayUsageSummary(
    val date: LocalDate,
    val totalScreenMs: Long,
    val appCount: Int,
    val apps: List<AppUsageItem>,
)

data class WeeklyUsageData(
    val days: List<DayUsageSummary>, // 7 days ordered oldest -> today
    val today: DayUsageSummary,
    val yesterdayMs: Long,
    val dailyAvgMs: Long,
)

class UsageStatsRepository(
    private val context: Context,
    private val dao: ChargeFlowDao,
) {
    private val iconCache = ConcurrentHashMap<String, Drawable?>()
    private val labelCache = ConcurrentHashMap<String, String>()

    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getAppIcon(packageName: String): Drawable? {
        iconCache[packageName]?.let { return it }
        val d = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
        if (d != null) iconCache[packageName] = d
        return d
    }

    fun getAppLabel(packageName: String): String {
        labelCache[packageName]?.let { return it }
        val pm = context.packageManager
        val label = runCatching {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName.substringAfterLast('.'))
        labelCache[packageName] = label
        return label
    }

    suspend fun loadLast7Days(capacityMah: Int?): WeeklyUsageData = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val todayDate = LocalDate.now(zone)
        val nowMs = System.currentTimeMillis()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

        val days = (6 downTo 0).map { offset ->
            val date = todayDate.minusDays(offset.toLong())
            val startMs = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = if (offset == 0) nowMs else date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

            // Query with a small 2h lookback solely to catch apps already open across midnight
            val rawEvents = readRawEvents(usm, (startMs - 7_200_000L).coerceAtLeast(0L), endMs)
            val perPkgMs = UsageEventAggregator.aggregateWindow(
                events = rawEvents,
                windowStartMs = startMs,
                windowEndMs = endMs,
                excludedPackages = setOf("com.android.systemui"),
            )

            val totalMs = perPkgMs.values.sum()
            val drainRows = dao.getAppDrainForDay(date.toEpochDay()).associateBy { it.packageName }
            val totalMeasuredDayMah = drainRows.values.sumOf { it.measuredDrainMah }

            val items = perPkgMs.entries
                .sortedByDescending { it.value }
                .map { (pkg, activeMs) ->
                    val share = if (totalMs > 0L) (activeMs * 100.0) / totalMs.toDouble() else 0.0
                    val measured = drainRows[pkg]
                    val drainMah = when {
                        measured != null && measured.drainSampleMs >= 15_000L -> {
                            // Scale measured drain rate gently if UsageStats active time is slightly broader
                            val rateMahPerMs = measured.measuredDrainMah / measured.drainSampleMs.toDouble()
                            val extrapolated = rateMahPerMs * activeMs.toDouble()
                            maxOf(measured.measuredDrainMah, extrapolated.coerceAtMost(measured.measuredDrainMah * 3.0))
                        }
                        totalMeasuredDayMah > 0.0 -> totalMeasuredDayMah * (share / 100.0)
                        else -> 0.0
                    }

                    val pctPerHour = if (measured != null && measured.drainSampleMs >= 60_000L && capacityMah != null && capacityMah > 0) {
                        val hours = measured.drainSampleMs / 3_600_000.0
                        val pctUsed = (measured.measuredDrainMah / capacityMah.toDouble()) * 100.0
                        (pctUsed / hours).roundToInt().takeIf { it in 1..99 }
                    } else null

                    AppUsageItem(
                        packageName = pkg,
                        label = getAppLabel(pkg),
                        activeMs = activeMs,
                        sharePercent = share,
                        estimatedDrainMah = drainMah,
                        percentPerHourWhileInUse = pctPerHour,
                    )
                }

            DayUsageSummary(
                date = date,
                totalScreenMs = totalMs,
                appCount = items.size,
                apps = items,
            )
        }

        val nonZeroDays = days.filter { it.totalScreenMs > 0L }
        val avgMs = if (nonZeroDays.isNotEmpty()) {
            nonZeroDays.sumOf { it.totalScreenMs } / nonZeroDays.size
        } else 0L

        WeeklyUsageData(
            days = days,
            today = days.last(),
            yesterdayMs = days.getOrNull(days.size - 2)?.totalScreenMs ?: 0L,
            dailyAvgMs = avgMs,
        )
    }

    private fun readRawEvents(usm: UsageStatsManager, startMs: Long, endMs: Long): List<RawUsageEvent> {
        val list = ArrayList<RawUsageEvent>(256)
        runCatching {
            val ue = usm.queryEvents(startMs, endMs) ?: return emptyList()
            val ev = UsageEvents.Event()
            while (ue.hasNextEvent()) {
                ue.getNextEvent(ev)
                @Suppress("DEPRECATION")
                when (ev.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED,
                    UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                        list += RawUsageEvent(ev.packageName.orEmpty(), ev.timeStamp, isResumed = true)
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED,
                    UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                        list += RawUsageEvent(ev.packageName.orEmpty(), ev.timeStamp, isResumed = false)
                    }
                    UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    UsageEvents.Event.KEYGUARD_SHOWN -> {
                        list += RawUsageEvent("", ev.timeStamp, isResumed = false, isScreenOff = true)
                    }
                }
            }
        }
        return list
    }
}
