package com.appblocker

import com.appblocker.data.AdultOff
import com.appblocker.data.OffSwitchGuard
import com.appblocker.data.UninstallUnlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 111 — every wait, "Very strong"** (his pick, 26 Nov 2026, the evening he relapsed by
 * uninstalling): off-switch guard 48 h, adult filter off 7 days, uninstall 14 days, the lockout after
 * a blocked word 6 h, and every "the switch works now" window 30 minutes. A wait that quietly shrank
 * back would look exactly as strict on screen, so each number is pinned here.
 */
class GuardWaitsTest {

    private val hour = 60 * 60_000L
    private val day = 24 * hour

    @Test
    fun `the off-switch guard waits two days`() {
        assertEquals(48 * hour, OffSwitchGuard.UNLOCK_DELAY_MS)
        assertEquals(30 * 60_000L, OffSwitchGuard.UNLOCK_WINDOW_MS)
    }

    @Test
    fun `uninstalling waits fourteen days, longer than any other wait`() {
        assertEquals(14 * day, UninstallUnlock.UNLOCK_DELAY_MS)
        assertTrue(UninstallUnlock.UNLOCK_DELAY_MS > OffSwitchGuard.UNLOCK_DELAY_MS)
    }

    @Test
    fun `both adult switches wait seven days, then work for only half an hour`() {
        assertEquals(7 * day, AdultOff.WAIT_MS)
        // It used to stay switchable for a whole further day once served.
        assertEquals(30 * 60_000L, AdultOff.WINDOW_MS)
        val store = source("data/AdultOff.kt").readText()
        assertTrue("SettingsStore.setAdultOffRequest(context, which, WAIT_MS, DeviceBoot.count(context))" in store)
        assertTrue("remaining(bootCount, extraMs = WINDOW_MS)" in store)
        // A wait that was running when the app updated keeps running, so the old name of its record stays.
        assertEquals("adult_pack_off_request", AdultOff.Switch.WORDS.requestKey)
        assertEquals(2, AdultOff.Switch.entries.map { it.requestKey }.toSet().size)
    }

    /**
     * **Invariant 146.** The word pack had its paragraph and its week; "Porn sites blocking", with 140,000
     * sites behind it, went off in two taps, while the notes of 1.210 said it had the same long wait.
     */
    @Test
    fun `neither adult switch goes off before its wait is over, or during Strict`() {
        for (phase in OffSwitchGuard.Phase.entries) for (strict in listOf(false, true)) {
            val case = "$phase, strict=$strict"
            val open = phase == OffSwitchGuard.Phase.OPEN && !strict
            assertEquals(case, !open, AdultOff.after(stored = true, wanted = false, phase = phase, strict = strict))
            assertTrue(case, AdultOff.after(stored = false, wanted = true, phase = phase, strict = strict))
            assertTrue(case, AdultOff.after(stored = true, wanted = true, phase = phase, strict = strict))
            assertFalse(case, AdultOff.after(stored = false, wanted = false, phase = phase, strict = strict))
        }
        assertEquals("nobody asked", OffSwitchGuard.Phase.GUARDED, AdultOff.phase(null, bootCount = 1))
    }

    /** The rule was skipped because it sat in one screen. A third way to switch one off would skip it again. */
    @Test
    fun `there is one way to switch an adult filter off`() {
        val write = Regex("""\b(setBlockAdult|setAdultWordsPack)\(([^)]*)\)""")
        val all = source("MainActivity.kt").parentFile!!.walkTopDown().filter { it.extension == "kt" }.toList()
        val elsewhere = all.filter { it.name != "AdultOff.kt" && it.name != "SettingsStore.kt" }
            .filter { f -> write.findAll(f.readText()).any { !it.groupValues[2].trim().endsWith(", true") } }
            .map { it.name }
        assertEquals("go through AdultOff.set, which holds the paragraph and the wait", emptyList<String>(), elsewhere)
        val keys = Regex("KEY_BLOCK_ADULT|\"block_adult\"|putBoolean\\([^,]*ADULT_WORDS_PACK")
        assertEquals(listOf("SettingsStore.kt"), all.filter { keys.containsMatchIn(it.readText()) }.map { it.name })

        for (screen in listOf("ui/KeywordsScreen.kt", "ui/BlockEditorScreen.kt")) {
            val text = source(screen).readText()
            for (part in listOf("AdultSwitchRow(", "AdultOffGate(", "strict = strictActive)")) assertTrue("$screen: $part", part in text)
        }
        val row = source("ui/AdultSwitch.kt").readText().substringAfter("internal fun AdultSwitchRow(")
        assertTrue("a tap that is too early asks for the paragraph", "Phase.GUARDED -> state.ask()" in row)
    }

    /**
     * **Invariant 149.** A site the phone learned by itself is part of the same protection, so taking one off is
     * the same paragraph and the same week. Each waits for its own.
     */
    @Test
    fun `there is one way to take a learned site off`() {
        val all = source("MainActivity.kt").parentFile!!.walkTopDown().filter { it.extension == "kt" }.toList()
        fun using(pattern: String) = all.filter { Regex(pattern).containsMatchIn(it.readText()) }.map { it.name }
        assertEquals(listOf("AdultOff.kt"), using("""LearnedSites\.takeOff\("""))
        assertEquals(listOf("LearnedSites.kt"), using("""SettingsStore\.(setLearnedDomains|setFreedSites|setSiteEvidence)\("""))
        assertEquals(listOf("SettingsStore.kt"), using("""putStringSet\(\s*KEY_(LEARNED_DOMAINS|FREED_SITES|SITE_EVIDENCE)"""))

        val row = source("ui/LearnedSiteList.kt").readText()
        for (part in listOf("Phase.GUARDED -> off.ask()", "on = false, strict = strictActive)", "enabled = works")) assertTrue(part, part in row)
        assertTrue("LearnedSiteGates(learnedSites)" in source("ui/KeywordsScreen.kt").readText())

        val keys = listOf("one.example", "two.example").map { AdultOff.Site(it).requestKey } + AdultOff.Switch.entries.map { it.requestKey }
        assertEquals("the half hour of one opens nothing else", keys.size, keys.toSet().size)
    }

    /**
     * What the screens say about those waits. Each used to be an English constant beside its number,
     * so an Arabic sentence read "ينتظر 48 hours"; now they are strings, and the strings are held to
     * the numbers here instead.
     */
    @Test
    fun `every wait is named in both languages, and says the real number`() {
        val en = EnglishStrings.read(EnglishStrings.resourceFile("values")).first
        val ar = EnglishStrings.read(EnglishStrings.resourceFile("values-ar")).first
        val waits = mapOf(
            "wait_guard" to "${OffSwitchGuard.UNLOCK_DELAY_MS / hour} hours",
            "wait_uninstall" to "${UninstallUnlock.UNLOCK_DELAY_MS / day} days",
            "wait_adult" to "${AdultOff.WAIT_MS / day} days",
            "wait_window" to "${OffSwitchGuard.UNLOCK_WINDOW_MS / 60_000L} minutes",
            "wait_lockout" to "6 hours",
        )
        for ((name, text) in waits) {
            assertEquals(name, text, en[name])
            assertTrue("$name in Arabic: ${ar[name]}", ar.getValue(name).startsWith(text.substringBefore(' ') + " "))
        }
        assertEquals(OffSwitchGuard.UNLOCK_WINDOW_MS, UninstallUnlock.UNLOCK_WINDOW_MS)
        assertEquals(OffSwitchGuard.UNLOCK_WINDOW_MS, AdultOff.WINDOW_MS)
        // The constants stay for the pages that are English only, and may not drift from these.
        assertEquals(OffSwitchGuard.DELAY_LABEL, en["wait_guard"])
        assertEquals(OffSwitchGuard.WINDOW_LABEL, en["wait_window"])
        assertEquals(UninstallUnlock.DELAY_LABEL, en["wait_uninstall"])
        assertEquals(UninstallUnlock.WINDOW_LABEL, en["wait_window"])
    }

    @Test
    fun `no translated text borrows the English names of the waits`() {
        val englishOnly = setOf("OffSwitchGuard.kt", "UninstallUnlock.kt", "InstructionsScreen.kt", "HealthFacts.kt")
        val borrowed = source("MainActivity.kt").parentFile!!.walkTopDown()
            .filter { it.extension == "kt" && it.name !in englishOnly }
            .filter { f -> f.readLines().any { l -> Regex("(DELAY|WINDOW)_LABEL").containsMatchIn(l) && "UNDO_WINDOW_LABEL" !in l } }
            .map { it.name }.toList()
        assertEquals("use R.string.wait_… instead", emptyList<String>(), borrowed)
    }

    @Test
    fun `an app stays locked six hours after a blocked word`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        assertTrue("private const val KEYWORD_LOCKOUT_MS = 6 * 60 * 60_000L" in text)
    }

    private fun source(path: String): File =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?: error("cannot find $path from ${File(".").absolutePath}")
}
