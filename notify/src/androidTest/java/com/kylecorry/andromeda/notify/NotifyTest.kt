package com.kylecorry.andromeda.notify

import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class NotifyTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @After
    fun teardown() {
        setNotifications("allow")
    }

    @Test
    fun channelsAreBlockedWhenNotificationsAreBlocked() {
        setNotifications("allow")
        assumeTrue(!Notify.areNotificationsBlocked(context))
        assertFalse(Notify.isChannelBlocked(context, "test"))

        setNotifications("ignore")
        assumeTrue(Notify.areNotificationsBlocked(context))
        assertTrue(Notify.isChannelBlocked(context, "test"))
    }

    private fun setNotifications(mode: String) {
        val output = instrumentation.uiAutomation
            .executeShellCommand("appops set ${context.packageName} POST_NOTIFICATION $mode")
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }
}
