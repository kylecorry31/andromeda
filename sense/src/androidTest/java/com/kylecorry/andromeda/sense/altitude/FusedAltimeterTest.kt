package com.kylecorry.andromeda.sense.altitude

import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.preferences.SharedPreferences
import com.kylecorry.andromeda.sense.MockBarometer
import com.kylecorry.andromeda.sense.MockGPS
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FusedAltimeterTest {

    private val preferences =
        SharedPreferences(InstrumentationRegistry.getInstrumentation().targetContext)
    private val gps = MockGPS()
    private val altimeter = FusedAltimeter(gps, MockBarometer(900f), preferences)
    private val listener = { true }

    @Before
    fun setup() {
        FusedAltimeter.clearCachedCalibration(preferences)
        altimeter.start(listener)
    }

    @After
    fun teardown() {
        altimeter.stop(listener)
        FusedAltimeter.clearCachedCalibration(preferences)
    }

    @Test
    fun doesNotCalibrateUsingAFixWithoutAltitude() {
        gps.hasAltitude = false
        assertFalse(updateGPSUntilCalibrated())

        gps.hasAltitude = true
        gps.altitude = 1000f
        assertTrue(updateGPSUntilCalibrated())
        assertEquals(1000f, altimeter.altitude, 1f)
    }

    @Test
    fun calibratesUsingMSLAltitudeWhenThereIsNoOtherAltitude() {
        gps.hasAltitude = false
        gps.mslAltitude = 500f
        assertTrue(updateGPSUntilCalibrated())
        assertEquals(500f, altimeter.altitude, 1f)
    }

    private fun updateGPSUntilCalibrated(): Boolean {
        repeat(20) {
            gps.update()
            Thread.sleep(100)
            if (altimeter.hasValidReading) {
                return true
            }
        }
        return false
    }
}
