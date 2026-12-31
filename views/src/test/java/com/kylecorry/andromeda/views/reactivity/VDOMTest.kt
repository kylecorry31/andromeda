package com.kylecorry.andromeda.views.reactivity

import android.widget.FrameLayout
import android.widget.LinearLayout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VDOMTest {

    @Test
    fun removesEveryExtraChild() {
        val root = FrameLayout(RuntimeEnvironment.getApplication())
        fun column(children: Int) = AndromedaViews.Column(*Array(children) { AndromedaViews.Column() })
        val view = VDOM.render(root, column(4)) as LinearLayout

        VDOM.render(root, column(1), view)

        assertEquals(1, view.childCount)
    }
}
