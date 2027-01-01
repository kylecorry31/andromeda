package com.kylecorry.andromeda.fragments

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.IdRes
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.kylecorry.andromeda.core.system.IntentResultRetriever
import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.permissions.PermissionRationale
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.andromeda.permissions.SpecialPermission
import com.kylecorry.luna.hooks.ComponentHooks
import com.kylecorry.luna.hooks.EffectScope
import com.kylecorry.luna.hooks.Ref

open class AndromedaBottomSheetFragment : BottomSheetDialogFragment(), IPermissionRequester,
    IntentResultRetriever,
    ReactiveComponent {

    private var resultLauncher: ActivityResultLauncher<Intent>? = null
    private var permissionLauncher: ActivityResultLauncher<Array<String>>? = null
    private lateinit var specialPermissionLauncher: SpecialPermissionLauncher

    private var resultAction: ((successful: Boolean, data: Intent?) -> Unit)? = null
    private var permissionAction: (() -> Unit)? = null

    private lateinit var hooks: ComponentHooks

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hooks = createHooks { onUpdate() }
        resultLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            val successful = it.resultCode == Activity.RESULT_OK
            resultAction?.invoke(successful, it.data)
        }
        permissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            permissionAction?.invoke()
        }
        specialPermissionLauncher = SpecialPermissionLauncher(requireContext(), this)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        hooks.reset()
    }

    override fun onDestroy() {
        super.onDestroy()
        resultLauncher?.unregister()
        permissionLauncher?.unregister()
    }

    open fun onUpdate() {
        // Do nothing by default
    }

    override fun requestPermissions(permissions: List<String>, action: () -> Unit) {
        val notGranted = permissions.filterNot { Permissions.hasPermission(requireContext(), it) }
        if (notGranted.isEmpty()) {
            action()
            return
        }
        permissionAction = action
        permissionLauncher?.launch(notGranted.toTypedArray())
    }

    override fun requestPermission(
        permission: SpecialPermission,
        rationale: PermissionRationale,
        action: () -> Unit
    ) {
        specialPermissionLauncher.requestPermission(permission, rationale, action)
    }

    override fun getResult(intent: Intent, action: (successful: Boolean, data: Intent?) -> Unit) {
        resultAction = action
        resultLauncher?.launch(intent)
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