package com.kylecorry.andromeda.fragments

import android.app.Activity
import android.app.Application
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.annotation.IdRes
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withStateAtLeast
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.color.DynamicColors
import com.kylecorry.andromeda.core.coroutines.BackgroundMinimumState
import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.core.ui.useLatest
import com.kylecorry.andromeda.core.ui.useLiveData
import com.kylecorry.luna.concurrency.CoroutineQueueRunner
import com.kylecorry.luna.hooks.Hooks
import com.kylecorry.luna.topics.ITopic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

fun Fragment.switchToFragment(
    fragment: Fragment,
    @IdRes holderId: Int,
    addToBackStack: Boolean = false
) {
    parentFragmentManager.commit(true) {
        if (addToBackStack) {
            this.addToBackStack(null)
        }
        this.replace(
            holderId,
            fragment
        )
    }
}

fun DialogFragment.show(fragment: Fragment, tag: String = javaClass.name) {
    show(fragment.requireActivity(), tag)
}

fun DialogFragment.show(activity: FragmentActivity, tag: String = javaClass.name) {
    show(activity.supportFragmentManager, tag)
}

fun BottomSheetDialogFragment.dismissOnPause(fragment: Fragment): LifecycleObserver {
    val observer = object : DefaultLifecycleObserver {
        override fun onPause(owner: LifecycleOwner) {
            dismiss()
        }
    }
    fragment.viewLifecycleOwner.lifecycle.addObserver(observer)
    return observer
}

fun BottomSheetDialogFragment.clearDismissOnPause(fragment: Fragment, observer: LifecycleObserver) {
    fragment.viewLifecycleOwner.lifecycle.removeObserver(observer)
}


fun Fragment.onBackPressed(
    enabled: Boolean = true,
    onBackPressed: OnBackPressedCallback.() -> Unit
): OnBackPressedCallback {
    return requireActivity().onBackPressedDispatcher.addCallback(this, enabled, onBackPressed)
}

fun Activity.useDynamicColors() {
    DynamicColors.applyToActivityIfAvailable(this)
}

fun Application.useDynamicColors() {
    DynamicColors.applyToActivitiesIfAvailable(this)
}

inline fun LifecycleOwner.repeatInBackground(
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    crossinline block: suspend CoroutineScope.() -> Unit
) {
    val minimumState = when (state) {
        BackgroundMinimumState.Resumed -> Lifecycle.State.RESUMED
        BackgroundMinimumState.Started -> Lifecycle.State.STARTED
        BackgroundMinimumState.Created -> Lifecycle.State.CREATED
        BackgroundMinimumState.Any -> Lifecycle.State.CREATED
    }

    lifecycleScope.launch {
        repeatOnLifecycle(minimumState) {
            block()
        }
    }
}

/**
 * Runs a block in the background
 * @param state The minimum state required to run the block
 * @param cancelWhenBelowState True to cancel the block when the state falls below the minimum state
 * @param repeat True to run the block every time the minimum state is reached
 * @param retryWhenInterrupted True to run the block again if it was cancelled because the state fell below the minimum state. The block should be safe to run more than once.
 * @param block The block to run
 */
fun LifecycleOwner.inBackground(
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    repeat: Boolean = false,
    retryWhenInterrupted: Boolean = false,
    block: suspend CoroutineScope.() -> Unit
): Job {
    return lifecycleScope.launch {
        runInState(state, cancelWhenBelowState, repeat, retryWhenInterrupted, block)
    }
}

/**
 * Runs a block once the owner reaches the [state], and returns when the block is done. See [inBackground] for the parameters.
 */
suspend fun LifecycleOwner.runInState(
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    repeat: Boolean = false,
    retryWhenInterrupted: Boolean = false,
    block: suspend CoroutineScope.() -> Unit
) {
    val minimumState = when (state) {
        BackgroundMinimumState.Resumed -> Lifecycle.State.RESUMED
        BackgroundMinimumState.Started -> Lifecycle.State.STARTED
        BackgroundMinimumState.Created -> Lifecycle.State.CREATED
        BackgroundMinimumState.Any -> null
    }

    // If there is no minimum state, just run the block
    if (minimumState == null) {
        coroutineScope(block)
        return
    }

    if (!cancelWhenBelowState) {
        // The block will just run until completion once the state is reached
        waitUntilState(minimumState, throwOnCancel = true)
        coroutineScope(block)
        return
    }

    // The block will be cancelled if the state falls below the minimum state
    // Need to use repeat on lifecycle because there's no better way to do this anymore
    var isComplete = false
    repeatOnLifecycle(minimumState) {
        if (!isComplete) {
            var isInterrupted = false
            try {
                block()
            } catch (e: CancellationException) {
                isInterrupted = !isActive
                throw e
            } finally {
                if (!repeat && !(retryWhenInterrupted && isInterrupted)) {
                    isComplete = true
                    this.cancel()
                }
            }
        }
    }
}

suspend inline fun LifecycleOwner.waitUntilState(
    state: Lifecycle.State,
    throwOnCancel: Boolean = false,
    crossinline block: () -> Unit = {}
) {
    try {
        withStateAtLeast(state) {
            block()
        }
    } catch (e: CancellationException) {
        if (throwOnCancel) {
            throw e
        }
    }
}

fun LifecycleOwner.scheduleStateUpdates(hooks: Hooks) {
    val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            hooks.startStateUpdates()
        } else if (event == Lifecycle.Event.ON_PAUSE) {
            hooks.stopStateUpdates()
        }
    }
    lifecycle.addObserver(observer)
}

// WHY: lifecycleScope runs the block immediately, but work that an effect starts has to wait until the other effects ran
private fun LifecycleOwner.launchInState(
    state: BackgroundMinimumState,
    cancelWhenBelowState: Boolean,
    repeat: Boolean = false,
    retryWhenInterrupted: Boolean = false,
    block: suspend CoroutineScope.() -> Unit
): Job {
    return lifecycleScope.launch(Dispatchers.Main) {
        runInState(state, cancelWhenBelowState, repeat, retryWhenInterrupted, block)
    }
}

/**
 * Runs work that suspends, such as loading or saving data, without blocking the screen.
 *
 * It starts after the first update, and again after each update where the [values] changed. The previous run is always cancelled
 * first, and also when the view is destroyed, so an old run can't finish after a newer one. Use [useBackgroundMemo] if the work
 * loads a value to show.
 *
 * If the screen leaves the [state] before the block finishes, it is cancelled and starts over when the screen returns. The
 * block should be safe to run more than once.
 *
 * Compose: `LaunchedEffect(values) { owner.runInState(state) { block() } }`. Without [runInState], the work also runs while the
 * screen isn't visible.
 * @param values everything the block reads that can change
 * @param state the block waits until the screen is in this state
 * @param cancelWhenBelowState false to let the block finish after the screen leaves the [state], as long as the view exists
 * @param repeat true to also run a block that finished each time the screen returns to the [state]
 * @param block the work to do on the main thread. It only sees values from the update when [values] last changed.
 */
fun ReactiveComponent.useBackgroundEffect(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    repeat: Boolean = false,
    block: suspend CoroutineScope.() -> Unit
) {
    val owner = useLifecycleOwner()
    useEffect(owner, *values) {
        val job = owner.launchInState(
            state,
            cancelWhenBelowState,
            repeat,
            retryWhenInterrupted = true,
            block
        )
        onDispose { job.cancel() }
    }
}

/**
 * A function that starts work which suspends, for use in listeners and effects. Each call starts a new run, and doesn't cancel
 * the ones before it.
 *
 * A run is cancelled when the view is destroyed. Use a scope that lasts longer for work that has to finish, such as saving.
 *
 * Compose: `remember(values) { { scope.launch { owner.runInState(state) { callback() } } } }`, with the scope from
 * `rememberCoroutineScope()`
 * @param values everything the callback reads that can change, since it only sees values from the update when these last changed
 * @param state the callback waits until the screen is in this state
 * @param cancelWhenBelowState false to let the callback finish after the screen leaves the [state]. Otherwise it is cancelled
 * and isn't run again.
 * @return a function that starts the callback and returns its job
 */
fun ReactiveComponent.useBackgroundCallback(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    callback: suspend CoroutineScope.() -> Unit
): () -> Job {
    val owner = useLifecycleOwner()
    return useMemo(owner, *values) { { owner.launchInState(state, cancelWhenBelowState, block = callback) } }
}

fun <R> ReactiveComponent.useBackgroundCallback(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    callback: suspend CoroutineScope.(R) -> Unit
): (R) -> Job {
    val owner = useLifecycleOwner()
    return useMemo(owner, *values) {
        { p1 ->
            owner.launchInState(state, cancelWhenBelowState) {
                callback(p1)
            }
        }
    }
}

fun <R, S> ReactiveComponent.useBackgroundCallback(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    callback: suspend CoroutineScope.(R, S) -> Unit
): (R, S) -> Job {
    val owner = useLifecycleOwner()
    return useMemo(owner, *values) {
        { p1, p2 ->
            owner.launchInState(state, cancelWhenBelowState) {
                callback(p1, p2)
            }
        }
    }
}

fun <R, S, U> ReactiveComponent.useBackgroundCallback(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    callback: suspend CoroutineScope.(R, S, U) -> Unit
): (R, S, U) -> Job {
    val owner = useLifecycleOwner()
    return useMemo(owner, *values) {
        { p1, p2, p3 ->
            owner.launchInState(state, cancelWhenBelowState) {
                callback(p1, p2, p3)
            }
        }
    }
}

fun <R, S, U, V> ReactiveComponent.useBackgroundCallback(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    callback: suspend CoroutineScope.(R, S, U, V) -> Unit
): (R, S, U, V) -> Job {
    val owner = useLifecycleOwner()
    return useMemo(owner, *values) {
        { p1, p2, p3, p4 ->
            owner.launchInState(
                state,
                cancelWhenBelowState,
            ) {
                callback(p1, p2, p3, p4)
            }
        }
    }
}

fun <R, S, U, V, W> ReactiveComponent.useBackgroundCallback(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    callback: suspend CoroutineScope.(R, S, U, V, W) -> Unit
): (R, S, U, V, W) -> Job {
    val owner = useLifecycleOwner()
    return useMemo(owner, *values) {
        { p1, p2, p3, p4, p5 ->
            owner.launchInState(
                state,
                cancelWhenBelowState,
            ) {
                callback(p1, p2, p3, p4, p5)
            }
        }
    }
}

/**
 * The latest value of a flow. The component updates when it changes, and it is only collected while the screen is in the
 * [state].
 *
 * It starts from null again with a new view, such as when returning to the screen. Use [useRetainedFlow] to keep the last value.
 *
 * Compose: `flow.collectAsStateWithLifecycle(null, minActiveState = state)`
 * @param flow must be memoized, since it is collected again when it changes
 * @param state the flow is collected while the screen is in this state
 * @param collectOn where the flow runs
 * @param observeOn where the value is set
 * @return the latest value, or null if there isn't one yet
 */
fun <T> ReactiveComponent.useFlow(
    flow: Flow<T>,
    state: BackgroundMinimumState = BackgroundMinimumState.Started,
    collectOn: CoroutineContext = Dispatchers.Default,
    observeOn: CoroutineContext = Dispatchers.Main
): T? {
    val (value, setValue) = useViewState<T?>(null)
    useCollect(flow, state, collectOn, observeOn, setValue)
    return value
}

/**
 * Like [useFlow], but it keeps the last value for as long as [ReactiveComponent.useState] does. Returning to the screen shows that
 * value until the flow has a new one, so the screen doesn't flash empty.
 *
 * Compose: `flow.onEach { value = it }`, with the value in `retain { mutableStateOf(null) }`, collected like [useFlow]
 * @param flow see [useFlow], and the same for the other parameters. Its values can outlive the view, so they must not hold a view,
 * fragment, or activity.
 * @return the latest value, or null if there hasn't been one yet
 */
fun <T> ReactiveComponent.useRetainedFlow(
    flow: Flow<T>,
    state: BackgroundMinimumState = BackgroundMinimumState.Started,
    collectOn: CoroutineContext = Dispatchers.Default,
    observeOn: CoroutineContext = Dispatchers.Main
): T? {
    val (value, setValue) = useState<T?>(null)
    useCollect(flow, state, collectOn, observeOn, setValue)
    return value
}

private fun <T> ReactiveComponent.useCollect(
    flow: Flow<T>,
    state: BackgroundMinimumState,
    collectOn: CoroutineContext,
    observeOn: CoroutineContext,
    onValue: (T) -> Unit
) {
    useBackgroundEffect(flow, state = state, repeat = true) {
        withContext(collectOn) {
            flow.collect {
                withContext(observeOn) {
                    onValue(it)
                }
            }
        }
    }
}

/**
 * Like the useTopic with a default, but it is null until the topic has a value
 */
fun <T : ITopic, V> ReactiveComponent.useTopic(
    topic: T,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    emitOnStart: Boolean = true,
    collectOn: CoroutineContext = Dispatchers.Default,
    observeOn: CoroutineContext = Dispatchers.Main,
    vararg values: Any?,
    mapper: (T) -> V?
): V? {
    return useTopic(
        topic,
        null,
        state = state,
        emitOnStart = emitOnStart,
        values = values,
        collectOn = collectOn,
        observeOn = observeOn,
        mapper = mapper
    )
}

/**
 * A value read from a topic, such as a sensor. The component updates when the value changes, and the topic is only subscribed to
 * while the screen is in the [state], so the sensor turns off when it isn't.
 *
 * Compose: `topic.flow.map { latestMapper(topic) }`, with the flow in `remember(topic, values)` and the latest mapper from
 * `rememberUpdatedState`, collected like [useFlow]
 * @param topic must be memoized, since it is subscribed to again when it changes
 * @param default returned until the topic publishes, unless [emitOnStart] is true
 * @param state the topic is subscribed to while the screen is in this state
 * @param emitOnStart true to read the topic's current value right away, without waiting for it to publish
 * @param collectOn where the topic is observed and the [mapper] runs
 * @param observeOn where the value is set
 * @param values the topic is read again when these change
 * @param mapper reads the value from the topic. The latest one runs, so it can read any value from the update.
 */
fun <T : ITopic, V> ReactiveComponent.useTopic(
    topic: T,
    default: V,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    emitOnStart: Boolean = true,
    collectOn: CoroutineContext = Dispatchers.Default,
    observeOn: CoroutineContext = Dispatchers.Main,
    vararg values: Any?,
    mapper: (T) -> V
): V {
    val latestMapper = useLatest(mapper)

    val flow = useMemo(topic, *values) {
        topic.flow
            .map { latestMapper.current(topic) }
            .onStart {
                if (emitOnStart) {
                    emit(latestMapper.current(topic))
                }
            }
    }
    return useFlow(
        flow,
        state = state,
        collectOn = collectOn,
        observeOn = observeOn
    ) ?: default
}

/**
 * The latest value of a topic. The component updates when it publishes, and it is only subscribed to while the screen is
 * started.
 *
 * Compose: `topic.asLiveData().observeAsState(default)`, with the LiveData in `remember(topic)`. See [useLiveData].
 * @param default returned until the topic has a value
 */
fun <T : Any> ReactiveComponent.useTopic(
    topic: com.kylecorry.luna.topics.generic.ITopic<T>,
    default: T
): T {
    return useLiveData(useMemo(topic) { topic.asLiveData() }, default)
}

/**
 * The latest value of a topic, or null until there is one. See the useTopic with a default for details.
 */
fun <T : Any> ReactiveComponent.useTopic(topic: com.kylecorry.luna.topics.generic.ITopic<T>): T? {
    return useLiveData(useMemo(topic) { topic.asLiveData() })
}

/**
 * Loads a value without blocking the screen, and updates the component when it is ready.
 *
 * It loads like [useBackgroundEffect]: again when the [values] change, and never with an old result replacing a newer one. The
 * previous value is returned while a new one loads. It starts from null again with a new view, such as when returning to the
 * screen. Use [useRetainedBackgroundMemo] to keep the last value.
 *
 * Compose: `produceState(null, values) { owner.runInState(state) { value = block() } }`
 * @param values everything the block reads that can change
 * @param state see [useBackgroundEffect], and the same for [cancelWhenBelowState]
 * @param block loads the value. It runs on the main thread, so switch to another one for slow work.
 * @return the last value that loaded, or null if none has
 */
fun <T> ReactiveComponent.useBackgroundMemo(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    block: suspend CoroutineScope.() -> T
): T? {
    val (currentState, setCurrentState) = useViewState<T?>(null)

    useBackgroundEffect(
        *values,
        state = state,
        cancelWhenBelowState = cancelWhenBelowState
    ) {
        setCurrentState(block())
    }

    return currentState
}

/**
 * Like [useBackgroundMemo], but it keeps the last value for as long as [ReactiveComponent.useState] does. Returning to the screen
 * shows that value while it loads again, so the screen doesn't flash empty.
 *
 * Compose: `LaunchedEffect(values) { owner.runInState(state) { value = block() } }`, with the value in
 * `retain { mutableStateOf(null) }`
 * @param values see [useBackgroundMemo], and the same for the other parameters. The value can outlive the view, so it must not hold
 * a view, fragment, or activity.
 * @return the last value that loaded, or null if none has
 */
fun <T> ReactiveComponent.useRetainedBackgroundMemo(
    vararg values: Any?,
    state: BackgroundMinimumState = BackgroundMinimumState.Resumed,
    cancelWhenBelowState: Boolean = true,
    block: suspend CoroutineScope.() -> T
): T? {
    val (value, setValue) = useState<T?>(null)
    useBackgroundEffect(
        *values,
        state = state,
        cancelWhenBelowState = cancelWhenBelowState
    ) {
        setValue(block())
    }
    return value
}

/**
 * Runs the latest [callback] when the view is clicked, so it can read any value from the update. It replaces the view's click
 * listener.
 *
 * Compose: `Modifier.clickable { callback() }`, or the `onClick` of the component
 */
fun ReactiveComponent.useClickCallback(view: View, callback: () -> Unit) {
    val latestCallback = useLatest(callback)

    useEffect(view) {
        view.setOnClickListener { latestCallback.current() }
    }
}

/**
 * An argument that the component was opened with, or null if it wasn't given.
 *
 * Compose: none, see [ReactiveComponent.useArguments]
 * @param T has to match the type that was passed, since it isn't checked
 */
fun <T> ReactiveComponent.useArgument(key: String): T? {
    val arguments = useArguments()
    return useMemo(arguments, key) {
        @Suppress("DEPRECATION", "UNCHECKED_CAST")
        arguments.get(key) as? T?
    }
}

/**
 * Runs suspending work one at a time, in order, and off of the main thread. New work is dropped while the queue is full, unless
 * it is given to [CoroutineQueueRunner.replace].
 *
 * The queue lasts as long as the view, but work that is in it isn't cancelled when the view is destroyed.
 *
 * Compose: `remember(queueSize, ignoreExceptions) { CoroutineQueueRunner(queueSize, ignoreExceptions = ignoreExceptions) }`
 * @param queueSize how much work can wait
 * @param ignoreExceptions true if an exception in the work shouldn't be thrown
 */
fun ReactiveComponent.useCoroutineQueue(
    queueSize: Int = 1,
    ignoreExceptions: Boolean = false
): CoroutineQueueRunner {
    return useMemo(queueSize, ignoreExceptions) {
        CoroutineQueueRunner(queueSize, ignoreExceptions = ignoreExceptions)
    }
}
