package com.kylecorry.andromeda.sense.orientation

import android.hardware.SensorManager
import com.kylecorry.andromeda.core.sensors.AbstractSensor
import com.kylecorry.andromeda.core.sensors.Quality
import com.kylecorry.andromeda.sense.accelerometer.IAccelerometer
import com.kylecorry.andromeda.sense.magnetometer.IMagnetometer
import com.kylecorry.sol.math.Quaternion
import kotlin.math.min

class CustomGeomagneticRotationSensor(
    private val magnetometer: IMagnetometer,
    private val accelerometer: IAccelerometer,
    private val onlyUseMagnetometerQuality: Boolean = false,
    private val maintainStateOnRestart: Boolean = false
) : AbstractSensor(), IOrientationSensor {

    private val rotationMatrix = FloatArray(16)
    private val _quaternion = Quaternion.zero.toFloatArray()

    private val lock = Any()

    override val headingAccuracy: Float?
        get() = null

    override fun startImpl() {
        if (!maintainStateOnRestart) Quaternion.zero.toFloatArray().copyInto(_quaternion)
        hasMagnetometerReading = false
        hasAccelerometerReading = false
        resetSessionMetadata()
        magnetometer.start(this::onMagnetometerUpdate)
        accelerometer.start(this::onAccelerometerUpdate)
    }

    override fun stopImpl() {
        magnetometer.stop(this::onMagnetometerUpdate)
        accelerometer.stop(this::onAccelerometerUpdate)
    }

    private var hasMagnetometerReading = false
    private var hasAccelerometerReading = false

    private fun onMagnetometerUpdate(): Boolean {
        hasMagnetometerReading = true
        return onSensorUpdate()
    }

    private fun onAccelerometerUpdate(): Boolean {
        hasAccelerometerReading = true
        return onSensorUpdate()
    }

    private fun onSensorUpdate(): Boolean {
        if (!hasMagnetometerReading || !hasAccelerometerReading) return true
        synchronized(lock) {
            val hasRotation = SensorManager.getRotationMatrix(
                rotationMatrix,
                null,
                accelerometer.rawAcceleration,
                magnetometer.rawMagneticField
            )
            if (hasRotation) {
                getQuaternionFromRotationMatrix(rotationMatrix, _quaternion)
            }
        }

        val latest =
            if (magnetometer.eventTimeElapsedNanos >= accelerometer.eventTimeElapsedNanos) {
                magnetometer
            } else {
                accelerometer
            }
        setEventTimeFrom(latest)
        notifyListeners()

        return true
    }


    override val orientation: Quaternion
        get() = Quaternion.from(rawOrientation)

    override val rawOrientation: FloatArray
        get() {
            return synchronized(lock) {
                _quaternion.clone()
            }
        }

    override val hasValidReading: Boolean
        get() = hasMagnetometerReading && hasAccelerometerReading && magnetometer.hasValidReading && accelerometer.hasValidReading

    override val quality: Quality
        get() = if (onlyUseMagnetometerQuality) {
            magnetometer.quality
        } else {
            Quality.entries[min(
                magnetometer.quality.ordinal,
                accelerometer.quality.ordinal
            )]
        }
}
