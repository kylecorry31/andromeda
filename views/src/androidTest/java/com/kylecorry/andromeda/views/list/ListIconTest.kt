package com.kylecorry.andromeda.views.list

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.views.image.AsyncImageView
import org.junit.Assert.assertEquals
import org.junit.Test

class ListIconTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }
    private val image = AsyncImageView(context, null).apply {
        layoutParams = ViewGroup.LayoutParams(10, 10)
    }
    private val loads = mutableListOf<String>()

    @Test
    fun iconsAreOnlyClickableWithAnAction() {
        var clicks = 0
        val icons = { onClick: (() -> Unit)? ->
            listOf(
                ResourceListIcon(android.R.drawable.ic_delete, onClick = onClick),
                DrawableListIcon(ColorDrawable(Color.RED), onClick = onClick),
                AsyncListIcon(owner, { load("A") }, onClick = onClick)
            )
        }
        instrumentation.runOnMainSync {
            for ((withAction, withoutAction) in icons { clicks++ }.zip(icons(null))) {
                withoutAction.apply(image)
                assertEquals(false, image.isClickable)
                withAction.apply(image)
                assertEquals(true, image.isClickable)
                image.performClick()
                withoutAction.apply(image)
                assertEquals(false, image.isClickable)
            }
        }
        assertEquals(3, clicks)
    }

    @Test
    fun onlyTheLatestImageIsLoadedAfterAPause() {
        moveTo(Lifecycle.State.RESUMED)
        listOf("A", "B").forEach { name ->
            instrumentation.runOnMainSync { AsyncListIcon(owner, { load(name) }).apply(image) }
            settle()
        }
        assertEquals(listOf("A", "B"), loads)

        pauseAndResume()
        assertEquals(listOf("A", "B", "B"), loads)

        instrumentation.runOnMainSync {
            DrawableListIcon(ColorDrawable(Color.RED)).apply(image)
        }
        pauseAndResume()
        assertEquals(listOf("A", "B", "B"), loads)
    }

    @Test
    fun imagesClearedOnPauseAreLoadedAgain() {
        moveTo(Lifecycle.State.RESUMED)
        instrumentation.runOnMainSync {
            AsyncListIcon(owner, { load("A") }, clearOnPause = true).apply(image)
        }
        settle()

        moveTo(Lifecycle.State.STARTED)
        settle()
        assertEquals(null, image.drawable)

        moveTo(Lifecycle.State.RESUMED)
        settle()
        assertEquals(listOf("A", "A"), loads)
        assertEquals(true, image.drawable != null)
    }

    @Test
    fun staticIconsAreNotClearedOnPause() {
        moveTo(Lifecycle.State.RESUMED)
        val icon = ColorDrawable(Color.RED)
        instrumentation.runOnMainSync {
            AsyncListIcon(owner, { load("A") }, clearOnPause = true).apply(image)
            DrawableListIcon(icon).apply(image)
        }

        pauseAndResume()

        assertEquals(icon, image.drawable)
    }

    private fun load(name: String): Bitmap {
        loads.add(name)
        return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    private fun pauseAndResume() {
        moveTo(Lifecycle.State.STARTED)
        moveTo(Lifecycle.State.RESUMED)
        settle()
    }

    private fun moveTo(state: Lifecycle.State) {
        instrumentation.runOnMainSync { owner.lifecycle.currentState = state }
    }

    private fun settle() {
        Thread.sleep(200)
        instrumentation.waitForIdleSync()
    }
}
