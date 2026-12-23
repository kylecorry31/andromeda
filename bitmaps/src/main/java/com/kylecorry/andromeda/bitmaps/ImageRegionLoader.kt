package com.kylecorry.andromeda.bitmaps

import android.graphics.Bitmap
import android.graphics.BitmapFactory.Options
import android.graphics.Canvas
import android.graphics.Point
import android.graphics.Rect
import android.util.Size
import androidx.core.graphics.createBitmap
import com.kylecorry.andromeda.bitmaps.BitmapUtils.decodeRegion
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

object ImageRegionLoader {

    fun decodeBitmapRegionWrapped(
        stream: InputStream,
        rect: Rect,
        imageSize: Size,
        destinationSize: Size = Size(rect.width(), rect.height()),
        wrap: Boolean = false,
        options: Options? = null,
        enforceBounds: Boolean = true
    ): Bitmap {
        val left = rect.left
        val top = rect.top
        val right = rect.right
        val fullImageWidth = imageSize.width

        val rectsToLoad = mutableListOf<Pair<Point, Rect>>()

        // Center
        val centerIntersection = getIntersection(rect, imageSize)
        val centerOffsetX = centerIntersection.left - left
        val centerOffsetY = centerIntersection.top - top
        if (centerIntersection.width() > 0 && centerIntersection.height() > 0) {
            rectsToLoad.add(
                Pair(
                    Point(centerOffsetX, centerOffsetY),
                    centerIntersection
                )
            )
        }

        // Left (display the right side of the image)
        if (wrap && centerOffsetX > 0) {
            val leftRect = Rect(
                fullImageWidth - centerOffsetX,
                centerIntersection.top,
                fullImageWidth,
                centerIntersection.bottom
            )
            rectsToLoad.add(
                Pair(
                    Point(0, centerOffsetY),
                    leftRect
                )
            )
        }

        // Right (display the left side of the image)
        if (wrap && right > fullImageWidth) {
            val rightRect = Rect(
                0,
                centerIntersection.top,
                right - fullImageWidth,
                centerIntersection.bottom
            )
            rectsToLoad.add(
                Pair(
                    Point(centerIntersection.width() + centerOffsetX, centerOffsetY),
                    rightRect
                )
            )
        }

        val resultBitmap = createBitmap(destinationSize.width, destinationSize.height)
        if (rectsToLoad.isEmpty()) {
            return resultBitmap
        }

        val canvas = Canvas(resultBitmap)
        // The decoder consumes the stream, so it needs to be shared between the regions
        val decoder = BitmapUtils.createRegionDecoder(stream) ?: return resultBitmap
        try {
            for ((offset, rectToLoad) in rectsToLoad) {
                val bitmap =
                    decoder.decodeRegion(rectToLoad, options, enforceBounds) ?: continue
                try {
                    val sourceRect = Rect(0, 0, bitmap.width, bitmap.height)
                    val pctLeftX = offset.x / rect.width().toFloat()
                    val pctTopY = offset.y / rect.height().toFloat()
                    val pctRightX = (offset.x + rectToLoad.width()) / rect.width().toFloat()
                    val pctBottomY = (offset.y + rectToLoad.height()) / rect.height().toFloat()

                    val destRect = Rect(
                        (pctLeftX * destinationSize.width).toInt(),
                        (pctTopY * destinationSize.height).toInt(),
                        (pctRightX * destinationSize.width).toInt(),
                        (pctBottomY * destinationSize.height).toInt()
                    )
                    canvas.drawBitmap(bitmap, sourceRect, destRect, null)
                } finally {
                    bitmap.recycle()
                }
            }
        } finally {
            decoder.recycle()
        }

        return resultBitmap
    }

    private fun getIntersection(rect: Rect, imageSize: Size): Rect {
        val left = max(0, rect.left)
        val top = max(0, rect.top)
        val right = min(imageSize.width, rect.right)
        val bottom = min(imageSize.height, rect.bottom)
        return Rect(left, top, right, bottom)
    }

}