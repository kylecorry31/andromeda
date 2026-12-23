package com.kylecorry.andromeda.bitmaps

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.util.Size
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ImageRegionLoaderTest {

    private val image = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).also {
        for (x in 0 until it.width) {
            for (y in 0 until it.height) {
                it.setPixel(x, y, Color.rgb(x * 6, y * 12, 0))
            }
        }
    }

    @Test
    fun loadsRegionsThatWrap() {
        // Each region needs 1, 2, 2, and 3 parts of the image
        for (region in listOf(
            Rect(3, 2, 13, 12),
            Rect(-8, 2, 6, 12),
            Rect(34, 0, 46, 20),
            Rect(-4, 0, 44, 20)
        )) {
            assertRegion(region, wrap = true)
        }
    }

    @Test
    fun leavesOutsideEmptyWithoutWrapping() {
        assertRegion(Rect(-8, 2, 6, 12), wrap = false)
        assertRegion(Rect(50, 0, 60, 10), wrap = false)
    }

    private fun assertRegion(region: Rect, wrap: Boolean) {
        val png = ByteArrayOutputStream()
        image.compress(Bitmap.CompressFormat.PNG, 100, png)

        val actual = ImageRegionLoader.decodeBitmapRegionWrapped(
            ByteArrayInputStream(png.toByteArray()),
            region,
            Size(image.width, image.height),
            wrap = wrap
        )

        assertEquals(region.width(), actual.width)
        assertEquals(region.height(), actual.height)
        for (x in 0 until actual.width) {
            for (y in 0 until actual.height) {
                val imageX = x + region.left
                val expected = if (wrap || imageX in 0 until image.width) {
                    image.getPixel(Math.floorMod(imageX, image.width), y + region.top)
                } else {
                    Color.TRANSPARENT
                }
                assertEquals("$region at $x, $y", expected, actual.getPixel(x, y))
            }
        }
    }
}
