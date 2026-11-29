package com.appblocker

import com.appblocker.data.Reclaimed
import com.appblocker.ui.SAME_DAY_MIN
import com.appblocker.ui.Versus
import com.appblocker.ui.usualDayMinutes
import com.appblocker.ui.versus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariants 121 + 122 — Insights "Your day in words" and Profile "Grouped and short" (29 Nov
 * 2026).** His ask "design the profile page and insights also"; three directions each, drawn side by
 * side; he picked A for both.
 */
class InsightsProfileRedesignTest {

    private fun src(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .first { it.isFile }.readText()

    // ---- Insights ---------------------------------------------------------------------------------

    @Test
    fun `his usual day leaves out today and the days with nothing`() {
        // Seven days, today last: a zero is a day before the app, not a day without the phone.
        assertEquals(100, usualDayMinutes(intArrayOf(0, 0, 90, 110, 100, 100, 500)))
        assertNull(usualDayMinutes(intArrayOf(0, 0, 0, 0, 0, 0, 120)))
    }

    @Test
    fun `about the same means within ten minutes`() {
        assertEquals(Versus.SAME, versus(105, 100, SAME_DAY_MIN))
        assertEquals(Versus.SAME, versus(91, 100, SAME_DAY_MIN))
        assertEquals(Versus.MORE, versus(129, 100, SAME_DAY_MIN))
        assertEquals(Versus.LESS, versus(60, 100, SAME_DAY_MIN))
    }

    /** One number for "time won back", on the block screen and in Insights alike. */
    @Test
    fun `time won back is counted one way everywhere`() {
        assertEquals(24, Reclaimed.minutes(8))
        assertEquals(0, Reclaimed.minutes(-3))
        val overlay = src("service/BlockOverlay.kt")
        assertTrue("Reclaimed.minutes(AttemptCounter.totalToday(context))" in overlay)
        assertFalse("no second copy of the 3", "MINUTES_PER_DODGE = 3" in overlay)
        assertTrue("Reclaimed.minutes(state.attemptsTodayTotal)" in src("ui/InsightsStory.kt"))
    }

    @Test
    fun `the page leads with the day in words, and the rest folds away`() {
        val screen = src("ui/InsightsScreen.kt")
        assertFalse("no percentage against an average", "R.string.insights_vs_average" in screen)
        val hero = screen.indexOf("StoryHero(tab, state)")
        val toggle = screen.indexOf("MoreDetailsToggle(open = moreDetails)")
        assertTrue(hero in 1 until toggle)
        // Above the fold: wins, the chart, the apps, the coach, the goals.
        for (part in listOf("TodaysWins(state)", "R.string.insights_most_used", "CoachCard(", "GoalsCard(")) {
            val at = screen.indexOf(part)
            assertTrue("$part must sit above the fold", at in hero until toggle)
        }
        // Folded: still there, one tap away.
        val fold = screen.substring(screen.indexOf("if (moreDetails) {"))
        for (part in listOf("BalanceCard(", "PatternsCard(", "SummaryStats(", "MoodCard(")) {
            assertTrue("$part must still exist, folded", part in fold)
        }
    }

    // ---- Profile ----------------------------------------------------------------------------------

    @Test
    fun `the counter is a way in, never its number`() {
        val shortcuts = src("ui/ProfileShortcuts.kt")
        assertTrue("onCounter" in shortcuts)
        assertFalse("CleanStreak" in shortcuts)
        val profile = src("ui/ProfileScreen.kt")
        assertTrue("ProfileShortcuts(" in profile)
        assertFalse("the hero no longer repeats the Blocking tab's numbers", "HeroStat(\n" in profile || "HeroStat(\r\n" in profile)
    }

    @Test
    fun `guides have their own section, and the family filter is protection`() {
        val profile = src("ui/ProfileScreen.kt")
        val guides = profile.indexOf("R.string.profile_section_guides")
        val about = profile.indexOf("SectionTitle(stringResource(R.string.profile_section_about))")
        assertTrue(guides in 1 until about)
        for (row in listOf("profile_instructions_title", "profile_diagnostics_title", "profile_detox_title", "profile_scenarios_title", "profile_steps_title")) {
            assertTrue("$row under Help & guides", profile.indexOf(row) in guides until about)
        }
        val protection = profile.indexOf("SectionTitle(stringResource(R.string.profile_section_protection))")
        val appearance = profile.indexOf("SectionTitle(stringResource(R.string.profile_section_appearance))")
        assertTrue(profile.indexOf("R.string.profile_netdns_title") in protection until appearance)
    }

    /** Only the drawing changed: the waits on Prevent uninstall and the guard are untouched. */
    @Test
    fun `a switch is drawn, the gates still decide`() {
        val profile = src("ui/ProfileScreen.kt")
        assertTrue("SwitchLook(badge)" in profile)
        assertTrue("onRequestGate(preventUninstallGate(context))" in profile)
        assertTrue("onRequestGate(guardOffGate(context))" in profile)
    }
}
