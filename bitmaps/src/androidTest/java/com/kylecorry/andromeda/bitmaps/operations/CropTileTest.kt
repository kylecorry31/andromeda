package com.kylecorry.andromeda.bitmaps.operations

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Size
import com.kylecorry.sol.science.geology.CoordinateBounds
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

class CropTileTest {

    @Test
    fun cropsToTheTile() {
        val image = bounds(west = 10.0, east = 30.0)
        // The first and last columns of the expected image coordinates, in tenths of a degree from the west
        assertCrop(image, bounds(west = 15.0, east = 25.0), 50, 149)
        assertCrop(image, bounds(west = 5.0, east = 15.0), null, 49)
        assertCrop(image, bounds(west = 25.0, east = 35.0), 150, null)
        assertCrop(image, bounds(west = -5.0, east = 35.0), null, null, middle = 50)
        assertCrop(image, bounds(west = 40.0, east = 50.0), null, null)
        assertCrop(image, bounds(west = 0.0, east = 10.0), null, null)
    }

    @Test
    fun cropsImagesThatCross180() {
        val image = bounds(west = 170.0, east = -170.0)
        assertCrop(image, bounds(west = 165.0, east = 175.0), null, 49)
        assertCrop(image, bounds(west = 175.0, east = -175.0), 50, 149)
        assertCrop(image, bounds(west = -175.0, east = -165.0), 150, null)
    }

    @Test
    fun cropsFromTheStartOfTheTileWhenItOverlapsBothEdges() {
        assertCrop(bounds(west = -100.0, east = 100.0), bounds(west = 90.0, east = -90.0), 190, null)
    }

    private fun assertCrop(
        imageBounds: CoordinateBounds,
        tileBounds: CoordinateBounds,
        first: Int?,
        last: Int?,
        middle: Int? = null
    ) {
        val image = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        for (x in 0 until image.width) {
            for (y in 0 until image.height) {
                image.setPixel(x, y, Color.rgb(x, y, 0))
            }
        }
        val pixelsPerDegree = image.width / imageBounds.widthDegrees()
        val size = Size((tileBounds.widthDegrees() * pixelsPerDegree).roundToInt(), 100)

        val tile = CropTile(imageBounds, tileBounds, size) { emptyList() }.execute(image)

        fun assertColumn(x: Int, imageX: Int?) {
            val expected = imageX?.let { Color.rgb(it, 50, 0) } ?: Color.TRANSPARENT
            assertEquals("$tileBounds at $x", expected, tile.getPixel(x, 50))
        }
        assertColumn(0, first)
        assertColumn(size.width - 1, last)
        middle?.let { assertColumn(size.width / 2, it) }
    }

    private fun bounds(west: Double, east: Double) = CoordinateBounds(10.0, east, 0.0, west)
}
