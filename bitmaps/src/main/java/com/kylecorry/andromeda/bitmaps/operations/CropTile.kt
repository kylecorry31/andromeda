package com.kylecorry.andromeda.bitmaps.operations

import android.graphics.Bitmap
import android.util.Size
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.geology.CoordinateBounds
import kotlin.math.roundToInt

class CropTile(
    private val imageBounds: CoordinateBounds,
    private val tileBounds: CoordinateBounds,
    private val tileSize: Size,
    private val getResizeOperations: (size: Size) -> List<BitmapOperation> = {
        listOf(Resize(it, exact = true, useBilinearScaling = true))
    }
) : BitmapOperation {

    override fun execute(bitmap: Bitmap): Bitmap {
        val pixelsPerDegreeX = bitmap.width / imageBounds.widthDegrees()
        val pixelsPerDegreeY = bitmap.height / imageBounds.heightDegrees()

        val cropX = getOffsetDegreesX() * pixelsPerDegreeX
        val cropY = (imageBounds.north - tileBounds.north) * pixelsPerDegreeY
        val cropWidth = tileBounds.widthDegrees() * pixelsPerDegreeX
        val cropHeight = tileBounds.heightDegrees() * pixelsPerDegreeY

        val scaleX = tileSize.width / cropWidth
        val scaleY = tileSize.height / cropHeight

        val newWidth = bitmap.width * scaleX
        val newHeight = bitmap.height * scaleY

        val newCropX = cropX * scaleX
        val newCropY = cropY * scaleY

        val desiredSize = Size(newWidth.roundToInt(), newHeight.roundToInt())

        return bitmap.applyOperations(
            *getResizeOperations(desiredSize).toTypedArray(),
            Crop(
                newCropX.toFloat(),
                newCropY.toFloat(),
                tileSize.width.toFloat(),
                tileSize.height.toFloat()
            )
        )
    }

    /**
     * Get the degrees from the west edge of the image to the west edge of the tile, negative if the tile starts before the image
     */
    private fun getOffsetDegreesX(): Double {
        val eastward = Trigonometry.normalizeAngle(tileBounds.west - imageBounds.west)
        val westward = eastward - 360
        val isStartInImage = eastward < imageBounds.widthDegrees()
        val isEndInImage = westward + tileBounds.widthDegrees() > 0
        return if (!isStartInImage && isEndInImage) westward else eastward
    }
}
