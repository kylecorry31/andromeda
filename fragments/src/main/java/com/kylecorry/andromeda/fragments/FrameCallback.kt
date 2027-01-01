package com.kylecorry.andromeda.fragments

import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs an action on the next frame, before it is drawn. Requests before then only run it once.
 */
internal class FrameCallback(private val action: () -> Unit) {

    private val isRequested = AtomicBoolean(false)

    /**
     * Can be called from any thread. The action runs on the main thread.
     */
    fun request() {
        if (isRequested.getAndSet(true)) {
            return
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            waitForFrame()
        } else {
            Handler(Looper.getMainLooper()).post { waitForFrame() }
        }
    }

    private fun waitForFrame() {
        Choreographer.getInstance().postFrameCallback {
            isRequested.set(false)
            action()
        }
    }
}
