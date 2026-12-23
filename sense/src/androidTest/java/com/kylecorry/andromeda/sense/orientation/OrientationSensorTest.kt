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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.absoluteValue
import kotlin.math.cos
import kotlin.math.sin

class OrientationSensorTest {

    private val accelerometer = MockVectorSensor()
    private val magnetometer = MockVectorSensor()
    private val listener = { true }

    @Test
    fun geomagneticOrientationIsCorrectAtAnyRotation() {
        val sensor = CustomGeomagneticRotationSensor(magnetometer, accelerometer)
        sensor.start(listener)

        for (axis in axes) {
            for (angle in -180..180 step 15) {
                val expected = quaternion(axis, angle.toFloat())
                accelerometer.reading = toDevice(expected, floatArrayOf(0f, 0f, 9.8f))
                magnetometer.reading = toDevice(expected, floatArrayOf(0f, 20f, -40f))
                accelerometer.update()
                magnetometer.update()

                assertSameRotation("$axis at $angle", expected, sensor.rawOrientation)
            }
        }
        sensor.stop(listener)
    }

    @Test
    fun gravityOrientationMatchesGravityAtAnyRotation() {
        val sensor = GravityRotationSensor(accelerometer)
        sensor.start(listener)

        for (axis in axes) {
            for (angle in -170..170 step 20) {
                val rotation = quaternion(axis, angle.toFloat())
                val gravity = toDevice(rotation, floatArrayOf(0f, 0f, 9.8f))
                accelerometer.reading = gravity
                accelerometer.update()
                if (gravity.any { it.absoluteValue < 0.01f }) {
                    // The gravity sensor can't determine an orientation
                    continue
                }

                assertArrayEquals(
                    "$axis at $angle",
                    gravity,
                    toDevice(sensor.rawOrientation, floatArrayOf(0f, 0f, 9.8f)),
                    0.01f
                )
            }
        }
        sensor.stop(listener)
    }

    @Test
    fun orientationIsUnchangedWhenThereIsNoRotation() {
        val sensor = CustomGeomagneticRotationSensor(magnetometer, accelerometer)
        sensor.start(listener)
        accelerometer.update()
        magnetometer.update()

        assertArrayEquals(Quaternion.zero.toFloatArray(), sensor.rawOrientation, 0f)
        sensor.stop(listener)
    }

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

    @Test
    fun filteredOrientationKeepsTheQuality() {
        val sensor = FilteredOrientationSensor(MockOrientationSensor(Quality.Moderate, 5f), passThrough)

        assertEquals(Quality.Moderate, sensor.quality)
        assertEquals(5f, sensor.headingAccuracy)
    }

    private fun update(wrapped: MockOrientationSensor, angle: Float) {
        val rotation = quaternion(axes.last(), angle)
        accelerometer.reading = toDevice(rotation, floatArrayOf(0f, 0f, 9.8f))
        magnetometer.reading = toDevice(rotation, floatArrayOf(0f, 20f, -40f))
        wrapped.rawOrientation = rotation
        accelerometer.update()
        magnetometer.update()
        wrapped.update()
    }

    private fun assertSameRotation(message: String, expected: FloatArray, actual: FloatArray) {
        // A quaternion and its negative are the same rotation
        val dot = expected.indices.map { expected[it] * actual[it] }.sum()
        val sign = if (dot < 0) -1 else 1
        assertArrayEquals(message, expected, actual.map { it * sign }.toFloatArray(), 0.001f)
        assertTrue(message, actual[3] >= 0)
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

    companion object {
        private val axes = listOf(
            Vector3(0f, 0f, 1f),
            Vector3(1f, 0f, 0f),
            Vector3(0f, 1f, 0f),
            Vector3(1f, 1f, 0f),
            Vector3(3f, 1f, 2f),
            Vector3(2f, 3f, 1f),
            Vector3(1f, 2f, 3f)
        )
    }
}
