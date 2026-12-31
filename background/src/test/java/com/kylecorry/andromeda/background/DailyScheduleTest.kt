package com.kylecorry.andromeda.background

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DailyScheduleTest {

    private val yesterday = LocalDate.of(2026, 1, 1)
    private val today = LocalDate.of(2026, 1, 2)
    private val tomorrow = LocalDate.of(2026, 1, 3)

    @Test
    fun runsOncePerDayWithinTheWindow() {
        val time = LocalTime.of(12, 0)
        assertRun(time, now = "11:29", lastRun = yesterday, expectedDate = null, next = today)
        assertRun(time, now = "11:30", lastRun = yesterday, expectedDate = today, next = tomorrow)
        assertRun(time, now = "12:00", lastRun = null, expectedDate = today, next = tomorrow)
        assertRun(time, now = "12:30", lastRun = yesterday, expectedDate = today, next = tomorrow)
        assertRun(time, now = "12:31", lastRun = yesterday, expectedDate = null, next = tomorrow)
        assertRun(time, now = "12:00", lastRun = today, expectedDate = null, next = tomorrow)
        // The clock moved backwards
        assertRun(time, now = "12:00", lastRun = tomorrow, expectedDate = today, next = tomorrow)
    }

    @Test
    fun runsAfterMidnight() {
        val time = LocalTime.of(22, 0)
        val tolerance = Duration.ofHours(6)
        val dayBefore = yesterday.minusDays(1)
        assertRun(time, "00:05", dayBefore, yesterday, today, tolerance)
        assertRun(time, "04:00", null, yesterday, today, tolerance)
        assertRun(time, "04:01", dayBefore, null, today, tolerance)
        assertRun(time, "00:05", yesterday, null, today, tolerance)
        assertRun(time, "16:00", yesterday, today, tomorrow, tolerance)
    }

    @Test
    fun doesNotRunForYesterdayAfterRunningToday() {
        val time = LocalTime.of(12, 0)
        assertRun(time, "11:00", today, null, tomorrow, Duration.ofHours(23))
    }

    @Test
    fun runsBeforeMidnightForATimeJustAfterIt() {
        val time = LocalTime.of(0, 15)
        val tolerance = Duration.ofHours(1)
        assertRun(time, "23:14", today, null, tomorrow, tolerance)
        assertRun(time, "23:45", today, tomorrow, tomorrow.plusDays(1), tolerance)
        assertRun(time, "23:45", tomorrow, null, tomorrow, tolerance)
    }

    private fun assertRun(
        time: LocalTime,
        now: String,
        lastRun: LocalDate?,
        expectedDate: LocalDate?,
        next: LocalDate,
        tolerance: Duration = Duration.ofMinutes(30)
    ) {
        val schedule = DailySchedule(time, tolerance)
        val currentTime = LocalDateTime.of(today, LocalTime.parse(now))
        val date = schedule.getDateToRun(currentTime, lastRun)
        assertEquals("$now, last run $lastRun", expectedDate, date)
        assertEquals(next.atTime(time), schedule.getNextRun(currentTime, date))
    }
}
