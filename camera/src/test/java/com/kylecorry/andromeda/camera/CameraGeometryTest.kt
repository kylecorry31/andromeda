package com.kylecorry.andromeda.camera

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraGeometryTest {

    @Test
    fun scaleFOV() {
        assertEquals(70f, scaleFOV(70f, 1f), 0.01f)
        assertEquals(38.6f, scaleFOV(70f, 0.5f), 0.01f)
        assertEquals(90f, scaleFOV(53.13f, 2f), 0.01f)
    }

    @Test
    fun scalePreview() {
        // The view is wider than the preview
        assertEquals(1000 to 2000, scalePreview(0.5f, 1000, 1000, fill = true))
        assertEquals(500 to 1000, scalePreview(0.5f, 1000, 1000, fill = false))
        // The view is taller than the preview
        assertEquals(2000 to 1000, scalePreview(2f, 1000, 1000, fill = true))
        assertEquals(1000 to 500, scalePreview(2f, 1000, 1000, fill = false))
        // Same aspect ratio
        assertEquals(1000 to 500, scalePreview(2f, 1000, 500, fill = true))
        assertEquals(1000 to 500, scalePreview(2f, 1000, 500, fill = false))
    }
}
