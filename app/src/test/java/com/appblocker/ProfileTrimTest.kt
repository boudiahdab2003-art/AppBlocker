package com.appblocker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 123 — Profile trimmed (29 Nov 2026).** His words: "Remove the pin from profile page and
 * all the unnecessary things dopamine detox and the 3 principles and the 12 SA".
 */
class ProfileTrimTest {

    private fun main(path: String): File =
        listOf(File("src/main/$path"), File("app/src/main/$path")).first { it.parentFile?.isDirectory == true }

    private fun src(path: String): String = main("java/com/appblocker/$path").readText()

    @Test
    fun `no PIN can be set from Profile, and an old one can still be removed`() {
        val profile = src("ui/ProfileScreen.kt")
        assertFalse("R.string.profile_pin_set" in profile)
        assertFalse("SetPinDialog(" in profile)
        // A PIN set before keeps its way out: the Remove row, only while one exists.
        val remove = profile.indexOf("R.string.profile_pin_remove)")
        val guard = profile.lastIndexOf("if (pinSet) {", remove)
        assertTrue("Remove PIN must sit inside if (pinSet)", guard in 0 until remove)
        assertTrue("PinStore.clear(context)" in profile)
    }

    @Test
    fun `the detox guide, its three truths and the Twelve Steps are gone`() {
        assertFalse(main("java/com/appblocker/ui/DopamineDetoxScreen.kt").exists())
        assertFalse(main("java/com/appblocker/ui/TwelveStepsScreen.kt").exists())
        val root = src("ui/AppRoot.kt")
        assertFalse("DetoxGuide" in root || "TwelveSteps" in root)
        // The coach must not send him to screens that no longer exist.
        val coach = src("data/AiCoach.kt")
        assertFalse("Twelve Steps" in coach || "Dopamine detox" in coach)
        // The hard-moment guides were not named, so they stay.
        assertTrue("Overlay.Scenarios" in root)
    }
}
