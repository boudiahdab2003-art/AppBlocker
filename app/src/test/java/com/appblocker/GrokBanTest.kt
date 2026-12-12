package com.appblocker

import com.appblocker.data.AppRule
import com.appblocker.data.BlockMode
import com.appblocker.service.BlockInputs
import com.appblocker.service.BlockWhy
import com.appblocker.service.CoverCoach
import com.appblocker.service.GrokBan
import com.appblocker.service.RecentsScreen
import com.appblocker.service.WebContentFilter
import com.appblocker.service.decideBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 128 — Grok is blocked completely, with no switch.** 12 Dec 2026, his words: "Make
 * grok always blocked i just use it for these stuff". Built like the Instagram ban (invariant 112):
 * nothing the phone can change may lift it.
 */
class GrokBanTest {

    private fun inputs(
        pkg: String,
        updatePaused: Boolean = false,
        quickEnforcing: Boolean = true,
        rule: AppRule? = null,
        allowlistMode: Boolean = false,
        isEssential: Boolean = false,
    ) = BlockInputs(
        pkg = pkg,
        updatePaused = updatePaused,
        lockoutRemainingMs = 0L,
        lockoutWord = null,
        strict = false,
        dangerZoneRemainingMs = 0L,
        isRealBrowser = false,
        quickEnforcing = quickEnforcing,
        allowlistEnforcing = quickEnforcing,
        rule = rule,
        allowlistMode = allowlistMode,
        isEssential = { isEssential },
        schedules = emptyList(),
        isUnsupportedBrowser = false,
        unsupportedBrowserBlockingActive = { false },
        usedMinutesToday = { 0 },
        opensToday = { 0 },
        scheduleConditionMet = { false },
        scheduleLabel = { "" },
        hourMinuteLabel = { "" },
        words = EnglishStrings,
    )

    private fun allowed(pkg: String) = AppRule(
        packageName = pkg, appLabel = "Grok", isBlocked = false, mode = BlockMode.HARD,
        isAllowed = true,
    )

    // ---- the app -------------------------------------------------------------------------------

    @Test
    fun `grok and every xai app are banned, x itself and look-alikes are not`() {
        for (p in listOf("ai.x.grok", "ai.x.something.new")) {
            assertTrue(p, GrokBan.isBannedApp(p))
        }
        for (p in listOf("com.twitter.android", "ai.xyz.app", "com.anthropic.claude", "com.openai.chatgpt", "x.ai.fake")) {
            assertFalse(p, GrokBan.isBannedApp(p))
        }
    }

    @Test
    fun `grok is blocked with nothing on the block list`() {
        val r = decideBlock(inputs("ai.x.grok"))
        assertEquals(BlockWhy.GROK, r?.why)
        assertEquals("Grok is blocked", r?.title)
    }

    @Test
    fun `nothing the phone can switch lifts it`() {
        val p = "ai.x.grok"
        assertEquals(BlockWhy.GROK, decideBlock(inputs(p, updatePaused = true))?.why)
        assertEquals(BlockWhy.GROK, decideBlock(inputs(p, quickEnforcing = false))?.why)
        assertEquals(BlockWhy.GROK, decideBlock(inputs(p, allowlistMode = true, rule = allowed(p)))?.why)
        assertEquals(BlockWhy.GROK, decideBlock(inputs(p, allowlistMode = true, isEssential = true))?.why)
        assertEquals(BlockWhy.GROK, decideBlock(inputs(p, rule = allowed(p).copy(isBlocked = false)))?.why)
    }

    @Test
    fun `x itself is not blocked by this`() {
        assertNull(decideBlock(inputs("com.twitter.android")))
    }

    // ---- the websites ----------------------------------------------------------------------------

    private val filter = WebContentFilter(emptyList(), emptyList(), emptyList(), emptyList(), EnglishStrings)

    @Test
    fun `grok's sites are blocked in the browser, grok inside x's website too`() {
        for (url in listOf(
            "grok.com", "https://grok.com/imagine", "www.grok.com/chat/abc", "accounts.x.ai/sign-in",
            "grok.x.ai", "x.ai", "x.com/i/grok", "https://x.com/i/grok?conversation=1",
            "mobile.x.com/i/grok", "twitter.com/i/grok", "google.com/search?q=grok.com",
        )) {
            val hit = filter.checkUrl(url, emptyList(), emptyList())
            assertTrue(url, hit?.site == true)
            assertEquals(url, "Grok is blocked", hit?.title)
        }
    }

    @Test
    fun `a site that merely shares letters, or the rest of x, is left alone`() {
        for (url in listOf(
            "max.ai", "netflix.ai", "x.com/home", "x.com/i/grokker", "notgrok.com", "grok.community",
            "wikipedia.org/wiki/Grok", "google.com/search?q=grok", "x.aix.net",
        )) {
            assertNull(url, GrokBan.bannedSite(url))
        }
    }

    // ---- the rest of the app knows it -------------------------------------------------------------

    @Test
    fun `its cover is hidden in recents and named to the coach`() {
        assertTrue(RecentsScreen.hidesFor(BlockWhy.GROK))
        assertEquals("Grok", CoverCoach.label(BlockWhy.GROK, "Grok"))
        assertTrue(BlockWhy.GROK in BlockWhy.ALL)
    }

    // ---- shape -----------------------------------------------------------------------------------

    @Test
    fun `there is no switch for it anywhere`() {
        val store = source("data/SettingsStore.kt").readText().lowercase()
        assertFalse("a setting for the Grok ban would be a switch", "grok" in store)
        val ban = source("service/GrokBan.kt").readText()
        assertFalse("the ban must not read settings", "SettingsStore" in ban || "Context" in ban)
    }

    @Test
    fun `the ban is asked before every switchable layer`() {
        val text = source("service/BlockDecision.kt").readText()
        val body = text.substringAfter("internal fun decideBlock(i: BlockInputs): BlockReason? {")
        val ifs = body.lines().map { it.trim() }.filter { it.startsWith("if (") }
        assertTrue("decideBlock must ask the Grok ban second, right after Instagram: ${ifs.take(2)}",
            "GrokBan.isBannedApp(i.pkg)" in ifs[1])
        val url = source("service/WebContentFilter.kt").readText()
            .substringAfter("fun checkUrl(url: String,").substringBefore("for (k in userKeywords)")
        assertTrue("checkUrl must ask the ban before the keywords", "GrokBan.bannedSite(" in url)
        val watcher = source("service/BlockerAccessibilityService.kt").readText()
        val recheck = watcher.substringAfter("private fun recheckMatters(", "").substringBefore("private fun ")
        assertTrue("recheckMatters must keep re-checking Grok", "GrokBan.isBannedApp(pkg)" in recheck)
    }

    private fun source(path: String): File =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?: error("cannot find $path from ${File(".").absolutePath}")
}
