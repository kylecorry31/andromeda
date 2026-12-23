package com.kylecorry.andromeda.sense

import com.kylecorry.andromeda.core.sensors.AbstractSensor
import com.kylecorry.andromeda.core.sensors.Quality
import com.kylecorry.andromeda.sense.accelerometer.IAccelerometer
import com.kylecorry.andromeda.sense.barometer.IBarometer
import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.andromeda.sense.magnetometer.IMagnetometer
import com.kylecorry.andromeda.sense.orientation.IOrientationSensor
import com.kylecorry.sol.math.Quaternion
import com.kylecorry.sol.math.Vector3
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

class MockVectorSensor(override val quality: Quality = Quality.Good) : MockSensor(),
    IAccelerometer, IMagnetometer {
    var reading = floatArrayOf(0f, 0f, 0f)

    override val acceleration get() = Vector3(reading[0], reading[1], reading[2])
    override val rawAcceleration get() = reading
    override val magneticField get() = acceleration
    override val rawMagneticField get() = reading
}

class MockOrientationSensor(
    override val quality: Quality,
    override val headingAccuracy: Float?
) : MockSensor(), IOrientationSensor {
    override var rawOrientation = Quaternion.zero.toFloatArray()
    override val orientation get() = Quaternion.from(rawOrientation)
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
