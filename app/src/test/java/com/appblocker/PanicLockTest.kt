package com.appblocker

import com.appblocker.data.AppCategory
import com.appblocker.data.PanicLock
import com.appblocker.data.WordSkip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 132 — the one-tap "I'm struggling" lock.** 14 Dec 2026, his words: "This 1 click
 * protocol should block all social media apps except whatsapp to a certain time include youtube
 * until i get better". His picks: until 6:00, and nothing else (no AI apps, no browsers).
 */
class PanicLockTest {

    private val other = AppCategory.OTHER

    @Test
    fun `social media and youtube are locked`() {
        for (p in listOf(
            "com.reddit.frontpage", "com.twitter.android", "com.zhiliaoapp.musically", "com.snapchat.android",
            "com.facebook.katana", "org.telegram.messenger", "com.discord", "com.tinder",
            "com.google.android.youtube", "org.schabi.newpipe", "app.revanced.android.youtube",
        )) {
            assertTrue(p, PanicLock.isTarget(p, other))
        }
        // A feed nobody listed, that the phone calls social media.
        assertTrue(PanicLock.isTarget("com.example.newfeed", AppCategory.SOCIAL))
    }

    @Test
    fun `whatsapp is spared, even where the phone calls it social media`() {
        for (p in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            assertFalse(p, PanicLock.isTarget(p, AppCategory.SOCIAL))
        }
    }

    @Test
    fun `the other messengers stay open - texts, signal, messenger, teams`() {
        for (p in listOf(
            "com.google.android.apps.messaging", "org.thoughtcrime.securesms", "com.facebook.orca",
            "com.microsoft.teams", "us.zoom.videomeetings",
        )) {
            assertFalse(p, PanicLock.isTarget(p, AppCategory.SOCIAL))
        }
    }

    /** His pick: "nothing else" — not the AI apps, not the browsers, not YouTube Music. */
    @Test
    fun `nothing else is taken`() {
        for (p in listOf(
            "com.anthropic.claude", "com.openai.chatgpt", "ai.character.app", "com.android.chrome",
            "com.brave.browser", "com.google.android.apps.youtube.music", "com.spotify.music",
        )) {
            assertFalse(p, PanicLock.isTarget(p, other))
        }
        for (p in WordSkip.AI_APPS) assertFalse(p, PanicLock.isTarget(p, AppCategory.SOCIAL))
    }

    /** Already blocked for good: a lock on them would be noise in the Locks list. */
    @Test
    fun `the apps banned for good are not locked again`() {
        for (p in listOf("com.instagram.android", "ai.x.grok", "com.mi.globalbrowser")) {
            assertFalse(p, PanicLock.isTarget(p, AppCategory.SOCIAL))
        }
    }

    /** A lock comes before the essentials check in Blocklist mode, so one must never land there. */
    @Test
    fun `an essential app is never locked, whatever its category`() {
        val installed = mapOf(
            "com.reddit.frontpage" to other,
            "com.example.dialer" to AppCategory.SOCIAL,
            "com.google.android.youtube" to AppCategory.ENTERTAINMENT,
            "com.whatsapp" to AppCategory.SOCIAL,
        )
        assertEquals(
            setOf("com.reddit.frontpage", "com.google.android.youtube"),
            PanicLock.targets(installed, essential = setOf("com.example.dialer")),
        )
    }

    @Test
    fun `it runs until six in the morning`() {
        assertEquals(8 * HOUR, PanicLock.durationMs(22, 0))
        assertEquals(5 * HOUR + 30 * MIN, PanicLock.durationMs(0, 30))
        assertEquals(15 * HOUR + 50 * MIN, PanicLock.durationMs(14, 10))
        assertEquals(24 * HOUR, PanicLock.durationMs(6, 0))
    }

    /** A tap at 5:50 must not lock for ten minutes. */
    @Test
    fun `it never lasts less than three hours`() {
        assertEquals(PanicLock.MIN_LOCK_MS, PanicLock.durationMs(5, 50))
        assertEquals(PanicLock.MIN_LOCK_MS, PanicLock.durationMs(3, 30))
        assertEquals(3 * HOUR, PanicLock.MIN_LOCK_MS)
    }

    // ---- shape -----------------------------------------------------------------------------------

    /**
     * The tap is a lock, not a rule: it must go through ItemLocks (unbreakable, lengthened never
     * shortened) and never write the block list or a setting a pause could undo.
     */
    @Test
    fun `the tap stores locks and nothing else`() {
        val lock = source("data/PanicLock.kt")
        assertTrue("engage must lock through ItemLocks.lockAllFor", "ItemLocks.lockAllFor(" in lock)
        for (w in listOf("SettingsStore.set", "appRuleDao", "upsert(", "loadLaunchableApps", "ensureLoaded")) {
            assertFalse("PanicLock must not use $w", w in lock)
        }
        val screen = source("ui/BlockingScreen.kt")
        assertTrue("the Blocking tab must show the button", "PanicButton()" in screen)
        assertTrue(
            "the button must come before the status card",
            screen.indexOf("PanicButton()") in 0 until screen.indexOf("StatusHero("),
        )
    }

    private fun source(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }?.readText()
            ?: error("cannot find $path from ${File(".").absolutePath}")

    private companion object {
        const val MIN = 60_000L
        const val HOUR = 60 * MIN
    }
}
