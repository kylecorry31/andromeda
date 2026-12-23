package com.kylecorry.andromeda.pickers.material

import android.R
import android.graphics.Color
import android.graphics.drawable.InsetDrawable
import android.os.Bundle
import android.os.Parcel
import androidx.core.graphics.drawable.toBitmap
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.datepicker.DayViewDecorator
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class AndromedaDayViewDecoratorTest {

    @Test
    fun indicatorColorsAreNotShared() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // The inset forces a draw, since toBitmap ignores the tint of a BitmapDrawable
        val load = { InsetDrawable(context.getDrawable(R.drawable.ic_menu_today)!!, 0) }
        // Resources only share the state of drawables which are still in use
        val original = load()
        val expected = original.toBitmap(24, 24)

        object : AndromedaDayViewDecorator() {
            fun create() = createIndicatorDrawable(context, R.drawable.ic_menu_today, 24, Color.RED)
        }.create()

        assertTrue(load().toBitmap(24, 24).sameAs(expected))
        assertTrue(original.toBitmap(24, 24).sameAs(expected))
    }

    @Test
    fun materialDecoratorSurvivesParcelRoundTrip() {
        val bundle = Bundle().apply {
            putParcelable("decorator", AndromedaDayViewDecorator().toMaterialDayViewDecorator())
        }

        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(bundle)
            parcel.setDataPosition(0)
            val restored = parcel.readBundle(javaClass.classLoader)!!
            @Suppress("DEPRECATION")
            val decorator = restored.getParcelable<DayViewDecorator>("decorator")
            assertNotNull(decorator)
        } finally {
            parcel.recycle()
        }
    }
}
