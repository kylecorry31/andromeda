package com.kylecorry.andromeda.fragments

import android.content.pm.ApplicationInfo
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.kylecorry.luna.hooks.ComponentHooks
import com.kylecorry.luna.hooks.RetainedHooks

/**
 * Creates the hooks of a fragment, and runs [onUpdate] before the fragment is shown and on the next frame after state changes.
 * Call this in the fragment's onCreate, and [ComponentHooks.reset] when its view is destroyed.
 */
internal fun Fragment.createHooks(onUpdate: () -> Unit): ComponentHooks {
    lateinit var hooks: ComponentHooks
    val updateIfNeeded = {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && hooks.needsUpdate) {
            hooks.update(onUpdate)
        }
    }
    val frame = FrameCallback(updateIfNeeded)
    hooks = ComponentHooks(
        ViewModelProvider(this)[RetainedHooksViewModel::class.java].hooks,
        isOrderChecked = requireContext().applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
        onUpdateNeeded = frame::request
    )
    lifecycle.addObserver(LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_START) {
            updateIfNeeded()
        }
    })
    return hooks
}

/**
 * Keeps hooks until the fragment is removed for good
 */
internal class RetainedHooksViewModel : ViewModel() {
    val hooks = RetainedHooks()
}
