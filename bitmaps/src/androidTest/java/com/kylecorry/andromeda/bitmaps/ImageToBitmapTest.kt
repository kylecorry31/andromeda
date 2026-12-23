package com.kylecorry.andromeda.bitmaps

import android.graphics.Color
import android.graphics.PixelFormat
import android.media.ImageReader
import android.media.ImageWriter
import com.kylecorry.andromeda.bitmaps.BitmapUtils.toBitmap
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class ImageToBitmapTest {

    @Test
    fun removesRowPadding() {
        val width = 50
        val height = 10
        ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).use { reader ->
            ImageWriter.newInstance(reader.surface, 2).use { writer ->
                val input = writer.dequeueInputImage()
                val plane = input.planes[0]
                assumeTrue("The device does not pad images", plane.rowStride > width * plane.pixelStride)
                for (y in 0 until height) {
                    for (x in 0 until plane.rowStride / plane.pixelStride) {
                        val index = y * plane.rowStride + x * plane.pixelStride
                        if (index + 3 < plane.buffer.capacity()) {
                            plane.buffer.put(index, x.toByte())
                            plane.buffer.put(index + 1, y.toByte())
                            plane.buffer.put(index + 2, 0)
                            plane.buffer.put(index + 3, 255.toByte())
                        }
                    }
                }
                writer.queueInputImage(input)

                var image = reader.acquireNextImage()
                while (image == null) {
                    Thread.sleep(10)
                    image = reader.acquireNextImage()
                }
                val bitmap = image.use { it.toBitmap(0f) }

                assertEquals(width, bitmap.width)
                assertEquals(height, bitmap.height)
                for (x in 0 until width) {
                    for (y in 0 until height) {
                        assertEquals(Color.rgb(x, y, 0), bitmap.getPixel(x, y))
                    }
                }
            }
        }
    }
}
