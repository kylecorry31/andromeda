package com.kylecorry.andromeda.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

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

    private fun onMain(action: () -> Unit) = onActivity { action() }

    private fun onActivity(action: (TestActivity) -> Unit) {
        scenario.onActivity { action(it) }
    }

    class TestFragment : ReactiveAndromedaFragment() {
        var updates = 0

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
        ) = View(requireContext())

        override fun onUpdate() {
            super.onUpdate()
            updates++
        }

        fun schedule(interval: Long) = scheduleUpdates(interval)
        fun cancel() = cancelUpdates()
    }
}
