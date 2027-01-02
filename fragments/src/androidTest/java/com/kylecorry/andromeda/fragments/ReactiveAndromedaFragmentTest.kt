package com.kylecorry.andromeda.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.MutableLiveData
import androidx.test.core.app.ActivityScenario
import com.kylecorry.andromeda.core.coroutines.BackgroundMinimumState
import com.kylecorry.andromeda.core.ui.useDestroyEffect
import com.kylecorry.andromeda.core.ui.useFirstShownEffect
import com.kylecorry.andromeda.core.ui.useIntervalKey
import com.kylecorry.andromeda.core.ui.useLatest
import com.kylecorry.andromeda.core.ui.useLiveData
import com.kylecorry.andromeda.core.ui.usePauseEffect
import com.kylecorry.andromeda.core.ui.useResumeEffect
import com.kylecorry.andromeda.core.ui.useResumeKey
import com.kylecorry.luna.hooks.Ref
import com.kylecorry.luna.topics.Topic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.ref.WeakReference
import java.time.Duration
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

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
    fun updatesBeforeItIsFirstShownAndThenOnlyWhenStateChanges() {
        var setCount: (Int) -> Unit = {}
        val shown = UpdatingFragment {
            val (_, setter) = useState(0)
            setCount = setter
        }
        onActivity { it.supportFragmentManager.beginTransaction().replace(android.R.id.content, shown).commitNow() }
        assertEquals(1, shown.updates)

        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(200)
        assertEquals(1, shown.updates)

        onMain {
            setCount(1)
            setCount(2)
        }
        assertTrue(waitFor { shown.updates == 2 })
        Thread.sleep(100)
        assertEquals(2, shown.updates)
    }

    @Test
    fun changesWhileStoppedAreShownOnStart() {
        var setCount: (Int) -> Unit = {}
        var count = 0
        val shown = UpdatingFragment {
            val (value, setter) = useState(0)
            count = value
            setCount = setter
        }
        onActivity { it.supportFragmentManager.beginTransaction().replace(android.R.id.content, shown).commitNow() }
        scenario.moveToState(Lifecycle.State.CREATED)
        onMain { setCount(1) }
        Thread.sleep(100)
        assertEquals(1, shown.updates)

        scenario.moveToState(Lifecycle.State.STARTED)

        assertEquals(1, count)
        assertEquals(2, shown.updates)
    }

    @Test
    fun resumeKeyOnlyChangesWhenTheScreenIsReturnedTo() {
        val keys = mutableListOf<Int>()
        fragment.update = {
            val key = useResumeKey()
            useEffect(key) { keys.add(key) }
        }
        onMain { fragment.schedule(20) }
        Thread.sleep(200)
        assertEquals(listOf(0), onMainResult { keys.toList() })

        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)

        assertTrue(waitFor { keys == listOf(0, 1) })
    }

    @Test
    fun intervalKeyChangesWhileResumed() {
        var key = 0
        val shown = UpdatingFragment { key = useIntervalKey(Duration.ofMillis(50)) }
        onActivity { it.supportFragmentManager.beginTransaction().replace(android.R.id.content, shown).commitNow() }
        assertEquals(0, key)
        assertTrue(waitFor { key >= 3 })

        scenario.moveToState(Lifecycle.State.STARTED)
        Thread.sleep(50)
        val paused = key
        Thread.sleep(200)

        assertEquals(paused, key)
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
    fun topicsAndBackgroundMemosContinueAfterAPause() {
        var isActive = false
        val topic = Topic.lazy({ isActive = true }, { isActive = false })
        val gate = CompletableDeferred<Unit>()
        var value: Int? = null
        fragment.update = {
            useTopic(topic) { it.toString() }
            value = useBackgroundMemo {
                gate.await()
                5
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { isActive })

        scenario.moveToState(Lifecycle.State.CREATED)
        assertTrue(waitFor { !isActive })
        gate.complete(Unit)
        scenario.moveToState(Lifecycle.State.RESUMED)

        assertTrue(waitFor { isActive })
        assertTrue(waitFor { value == 5 })
    }

    @Test
    fun backgroundMemoIgnoresAReplacedRunThatFinishesLast() {
        val gates = List(2) { CompletableDeferred<Unit>() }
        var key = 0
        var value: Int? = null
        fragment.update = {
            val current = key
            value = useBackgroundMemo(current) {
                gates[current].await()
                current
            }
        }
        onMain { fragment.schedule(20) }
        Thread.sleep(100)
        onMain { key = 1 }
        Thread.sleep(100)

        gates[1].complete(Unit)
        assertTrue(waitFor { value == 1 })
        gates[0].complete(Unit)
        Thread.sleep(200)

        assertEquals(1, value)
    }

    @Test
    fun effectsAreNotCleanedUpOnPause() {
        val events = mutableListOf<String>()
        fragment.update = {
            useEffect {
                events.add("started")
                onDispose { events.add("stopped") }
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { events.size == 1 })

        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        Thread.sleep(200)

        assertEquals(listOf("started"), events)
    }

    @Test
    fun resumeEffectsAreCleanedUpOnPauseAndWhenTheValuesChange() {
        val events = mutableListOf<String>()
        var key = 0
        fragment.update = {
            val current = key
            useResumeEffect(current) {
                events.add("started $current")
                onPauseOrDispose { events.add("stopped $current") }
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { events.size == 1 })

        scenario.moveToState(Lifecycle.State.STARTED)
        assertEquals(listOf("started 0", "stopped 0"), events)

        scenario.moveToState(Lifecycle.State.RESUMED)
        assertTrue("Events: $events", waitFor { events == listOf("started 0", "stopped 0", "started 0") })

        onMain { key = 1 }
        assertTrue(waitFor { events.size == 5 })
        assertEquals(listOf("stopped 0", "started 1"), events.takeLast(2))

        onActivity { it.supportFragmentManager.beginTransaction().detach(fragment).commitNow() }
        assertEquals("stopped 1", events.last())
        assertEquals(6, events.size)
    }

    @Test
    fun effectsRunAfterTheUpdateInOrder() {
        val events = mutableListOf<String>()
        var key = 0
        fragment.update = {
            val current = key
            val isNew = useMemo(current) { Ref(true) }
            useEffect(current) {
                events.add("first $current")
                onDispose { events.add("cleanup first $current") }
            }
            useEffect(current) {
                events.add("second $current")
                onDispose { events.add("cleanup second $current") }
            }
            if (isNew.current) {
                events.add("update $current")
                isNew.current = false
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { events.size == 3 })
        assertEquals(listOf("update 0", "first 0", "second 0"), events)

        onMain { key = 1 }

        assertTrue(waitFor { events.size == 8 })
        assertEquals(
            listOf("update 1", "cleanup second 0", "cleanup first 0", "first 1", "second 1"),
            events.takeLast(5)
        )
    }

    @Test
    fun backgroundEffectsStartAfterTheOtherEffects() {
        val events = Collections.synchronizedList(mutableListOf<String>())
        fragment.update = {
            useBackgroundEffect { events.add("background") }
            useEffect { events.add("effect") }
        }
        onMain { fragment.schedule(20) }

        assertTrue(waitFor { events.toList() == listOf("effect", "background") })
    }

    @Test
    fun settingAnEqualStateKeepsTheOriginalValue() {
        val original = listOf(1)
        var shown: List<Int>? = null
        var setItems: (List<Int>) -> Unit = {}
        fragment.update = {
            val (items, setter) = useState(original)
            shown = items
            setItems = setter
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { shown != null })

        onMain { setItems(original.toMutableList()) }
        Thread.sleep(100)

        assertSame(original, shown)
    }

    @Test
    fun destroyEffectsRunTheLatestActionWithTheView() {
        val events = mutableListOf<Int>()
        var key = 0
        fragment.update = {
            val current = key
            useDestroyEffect { events.add(current) }
        }
        onMain { fragment.schedule(20) }
        Thread.sleep(100)
        onMain { key = 1 }
        Thread.sleep(100)
        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals(emptyList<Int>(), events)

        recreateView()

        assertEquals(listOf(1), events)
    }

    @Test
    fun pauseEffectsRunTheLatestActionOnce() {
        val events = mutableListOf<Int>()
        var key = 0
        fragment.update = {
            val current = key
            usePauseEffect { events.add(current) }
        }
        onMain { fragment.schedule(20) }
        Thread.sleep(100)
        onMain { key = 1 }
        Thread.sleep(100)

        scenario.moveToState(Lifecycle.State.STARTED)

        assertEquals(listOf(1), events)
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
        fragment.update = { useFlow(flows[current]) }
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

    @Test
    fun releasesTheViewWhenItIsDestroyed() {
        var view: WeakReference<View>? = null
        fragment.update = {
            val root = useRootView()
            view = WeakReference(root)
            val holder = useMemo(root) { ViewHolder(root) }
            useEffect(holder, 1) { holder.view.alpha = 1f }
            useEffect(root) { onDispose { root.alpha = 0f } }
            useBackgroundEffect(root, repeat = true) { root.alpha = 1f }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { view != null })
        Thread.sleep(100)

        onActivity { it.supportFragmentManager.beginTransaction().detach(fragment).commitNow() }

        assertTrue(waitFor {
            Runtime.getRuntime().gc()
            view?.get() == null
        })
    }

    @Test
    fun effectsMemosAndRefsStartOverForANewView() {
        val runs = mutableListOf<String>()
        fragment.update = {
            val visits = useRef(0)
            useMemo { runs.add("memo") }
            useEffect {
                visits.current++
                runs.add("effect ${visits.current}")
            }
            useEffect { onDispose { runs.add("cleanup") } }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { runs.size == 2 })

        recreateView()

        assertTrue(waitFor { runs.size >= 5 })
        assertEquals(listOf("memo", "effect 1", "cleanup", "memo", "effect 1"), runs)
    }

    @Test
    fun keepsStateAndRetainedValuesForANewView() {
        var created = 0
        var shown: Pair<Int, Int>? = null
        fragment.update = {
            val (count, setCount) = useState(0)
            val retained = useRetained { ++created }
            useEffect { setCount(count + 1) }
            shown = count to retained
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { shown == 1 to 1 })

        recreateView()

        assertTrue(waitFor { shown == 2 to 1 })
    }

    @Test
    fun backgroundEffectsStopWithTheViewAndRunAgainForANewOne() {
        val events = Collections.synchronizedList(mutableListOf<String>())
        fragment.update = {
            useBackgroundEffect(state = BackgroundMinimumState.Any, cancelWhenBelowState = false) {
                events.add("started")
                try {
                    awaitCancellation()
                } finally {
                    events.add("stopped")
                }
            }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { events.size == 1 })

        recreateView()

        assertTrue(waitFor { events.size >= 3 })
        assertEquals(listOf("started", "stopped", "started"), events.toList())
    }

    @Test
    fun keepsStateAndRetainedValuesWhenTheActivityIsRecreated() {
        onActivity {
            it.supportFragmentManager.beginTransaction().add(android.R.id.content, CountingFragment(), "counting").commitNow()
        }
        onMain { counting(it).setCount(5) }
        assertTrue(waitFor { onMainResult { counting(it).count } == 5 })
        val original = onMainResult { counting(it) }
        val retained = original.retained

        scenario.recreate()

        assertTrue(waitFor { onMainResult { counting(it).count } == 5 })
        val recreated = onMainResult { counting(it) }
        assertNotSame(original, recreated)
        assertSame(retained, recreated.retained)
        assertNotSame(original.memo, recreated.memo)

        // A setter from before, such as in work that is finishing, still updates the screen
        onMain { original.setCount(6) }
        assertTrue(waitFor { onMainResult { counting(it).count } == 6 })
    }

    @Test
    fun startsOverForANewFragment() {
        repeat(2) { i ->
            val counter = CountingFragment()
            onActivity { it.supportFragmentManager.beginTransaction().replace(android.R.id.content, counter).commitNow() }
            assertTrue(waitFor { counter.count == 0 })
            onMain { counter.setCount(i + 1) }
            assertTrue(waitFor { counter.count == i + 1 })
        }
    }

    @Test
    fun stateChangesUpdateTheScreenWhileItIsVisibleButPaused() {
        var shown: Int? = null
        var setCount: (Int) -> Unit = {}
        fragment.update = {
            val (count, setter) = useState(0)
            shown = count
            setCount = setter
        }
        onMain { fragment.schedule(60_000) }
        scenario.moveToState(Lifecycle.State.STARTED)
        assertTrue(waitFor { shown == 0 })
        Thread.sleep(100)

        onMain { setCount(1) }

        assertTrue(waitFor { shown == 1 })
    }

    @Test
    fun loadedDataStartsOverForANewView() {
        var loads = 0
        var shown: Int? = null
        fragment.update = {
            shown = useBackgroundMemo { if (loads++ == 0) 1 else awaitCancellation() }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { shown == 1 })

        recreateView()

        assertTrue(waitFor { loads == 2 })
        assertEquals(null, onMainResult { shown })
    }

    @Test
    fun retainedDataIsShownUntilItLoadsAgainForANewView() {
        var loads = 0
        val gate = CompletableDeferred<Unit>()
        val shown = mutableListOf<Int?>()
        fragment.update = {
            val value = useRetainedBackgroundMemo {
                loads++
                if (loads == 2) gate.await()
                loads
            }
            if (shown.isEmpty() || shown.last() != value) shown.add(value)
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { onMainResult { shown.lastOrNull() } == 1 })
        onMain { shown.clear() }

        recreateView()
        assertTrue(waitFor { onMainResult { loads } == 2 })
        assertEquals(listOf<Int?>(1), onMainResult { shown.toList() })
        gate.complete(Unit)

        assertTrue(waitFor { onMainResult { shown.toList() } == listOf<Int?>(1, 2) })
    }

    @Test
    fun retainedFlowIsShownUntilItHasANewValueForANewView() {
        val collections = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        val source = flow {
            val collection = collections.incrementAndGet()
            if (collection == 2) gate.await()
            emit(collection)
            awaitCancellation()
        }
        val shown = mutableListOf<Int?>()
        fragment.update = {
            val value = useRetainedFlow(source)
            if (shown.isEmpty() || shown.last() != value) shown.add(value)
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { onMainResult { shown.lastOrNull() } == 1 })
        onMain { shown.clear() }

        recreateView()
        assertTrue(waitFor { collections.get() == 2 })
        assertEquals(listOf<Int?>(1), onMainResult { shown.toList() })
        gate.complete(Unit)

        assertTrue(waitFor { onMainResult { shown.toList() } == listOf<Int?>(1, 2) })
    }

    @Test
    fun firstShownEffectDoesNotRepeatForANewView() {
        val events = mutableListOf<String>()
        fragment.update = {
            useFirstShownEffect { events.add("first shown") }
            useEffect { events.add("shown") }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { onMainResult { events.size } == 2 })

        recreateView()

        assertTrue(waitFor { onMainResult { events.size } >= 3 })
        assertEquals(listOf("first shown", "shown", "shown"), onMainResult { events.toList() })
    }

    @Test
    fun latestIsReadByAnEffectThatRanBefore() {
        var key = 0
        var read: () -> Int = { -1 }
        fragment.update = {
            val latest = useLatest(key)
            useEffect { read = { latest.current } }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { onMainResult { read() } == 0 })

        onMain { key = 1 }

        assertTrue(waitFor { onMainResult { read() } == 1 })
    }

    @Test
    fun liveDataStartsWithTheValueItHas() {
        val data = MutableLiveData<Int>()
        val shown = mutableListOf<Int>()
        onMain { data.value = 1 }
        fragment.update = { shown.add(useLiveData(data, 0)) }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { shown.isNotEmpty() })

        assertEquals(1, onMainResult { shown.first() })
    }

    @Test
    fun clicksAndTopicsUseTheLatestCallback() {
        val clicks = mutableListOf<Int>()
        val topic = Topic()
        var key = 0
        var value: Int? = null
        fragment.update = {
            val current = key
            useClickCallback(useRootView()) { clicks.add(current) }
            value = useTopic(topic) { current }
        }
        onMain { fragment.schedule(20) }
        assertTrue(waitFor { value == 0 })
        onMain { key = 1 }
        Thread.sleep(100)

        onMain { fragment.requireView().performClick() }
        topic.publish()

        assertEquals(listOf(1), clicks)
        assertTrue(waitFor { value == 1 })
    }

    @Test
    fun backgroundCallbacksStopWithTheView() {
        val events = Collections.synchronizedList(mutableListOf<String>())
        var start: () -> Unit = {}
        fragment.update = {
            val callback = useBackgroundCallback {
                events.add("started")
                try {
                    awaitCancellation()
                } finally {
                    events.add("stopped")
                }
            }
            start = { callback() }
        }
        onMain { fragment.schedule(20) }
        Thread.sleep(100)
        onMain { start() }
        assertTrue(waitFor { events.size == 1 })

        recreateView()

        assertTrue(waitFor { events.toList() == listOf("started", "stopped") })
    }

    private fun counting(activity: TestActivity): CountingFragment {
        return activity.supportFragmentManager.findFragmentByTag("counting") as CountingFragment
    }

    private fun <T> onMainResult(action: (TestActivity) -> T): T {
        var result: Result<T>? = null
        onActivity { result = runCatching { action(it) } }
        return result!!.getOrThrow()
    }

    private fun recreateView() {
        onActivity { it.supportFragmentManager.beginTransaction().detach(fragment).commitNow() }
        onActivity { it.supportFragmentManager.beginTransaction().attach(fragment).commitNow() }
        onMain { fragment.schedule(20) }
    }

    private class ViewHolder(val view: View)

    private fun onMain(action: (TestActivity) -> Unit) = onActivity(action)

    private fun onActivity(action: (TestActivity) -> Unit) {
        scenario.onActivity { action(it) }
    }

    class CountingFragment : ReactiveAndromedaFragment() {
        var count: Int? = null
        var setCount: (Int) -> Unit = {}
        var retained: Any? = null
        var memo: Any? = null

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
        ) = View(requireContext())

        override fun onUpdate() {
            val (value, setValue) = useState(0)
            count = value
            setCount = setValue
            retained = useRetained { Any() }
            memo = useMemo { Any() }
        }
    }

    class UpdatingFragment(private val update: UpdatingFragment.() -> Unit = {}) : ReactiveAndromedaFragment() {
        var updates = 0

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
        ) = View(requireContext())

        override fun onUpdate() {
            updates++
            update()
        }
    }

    class TestFragment : ReactiveAndromedaFragment() {
        var update: TestFragment.() -> Unit = {}
        var viewCreated: () -> Unit = {}

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
        ) = View(requireContext())

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            viewCreated()
        }

        private var requestUpdate: () -> Unit = {}

        override fun onUpdate() {
            val (count, setCount) = useViewState(0)
            requestUpdate = { setCount(count + 1) }
            update()
        }

        /**
         * Updates now and after each [interval], until the view is destroyed
         */
        fun schedule(interval: Long) {
            val view = view ?: return
            requestUpdate()
            view.postDelayed({ if (view == this.view) schedule(interval) }, interval)
        }
    }
}
