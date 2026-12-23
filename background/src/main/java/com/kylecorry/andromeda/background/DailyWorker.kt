package com.kylecorry.andromeda.background

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.kylecorry.andromeda.core.system.Wakelocks
import com.kylecorry.andromeda.core.tryOrDefault
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.andromeda.preferences.SharedPreferences
import com.kylecorry.sol.time.Time.toZonedDateTime
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

abstract class DailyWorker(
    context: Context,
    params: WorkerParameters,
    private val tolerance: Duration = Duration.ofMinutes(30),
    private val wakelockDuration: Duration? = null,
    private val getPreferences: (Context) -> IPreferences = { SharedPreferences(it) }
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {

        val wakelock = if (wakelockDuration != null) {
            val wakelockTag = "$uniqueId::interval::wakelock"
            tryOrDefault(null) {
                Wakelocks.get(applicationContext, wakelockTag)
                    ?.also { it.acquire(wakelockDuration.toMillis()) }
            }
        } else {
            null
        }

        try {
            val context = applicationContext

            val now = LocalDateTime.now()
            val preferences = getPreferences(context)
            val schedule = DailySchedule(getScheduledTime(context), tolerance)
            val dateToRun = if (isEnabled(context)) {
                schedule.getDateToRun(now, preferences.getLocalDate(getLastRunKey(context)))
            } else {
                null
            }

            try {
                if (dateToRun != null) {
                    Log.d(javaClass.simpleName, "Executing for $dateToRun")
                    val foregroundInfo = getForegroundInfo(context)
                    if (foregroundInfo != null) {
                        setForeground(foregroundInfo)
                    }
                    execute(context)
                    preferences.putLocalDate(getLastRunKey(context), dateToRun)
                } else {
                    Log.d(
                        javaClass.simpleName,
                        "Not executing because it is outside the window, it already ran, or it is not enabled"
                    )
                }
            } finally {
                // WHY: A cancelled worker should not start again, and the system restarts the workers it interrupts
                if (!isStopped) {
                    setAlarm(context, schedule.getNextRun(now, dateToRun))
                }
            }
        } finally {
            wakelock?.release()
        }

        return Result.success()
    }

    protected open fun isEnabled(context: Context): Boolean {
        return true
    }

    protected abstract fun getScheduledTime(context: Context): LocalTime

    protected open fun getLastRunKey(context: Context): String {
        return "pref_andromeda_daily_worker_last_run_date_$uniqueId"
    }

    protected abstract suspend fun execute(context: Context)
    protected abstract val uniqueId: Int

    protected open fun getForegroundInfo(context: Context): ForegroundInfo? {
        return null
    }

    protected open fun getScheduler(context: Context): IOneTimeTaskScheduler {
        return OneTimeTaskSchedulerFactory(context).deferrable(this::class.java, uniqueId)
    }

    private fun setAlarm(context: Context, time: LocalDateTime) {
        val scheduler = getScheduler(context)
        scheduler.cancel()
        scheduler.once(time.toZonedDateTime().toInstant())
        Log.d(
            javaClass.simpleName,
            "Scheduled the next run for $time"
        )
    }
}