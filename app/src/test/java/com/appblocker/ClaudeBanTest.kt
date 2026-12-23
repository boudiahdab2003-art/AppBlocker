package com.appblocker

import com.appblocker.data.AppRule
import com.appblocker.data.BlockMode
import com.appblocker.data.WordSkip
import com.appblocker.service.BlockInputs
import com.appblocker.service.BlockWhy
import com.appblocker.service.CoverCoach
import com.appblocker.service.ClaudeBan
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
 * **Invariant 137 — Claude is blocked completely on the phone, with no switch.** 23 Dec 2026. Built like
 * the Grok ban (invariant 128): nothing the phone can change may lift it.
 */
class ClaudeBanTest {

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
        usedMinutesToday = { 0 },
        opensToday = { 0 },
        scheduleConditionMet = { false },
        scheduleLabel = { "" },
        hourMinuteLabel = { "" },
        words = EnglishStrings,
    )

    private fun allowed(pkg: String) = AppRule(
        packageName = pkg, appLabel = "Claude", isBlocked = false, mode = BlockMode.HARD,
        isAllowed = true,
    )

    private val claude = "com.anthropic.claude"

    @Test
    fun `claude is banned, other assistants and look-alikes are not`() {
        for (p in listOf(claude, "com.anthropic.something.new")) assertTrue(p, ClaudeBan.isBannedApp(p))
        for (p in listOf("com.openai.chatgpt", "com.anthropical.app", "ai.x.grok")) {
            assertFalse(p, ClaudeBan.isBannedApp(p))
        }
    }

    @Test
    fun `nothing the phone can switch lifts it`() {
        assertEquals("Claude is blocked", decideBlock(inputs(claude))?.title)
        for (i in listOf(
            inputs(claude), inputs(claude, updatePaused = true), inputs(claude, quickEnforcing = false),
            inputs(claude, allowlistMode = true, rule = allowed(claude)),
            inputs(claude, allowlistMode = true, isEssential = true),
        )) assertEquals(BlockWhy.CLAUDE, decideBlock(i)?.why)
    }

    private val filter = WebContentFilter(emptyList(), emptyList(), emptyList(), emptyList(), EnglishStrings)

    @Test
    fun `its sites are blocked in the browser`() {
        for (url in listOf(
            "claude.ai", "https://claude.ai/new?incognito", "www.claude.ai/chat/abc", "claude.com",
            "platform.claude.com/workbench", "console.anthropic.com/login",
        )) {
            val hit = filter.checkUrl(url, emptyList(), emptyList())
            assertTrue(url, hit?.site == true)
            assertEquals(url, "Claude is blocked", hit?.title)
        }
    }

    @Test
    fun `a site that merely shares letters is left alone`() {
        for (url in listOf(
            "wikipedia.org/wiki/Claude_Monet", "google.com/search?q=claude", "notclaude.ai",
            "claude.airlines.com", "claude.community", "anthropic.com/news",
        )) assertNull(url, ClaudeBan.bannedSite(url))
    }

    /** The gap itself: it was the one AI app never read for words (invariant 96). */
    @Test
    fun `claude is no longer left out of the word check`() {
        assertFalse(WordSkip.skips(claude, setOf(claude), isBrowser = false, dangerZoneOn = false))
        assertTrue(WordSkip.neverSkipped(claude))
        assertTrue(WordSkip.ALWAYS.none { it in WordSkip.AI_APPS || ClaudeBan.isBannedApp(it) })
    }

    @Test
    fun `its cover is hidden in recents and named to the coach`() {
        assertTrue(RecentsScreen.hidesFor(BlockWhy.CLAUDE))
        assertEquals("Claude", CoverCoach.label(BlockWhy.CLAUDE, "Claude"))
        assertTrue(BlockWhy.CLAUDE in BlockWhy.ALL)
    }

    @Test
    fun `there is no switch, and the watcher keeps asking`() {
        assertFalse("claude" in source("data/SettingsStore.kt").readText().lowercase())
        val ban = source("service/ClaudeBan.kt").readText()
        assertFalse("the ban must not read settings", "SettingsStore" in ban || "Context" in ban)
        val body = source("service/BlockDecision.kt").readText()
            .substringAfter("internal fun decideBlock(i: BlockInputs): BlockReason? {")
        val ifs = body.lines().map { it.trim() }.filter { it.startsWith("if (") }
        assertTrue("asked fourth: ${ifs.take(4)}", "ClaudeBan.isBannedApp(i.pkg)" in ifs[3])
        val watcher = source("service/BlockerAccessibilityService.kt").readText()
        val recheck = watcher.substringAfter("private fun recheckMatters(", "").substringBefore("private fun ")
        assertTrue("ClaudeBan.isBannedApp(pkg)" in recheck)
        assertTrue("addAll(ClaudeBan.KNOWN_PACKAGES)" in watcher)
    }

    private fun source(path: String): File =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?: error("cannot find $path from ${File(".").absolutePath}")
}
