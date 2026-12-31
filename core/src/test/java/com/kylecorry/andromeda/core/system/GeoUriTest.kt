package com.kylecorry.andromeda.core.system

import com.kylecorry.sol.units.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GeoUriTest {

    @Test
    fun leavesOutAnAltitudeWhichIsNotANumber() {
        val uri = GeoUri(Coordinate(1.0, 2.0), Float.NaN, mapOf("label" to "x"))
        assertEquals("geo:1.0,2.0?label=x", uri.toString())
    }
}
