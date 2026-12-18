package com.appblocker

import com.appblocker.service.ProtectionNotifier
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the Editorial Minimal notification design across every notifier in the app:
 * - No clashing large-icon double shields and no loud ALL-CAPS BigPictureStyle bitmaps
 * - Three distinct meaningful accent tones (info blue, warn amber, urgent crimson)
 * - Every notifier carries a crisp native subText status label, color, and BigTextStyle
 */
class NotificationStyleTest {

    private fun readService(name: String): String {
        val candidates = listOf(
            File("src/main/java/com/appblocker/service/$name"),
            File("app/src/main/java/com/appblocker/service/$name"),
        )
        return candidates.first { it.exists() }.readText()
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("//.*"), "")
    }

    @Test
    fun threeSemanticNotificationColorsAreDistinct() {
        val colors = setOf(
            ProtectionNotifier.COLOR_INFO,
            ProtectionNotifier.COLOR_WARN,
            ProtectionNotifier.COLOR_URGENT,
        )
        assertTrue("Info, Warn, and Urgent notification colors must all be distinct", colors.size == 3)
    }

    @Test
    fun protectionNotifierDropsBigPictureAndLargeIcon() {
        val src = readService("ProtectionNotifier.kt")
        assertFalse("ProtectionNotifier must not use BigPictureStyle", src.contains("BigPictureStyle"))
        assertFalse("ProtectionNotifier must not set a clashing large icon", src.contains("setLargeIcon"))
        assertFalse("Obsolete NotificationBanner must not be referenced", src.contains("NotificationBanner"))
        assertTrue("ProtectionNotifier must use BigTextStyle", src.contains("BigTextStyle"))
        assertTrue("ProtectionNotifier must set native subText status labels", src.contains("setSubText"))
    }

    @Test
    fun allNotifiersShareEditorialMinimalAnatomy() {
        for (file in listOf("ProtectionNotifier.kt", "SetupStepsNotifier.kt", "InstallResultReceiver.kt")) {
            val src = readService(file)
            assertTrue("$file must set a status subText", src.contains("setSubText("))
            assertTrue("$file must set a meaningful accent color", src.contains("setColor("))
            assertTrue("$file must use BigTextStyle", src.contains("BigTextStyle("))
        }
    }
}
