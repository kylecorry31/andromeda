package com.kylecorry.andromeda.background

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.andromeda.preferences.SharedPreferences
import com.kylecorry.sol.time.Time.toZonedDateTime
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

abstract class DailyJobReceiver(
    private val tolerance: Duration = Duration.ofMinutes(30),
    private val getPreferences: (Context) -> IPreferences = { SharedPreferences(it) }
) : BroadcastReceiver() {

    private val lock = Any()

    override fun onReceive(context: Context, intent: Intent?) {
        synchronized(lock) {
            val now = LocalDateTime.now()
            val preferences = getPreferences(context)
            val schedule = DailySchedule(getScheduledTime(context), tolerance)
            val dateToRun = if (isEnabled(context)) {
                schedule.getDateToRun(now, preferences.getLocalDate(getLastRunKey(context)))
            } else {
                null
            }

            if (dateToRun != null) {
                Log.d(
                    "ScheduledJobReceiver",
                    "${this::class.java.simpleName} executing for $dateToRun"
                )
                execute(context)
                preferences.putLocalDate(getLastRunKey(context), dateToRun)
            } else {
                Log.d(
                    "ScheduledJobReceiver",
                    "${this::class.java.simpleName} not executing because it is outside the window, it already ran, or it is not enabled"
                )
            }

            setAlarm(context, schedule.getNextRun(now, dateToRun))
        }
    }

    protected abstract fun isEnabled(context: Context): Boolean
    protected abstract fun getScheduledTime(context: Context): LocalTime
    protected abstract fun getLastRunKey(context: Context): String
    protected abstract fun execute(context: Context)
    protected abstract val pendingIntentId: Int

    protected open fun getIntent(context: Context): Intent {
        return Intent(context, this::class.java)
    }

    protected open fun getScheduler(context: Context): IOneTimeTaskScheduler {
        return AlarmTaskScheduler(context) {
            PendingIntent.getBroadcast(
                context,
                pendingIntentId,
                getIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    private fun setAlarm(context: Context, time: LocalDateTime) {
        val scheduler = getScheduler(context)
        scheduler.cancel()
        scheduler.once(time.toZonedDateTime().toInstant())
        Log.d(
            "ScheduledJobReceiver",
            "${this::class.java.simpleName} schedule the next alarm for $time"
        )
    }
}
