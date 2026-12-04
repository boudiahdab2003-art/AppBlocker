package com.appblocker

import com.appblocker.data.RecentsTaint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which apps' Recents pictures show what a cover hid — invariant 126.
 *
 * Android takes a task's Recents picture from the app's own window, without the cover over it. So an
 * app left with a cover over it leaves a picture of exactly what was blocked, and it keeps it until
 * Android takes a new one: the next time the app leaves the front with nothing over it.
 */
class RecentsTaintTest {

    private val day = 24 * 60 * 60_000L
    private val now = 100 * day

    @Test
    fun `an app left with a cover over it is remembered`() {
        val list = RecentsTaint.update(emptyMap(), CHROME, covered = true, now = now)
        assertEquals(mapOf(CHROME to now), list)
    }

    /** The new picture is of something the blocker let him see — it is not hidden any more. */
    @Test
    fun `leaving the same app uncovered forgets it`() {
        val list = RecentsTaint.update(mapOf(CHROME to now - day), CHROME, covered = false, now = now)
        assertTrue(list.isEmpty())
    }

    @Test
    fun `leaving another app touches nobody else's entry`() {
        val start = mapOf(CHROME to now - day)
        assertEquals(start, RecentsTaint.update(start, "com.whatsapp", covered = false, now = now))
    }

    /** "Unchanged" is what keeps the watcher from writing to disk on every app switch. */
    @Test
    fun `an uncovered switch on an empty list changes nothing`() {
        val start = emptyMap<String, Long>()
        assertEquals(start, RecentsTaint.update(start, CHROME, covered = false, now = now))
    }

    @Test
    fun `a second cover refreshes the time`() {
        val list = RecentsTaint.update(mapOf(CHROME to now - day), CHROME, covered = true, now = now)
        assertEquals(now, list[CHROME])
    }

    @Test
    fun `entries nobody has seen for the keep time are forgotten`() {
        val start = mapOf(CHROME to now - RecentsTaint.KEEP_MS, "com.reddit" to now - RecentsTaint.KEEP_MS + 1)
        val list = RecentsTaint.update(start, "com.whatsapp", covered = false, now = now)
        assertFalse(CHROME in list)
        assertTrue("com.reddit" in list)
    }

    /** A clock set back must not throw a fresh entry away: an age below zero is not old. */
    @Test
    fun `a clock set back keeps an entry`() {
        val list = RecentsTaint.update(mapOf(CHROME to now + day), "com.whatsapp", covered = false, now = now)
        assertTrue(CHROME in list)
    }

    @Test
    fun `the list is bounded and the oldest go first`() {
        val full = (1..RecentsTaint.MAX_APPS).associate { "app.$it" to now - day + it }
        val list = RecentsTaint.update(full, CHROME, covered = true, now = now)
        assertEquals(RecentsTaint.MAX_APPS, list.size)
        assertTrue(CHROME in list)
        assertFalse("app.1" in list)
        assertTrue("app.2" in list)
    }

    @Test
    fun `the stored form reads back as written`() {
        val list = mapOf(CHROME to now, "com.instagram.android" to now - 5)
        assertEquals(list, RecentsTaint.decode(RecentsTaint.encode(list)))
        assertTrue(RecentsTaint.decode(null).isEmpty())
        assertTrue(RecentsTaint.decode("").isEmpty())
        // A damaged entry is skipped, never thrown: this is read on the watcher's hot path.
        assertEquals(mapOf(CHROME to 7L), RecentsTaint.decode("$CHROME@7;broken;@9;x@y"))
    }

    private companion object {
        const val CHROME = "com.android.chrome"
    }
}
