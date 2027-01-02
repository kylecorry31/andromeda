package com.kylecorry.andromeda.core.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.annotation.IdRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.luna.hooks.EffectScope
import com.kylecorry.luna.hooks.Ref
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.luna.time.TimerActionBehavior
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.time.Duration
import java.util.UUID
import kotlin.coroutines.CoroutineContext

/**
 * A component, such as a fragment, whose screen is described by an update function that calls hooks.
 *
 * The update function runs each time the component may have changed. Hooks are what let it remember things between those
 * updates: state to show, values that are slow to create, and work that has to start and stop.
 *
 * ```
 * val (count, setCount) = useState(0)
 * val button = useView<Button>(R.id.button)
 *
 * useClickCallback(button) { setCount(count + 1) }
 * useEffect(button, count) { button.text = count.toString() }
 * ```
 *
 * **When it updates:** just before the component is first shown, and on the next frame after state changes. If state changes
 * while the component is stopped, it updates when it starts again. Anything else that is read during the update, such as the
 * time or a permission, doesn't cause an update. Use [useIntervalKey] or [useResumeKey] to read it again.
 *
 * **How long things last:**
 * - [useMemo], [useRef], [useViewState], and [useEffect] last as long as the view
 * - [useState] and [useRetained] also last while the component is on the back stack, and when the activity is recreated, such
 * as when the theme changes. They are lost when Android kills the app.
 *
 * **Rules:** call the same hooks in the same order every update, so never in a condition, loop, or listener. Returning early is
 * fine, since the hooks before it keep their order.
 *
 * The hooks behave like their Compose equivalents, which each one lists, so a screen can move to Compose by replacing what is
 * inside the hooks.
 */
interface ReactiveComponent {
    /**
     * The context to load resources and create views with.
     *
     * Compose: `LocalContext.current`
     */
    fun useAndroidContext(): Context

    /**
     * Runs work that affects something outside of the update, such as changing a view or registering a listener.
     *
     * It runs after the first update, and again after each update where the [values] changed. The cleanup from
     * [EffectScope.onDispose] runs before the next run and when the view is destroyed, but not when the screen pauses. Use
     * [useResumeEffect] for things that should stop while the screen is paused.
     *
     * ```
     * useEffect(sensor) {
     *     sensor.start(listener)
     *     onDispose { sensor.stop(listener) }
     * }
     * ```
     *
     * When several effects change in one update, all of the old ones are cleaned up first, in reverse order. Then the new ones run
     * in the order they are called.
     *
     * Compose: `DisposableEffect(values) { action(); onDispose { } }`
     * @param values everything the action reads that can change. Without any, it runs once for each view.
     * @param action the work to do. It only sees values from the update when [values] last changed.
     */
    fun useEffect(vararg values: Any?, action: EffectScope.() -> Unit)

    /**
     * Creates a value once and returns the same one on later updates, until the [values] change or the view is destroyed.
     *
     * Use it for things which are slow to create or have to stay the same object, such as an adapter or a formatter. The value is
     * created during the update, so don't change views or state in it. Use `useBackgroundMemo` for values that suspend.
     *
     * Compose: `remember(values) { value() }`
     * @param values everything used to create the value that can change
     * @param value creates the value
     */
    fun <T> useMemo(vararg values: Any?, value: () -> T): T

    /**
     * Like [useMemo], but the value lasts as long as [useState] does. Use it for objects that hold what the user was doing, such as a
     * form or a stopwatch, when they should still be there after returning to the screen or changing the theme.
     *
     * Compose: `retain(values) { value() }`
     * @param values the value is created again when these change
     * @param value creates the value. It can outlive the view, so it must not hold a view, fragment, or activity.
     */
    fun <T> useRetained(vararg values: Any?, value: () -> T): T

    /**
     * A value that updates the component when it changes.
     *
     * ```
     * val (isPlaying, setPlaying) = useState(false)
     * ```
     *
     * The setter can be called from any thread, and can be used in listeners and effects without listing it in their values. The
     * new value is returned by the next update, so the value already read in this update stays the same. Setting a value equal to
     * the current one does nothing, so set a new list instead of changing the one it has.
     *
     * Use it for what the user was doing, such as a selected tab. Use [useViewState] for data that can be loaded again.
     *
     * Compose: `val (value, setValue) = retain { mutableStateOf(initialValue) }`
     * @param initialValue only used the first time. It can outlive the view, so it must not hold a view, fragment, or activity,
     * and the same goes for values passed to the setter.
     * @return the current value and its setter
     */
    fun <T> useState(initialValue: T): Pair<T, (T) -> Unit>

    /**
     * Like [useState], but it starts over with a new view, such as when returning to the screen. Use it for a copy of data that
     * is stored somewhere else, so the screen doesn't show an old version of it.
     *
     * Compose: `val (value, setValue) = remember { mutableStateOf(initialValue) }`
     * @param initialValue only used the first time for each view
     * @return the current value and its setter
     */
    fun <T> useViewState(initialValue: T): Pair<T, (T) -> Unit>

    /**
     * Finds a view in the component's layout. It is looked up once for each root view.
     *
     * Compose: none, since there are no views to find. What is done with the view moves into the Compose tree.
     * @throws NullPointerException if there is no view with the [id]
     */
    fun <T> useView(@IdRes id: Int): T

    /**
     * Holds a value that can change without causing an update, such as the previous reading. It starts over with a new view.
     *
     * Use [useLatest] for a listener that is only set once but has to read the latest value.
     *
     * Compose: `remember { Ref(initialValue) }`
     */
    fun <T> useRef(initialValue: T): Ref<T>

    /**
     * The root view of the component's layout.
     *
     * Compose: none, see [useView]
     */
    fun useRootView(): View

    /**
     * The lifecycle of the component's view. It is destroyed with the view, even if the fragment is kept on the back stack.
     *
     * Compose: `LocalLifecycleOwner.current`
     */
    fun useLifecycleOwner(): LifecycleOwner

    /**
     * The arguments that the component was opened with. See `useArgument` to get one of them.
     *
     * Compose: none, since the navigation library passes the arguments to the screen
     */
    fun useArguments(): Bundle

    /**
     * The activity that the component is in.
     *
     * Compose: `LocalActivity.current`, which is null if it isn't in an activity
     */
    fun useActivity(): Activity
}

/**
 * What the action of [useResumeEffect] can do besides its work
 */
class ResumeEffectScope(private val effect: EffectScope) {

    /**
     * @param cleanup runs when the screen pauses, before the effect runs again, or when the view is destroyed
     */
    fun onPauseOrDispose(cleanup: () -> Unit) {
        effect.onDispose(cleanup)
    }
}

/**
 * Holds the [value] from the latest update, so a listener or effect that is only set once can read it. Read [Ref.current] in the
 * listener, and not during the update.
 *
 * ```
 * val latestCount = useLatest(count)
 * useEffect(button) { button.setOnClickListener { save(latestCount.current) } }
 * ```
 *
 * Compose: `rememberUpdatedState(value)`
 */
fun <T> ReactiveComponent.useLatest(value: T): Ref<T> {
    val latest = useRef(value)
    latest.current = value
    return latest
}

/**
 * Returns the same function on later updates, until the [values] change. Use it when something is set up again each time the
 * function it is given changes, such as when the function is one of the values of an effect.
 *
 * Compose: `remember(values) { callback }`. Compose remembers most lambdas on its own, so it is rarely needed there.
 * @param values everything the callback reads that can change, since it only sees values from the update when these last changed
 */
fun <T> ReactiveComponent.useCallback(vararg values: Any?, callback: () -> T): () -> T {
    return useMemo(*values) { callback }
}

fun <R, T> ReactiveComponent.useCallback(vararg values: Any?, callback: (R) -> T): (R) -> T {
    return useMemo(*values) { callback }
}

fun <R, S, T> ReactiveComponent.useCallback(
    vararg values: Any?,
    callback: (R, S) -> T
): (R, S) -> T {
    return useMemo(*values) { callback }
}

fun <R, S, U, T> ReactiveComponent.useCallback(
    vararg values: Any?,
    callback: (R, S, U) -> T
): (R, S, U) -> T {
    return useMemo(*values) { callback }
}

fun <R, S, U, V, T> ReactiveComponent.useCallback(
    vararg values: Any?,
    callback: (R, S, U, V) -> T
): (R, S, U, V) -> T {
    return useMemo(*values) { callback }
}

fun <R, S, U, V, W, T> ReactiveComponent.useCallback(
    vararg values: Any?,
    callback: (R, S, U, V, W) -> T
): (R, S, U, V, W) -> T {
    return useMemo(*values) { callback }
}

/**
 * A string from the app's resources, in the user's language.
 *
 * Compose: `stringResource(resId)`
 */
fun ReactiveComponent.useString(resId: Int): String {
    val context = useAndroidContext()
    return useMemo(context, resId) {
        context.getString(resId)
    }
}

/**
 * A string from the app's resources with its placeholders filled in.
 *
 * Compose: `stringResource(resId, formatArgs)`
 */
fun ReactiveComponent.useString(resId: Int, vararg formatArgs: Any): String {
    val context = useAndroidContext()
    return useMemo(context, resId, *formatArgs) {
        context.getString(resId, *formatArgs)
    }
}

/**
 * Converts density independent pixels to pixels.
 *
 * Compose: `with(LocalDensity.current) { dp.dp.toPx() }`
 */
fun ReactiveComponent.useSizeDp(dp: Float): Float {
    val context = useAndroidContext()
    return useMemo(context, dp) {
        Resources.dp(context, dp)
    }
}

/**
 * Converts scaled pixels, which follow the user's font size, to pixels.
 *
 * Compose: `with(LocalDensity.current) { sp.sp.toPx() }`
 */
fun ReactiveComponent.useSizeSp(sp: Float): Float {
    val context = useAndroidContext()
    return useMemo(context, sp) {
        Resources.sp(context, sp)
    }
}

/**
 * Gets a service that was registered in the [DependencyRegistry].
 *
 * Compose: `remember { DependencyRegistry.get<T>() }`
 */
inline fun <reified T : Any> ReactiveComponent.useService(): T {
    return useMemo {
        DependencyRegistry.get<T>()
    }
}

/**
 * Runs the [action] each time the view's lifecycle reaches the event. The latest action runs, so it can read any value from the
 * update.
 *
 * Use [useResumeEffect] when something started in one event has to be stopped in another.
 *
 * Compose: `LifecycleEventEffect(lifecycleEvent) { action() }`
 * @param lifecycleEvent any event except `ON_DESTROY`. Use [useDestroyEffect] for that.
 * @throws IllegalArgumentException if the event is `ON_DESTROY`
 */
fun ReactiveComponent.useLifecycleEffect(lifecycleEvent: Lifecycle.Event, action: () -> Unit) {
    require(lifecycleEvent != Lifecycle.Event.ON_DESTROY) { "Use useDestroyEffect instead" }
    val owner = useLifecycleOwner()
    val latestAction = useLatest(action)

    useEffect(owner, lifecycleEvent) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == lifecycleEvent) {
                latestAction.current()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

/**
 * Runs work that should only happen while the screen is in use, such as listening to a sensor or keeping the screen on.
 *
 * It runs each time the screen resumes, and again when the [values] change while it is resumed. The cleanup from
 * [ResumeEffectScope.onPauseOrDispose] runs when the screen pauses, before the next run, and when the view is destroyed.
 *
 * ```
 * useResumeEffect(player) {
 *     player.play()
 *     onPauseOrDispose { player.pause() }
 * }
 * ```
 *
 * Compose: `LifecycleResumeEffect(values) { action(); onPauseOrDispose { } }`
 * @param values everything the action reads that can change
 * @param action the work to do. It only sees values from the update when [values] last changed.
 */
fun ReactiveComponent.useResumeEffect(vararg values: Any?, action: ResumeEffectScope.() -> Unit) {
    val owner = useLifecycleOwner()
    useEffect(owner, *values) {
        val resumed = EffectScope()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ResumeEffectScope(resumed).action()
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                resumed.dispose()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            resumed.dispose()
        }
    }
}

/**
 * Runs the latest [action] once, when the view is destroyed. To clean up after an effect, use [EffectScope.onDispose] instead.
 *
 * Compose: `DisposableEffect(Unit) { onDispose { latestAction() } }`, with the latest action from `rememberUpdatedState`
 */
fun ReactiveComponent.useDestroyEffect(action: () -> Unit) {
    val latestAction = useLatest(action)
    useEffect { onDispose { latestAction.current() } }
}

/**
 * Runs the [action] the first time the screen is shown, but not when the user returns to it or the activity is recreated. Use it
 * for things which shouldn't repeat, such as opening a dialog or another app.
 *
 * Compose: `val wasShown = retain { Ref(false) }`, which is checked and set in a `LaunchedEffect(Unit)`
 */
fun ReactiveComponent.useFirstShownEffect(action: () -> Unit) {
    val wasShown = useRetained { Ref(false) }
    useEffect {
        if (!wasShown.current) {
            wasShown.current = true
            action()
        }
    }
}

/**
 * Runs the latest [action] each time the screen pauses, such as to save what was entered.
 *
 * Compose: `LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { action() }`
 */
fun ReactiveComponent.usePauseEffect(action: () -> Unit) {
    useLifecycleEffect(Lifecycle.Event.ON_PAUSE, action)
}

/**
 * The latest value of a LiveData. The component updates when it changes, and it is only observed while the screen is started.
 *
 * Compose: `data.observeAsState(default)`
 * @param data must be memoized, since it is observed again when it changes
 * @param default returned until there is a value
 */
@Suppress("UNCHECKED_CAST")
fun <T> ReactiveComponent.useLiveData(data: LiveData<T>, default: T): T {
    val (value, setValue) = useViewState(useMemo { if (data.isInitialized) data.value as T else default })
    val owner = useLifecycleOwner()

    useEffect(data, owner) {
        val observer = Observer<T> { setValue(it) }
        data.observe(owner, observer)
        onDispose { data.removeObserver(observer) }
    }

    return value
}

/**
 * The latest value of a LiveData, or null until there is one. See the other useLiveData for details.
 */
fun <T> ReactiveComponent.useLiveData(data: LiveData<T>): T? {
    // WHY: LiveData is written in Java, so the compiler can't see that any value it has is also a T?
    @Suppress("UNCHECKED_CAST")
    return useLiveData(data as LiveData<T?>, null)
}

/**
 * Runs the latest [runnable] repeatedly while the screen is resumed, starting when it resumes.
 *
 * Compose: none, but it only uses other hooks so it can stay as it is
 * @param interval milliseconds between runs. The timer restarts when this changes.
 * @param scope runs the timer
 * @param observeOn where the [runnable] runs
 * @param actionBehavior what to do when it is time to run again and the last run isn't finished
 */
fun ReactiveComponent.useTimer(
    interval: Long,
    scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    observeOn: CoroutineContext = Dispatchers.Main,
    actionBehavior: TimerActionBehavior = TimerActionBehavior.Wait,
    runnable: suspend () -> Unit
) {
    val latestRunnable = useLatest(runnable)

    val timer = useMemo {
        CoroutineTimer(scope, observeOn, actionBehavior) {
            latestRunnable.current()
        }
    }

    useResumeEffect(timer, interval) {
        timer.interval(interval)
        onPauseOrDispose { timer.stop() }
    }
}

/**
 * A key that changes each time the screen resumes, except for the first time. Give it to effects and memos that read something
 * which can change while the screen is paused, such as a permission.
 *
 * ```
 * val resumeKey = useResumeKey()
 * val canUseCamera = useMemo(resumeKey) { Permissions.isCameraEnabled(context) }
 * ```
 *
 * Use [useResumeEffect] for work that should also stop when the screen pauses.
 *
 * Compose: none, but it only uses other hooks so it can stay as it is
 */
fun ReactiveComponent.useResumeKey(): Int {
    val (key, setKey) = useViewState(0)
    val hasResumed = useRef(false)
    useLifecycleEffect(Lifecycle.Event.ON_RESUME) {
        if (hasResumed.current) {
            setKey(key + 1)
        }
        hasResumed.current = true
    }
    return key
}

/**
 * A key that changes each time the [interval] passes while the screen is resumed, and when the screen resumes again. Since it
 * causes an update, it also keeps things like the current time up to date.
 *
 * Use the longest interval that works, since every update uses battery.
 *
 * ```
 * val minuteKey = useIntervalKey(Duration.ofMinutes(1))
 * val timeUntilSunset = useMemo(minuteKey, sunset) { Duration.between(Instant.now(), sunset) }
 * ```
 *
 * Compose: none, but it only uses other hooks so it can stay as it is
 */
fun ReactiveComponent.useIntervalKey(interval: Duration): Int {
    val (key, setKey) = useViewState(0)
    val hasStarted = useRef(false)
    useTimer(interval.toMillis()) {
        if (hasStarted.current) {
            setKey(key + 1)
        }
        hasStarted.current = true
    }
    return key
}

/**
 * A key to run effects and memos again on demand, such as to reload data after it was edited.
 *
 * ```
 * val (reloadKey, reload) = useTrigger()
 * val items = useBackgroundMemo(reloadKey) { repo.getAll() }
 * useClickCallback(button) { reload() }
 * ```
 *
 * Compose: none, but it only uses other hooks so it can stay as it is
 * @return the key, and a function that changes it
 */
fun ReactiveComponent.useTrigger(): Pair<String, () -> Unit> {
    val (key, setKey) = useState("")
    val trigger = useCallback<Unit> {
        setKey(UUID.randomUUID().toString())
    }
    return useMemo(key, trigger) { key to trigger }
}
