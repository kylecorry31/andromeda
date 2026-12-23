package com.kylecorry.andromeda.signal

import org.junit.Assert.assertEquals
import org.junit.Test

class NrCellSignalDistanceCalculatorTest {

    private val calculator = NrCellSignalDistanceCalculator()

    @Test
    fun getTimingAdvanceDistance() {
        assertEquals(149.9f, calculator.getTimingAdvanceDistance(1), 0.1f)
        assertEquals(1499f, calculator.getTimingAdvanceDistance(10), 0.1f)
    }

    @Test
    fun getTimingAdvanceDistanceError() {
        assertEquals(74.95f, calculator.getTimingAdvanceDistanceError(1), 0.1f)
        assertEquals(74.95f, calculator.getTimingAdvanceDistanceError(10), 0.1f)
    }
}
