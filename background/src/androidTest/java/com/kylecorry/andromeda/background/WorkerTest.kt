package com.kylecorry.andromeda.background

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.kylecorry.andromeda.preferences.SharedPreferences
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class WorkerTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = SharedPreferences(context)
    private val scheduler = MockScheduler()
    private var started = CountDownLatch(1)

    @Before
    @After
    fun clear() {
        preferences.remove(LAST_RUN)
    }

    @Test
    fun dailyWorkerIsMarkedAsRunAfterItCompletes() = runBlocking {
        var lastRunDuringExecution: LocalDate? = null
        daily { lastRunDuringExecution = preferences.getLocalDate(LAST_RUN) }.doWork()

        assertNull(lastRunDuringExecution)
        assertTrue(preferences.getLocalDate(LAST_RUN) != null)
        assertEquals(1, scheduler.scheduled)
    }

    @Test
    fun failedDailyWorkerIsScheduledButNotMarkedAsRun() {
        val worker = daily { throw IllegalStateException() }

        assertThrows(IllegalStateException::class.java) { runBlocking { worker.doWork() } }

        assertNull(preferences.getLocalDate(LAST_RUN))
        assertEquals(1, scheduler.scheduled)
    }

    @Test
    fun cancelledWorkersAreNotScheduled() {
        val execute: suspend () -> Unit = {
            started.countDown()
            awaitCancellation()
        }
        for (worker in listOf(daily(execute), interval(execute = execute))) {
            started = CountDownLatch(1)
            val result = worker.startWork()
            assertTrue(started.await(5, TimeUnit.SECONDS))
            // This is the order that the WorkManager stops a worker
            worker.stop(0)
            result.cancel(false)
            Thread.sleep(200)
        }

        assertNull(preferences.getLocalDate(LAST_RUN))
        assertEquals(0, scheduler.scheduled)
    }

    @Test
    fun intervalWorkerIsScheduledWhenForegroundFails() {
        val worker = interval(isForegroundAllowed = false) {}

        assertThrows(IllegalStateException::class.java) { runBlocking { worker.doWork() } }

        assertEquals(1, scheduler.scheduled)
    }

    private fun daily(execute: suspend () -> Unit) = build<DailyWorker> { context, params ->
        object : DailyWorker(context, params, Duration.ofHours(13)) {
            override val uniqueId = 1
            override fun getScheduledTime(context: Context): LocalTime = LocalTime.NOON
            override fun getLastRunKey(context: Context) = LAST_RUN
            override fun getScheduler(context: Context) = scheduler
            override suspend fun execute(context: Context) = execute()
        }
    }

    private fun interval(
        isForegroundAllowed: Boolean = true,
        execute: suspend () -> Unit
    ) = build<IntervalWorker> { context, params ->
        object : IntervalWorker(context, params) {
            override val uniqueId = 2
            override fun getFrequency(context: Context): Duration = Duration.ofHours(1)
            override fun getScheduler(context: Context) = scheduler
            override fun getForegroundInfo(context: Context) =
                if (isForegroundAllowed) null else throw IllegalStateException()

            override suspend fun execute(context: Context) = execute()
        }
    }

    private inline fun <reified T : ListenableWorker> build(
        crossinline create: (Context, WorkerParameters) -> T
    ): T {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters
            ) = create(appContext, workerParameters)
        }
        return TestListenableWorkerBuilder.from(context, T::class.java)
            .setWorkerFactory(factory)
            .build()
    }

    private class MockScheduler : IOneTimeTaskScheduler {
        var scheduled = 0
        override fun once(delay: Duration) {
            scheduled++
        }

        override fun once(time: Instant) {
            scheduled++
        }

        override fun start() {}
        override fun cancel() {}
    }

    companion object {
        private const val LAST_RUN = "test_last_run"
    }
}
