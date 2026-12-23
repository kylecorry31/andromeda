package com.kylecorry.andromeda.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.kylecorry.luna.topics.Topic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections

class ReactiveAndromedaFragmentTest {

    private val scenario = ActivityScenario.launch(TestActivity::class.java)
    private val fragment = TestFragment()

    @Before
    fun setup() {
        scenario.onActivity {
            it.supportFragmentManager.beginTransaction()
                .add(android.R.id.content, fragment)
                .commitNow()
        }
    }

    @After
    fun teardown() {
        scenario.close()
    }

    @Test
    fun cancelUpdatesStopsTheTimer() {
        onMain {
            fragment.schedule(20)
            fragment.schedule(20)
        }
        assertTrue(waitFor { fragment.updates > 5 })

        onMain { fragment.cancel() }
        val updates = fragment.updates
        Thread.sleep(300)
        assertEquals(updates, fragment.updates)

        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(300)
        // Resuming updates the hooks once
        assertTrue(fragment.updates <= updates + 1)
    }

    @Test
    fun schedulingUpdatesReplacesThePreviousTimer() {
        onMain {
            fragment.schedule(20)
            fragment.schedule(60_000)
        }
        Thread.sleep(500)

        assertTrue("${fragment.updates} updates", fragment.updates <= 2)
    }

    @Test
    fun backgroundMemoIsRetriedAfterAPause() {
        var runs = 0
        val gate = CompletableDeferred<Unit>()
        var value: Int? = null
        fragment.update = {
            value = useBackgroundMemo {
                runs++
                gate.await()
                5
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { runs == 1 })

        scenario.moveToState(Lifecycle.State.STARTED)
        gate.complete(Unit)
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue(waitFor { value == 5 })
        assertEquals(2, runs)

        // It shouldn't run again once complete
        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(200)
        assertEquals(2, runs)
    }

    @Test
    fun replacedBackgroundMemoIsNotRetried() {
        val runs = mutableListOf<Int>()
        var key = 0
        fragment.update = {
            val current = key
            useBackgroundMemo(current) {
                runs.add(current)
                delay(60_000)
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { runs == listOf(0) })

        scenario.moveToState(Lifecycle.State.STARTED)
        key = 1
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue(waitFor { 1 in runs })

        scenario.moveToState(Lifecycle.State.STARTED)
        runs.clear()
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue(waitFor { 1 in runs })
        Thread.sleep(200)
        assertEquals(listOf(1), runs)
    }

    @Test
    fun hooksContinueAfterEffectsAreCleanedUpOnPause() {
        var isActive = false
        val topic = Topic.lazy({ isActive = true }, { isActive = false })
        val gate = CompletableDeferred<Unit>()
        val values = mutableListOf<Int?>(null, null)
        fragment.cleanupOnPause = true
        fragment.update = {
            useTopic(topic) { it.toString() }
            listOf(true, false).forEachIndexed { i, cancelWhenRerun ->
                values[i] = useBackgroundMemo(cancelWhenRerun = cancelWhenRerun) {
                    gate.await()
                    5
                }
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { isActive })

        scenario.moveToState(Lifecycle.State.CREATED)
        assertTrue(waitFor { !isActive })
        gate.complete(Unit)
        scenario.moveToState(Lifecycle.State.RESUMED)

        assertTrue(waitFor { isActive })
        assertTrue("Values: $values", waitFor { values == listOf(5, 5) })
    }

    @Test
    fun interruptedBackgroundActionIsNotRetried() {
        var runs = 0
        onMain {
            fragment.inBackground {
                runs++
                delay(60_000)
            }
        }
        assertTrue(waitFor { runs == 1 })

        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(200)

        assertEquals(1, runs)
    }

    @Test
    fun cancelledBackgroundActionDoesNotRun() {
        var didRun = false
        scenario.moveToState(Lifecycle.State.STARTED)
        onMain {
            fragment.inBackground(cancelWhenBelowState = false) { didRun = true }.cancel()
        }
        onMain {
            fragment.inBackground(cancelWhenBelowState = false) { didRun = true }
        }
        scenario.moveToState(Lifecycle.State.DESTROYED)
        Thread.sleep(200)

        assertEquals(false, didRun)
    }

    @Test
    fun useTopicStopsUsingThePreviousTopic() {
        val active = mutableSetOf<Int>()
        val topics = (0..1).map { Topic.lazy({ active.add(it) }, { active.remove(it) }) }
        var current = 0
        fragment.update = { useTopic(topics[current]) { it.toString() } }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { active == setOf(0) })

        current = 1

        assertTrue("Active: $active", waitFor { active == setOf(1) })
    }

    @Test
    fun useFlowStopsUsingThePreviousFlow() {
        val active = Collections.synchronizedSet(mutableSetOf<Int>())
        val flows = (0..1).map {
            flow {
                active.add(it)
                try {
                    emit(it)
                    awaitCancellation()
                } finally {
                    active.remove(it)
                }
            }
        }
        var current = 0
        fragment.update = { useFlow(flows[current], current) }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { active == setOf(0) })

        current = 1

        assertTrue("Active: $active", waitFor { active == setOf(1) })
    }

    @Test
    fun backgroundEffectIsNotRetriedWhenItCancelsItself() {
        var runs = 0
        fragment.update = {
            useBackgroundEffect {
                runs++
                throw CancellationException()
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { runs == 1 })

        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(200)

        assertEquals(1, runs)
    }

    @Test
    fun observeUsesTheCurrentView() {
        val topic = Topic()
        var events = 0
        fragment.viewCreated = { fragment.observe(topic) { events++ } }
        repeat(3) {
            onActivity {
                it.supportFragmentManager.beginTransaction().detach(fragment).commitNow()
                it.supportFragmentManager.beginTransaction().attach(fragment).commitNow()
            }
        }
        Thread.sleep(200)

        topic.publish()
        Thread.sleep(200)

        assertEquals(1, events)
    }

    private fun onMain(action: () -> Unit) = onActivity { action() }

    private fun onActivity(action: (TestActivity) -> Unit) {
        scenario.onActivity { action(it) }
    }

    class TestFragment : ReactiveAndromedaFragment() {
        var updates = 0
        var update: TestFragment.() -> Unit = {}
        var viewCreated: () -> Unit = {}
        var cleanupOnPause = false

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
        ) = View(requireContext())

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            viewCreated()
        }

        override fun onPause() {
            super.onPause()
            if (cleanupOnPause) {
                cleanupEffects()
            }
        }

        override fun onUpdate() {
            super.onUpdate()
            updates++
            update()
        }

        fun schedule(interval: Long) = scheduleUpdates(interval)
        fun cancel() = cancelUpdates()
    }
}
