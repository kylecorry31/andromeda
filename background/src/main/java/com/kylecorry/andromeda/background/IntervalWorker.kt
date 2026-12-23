package com.kylecorry.andromeda.background

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.kylecorry.andromeda.core.system.Wakelocks
import com.kylecorry.andromeda.core.tryOrDefault
import java.time.Duration
import java.time.LocalDateTime

// TODO: Prevent it from running too frequently
abstract class IntervalWorker(
    context: Context,
    params: WorkerParameters,
    private val wakelockDuration: Duration? = null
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

            Log.d(javaClass.simpleName, "Started")
            try {
                val foregroundInfo = getForegroundInfo(applicationContext)
                if (foregroundInfo != null) {
                    setForeground(foregroundInfo)
                }
                execute(applicationContext)
            } finally {
                // WHY: A cancelled worker should not start again, and the system restarts the workers it interrupts
                if (!isStopped && isEnabled(applicationContext)) {
                    setAlarm(applicationContext, getFrequency(applicationContext))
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

    protected abstract fun getFrequency(context: Context): Duration
    protected abstract suspend fun execute(context: Context)
    protected abstract val uniqueId: Int

    protected open fun getForegroundInfo(context: Context): ForegroundInfo? {
        return null
    }

    protected open fun getScheduler(context: Context): IOneTimeTaskScheduler {
        return OneTimeTaskSchedulerFactory(context).deferrable(this::class.java, uniqueId)
    }

    private fun setAlarm(context: Context, delay: Duration) {
        val scheduler = getScheduler(context)
        scheduler.cancel()
        scheduler.once(delay)
        Log.d(
            javaClass.simpleName,
            "Scheduled the next run for ${LocalDateTime.now().plus(delay)}"
        )
    }
}