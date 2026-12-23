package com.kylecorry.andromeda.sense.orientation

import kotlin.math.sqrt

/**
 * Converts a rotation matrix from the SensorManager to a quaternion
 * @param matrix the 4x4 rotation matrix
 * @param quaternion the array to write the quaternion to (x, y, z, w), where w is not negative
 */
internal fun getQuaternionFromRotationMatrix(matrix: FloatArray, quaternion: FloatArray) {
    val m00 = matrix[0]
    val m11 = matrix[5]
    val m22 = matrix[10]

    // Four times the square of each component
    val x2 = 1 + m00 - m11 - m22
    val y2 = 1 - m00 + m11 - m22
    val z2 = 1 - m00 - m11 + m22
    val w2 = 1 + m00 + m11 + m22

    // Products of components, multiplied by four
    val wx = matrix[9] - matrix[6]
    val wy = matrix[2] - matrix[8]
    val wz = matrix[4] - matrix[1]
    val xy = matrix[4] + matrix[1]
    val xz = matrix[8] + matrix[2]
    val yz = matrix[9] + matrix[6]

    // WHY: Dividing by the largest component avoids dividing by a value near zero
    when (maxOf(x2, y2, z2, w2)) {
        w2 -> setScaled(quaternion, wx, wy, wz, w2, w2)
        x2 -> setScaled(quaternion, x2, xy, xz, wx, x2)
        y2 -> setScaled(quaternion, xy, y2, yz, wy, y2)
        else -> setScaled(quaternion, xz, yz, z2, wz, z2)
    }
}

private fun setScaled(
    quaternion: FloatArray,
    x: Float,
    y: Float,
    z: Float,
    w: Float,
    largestSquared: Float
) {
    val sign = if (w < 0) -1 else 1
    val scale = sign / (2 * sqrt(largestSquared))
    quaternion[0] = x * scale
    quaternion[1] = y * scale
    quaternion[2] = z * scale
    quaternion[3] = w * scale
}
