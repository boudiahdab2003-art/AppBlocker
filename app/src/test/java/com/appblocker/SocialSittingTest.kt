package com.appblocker

import com.appblocker.data.AppCategory
import com.appblocker.data.SocialNudge
import com.appblocker.data.SocialSitting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The time check-ins' clock (invariant 134): his picks were 15 minutes in one go, then every 10, on
 * the "I'm struggling" apps. Times are monotonic milliseconds, as the watcher passes them.
 */
class SocialSittingTest {

    private val min = 60_000L
    private val first = 15 * min
    private val repeat = SocialNudge.REPEAT_MS

    @Test
    fun `the first card is due fifteen minutes into a sitting, then every ten`() {
        val s = SocialSitting()
        s.onApp("com.zhiliaoapp.musically", counts = true, now = 0L)
        assertEquals(15 * min, s.dueAt(first, repeat))
        s.onWarned(15 * min, first, repeat)
        assertEquals(1, s.cardsShown)
        assertEquals(25 * min, s.dueAt(first, repeat))
        s.onWarned(25 * min, first, repeat)
        assertEquals(35 * min, s.dueAt(first, repeat))
    }

    @Test
    fun `moving between social apps is one sitting`() {
        val s = SocialSitting()
        s.onApp("com.zhiliaoapp.musically", true, 0L)
        s.onApp("com.reddit.frontpage", true, 6 * min)
        assertEquals(15 * min, s.dueAt(first, repeat))
        assertTrue("two apps: the card says social media, not one app's name", s.mixed)
    }

    @Test
    fun `one app all along is named`() {
        val s = SocialSitting()
        s.onApp("com.reddit.frontpage", true, 0L)
        s.onApp("com.reddit.frontpage", true, 5 * min) // another window of the same app
        assertFalse(s.mixed)
        assertEquals("com.reddit.frontpage", s.firstPkg)
    }

    @Test
    fun `a short trip out pauses the sitting and is taken out of the minutes`() {
        val s = SocialSitting()
        s.onApp("com.reddit.frontpage", true, 0L)
        s.onApp("com.whatsapp", counts = false, now = 10 * min) // a reply
        assertEquals("no card while away", SocialSitting.NONE, s.dueAt(first, repeat))
        s.onApp("com.reddit.frontpage", true, 11 * min)
        assertEquals(10 * min, s.usedMs(11 * min))
        assertEquals("the minute away pushes the card a minute later", 16 * min, s.dueAt(first, repeat))
    }

    @Test
    fun `two minutes away ends the sitting`() {
        val s = SocialSitting()
        s.onApp("com.reddit.frontpage", true, 0L)
        s.onWarned(15 * min, first, repeat)
        s.leave(20 * min) // screen off, or home
        s.onApp("com.reddit.frontpage", true, 20 * min + SocialSitting.BREAK_MS)
        assertEquals(0L, s.usedMs(20 * min + SocialSitting.BREAK_MS))
        assertEquals(0, s.cardsShown)
        assertEquals(20 * min + SocialSitting.BREAK_MS + first, s.dueAt(first, repeat))
    }

    @Test
    fun `just under two minutes away does not`() {
        val s = SocialSitting()
        s.onApp("com.reddit.frontpage", true, 0L)
        s.leave(5 * min)
        s.onApp("com.reddit.frontpage", true, 5 * min + SocialSitting.BREAK_MS - 1)
        assertEquals(5 * min, s.usedMs(5 * min + SocialSitting.BREAK_MS - 1))
    }

    @Test
    fun `a late card books the next one ahead, never a burst to catch up`() {
        val s = SocialSitting()
        s.onApp("com.reddit.frontpage", true, 0L)
        // The moment was wrong at 15 (a block screen up) and the card finally showed at 31.
        s.onWarned(31 * min, first, repeat)
        val next = s.dueAt(first, repeat)
        assertTrue("next card must be in the future, was ${next / min} min", next > 31 * min)
        assertEquals(35 * min, next)
    }

    @Test
    fun `nothing counts until a social app is in front`() {
        val s = SocialSitting()
        s.onApp("com.android.chrome", counts = false, now = 0L)
        assertEquals(SocialSitting.NONE, s.dueAt(first, repeat))
        assertEquals(0L, s.usedMs(10 * min))
    }

    @Test
    fun `switching it off forgets the sitting`() {
        val s = SocialSitting()
        s.onApp("com.reddit.frontpage", true, 0L)
        s.reset()
        assertEquals(SocialSitting.NONE, s.dueAt(first, repeat))
        assertEquals(0L, s.usedMs(20 * min))
    }

    @Test
    fun `a raised number moves the card later`() {
        val s = SocialSitting()
        s.onApp("com.reddit.frontpage", true, 0L)
        assertEquals(30 * min, s.dueAt(30 * min, repeat))
    }

    /** His pick: the same apps as "I'm struggling" — social media and YouTube, never WhatsApp. */
    @Test
    fun `the apps that count are the I'm struggling apps`() {
        assertTrue(SocialNudge.counts("com.google.android.youtube", AppCategory.OTHER))
        assertTrue(SocialNudge.counts("com.zhiliaoapp.musically", AppCategory.OTHER))
        assertTrue(SocialNudge.counts("some.new.social.app", AppCategory.SOCIAL))
        assertFalse(SocialNudge.counts("com.whatsapp", AppCategory.SOCIAL))
        assertFalse(SocialNudge.counts("org.thoughtcrime.securesms", AppCategory.SOCIAL))
        assertFalse(SocialNudge.counts("com.android.chrome", AppCategory.OTHER))
        assertFalse(SocialNudge.counts("com.anthropic.claude", AppCategory.OTHER))
    }

    @Test
    fun `fifteen minutes is the default and the choices offer it`() {
        assertEquals(15, SocialNudge.DEFAULT_MINUTES)
        assertTrue(SocialNudge.DEFAULT_MINUTES in SocialNudge.CHOICES)
    }
}
