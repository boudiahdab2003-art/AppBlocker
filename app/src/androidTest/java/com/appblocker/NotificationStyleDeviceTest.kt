package com.appblocker

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.service.ProtectionNotifier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies the Editorial Minimal notification style on real Android Notification objects posted to
 * NotificationManager: meaningful accent colour, native subText status tag, BigTextStyle body,
 * and zero clashing large icon or BigPictureStyle bitmap.
 */
@RunWith(AndroidJUnit4::class)
class NotificationStyleDeviceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val manager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
            context.packageName, "android.permission.POST_NOTIFICATIONS",
        )
        ProtectionNotifier.cancel(context)
        val compat = NotificationManagerCompat.from(context)
        val deadline = SystemClock.uptimeMillis() + 5_000L
        while (!compat.areNotificationsEnabled() && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(50)
        }
        assertTrue("POST_NOTIFICATIONS not granted in time", compat.areNotificationsEnabled())
        ProtectionNotifier.createChannel(context)
    }

    @After
    fun tearDown() {
        ProtectionNotifier.cancel(context)
    }

    private fun awaitByTitle(title: String, timeoutMs: Long = 5_000L): Notification? {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            val found = manager.activeNotifications
                .firstOrNull { it.notification.extras.getString(Notification.EXTRA_TITLE) == title }
                ?.notification
            if (found != null) return found
            SystemClock.sleep(50)
        }
        return null
    }

    @Test
    fun disabledAlertUsesWarmAmberSubTextAndCleanBigText() {
        ProtectionNotifier.notifyDisabled(context, force = true)
        val n = awaitByTitle("Protection is off")
        assertNotNull("Protection is off notification was not posted", n)
        assertEquals(ProtectionNotifier.COLOR_WARN, n!!.color)
        assertEquals("Paused", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().isNotBlank())
        assertNull("Editorial Minimal must not attach a clashing large icon", n.getLargeIcon())
        assertFalse("Editorial Minimal must not attach a BigPictureStyle bitmap", n.extras.containsKey(Notification.EXTRA_PICTURE))
    }

    @Test
    fun stalledAlertUsesUrgentCrimsonAndActionNeededSubText() {
        ProtectionNotifier.notifyStalled(context, force = true)
        val n = awaitByTitle("Blocking has stopped")
        assertNotNull("Blocking has stopped notification was not posted", n)
        assertEquals(ProtectionNotifier.COLOR_URGENT, n!!.color)
        assertEquals("Action needed", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().isNotBlank())
        assertNull(n.getLargeIcon())
        assertFalse(n.extras.containsKey(Notification.EXTRA_PICTURE))
    }

    @Test
    fun testAlertUsesCalmInfoBlueAndAllSetSubText() {
        ProtectionNotifier.notifyTest(context)
        val n = awaitByTitle("Notifications are on")
        assertNotNull("Notifications are on notification was not posted", n)
        assertEquals(ProtectionNotifier.COLOR_INFO, n!!.color)
        assertEquals("All set", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertTrue(n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString().isNotBlank())
        assertNull(n.getLargeIcon())
        assertFalse(n.extras.containsKey(Notification.EXTRA_PICTURE))
    }
}
