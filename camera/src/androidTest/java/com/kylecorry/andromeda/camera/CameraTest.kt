package com.kylecorry.andromeda.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CameraTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val listener = { true }

    @Before
    fun setup() {
        assumeTrue(Camera.hasBackCamera(context))
    }

    @Test
    fun stopOnlyUnbindsItsOwnUseCases() {
        val provider = ProcessCameraProvider.getInstance(context).get()
        val otherOwner = owner()
        val other = ImageCapture.Builder().build()
        val camera = Camera(context, owner(), captureSettings = ImageCaptureSettings())
        instrumentation.runOnMainSync {
            provider.bindToLifecycle(otherOwner, CameraSelector.DEFAULT_BACK_CAMERA, other)
            camera.start(listener)
        }
        settle()
        assertTrue(camera.zoom != null)

        instrumentation.runOnMainSync { camera.stop(listener) }
        settle()

        assertTrue(provider.isBound(other))
        assertEquals(null, camera.zoom)
        instrumentation.runOnMainSync { provider.unbind(other) }
        assertCameraIsReleased()
    }

    private fun assertCameraIsReleased() {
        val manager = context.getSystemService(CameraManager::class.java)
        val backCamera = manager.cameraIdList.first {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
        }
        val released = CountDownLatch(1)
        val callback = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) {
                if (cameraId == backCamera) {
                    released.countDown()
                }
            }
        }
        manager.registerAvailabilityCallback(callback, Handler(Looper.getMainLooper()))
        try {
            assertTrue(released.await(10, TimeUnit.SECONDS))
        } finally {
            manager.unregisterAvailabilityCallback(callback)
        }
    }

    private fun settle() {
        Thread.sleep(1000)
        instrumentation.waitForIdleSync()
    }

    private fun owner(): TestLifecycleOwner {
        val owner = TestLifecycleOwner()
        instrumentation.runOnMainSync { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        return owner
    }

    private class TestLifecycleOwner : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }
}
