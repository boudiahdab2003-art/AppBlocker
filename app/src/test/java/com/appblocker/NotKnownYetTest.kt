package com.appblocker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Invariant 144: **"not known yet" is not "off", and "can't tell" is not "over".**
 *
 * Android code a JVM test cannot run, so these read the source. The arithmetic behind them is in
 * [SessionClockTest] and [ItemLocksTest].
 */
class NotKnownYetTest {

    private fun source(path: String) = File("src/main/java/com/appblocker/$path").readText()

    /** The screens unlock every switch on "no Strict session", so that may not be the first guess. */
    @Test fun `the screens start from the saved session, not from none`() {
        val s = source("ui/FocusViewModel.kt")
        assertTrue("SettingsStore.strictSnapshot(app)" in s.substringAfter("private val atStart: Long =").substringBefore("\n\n"))
        val left = s.substringAfter("val remainingMillis: StateFlow<Long> =").substringBefore("val isActive")
        assertTrue(left.trimEnd().endsWith("SharingStarted.WhileSubscribed(5_000), atStart)"))
        val active = s.substringAfter("val isActive: StateFlow<Boolean> =").substringBefore("/**")
        assertTrue("SharingStarted.WhileSubscribed(5_000), atStart > 0L)" in active)
    }

    /** Both places that empty the row of an ended session ask whether it is over, not whether anything is left. */
    @Test fun `a session is only forgotten when it is over for good`() {
        val ticker = source("ui/FocusViewModel.kt").substringBefore("dao.clearEnded(")
        assertTrue("if (over && rowNotEmpty && !clearing) {" in ticker)
        assertTrue("val over = SessionClock.isOver(" in ticker)
        val runnable = source("service/BlockerAccessibilityService.kt")
            .substringAfter("private val focusClearRunnable = Runnable {").substringBefore(".clearEnded(")
        assertTrue("val over = SessionClock.isOver(" in runnable)
        assertTrue("if (over && (focusWallEnd > 0L || focusRealtimeEnd > 0L)) {" in runnable)
        assertFalse("strictRemaining()" in runnable)
    }

    /** The answer to a deleted conversation used to arrive in the empty chat and was saved again. */
    @Test fun `clearing the chat drops the answer on its way`() {
        val s = source("ui/CoachChatViewModel.kt")
        assertEquals(1, Regex("asking = viewModelScope\\.launch \\{").findAll(s).count())
        val clear = s.substringAfter("    fun clearChat() {").substringBefore("\n    }")
        assertTrue(clear.indexOf("asking?.cancel()") in 0 until clear.indexOf("AiCoach.clearChat("))
        assertTrue("_sending.value = false" in clear)
    }

    /** Read, change, write back: two at once and one of them is lost. */
    @Test fun `the report queue is changed by one at a time`() {
        val s = source("data/BugReportQueue.kt")
        for (name in listOf("enqueue", "markSent", "dropAutomatic")) {
            val body = s.substringAfter("    fun $name(").substringBefore("\n    }")
            val lock = body.indexOf("synchronized(this) {")
            assertTrue("$name", lock in 0 until body.indexOf("pending(context)"))
            assertTrue("$name", lock in 0 until body.indexOf("KEY_PENDING"))
        }
    }
}
