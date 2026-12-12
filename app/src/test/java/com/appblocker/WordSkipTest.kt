package com.appblocker

import com.appblocker.data.AppCategory
import com.appblocker.data.WordSkip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Invariant 87: the apps "check every app" leaves out, his choice of 10 Oct 2026 — YouTube, Claude
 * and WhatsApp, for battery. What it skips, what it never reaches, and the Strict rule on the write.
 * Invariant 129: social media, dating and AI chat apps are never on it.
 */
class WordSkipTest {

    private val whatsapp = "com.whatsapp"
    private val claude = "com.anthropic.claude"
    private val chrome = "com.android.chrome"
    private val list = setOf(whatsapp, claude)

    @Test
    fun `an app on the list is not read for words`() {
        assertTrue(WordSkip.skips(whatsapp, list, isBrowser = false, dangerZoneOn = false))
    }

    @Test
    fun `an app not on the list is read as before`() {
        assertFalse(WordSkip.skips("com.instagram.android", list, isBrowser = false, dangerZoneOn = false))
    }

    @Test
    fun `an empty list skips nothing`() {
        assertFalse(WordSkip.skips(whatsapp, emptySet(), isBrowser = false, dangerZoneOn = false))
    }

    @Test
    fun `a browser is never skipped, even if it is on the list`() {
        // The browser scan carries the site layer and the adult list, not just his words.
        assertFalse(WordSkip.skips(chrome, list + chrome, isBrowser = true, dangerZoneOn = false))
    }

    @Test
    fun `the danger hour reads every app, the skipped ones too`() {
        assertFalse(WordSkip.skips(whatsapp, list, isBrowser = false, dangerZoneOn = true))
    }

    @Test
    fun `outside Strict the list is stored as chosen`() {
        assertEquals(setOf(whatsapp, "com.google.android.youtube"),
            WordSkip.allowed(setOf(whatsapp), setOf(whatsapp, "com.google.android.youtube"), strict = false))
        assertEquals(emptySet<String>(), WordSkip.allowed(list, emptySet(), strict = false))
    }

    @Test
    fun `during Strict nothing can be added to the list`() {
        assertEquals(list, WordSkip.allowed(list, list + "com.google.android.youtube", strict = true))
    }

    @Test
    fun `during Strict an app can always be taken off the list`() {
        // Taking one off makes blocking stronger, and refusing that is never the safe direction.
        assertEquals(setOf(claude), WordSkip.allowed(list, setOf(claude), strict = true))
    }

    @Test
    fun `during Strict a swap is only the removal half`() {
        assertEquals(setOf(claude), WordSkip.allowed(list, setOf(claude, "com.google.android.youtube"), strict = true))
    }

    // ---- invariant 94: Spotify, always ------------------------------------------------------

    private val spotify = "com.spotify.music"

    @Test
    fun `Spotify is never read for words, with no list at all`() {
        assertTrue(WordSkip.skips(spotify, emptySet(), isBrowser = false, dangerZoneOn = false))
        assertTrue(WordSkip.skips("com.spotify.lite", emptySet(), isBrowser = false, dangerZoneOn = false))
    }

    /** A Strict session refuses additions to the list, and Spotify needs none — that is the point. */
    @Test
    fun `Spotify needs no list entry, so Strict does not stand in its way`() {
        val duringStrict = WordSkip.allowed(emptySet(), setOf(spotify), strict = true)
        assertEquals(emptySet<String>(), duringStrict)
        assertTrue(WordSkip.skips(spotify, duringStrict, isBrowser = false, dangerZoneOn = false))
    }

    @Test
    fun `the danger hour still reads Spotify`() {
        assertFalse(WordSkip.skips(spotify, emptySet(), isBrowser = false, dangerZoneOn = true))
    }

    @Test
    fun `the exception never reaches a browser or any other app`() {
        assertFalse(WordSkip.skips(spotify, emptySet(), isBrowser = true, dangerZoneOn = false))
        assertFalse(WordSkip.skips("com.instagram.android", emptySet(), isBrowser = false, dangerZoneOn = false))
        assertTrue(WordSkip.ALWAYS.none { it == chrome })
    }

    // ---- invariant 96: Claude, always -------------------------------------------------------

    @Test
    fun `Claude is never read for words, with no list at all`() {
        assertTrue(WordSkip.skips(claude, emptySet(), isBrowser = false, dangerZoneOn = false))
    }

    @Test
    fun `the danger hour still reads Claude`() {
        assertFalse(WordSkip.skips(claude, emptySet(), isBrowser = false, dangerZoneOn = true))
    }

    // ---- invariant 129: where a relapse can start is always read --------------------------------

    private val risky = listOf(
        "com.reddit.frontpage", "com.twitter.android", "ai.x.grok", "com.zhiliaoapp.musically",
        "org.telegram.messenger", "com.discord", "com.snapchat.android", "com.tinder",
        "ai.character.app", "com.instagram.android", "com.instagram.barcelona",
        "com.openai.chatgpt", "com.google.android.apps.bard", "com.microsoft.copilot",
    )

    /** 12 Dec 2026, his words: "reddit x grok and other social media how did you forget all of this". */
    @Test
    fun `reddit, x, grok and the other feeds are read even if they are on the list`() {
        for (p in risky) {
            assertTrue(p, WordSkip.neverSkipped(p))
            assertFalse(p, WordSkip.skips(p, setOf(p), isBrowser = false, dangerZoneOn = false))
        }
    }

    @Test
    fun `they cannot be stored, in Strict or out of it`() {
        val target = risky.toSet() + whatsapp
        assertEquals(setOf(whatsapp), WordSkip.allowed(emptySet(), target, strict = false))
        // Already on the list from before: Strict keeps what was there, but never these.
        assertEquals(setOf(whatsapp), WordSkip.allowed(target, target, strict = true))
    }

    @Test
    fun `the picker does not offer them, nor any social app that is not a messenger`() {
        for (p in risky) assertTrue(p, WordSkip.mustBeChecked(p, AppCategory.SOCIAL))
        for (p in risky) assertTrue("by name, even with no category: $p", WordSkip.mustBeChecked(p, null))
        // A feed nobody listed by name is still caught by what the phone says it is.
        assertTrue(WordSkip.mustBeChecked("com.example.newfeed", AppCategory.SOCIAL))
    }

    @Test
    fun `what he chose himself stays his choice`() {
        // WhatsApp and YouTube, his picks of 10 Oct (invariant 87); Spotify and Claude, always.
        assertFalse(WordSkip.mustBeChecked(whatsapp, AppCategory.SOCIAL))
        assertTrue(WordSkip.skips(whatsapp, setOf(whatsapp), isBrowser = false, dangerZoneOn = false))
        assertFalse(WordSkip.mustBeChecked("com.google.android.youtube", AppCategory.ENTERTAINMENT))
        assertTrue(WordSkip.skips("com.google.android.youtube", setOf("com.google.android.youtube"),
            isBrowser = false, dangerZoneOn = false))
        assertFalse(WordSkip.mustBeChecked(spotify, AppCategory.ENTERTAINMENT))
        assertFalse(WordSkip.mustBeChecked(claude, AppCategory.PRODUCTIVITY))
        // An ordinary app is still offered.
        assertFalse(WordSkip.mustBeChecked("com.example.notes", AppCategory.PRODUCTIVITY))
    }

    /** "The ai apps shouldnt be able to skip just claude because i use it for the app." */
    @Test
    fun `among the AI apps only Claude is left out`() {
        assertTrue(WordSkip.skips(claude, emptySet(), isBrowser = false, dangerZoneOn = false))
        assertFalse(WordSkip.neverSkipped(claude))
        for (p in listOf("com.openai.chatgpt", "com.google.android.apps.bard", "com.google.android.googlequicksearchbox",
            "ai.perplexity.app.android", "com.deepseek.chat")) {
            assertFalse(p, WordSkip.skips(p, setOf(p), isBrowser = false, dangerZoneOn = false))
            assertTrue(p, WordSkip.mustBeChecked(p, AppCategory.PRODUCTIVITY))
        }
    }

    @Test
    fun `the lists do not contradict each other`() {
        assertTrue(WordSkip.NEVER.intersect(WordSkip.MESSENGERS).isEmpty())
        assertTrue(WordSkip.NEVER.intersect(WordSkip.ALWAYS).isEmpty())
        assertTrue(WordSkip.ALWAYS.none { WordSkip.neverSkipped(it) })
        assertTrue(WordSkip.MESSENGERS.none { WordSkip.neverSkipped(it) })
    }

    @Test
    fun `the screens ask the same rule`() {
        val picker = source("ui/WordSkipPicker.kt").readText()
        assertTrue("the picker must hide what must be checked", "WordSkip.mustBeChecked(" in picker)
        val screen = source("ui/KeywordsScreen.kt").readText()
        assertTrue("the Blocked words screen must clean old entries", "WordSkip.mustBeChecked(" in screen)
    }

    private fun source(path: String): File =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?: error("cannot find $path from ${File(".").absolutePath}")
}
