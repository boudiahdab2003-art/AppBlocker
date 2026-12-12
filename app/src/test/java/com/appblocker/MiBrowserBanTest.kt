package com.appblocker

import com.appblocker.data.AppRule
import com.appblocker.data.BlockMode
import com.appblocker.service.BlockInputs
import com.appblocker.service.BlockWhy
import com.appblocker.service.CoverCoach
import com.appblocker.service.MiBrowserBan
import com.appblocker.service.RecentsScreen
import com.appblocker.service.decideBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 131 — Mi Browser is blocked completely, with no switch.** 12 Dec 2026, his words: "Mi
 * browser should always be blocked". Built like the Instagram and Grok bans (invariants 112, 128):
 * nothing the phone can change may lift it, and it does not wait for Mi Browser to be recognised as
 * a browser.
 */
class MiBrowserBanTest {

    private fun inputs(
        pkg: String,
        updatePaused: Boolean = false,
        quickEnforcing: Boolean = true,
        rule: AppRule? = null,
        allowlistMode: Boolean = false,
        isEssential: Boolean = false,
        isRealBrowser: Boolean = false,
        isUnsupportedBrowser: Boolean = false,
    ) = BlockInputs(
        pkg = pkg,
        updatePaused = updatePaused,
        lockoutRemainingMs = 0L,
        lockoutWord = null,
        strict = false,
        dangerZoneRemainingMs = 0L,
        isRealBrowser = isRealBrowser,
        quickEnforcing = quickEnforcing,
        allowlistEnforcing = quickEnforcing,
        rule = rule,
        allowlistMode = allowlistMode,
        isEssential = { isEssential },
        schedules = emptyList(),
        isUnsupportedBrowser = isUnsupportedBrowser,
        usedMinutesToday = { 0 },
        opensToday = { 0 },
        scheduleConditionMet = { false },
        scheduleLabel = { "" },
        hourMinuteLabel = { "" },
        words = EnglishStrings,
    )

    private fun allowed(pkg: String) = AppRule(
        packageName = pkg, appLabel = "Mi Browser", isBlocked = false, mode = BlockMode.HARD,
        isAllowed = true,
    )

    @Test
    fun `every name xiaomi's browser ships under is banned, other browsers are not`() {
        for (p in listOf("com.mi.globalbrowser", "com.mi.globalbrowser.mini", "com.miui.browser", "com.android.browser")) {
            assertTrue(p, MiBrowserBan.isBannedApp(p))
        }
        for (p in listOf(
            "com.android.chrome", "com.brave.browser", "org.mozilla.firefox", "com.microsoft.emmx",
            "com.sec.android.app.sbrowser", "com.miui.home", "com.miui.securitycenter", "com.miui.videoplayer",
        )) {
            assertFalse(p, MiBrowserBan.isBannedApp(p))
        }
    }

    @Test
    fun `mi browser is blocked with nothing on the block list, browser or not`() {
        val r = decideBlock(inputs("com.mi.globalbrowser"))
        assertEquals(BlockWhy.MI_BROWSER, r?.why)
        assertEquals("Mi Browser is blocked", r?.title)
        // Recognised as a browser the app can read, it is still this ban that answers.
        assertEquals(BlockWhy.MI_BROWSER, decideBlock(inputs("com.miui.browser", isRealBrowser = true))?.why)
    }

    @Test
    fun `nothing the phone can switch lifts it`() {
        val p = "com.mi.globalbrowser"
        assertEquals(BlockWhy.MI_BROWSER, decideBlock(inputs(p, updatePaused = true))?.why)
        assertEquals(BlockWhy.MI_BROWSER, decideBlock(inputs(p, quickEnforcing = false))?.why)
        assertEquals(BlockWhy.MI_BROWSER, decideBlock(inputs(p, allowlistMode = true, rule = allowed(p)))?.why)
        assertEquals(BlockWhy.MI_BROWSER, decideBlock(inputs(p, allowlistMode = true, isEssential = true))?.why)
        assertEquals(BlockWhy.MI_BROWSER, decideBlock(inputs(p, rule = allowed(p).copy(isBlocked = false)))?.why)
    }

    @Test
    fun `chrome is not blocked by this`() {
        assertNull(decideBlock(inputs("com.android.chrome", isRealBrowser = true)))
    }

    @Test
    fun `its cover is hidden in recents and named to the coach`() {
        assertTrue(RecentsScreen.hidesFor(BlockWhy.MI_BROWSER))
        assertEquals("Mi Browser", CoverCoach.label(BlockWhy.MI_BROWSER, "Mi Browser"))
        assertTrue(BlockWhy.MI_BROWSER in BlockWhy.ALL)
        assertTrue("BlockLog truncates why to 16", BlockWhy.MI_BROWSER.length <= 16)
    }

    @Test
    fun `there is no switch for it anywhere`() {
        val store = source("data/SettingsStore.kt").readText().lowercase()
        for (word in listOf("mibrowser", "mi_browser", "mi browser", "globalbrowser")) {
            assertFalse("a setting for the Mi Browser ban would be a switch ($word)", word in store)
        }
        val ban = source("service/MiBrowserBan.kt").readText()
        assertFalse("the ban must not read settings", "SettingsStore" in ban || "Context" in ban)
    }

    @Test
    fun `the ban is asked right after instagram and grok, before every switchable layer`() {
        val text = source("service/BlockDecision.kt").readText()
        val body = text.substringAfter("internal fun decideBlock(i: BlockInputs): BlockReason? {")
        val ifs = body.lines().map { it.trim() }.filter { it.startsWith("if (") }
        assertTrue("decideBlock must ask the Mi Browser ban third: ${ifs.take(3)}",
            "MiBrowserBan.isBannedApp(i.pkg)" in ifs[2])
        val watcher = source("service/BlockerAccessibilityService.kt").readText()
        val recheck = watcher.substringAfter("private fun recheckMatters(", "").substringBefore("private fun ")
        assertTrue("recheckMatters must keep re-checking Mi Browser", "MiBrowserBan.isBannedApp(pkg)" in recheck)
        assertTrue("Recents must ask about Mi Browser's card", "addAll(MiBrowserBan.PACKAGES)" in watcher)
    }

    private fun source(path: String): File =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?: error("cannot find $path from ${File(".").absolutePath}")
}
