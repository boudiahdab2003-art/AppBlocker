package com.appblocker

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Design-system invariants for the redesigned Your Counter screen (Option A — Calm Horizon Card).
 */
class CleanCounterUiTest {

    private fun src(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?.readText()
            ?: error("cannot find $path")

    @Test
    fun `counter screen keeps every readable label at least 16sp`() {
        val screen = src("ui/CleanCounterScreen.kt")
        assertFalse("must not use 14sp bodySmall", "typography.bodySmall" in screen)
        assertFalse("must not use 14sp labelMedium", "typography.labelMedium" in screen)
        assertFalse("must not use 13sp labelSmall", "typography.labelSmall" in screen)
    }

    @Test
    fun `counter screen never uses punishment error red for relapse`() {
        val screen = src("ui/CleanCounterScreen.kt")
        assertFalse("must not paint relapse with error red", "colorScheme.error" in screen)
        assertTrue("uses calm warm semantic tone from theme", "appStatusColors()" in screen)
    }

    @Test
    fun `counter screen uses shared theme tokens, tablet width cap, and remove-animations check`() {
        val screen = src("ui/CleanCounterScreen.kt")
        assertTrue("uses shared brand blue-indigo counter gradient", "AppGradients.counter" in screen)
        assertTrue("uses softer Day-0 gradient", "AppGradients.counterFresh" in screen)
        assertTrue("caps width on tablets", ".pageWidth()" in screen)
        assertTrue("respects Remove animations setting", "animationsEnabled()" in screen)
        assertTrue("keeps AppCard surface for action rows", "AppCard(" in screen)
    }

    @Test
    fun `day 0 still shows the start time while keeping the record hidden`() {
        val screen = src("ui/CleanCounterScreen.kt")
        val heroFooter = screen
            .substringAfter("val isFreshDay = elapsedMs < DAY_MS")
            .substringAfter("HorizontalDivider(")
        val sinceIdx = heroFooter.indexOf("R.string.counter_since")
        val freshBranchIdx = heroFooter.indexOf("if (isFreshDay)")
        assertTrue("counter_since must exist in the hero footer", sinceIdx > 0)
        assertTrue("if (isFreshDay) branch must exist in the hero footer", freshBranchIdx > 0)
        assertTrue("counter_since must render before the Day-0 branch so Day 0 shows start time", sinceIdx < freshBranchIdx)
    }

    @Test
    fun `counter number still never leaks outside CleanCounterScreen`() {
        val profile = src("ui/ProfileScreen.kt")
        val blocking = src("ui/BlockingScreen.kt")
        val strict = src("ui/StrictModeScreen.kt")
        assertFalse("ProfileScreen must not read CleanStreak", "CleanStreak" in profile)
        assertFalse("BlockingScreen must not read CleanStreak", "CleanStreak" in blocking)
        assertFalse("StrictModeScreen must not read CleanStreak", "CleanStreak" in strict)
    }
}
