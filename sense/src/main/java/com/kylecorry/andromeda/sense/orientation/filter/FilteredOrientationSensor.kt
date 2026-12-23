package com.kylecorry.andromeda.sense.orientation.filter

import com.kylecorry.andromeda.core.sensors.AbstractSensor
import com.kylecorry.andromeda.core.sensors.Quality
import com.kylecorry.andromeda.sense.orientation.IOrientationSensor
import com.kylecorry.sol.math.Quaternion

class FilteredOrientationSensor(
    private val sensor: IOrientationSensor,
    private val filter: OrientationSensorFilter,
    private val maintainStateOnRestart: Boolean = false
) : AbstractSensor(), IOrientationSensor {

    private val reading = Quaternion.zero.toFloatArray()
    private val lock = Any()
    private var hasReading = false
    private var isFilterInitialized = false

    override fun startImpl() {
        if (!maintainStateOnRestart) {
            synchronized(lock) {
                Quaternion.zero.toFloatArray().copyInto(reading)
            }
        }
        hasReading = false
        resetSessionMetadata()
        sensor.start(this::onSensorUpdate)
    }

    override fun stopImpl() {
        sensor.stop(this::onSensorUpdate)
    }

    override val hasValidReading: Boolean
        get() = hasReading && sensor.hasValidReading

    override val headingAccuracy: Float?
        get() = sensor.headingAccuracy

    override val quality: Quality
        get() = sensor.quality

    override val orientation: Quaternion
        get() = Quaternion.from(rawOrientation)

    override val rawOrientation: FloatArray
        get() = synchronized(lock) { reading.clone() }

    private fun onSensorUpdate(): Boolean {
        setEventTimeFrom(sensor)

        if (!isFilterInitialized || (!hasReading && !maintainStateOnRestart)) {
            synchronized(lock) {
                sensor.rawOrientation.copyInto(reading)
                filter.reset(reading)
            }
            hasReading = true
            isFilterInitialized = true
            notifyListeners()
            return true
        }

        hasReading = true

        val newReading = sensor.rawOrientation.copyOf()
        synchronized(lock) {
            filter.filter(newReading, reading)
        }

        notifyListeners()
        return true
    }
}
