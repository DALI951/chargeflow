package com.dali951.chargeflow.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleWindowTest {

    @Test
    fun disabledScheduleNeverHides() {
        assertFalse(ScheduleWindow.isHiddenAt(23 * 60, 22 * 60, 6 * 60, enabled = false))
    }

    @Test
    fun equalBoundsTreatedAsInactive() {
        assertFalse(ScheduleWindow.isHiddenAt(0, 0, 0, enabled = true))
        assertFalse(ScheduleWindow.isHiddenAt(12 * 60, 12 * 60, 12 * 60, enabled = true))
    }

    @Test
    fun daytimeWindowInclusiveStartExclusiveEnd() {
        val start = 9 * 60
        val end = 17 * 60
        assertFalse(ScheduleWindow.isHiddenAt(start - 1, start, end, true))
        assertTrue(ScheduleWindow.isHiddenAt(start, start, end, true))
        assertTrue(ScheduleWindow.isHiddenAt(13 * 60, start, end, true))
        assertFalse(ScheduleWindow.isHiddenAt(end, start, end, true))
    }

    @Test
    fun overnightWrap22To06HandlesMidnight() {
        val start = 22 * 60
        val end = 6 * 60
        assertFalse(ScheduleWindow.isHiddenAt(21 * 60 + 59, start, end, true))
        assertTrue(ScheduleWindow.isHiddenAt(22 * 60, start, end, true))
        assertTrue(ScheduleWindow.isHiddenAt(23 * 60 + 59, start, end, true))
        assertTrue(ScheduleWindow.isHiddenAt(0, start, end, true))
        assertTrue(ScheduleWindow.isHiddenAt(5 * 60 + 59, start, end, true))
        assertFalse(ScheduleWindow.isHiddenAt(6 * 60, start, end, true))
    }

    @Test
    fun formatsMinutesIn24And12HourWesternDigits() {
        assertEquals("22:00", ScheduleWindow.formatMinute(22 * 60, use24Hour = true))
        assertEquals("10:00 PM", ScheduleWindow.formatMinute(22 * 60, use24Hour = false))
        assertEquals("12:05 AM", ScheduleWindow.formatMinute(5, use24Hour = false))
    }
}
