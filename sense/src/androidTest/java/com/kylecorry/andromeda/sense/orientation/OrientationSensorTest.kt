package com.kylecorry.andromeda.sense.orientation

import com.kylecorry.andromeda.core.sensors.Quality
import com.kylecorry.andromeda.sense.MockOrientationSensor
import com.kylecorry.andromeda.sense.MockVectorSensor
import com.kylecorry.andromeda.sense.orientation.filter.FilteredOrientationSensor
import com.kylecorry.andromeda.sense.orientation.filter.OrientationSensorFilter
import com.kylecorry.sol.math.Quaternion
import com.kylecorry.sol.math.QuaternionMath
import com.kylecorry.sol.math.Vector3
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class OrientationSensorTest {

    private val accelerometer = MockVectorSensor()
    private val magnetometer = MockVectorSensor()
    private val listener = { true }

    @Test
    fun orientationReadingsDoNotChange() {
        val wrapped = MockOrientationSensor(Quality.Good, 5f)
        val sensors = listOf(
            CustomGeomagneticRotationSensor(magnetometer, accelerometer),
            GravityRotationSensor(accelerometer),
            FilteredOrientationSensor(wrapped, passThrough)
        )
        sensors.forEach { it.start(listener) }
        update(wrapped, 30f)
        val readings = sensors.map { it.rawOrientation }
        val original = readings.map { it.clone() }

        update(wrapped, 60f)

        for (i in sensors.indices) {
            assertArrayEquals(original[i], readings[i], 0f)
            assertTrue(!original[i].contentEquals(sensors[i].rawOrientation))
        }
        sensors.forEach { it.stop(listener) }
    }

    private fun update(wrapped: MockOrientationSensor, angle: Float) {
        val rotation = quaternion(Vector3(1f, 2f, 3f), angle)
        accelerometer.reading = toDevice(rotation, floatArrayOf(0f, 0f, 9.8f))
        magnetometer.reading = toDevice(rotation, floatArrayOf(0f, 20f, -40f))
        wrapped.rawOrientation = rotation
        accelerometer.update()
        magnetometer.update()
        wrapped.update()
    }

    private fun quaternion(axis: Vector3, degrees: Float): FloatArray {
        val halfAngle = Math.toRadians(degrees / 2.0)
        val unit = axis.normalize()
        val s = sin(halfAngle).toFloat()
        return floatArrayOf(unit.x * s, unit.y * s, unit.z * s, cos(halfAngle).toFloat())
    }

    private fun toDevice(orientation: FloatArray, world: FloatArray): FloatArray {
        val inverse = FloatArray(4)
        QuaternionMath.inverse(orientation, inverse)
        val device = FloatArray(3)
        QuaternionMath.rotate(world, inverse, device)
        return device
    }

    private val passThrough = object : OrientationSensorFilter {
        override fun reset(value: FloatArray) {}
        override fun filter(newReading: FloatArray, reading: FloatArray) {
            newReading.copyInto(reading)
        }
    }
}
