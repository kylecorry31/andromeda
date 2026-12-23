package com.kylecorry.andromeda.views.chart

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.View.MeasureSpec
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.views.chart.data.AreaChartLayer
import com.kylecorry.andromeda.views.chart.data.BoundsChartLayer
import com.kylecorry.andromeda.views.chart.data.ChartLayer
import com.kylecorry.andromeda.views.chart.data.FullAreaChartLayer
import com.kylecorry.andromeda.views.chart.data.LineChartLayer
import com.kylecorry.andromeda.views.chart.label.ChartLabelFormatter
import com.kylecorry.sol.math.Vector2
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = ContextThemeWrapper(
        instrumentation.targetContext,
        com.google.android.material.R.style.Theme_Material3_Light
    )

    @Test
    fun drawsEmptyText() = onMain {
        val chart = chart()
        chart.emptyText = "Empty"
        chart.emptyTextColor = Color.RED
        chart.plot(emptyList())

        assertTrue(hasColor(draw(chart), Color.RED))
    }

    @Test
    fun drawsLayersThatDoNotReportChanges() = onMain {
        val chart = chart()
        chart.plot(listOf(FullAreaChartLayer(8f, 2f, Color.RED)))

        assertTrue(hasColor(draw(chart), Color.RED))
    }

    @Test
    fun updatesLayersWhenTheChartChanges() = onMain {
        val changes = listOf<(Chart) -> Bitmap>(
            {
                it.configureYAxis(0f, 20f)
                draw(it)
            },
            {
                it.configureXAxis(-10f, 10f)
                draw(it)
            },
            {
                it.configureYAxis(0f, 10f, labelFormatter = longLabels)
                draw(it)
            },
            { draw(it, width = 200) },
            { draw(it, height = 200) }
        )
        for ((i, change) in changes.withIndex()) {
            val chart = chart()
            chart.plot(layers())
            draw(chart)

            val fresh = chart()
            fresh.plot(layers())

            assertTrue("Change $i", change(chart).sameAs(change(fresh)))
        }
    }

    @Test
    fun updatesLayersThatWereUsedByAnotherChart() = onMain {
        val layers = layers()
        val other = chart()
        other.configureYAxis(0f, 100f)
        other.plot(layers)
        draw(other)

        val chart = chart()
        chart.plot(layers())
        draw(chart)
        chart.plot(layers)
        val expected = chart()
        expected.plot(layers())

        assertTrue(draw(chart).sameAs(draw(expected)))
    }

    @Test
    fun layersWithoutAnAreaDrawNothing() = onMain {
        val empty = chart()
        empty.plot(emptyList())
        val expected = draw(empty)

        val point = listOf(Vector2(5f, 5f))
        for (layer in listOf(
            AreaChartLayer(emptyList(), Color.RED, Color.RED),
            BoundsChartLayer(emptyList(), emptyList(), Color.RED),
            AreaChartLayer(point, Color.RED, Color.RED),
            BoundsChartLayer(point, listOf(Vector2(5f, 5f)), Color.RED)
        )) {
            val chart = chart()
            chart.plot(listOf(layer))
            assertTrue(layer.javaClass.simpleName, draw(chart).sameAs(expected))
        }
    }

    @Test
    fun boundsCanStartWithASinglePoint() = onMain {
        val chart = chart()
        chart.plot(
            listOf(
                BoundsChartLayer(
                    listOf(Vector2(5f, 9f)),
                    listOf(Vector2(4f, 1f), Vector2(6f, 1f)),
                    Color.RED
                )
            )
        )
        val bitmap = draw(chart)

        assertTrue(hasColor(bitmap, Color.RED))
        // Nothing should be drawn left of the bounds
        val left = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width / 3, bitmap.height)
        assertFalse(hasColor(left, Color.RED))
    }

    private val longLabels = object : ChartLabelFormatter {
        override fun format(value: Float) = "A much longer label"
    }

    private fun layers(): List<ChartLayer> {
        val data = listOf(Vector2(0f, 1f), Vector2(5f, 8f), Vector2(10f, 3f))
        return listOf(
            LineChartLayer(data, Color.BLUE),
            AreaChartLayer(data, Color.GREEN, Color.YELLOW),
            BoundsChartLayer(data, data.map { it.copy(y = it.y / 2) }, Color.RED)
        )
    }

    private fun chart(): Chart {
        val chart = Chart(context)
        chart.configureXAxis(0f, 10f)
        chart.configureYAxis(0f, 10f)
        return chart
    }

    private fun draw(chart: Chart, width: Int = 400, height: Int = 400): Bitmap {
        chart.measure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
        )
        chart.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        chart.draw(Canvas(bitmap))
        return bitmap
    }

    private fun hasColor(bitmap: Bitmap, color: Int): Boolean {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.any { it == color }
    }

    private fun onMain(action: () -> Unit) {
        var error: Throwable? = null
        instrumentation.runOnMainSync {
            error = runCatching(action).exceptionOrNull()
        }
        error?.let { throw it }
    }
}
