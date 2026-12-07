package com.dali951.chargeflow.service

import java.util.Calendar
import java.util.Locale

object ScheduleWindow {
    /**
     * Evaluates whether [minuteOfDay] (0..1439) falls inside the quiet window [startMinute, endMinute).
     * Supports overnight wrap (e.g. 22:00 -> 06:00). Equal start & end disables the window.
     */
    fun isHiddenAt(
        minuteOfDay: Int,
        startMinute: Int,
        endMinute: Int,
        enabled: Boolean,
    ): Boolean {
        if (!enabled) return false
        val m = ((minuteOfDay % 1440) + 1440) % 1440
        val s = ((startMinute % 1440) + 1440) % 1440
        val e = ((endMinute % 1440) + 1440) % 1440
        if (s == e) return false
        return if (s < e) {
            m in s until e
        } else {
            m >= s || m < e
        }
    }

    fun currentMinuteOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun formatMinute(minuteOfDay: Int, use24Hour: Boolean): String {
        val norm = ((minuteOfDay % 1440) + 1440) % 1440
        val h = norm / 60
        val m = norm % 60
        return if (use24Hour) {
            String.format(Locale.US, "%02d:%02d", h, m)
        } else {
            val suffix = if (h < 12) "AM" else "PM"
            val h12 = when {
                h == 0 -> 12
                h > 12 -> h - 12
                else -> h
            }
            String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
        }
    }
}
