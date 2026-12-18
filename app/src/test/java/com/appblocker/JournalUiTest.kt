package com.appblocker

import com.appblocker.data.dayStampOf
import com.appblocker.ui.calendarParts
import java.io.File
import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Design-system invariants for the redesigned Journal screen (Option A — Calm Date Cards).
 */
class JournalUiTest {

    private fun src(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?.readText()
            ?: error("cannot find $path")

    @Test
    fun `journal screen keeps every readable label at least 16sp`() {
        val screen = src("ui/JournalScreen.kt")
        assertFalse("must not use 14sp bodySmall", "typography.bodySmall" in screen)
        assertFalse("must not use 14sp labelMedium", "typography.labelMedium" in screen)
        assertFalse("must not use 13sp labelSmall", "typography.labelSmall" in screen)
    }

    @Test
    fun `journal screen uses calm warm dots instead of punishment error red`() {
        val screen = src("ui/JournalScreen.kt")
        assertFalse("must not use harsh error red for reset dots or delete", "colorScheme.error" in screen)
        assertTrue("uses calm warm semantic tone from theme", "appStatusColors()" in screen)
    }

    @Test
    fun `journal screen uses shared theme tokens, tablet width cap, and remove-animations check`() {
        val screen = src("ui/JournalScreen.kt")
        assertTrue("uses brand blue-indigo hero gradient", "AppGradients.counter" in screen)
        assertTrue("uses AppCard for past entries", "AppCard(" in screen)
        assertTrue("caps width on tablets", ".pageWidth()" in screen)
        assertTrue("respects Remove animations setting", "animationsEnabled()" in screen)
        assertTrue("keeps minimum writing-area floor", "JOURNAL_FIELD_FLOOR" in screen)
    }

    @Test
    fun `calendarParts returns the local day of month and short month name`() {
        val cal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 14, 12, 0, 0) }
        val stamp = dayStampOf(cal.timeInMillis)
        val (dayNum, monthShort) = calendarParts(stamp, Locale.US)
        assertEquals("14", dayNum)
        assertTrue("expected Dec short month, got $monthShort", monthShort.startsWith("Dec"))
    }
}
