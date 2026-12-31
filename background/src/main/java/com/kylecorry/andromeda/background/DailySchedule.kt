package com.kylecorry.andromeda.background

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Determines when a daily task should run
 * @param time The time the task is scheduled for
 * @param tolerance The time before and after the scheduled time that the task can run, which may cross midnight
 */
internal class DailySchedule(private val time: LocalTime, private val tolerance: Duration) {

    /**
     * Get the scheduled date that the task should run for now
     * @param now The current time
     * @param lastRun The last scheduled date that the task ran for
     * @return The scheduled date or null if the task should not run now
     */
    fun getDateToRun(now: LocalDateTime, lastRun: LocalDate?): LocalDate? {
        val today = now.toLocalDate()
        // WHY: Tomorrow's window can open before midnight, but waits for today's window to close
        val isTodayOver = now > today.atTime(time) + tolerance
        val dates = listOfNotNull(today.minusDays(1), today, today.plusDays(1).takeIf { isTodayOver })
        return dates.firstOrNull {
            val hasRun = lastRun == it || (it <= today && lastRun == today)
            !hasRun && now >= it.atTime(time) - tolerance && now <= it.atTime(time) + tolerance
        }
    }

    /**
     * Get the next time to schedule the task for
     * @param now The current time
     * @param ranFor The scheduled date that the task is running for, or null if it isn't running
     */
    fun getNextRun(now: LocalDateTime, ranFor: LocalDate?): LocalDateTime {
        val todayRun = now.toLocalDate().atTime(time)
        return when {
            ranFor != null -> ranFor.plusDays(1).atTime(time)
            now < todayRun - tolerance -> todayRun
            else -> todayRun.plusDays(1)
        }
    }
}
