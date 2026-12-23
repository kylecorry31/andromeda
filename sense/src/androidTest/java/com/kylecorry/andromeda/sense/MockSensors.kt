package com.kylecorry.andromeda.sense

import com.kylecorry.andromeda.core.sensors.AbstractSensor
import com.kylecorry.andromeda.sense.barometer.IBarometer
import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Speed
import com.kylecorry.sol.units.TimeUnits

abstract class MockSensor : AbstractSensor() {
    override val hasValidReading = true
    override fun startImpl() {}
    override fun stopImpl() {}

    fun update() {
        setEventTimeToNow()
        notifyListeners()
    }
}

class MockBarometer(override val pressure: Float) : MockSensor(), IBarometer

class MockGPS : MockSensor(), IGPS {
    override var altitude = 0f
    override var hasAltitude = true
    override var mslAltitude: Float? = null
    override val location = Coordinate(1.0, 2.0)
    override val verticalAccuracy: Float? = null
    override val horizontalAccuracy: Float? = null
    override val bearing: Bearing? = null
    override val rawBearing: Float? = null
    override val bearingAccuracy: Float? = null
    override val speedAccuracy: Float? = null
    override val speed = Speed.from(0f, DistanceUnits.Meters, TimeUnits.Seconds)
}
