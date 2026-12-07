package com.dali951.chargeflow.data.usage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageEventAggregatorTest {

    @Test
    fun clampsSessionSpanningMidnightWithoutOverCounting() {
        val midnight = 10_000_000L
        val endOfDay = midnight + 3_600_000L
        val events = listOf(
            // App opened 30 min before midnight, closed 15 min after midnight
            RawUsageEvent("com.example.app", midnight - 1_800_000L, isResumed = true),
            RawUsageEvent("com.example.app", midnight + 900_000L, isResumed = false),
        )
        val result = UsageEventAggregator.aggregateWindow(events, midnight, endOfDay)
        assertEquals(900_000L, result["com.example.app"])
    }

    @Test
    fun ignoresOrphanPauseAndClosesOnScreenOff() {
        val start = 1_000_000L
        val end = 2_000_000L
        val events = listOf(
            RawUsageEvent("com.orphan", start + 5_000L, isResumed = false),
            RawUsageEvent("com.social", start + 10_000L, isResumed = true),
            RawUsageEvent("", start + 70_000L, isResumed = false, isScreenOff = true),
        )
        val result = UsageEventAggregator.aggregateWindow(events, start, end)
        assertTrue("com.orphan" !in result)
        assertEquals(60_000L, result["com.social"])
    }

    @Test
    fun excludesSystemUiAndStillOpenAppClosesAtWindowEnd() {
        val start = 0L
        val end = 120_000L
        val events = listOf(
            RawUsageEvent("com.android.systemui", 0L, isResumed = true),
            RawUsageEvent("com.android.systemui", 50_000L, isResumed = false),
            RawUsageEvent("com.browser", 60_000L, isResumed = true),
        )
        val result = UsageEventAggregator.aggregateWindow(
            events,
            start,
            end,
            excludedPackages = setOf("com.android.systemui"),
        )
        assertEquals(1, result.size)
        assertEquals(60_000L, result["com.browser"])
    }
}
