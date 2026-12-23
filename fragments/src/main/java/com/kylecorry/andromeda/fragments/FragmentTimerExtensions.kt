package com.kylecorry.andromeda.fragments

import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.kylecorry.luna.time.CoroutineTimer
import java.time.Duration

fun Fragment.interval(
    interval: Long,
    delay: Long = 0L,
    action: suspend () -> Unit
): LifecycleEventObserver {
    return LifecycleTimer(viewLifecycleOwner.lifecycle, action) { it.interval(interval, delay) }
}

fun Fragment.interval(
    interval: Duration,
    delay: Duration = Duration.ZERO,
    action: suspend () -> Unit
): LifecycleEventObserver {
    return interval(interval.toMillis(), delay.toMillis(), action)
}

fun Fragment.once(
    delay: Long = 0L,
    action: suspend () -> Unit
): LifecycleEventObserver {
    return LifecycleTimer(viewLifecycleOwner.lifecycle, action) { it.once(delay) }
}

fun Fragment.once(
    delay: Duration = Duration.ZERO,
    action: suspend () -> Unit
): LifecycleEventObserver {
    return once(delay.toMillis(), action)
}

/**
 * A timer which runs while the lifecycle is resumed, until it is cancelled
 */
internal class LifecycleTimer(
    private val lifecycle: Lifecycle,
    action: suspend () -> Unit,
    private val start: (timer: CoroutineTimer) -> Unit
) : LifecycleEventObserver {

    private val timer = CoroutineTimer(action = action)

    init {
        lifecycle.addObserver(this)
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        if (event == Lifecycle.Event.ON_RESUME) {
            start(timer)
        } else if (event == Lifecycle.Event.ON_PAUSE) {
            timer.stop()
        }
    }

    fun cancel() {
        lifecycle.removeObserver(this)
        timer.stop()
    }
}
