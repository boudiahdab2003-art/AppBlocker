package com.appblocker

import com.appblocker.ui.localeNarrowWeekdays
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

    @Test
    fun `localeNarrowWeekdays produces distinct Arabic letters and S M T W T F S in English`() {
        val en = localeNarrowWeekdays(Locale.US)
        assertEquals(listOf("S", "M", "T", "W", "T", "F", "S"), en)
        val ar = localeNarrowWeekdays(Locale("ar"))
        assertEquals(7, ar.size)
        assertTrue("Arabic narrow day letters must all be non-blank", ar.all { it.isNotBlank() })
        assertEquals(
            "Arabic day circles must all be distinct (not 7 identical Alifs): $ar",
            7,
            ar.toSet().size,
        )
    }

    @Test
    fun `locked schedule controls visually dim when disabled during Strict Mode`() {
        val screen = src("ui/ScheduleEditorScreen.kt")
        for (fn in listOf("TimeField(", "DayCircle(", "DayPill(", "PresetPill(", "StepperField(")) {
            val body = screen.substringAfter("private fun $fn").substringBefore("\n@Composable")
            assertTrue("$fn must dim visually when disabled", ".alpha(if (enabled)" in body)
        }
    }

    @Test
    fun `the steppers say 1 hour, and an enabled schedule does not claim to be blocking right now`() {
        val xml = File("src/main/res/values/strings.xml").takeIf { it.exists() }
            ?: File("app/src/main/res/values/strings.xml")
        val text = xml.readText()
        for ((name, one) in listOf("sched_hours_unit" to "hour", "sched_minutes_unit" to "minute", "sched_opens_unit" to "open")) {
            val block = text.substringAfter("<plurals name=\"$name\">", "").substringBefore("</plurals>")
            assertTrue("$name must have a singular", "<item quantity=\"one\">$one</item>" in block)
        }
        // Shown at any hour of the day, so it may only say what is true at any hour.
        val on = text.substringAfter("<string name=\"sched_enforcing\">").substringBefore("</string>")
        assertTrue("\"$on\" claims more than being switched on", "right now" !in on)
    }
}

