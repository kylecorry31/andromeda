package com.kylecorry.andromeda.fragments

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.annotation.IdRes
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.luna.hooks.ComponentHooks
import com.kylecorry.luna.hooks.EffectScope
import com.kylecorry.luna.hooks.Ref
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

open class ReactiveAndromedaFragment : AndromedaFragment(), ReactiveComponent {

    private lateinit var hooks: ComponentHooks

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hooks = createHooks { onUpdate() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        hooks.reset()
    }

    open fun onUpdate() {
        // Do nothing by default
    }

    protected fun runInBackground(
        context: CoroutineContext = EmptyCoroutineContext,
        start: CoroutineStart = CoroutineStart.DEFAULT,
        block: suspend CoroutineScope.() -> Unit
    ): Job {
        return lifecycleScope.launch(context, start, block)
    }

    override fun useAndroidContext(): Context {
        return requireContext()
    }

    override fun useEffect(vararg values: Any?, action: EffectScope.() -> Unit) {
        hooks.effect(*values, action = action)
    }

    override fun <T> useMemo(vararg values: Any?, value: () -> T): T {
        return hooks.memo(*values, value = value)
    }

    override fun <T> useRetained(vararg values: Any?, value: () -> T): T {
        return hooks.retainedMemo(*values, value = value)
    }

    override fun <T> useState(initialValue: T): Pair<T, (T) -> Unit> {
        val state = hooks.retainedState(initialValue)
        return state.value to state.setter
    }

    override fun <T> useViewState(initialValue: T): Pair<T, (T) -> Unit> {
        val state = hooks.state(initialValue)
        return state.value to state.setter
    }

    override fun <T> useRef(initialValue: T): Ref<T> {
        return hooks.ref(initialValue)
    }

    override fun useRootView(): View {
        return requireView()
    }

    override fun useLifecycleOwner(): LifecycleOwner {
        return viewLifecycleOwner
    }

    override fun useArguments(): Bundle {
        return requireArguments()
    }

    override fun useActivity(): Activity {
        return requireActivity()
    }

    override fun <T> useView(@IdRes id: Int): T {
        return useMemo(useRootView(), id) {
            requireView().findViewById(id)!!
        }
    }
}
