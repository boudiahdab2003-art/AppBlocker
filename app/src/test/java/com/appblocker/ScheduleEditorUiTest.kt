package com.appblocker

import com.appblocker.ui.localeShortWeekdays
import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Design-system invariants for the redesigned Schedule Editor screen (Option A — Calm Blueprint Cards).
 */
class ScheduleEditorUiTest {

    private fun src(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?.readText()
            ?: error("cannot find $path")

    @Test
    fun `schedule editor keeps every readable label at least 16sp`() {
        val screen = src("ui/ScheduleEditorScreen.kt")
        assertFalse("must not use 14sp bodySmall", "typography.bodySmall" in screen)
        assertFalse("must not use 14sp labelMedium", "typography.labelMedium" in screen)
        assertFalse("must not use 13sp labelSmall", "typography.labelSmall" in screen)
    }

    @Test
    fun `schedule editor uses calm warm notices instead of harsh error red`() {
        val screen = src("ui/ScheduleEditorScreen.kt")
        assertFalse("must not use harsh error red", "colorScheme.error" in screen)
        assertFalse("must not use errorContainer", "errorContainer" in screen)
        assertTrue("uses calm warm semantic tone from theme", "appStatusColors()" in screen)
    }

    @Test
    fun `schedule editor uses shared theme tokens and tablet width cap`() {
        val screen = src("ui/ScheduleEditorScreen.kt")
        assertTrue("uses brand blue-indigo summary hero", "AppGradients.counter" in screen)
        assertTrue("uses AppCard for rule sections", "AppCard(" in screen)
        assertTrue("caps width on tablets", ".pageWidth()" in screen)
    }

    @Test
    fun `localeShortWeekdays returns 7 non-empty labels starting on Sunday`() {
        val en = localeShortWeekdays(Locale.US)
        assertEquals(7, en.size)
        assertTrue("first label should be Sunday (bit0), got ${en[0]}", en[0].startsWith("Sun"))
        val ar = localeShortWeekdays(Locale("ar"))
        assertEquals(7, ar.size)
        assertTrue("Arabic labels must all be non-blank", ar.all { it.isNotBlank() })
    }
}
