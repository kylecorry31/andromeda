package com.kylecorry.andromeda.core.ui.colormaps

import android.graphics.Color
import com.kylecorry.andromeda.core.ui.Colors

open class SampledColorMap(samples: Map<Float, Int>) : ColorMap {

    private val percents = samples.keys.sorted().toFloatArray()
    private val colors = IntArray(percents.size) { samples.getValue(percents[it]) }

    override fun getColor(percent: Float): Int {
        if (colors.isEmpty()) {
            return Color.BLACK
        }

        val upper = percents.indexOfFirst { it >= percent }
        if (upper == -1) {
            return colors.last()
        }
        if (upper == 0) {
            return colors.first()
        }

        val lower = upper - 1
        val factor = (percent - percents[lower]) / (percents[upper] - percents[lower])
        return Colors.interpolate(colors[lower], colors[upper], factor)
    }
}
