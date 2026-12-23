package com.appblocker

import com.appblocker.data.SmartSuggestions
import com.appblocker.ui.HeroState
import com.appblocker.ui.heroOffers
import com.appblocker.ui.heroStateOf
import com.appblocker.ui.heroStrictMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 120 — the Blocking tab, "Status first" (29 Nov 2026).** His ask "start improve the
 * blocking page in the app design"; three directions drawn side by side, he picked A: one card that
 * says in words whether he is protected, Strict and Timer as its big buttons, pausing as small text.
 */
class BlockingHeroTest {

    private fun ui(name: String): String =
        listOf(File("src/main/java/com/appblocker/ui/$name"), File("app/src/main/java/com/appblocker/ui/$name"))
            .first { it.isFile }.readText()

    private fun state(
        configured: Boolean = true, paused: Boolean = false, strict: Long = 0L, session: Boolean = false,
        allowlist: Boolean = false,
    ) = heroStateOf(
        configured = configured, paused = paused, strictRemainingMs = strict,
        sessionActive = session, sessionLabel = "Time left", sessionRemainingMs = 60_000L,
        apps = 17, words = 5, adult = true, allowlist = allowlist, allowed = 3,
    )

    @Test
    fun `the card says what is true, Strict first`() {
        assertEquals(HeroState.Protected(17, 5, true, false, 3), state())
        assertEquals(HeroState.Paused(17), state(paused = true))
        assertEquals("an allowlist has no apps on a block list", HeroState.Paused(0), state(paused = true, allowlist = true))
        assertEquals(HeroState.Setup, state(configured = false))
        assertTrue(state(session = true) is HeroState.Session)
        // Strict wins over everything, even a paused Quick Block: its list is blocked either way.
        assertTrue(state(paused = true, strict = 5_000L) is HeroState.Strict)
        assertTrue(state(session = true, strict = 5_000L) is HeroState.Strict)
    }

    /** Invariant 97: in Allowlist mode Stop works during Strict, because Strict's own list keeps blocking. */
    @Test
    fun `during Strict only an allowlist can still be paused`() {
        assertFalse((state(strict = 5_000L) as HeroState.Strict).canPauseAllowlist)
        assertTrue((state(strict = 5_000L, allowlist = true) as HeroState.Strict).canPauseAllowlist)
        assertFalse((state(strict = 5_000L, allowlist = true, paused = true) as HeroState.Strict).canPauseAllowlist)
    }

    @Test
    fun `Strict on the big button is an hour by day and two in the evening`() {
        assertEquals(60, heroStrictMinutes(14))
        assertEquals(120, heroStrictMinutes(21))
        assertEquals(120, heroStrictMinutes(2))
    }

    @Test
    fun `stronger moves are the big buttons, pausing is small text`() {
        val hero = ui("StatusHero.kt")
        assertTrue("HeroLink(stringResource(R.string.hero_pause), onPause)" in hero)
        assertFalse("pausing is never a big button", "HeroPrimary(stringResource(R.string.hero_pause)" in hero)
        assertTrue("HeroPrimary(stringResource(R.string.suggest_btn_resume), onResume)" in hero)
        // Not the screen's scope: a tap on Strict must start it even if the tab is left at once.
        assertFalse("rememberCoroutineScope" in hero)
        assertTrue("heroScope.launch" in hero)
        val screen = ui("BlockingScreen.kt")
        assertTrue("StatusHero(" in screen && "BlockingTiles(" in screen)
        assertFalse("the old card's big Stop button is gone", "Icons.Filled.Stop, \"Stop\"" in screen)
    }

    /** Nothing twice on one page: what the status card offers, the suggestions leave out. */
    @Test
    fun `the suggestions do not repeat the status card`() {
        assertTrue(heroOffers(SmartSuggestions.Move.RESUME_QUICK_BLOCK, quickPaused = true))
        assertTrue("Strict is on the card whenever Quick Block runs", heroOffers(SmartSuggestions.Move.STRICT, quickPaused = false))
        assertFalse("paused, the card's button is Turn it back on: Strict stays a suggestion", heroOffers(SmartSuggestions.Move.STRICT, quickPaused = true))
        assertFalse(heroOffers(SmartSuggestions.Move.BROWSER_TONIGHT, quickPaused = false))
        val card = ui("SuggestionsCard.kt")
        assertTrue(".filter { m -> !heroOffers(m.move, quickPaused) }" in card)
        assertTrue(".filter { it.action.type !in HERO_TYPES }" in card)
    }

    /** Seen on the emulator, 29 Nov: Strict started from the card, and the coach's "Strict 15 h" stayed
     *  under it until the next five-minute look. The coach's own switch (invariant 148) counts the same way. */
    @Test
    fun `the suggestions follow a tap on the status card at once`() {
        assertTrue("LaunchedEffect(resumeTick, apps.size, stateKey, coachOn)" in ui("SuggestionsCard.kt"))
        assertTrue("stateKey = listOf(focusActive, settingsChanged)" in ui("BlockingScreen.kt"))
    }
}
