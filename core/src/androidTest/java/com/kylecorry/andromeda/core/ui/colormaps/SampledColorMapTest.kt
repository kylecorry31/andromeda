package com.kylecorry.andromeda.core.ui.colormaps

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class SampledColorMapTest {

    @Test
    fun returnsTheExactColorOfEverySample() {
        val samples = mapOf(
            0f to Color.GREEN,
            0.018f to Color.YELLOW,
            0.027f to Color.BLUE,
            0.5f to Color.MAGENTA,
            1f to Color.RED
        )
        val map = SampledColorMap(samples)

        samples.forEach { (percent, color) ->
            assertEquals(color, map.getColor(percent))
        }
    }

    @Test
    fun interpolatesBetweenSamples() {
        val map = SampledColorMap(
            mapOf(
                1f to Color.rgb(200, 100, 0),
                0f to Color.rgb(0, 0, 0),
                0.5f to Color.rgb(100, 0, 200)
            )
        )

        assertEquals(Color.rgb(50, 0, 100), map.getColor(0.25f))
        assertEquals(Color.rgb(150, 50, 100), map.getColor(0.75f))
    }

    @Test
    fun usesTheClosestSampleOutsideOfTheRange() {
        val map = SampledColorMap(mapOf(0.2f to Color.GREEN, 0.8f to Color.RED))

        assertEquals(Color.GREEN, map.getColor(0f))
        assertEquals(Color.GREEN, map.getColor(-1f))
        assertEquals(Color.RED, map.getColor(1f))
        assertEquals(Color.RED, map.getColor(2f))
    }

    @Test
    fun handlesFewSamples() {
        assertEquals(Color.BLACK, SampledColorMap(emptyMap()).getColor(0.5f))
        assertEquals(Color.RED, SampledColorMap(mapOf(0.5f to Color.RED)).getColor(0.1f))
    }
}
