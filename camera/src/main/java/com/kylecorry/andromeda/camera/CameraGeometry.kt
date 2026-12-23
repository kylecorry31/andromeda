package com.kylecorry.andromeda.camera

import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.MathExtensions.toRadians
import kotlin.math.atan
import kotlin.math.tan

/**
 * Get the field of view when only a portion of the image is visible
 * @param fov The field of view of the full image in degrees
 * @param scale The portion of the image that is visible (0 to 1)
 */
internal fun scaleFOV(fov: Float, scale: Float): Float {
    return (2 * atan(tan(fov.toRadians() / 2) * scale)).toDegrees()
}

/**
 * Get the size of the preview after it is scaled to the view
 * @param aspectRatio The width / height of the preview
 * @param fill True if the preview covers the view, false if it fits inside of the view
 * @return The width and height
 */
internal fun scalePreview(
    aspectRatio: Float,
    viewWidth: Int,
    viewHeight: Int,
    fill: Boolean
): Pair<Int, Int> {
    val isViewWider = viewWidth / viewHeight.toFloat() > aspectRatio
    return if (isViewWider == fill) {
        viewWidth to (viewWidth / aspectRatio).toInt()
    } else {
        (viewHeight * aspectRatio).toInt() to viewHeight
    }
}
