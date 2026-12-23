package com.kylecorry.andromeda.signal

/**
 * Calculates the distance using a round trip timing advance in microseconds
 */
internal class NrCellSignalDistanceCalculator : CellSignalDistanceCalculator {

    override fun getTimingAdvanceDistance(timingAdvance: Int): Float {
        return timingAdvance * METERS_PER_MICROSECOND
    }

    override fun getTimingAdvanceDistanceError(timingAdvance: Int): Float {
        return METERS_PER_MICROSECOND / 2
    }

    companion object {
        // Half the distance light travels in a microsecond, since the timing advance is a round trip
        private const val METERS_PER_MICROSECOND = 149.89623f
    }
}
