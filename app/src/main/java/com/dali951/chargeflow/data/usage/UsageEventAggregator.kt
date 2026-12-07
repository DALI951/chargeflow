package com.dali951.chargeflow.data.usage

data class RawUsageEvent(
    val packageName: String,
    val timestampMs: Long,
    val isResumed: Boolean, // true = ACTIVITY_RESUMED/MOVE_TO_FOREGROUND, false = PAUSED/STOPPED/SCREEN_NON_INTERACTIVE
    val isScreenOff: Boolean = false,
)

/**
 * Pairs foreground resume/pause UsageEvents clamped cleanly to [windowStartMs, windowEndMs],
 * preventing Android's rolling INTERVAL_DAILY over-counting and negative/midnight-spill bugs.
 */
object UsageEventAggregator {

    fun aggregateWindow(
        events: List<RawUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
        excludedPackages: Set<String> = emptySet(),
    ): Map<String, Long> {
        if (windowEndMs <= windowStartMs || events.isEmpty()) return emptyMap()
        val totals = HashMap<String, Long>()
        val openSince = HashMap<String, Long>()

        val sorted = events.sortedBy { it.timestampMs }
        for (ev in sorted) {
            val t = ev.timestampMs.coerceIn(windowStartMs, windowEndMs)
            if (ev.isScreenOff) {
                for ((pkg, start) in openSince) {
                    val delta = (t - start).coerceAtLeast(0L)
                    if (delta > 0L && pkg !in excludedPackages) {
                        totals[pkg] = (totals[pkg] ?: 0L) + delta
                    }
                }
                openSince.clear()
                continue
            }
            val pkg = ev.packageName
            if (pkg.isBlank()) continue
            if (ev.isResumed) {
                if (!openSince.containsKey(pkg)) {
                    openSince[pkg] = t
                }
            } else {
                val start = openSince.remove(pkg) ?: continue
                val delta = (t - start).coerceAtLeast(0L)
                if (delta > 0L && pkg !in excludedPackages) {
                    totals[pkg] = (totals[pkg] ?: 0L) + delta
                }
            }
        }

        // Close any still-resumed activity cleanly at windowEndMs (e.g., active app or midnight boundary)
        for ((pkg, start) in openSince) {
            val delta = (windowEndMs - start).coerceAtLeast(0L)
            if (delta > 0L && pkg !in excludedPackages) {
                totals[pkg] = (totals[pkg] ?: 0L) + delta
            }
        }

        return totals.filterValues { it >= 1_000L }
    }
}
