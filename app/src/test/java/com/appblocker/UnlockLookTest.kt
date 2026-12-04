package com.appblocker

import com.appblocker.service.UnlockLook
import com.appblocker.service.UnlockLook.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The look at the screen right after an unlock — invariant 125.
 *
 * Screen-off takes every cover down and forgets the app in front. A blocked app left open was still
 * open at the unlock, and an app showing one still picture sends no event to be covered by — on
 * 4 Dec 2026 that was the image he had tapped, on screen for seconds after unlocking.
 */
class UnlockLookTest {

    private fun next(
        active: String?,
        last: String? = null,
        transient: Boolean = false,
        look: Int = 1,
    ) = UnlockLook.next(active, OWN, last, transient, look)

    /** The case it exists for: the forgotten app is in front again, and nothing has decided it. */
    @Test
    fun `an app in front that nothing has decided since the unlock is decided`() {
        assertEquals(Step.DECIDE, next(INSTAGRAM))
    }

    /** An event got there first: the cache is set again only by an event after the unlock, and that
     *  event already covered the app. Deciding it twice would count a second attempt. */
    @Test
    fun `an app its own event already decided is left alone`() {
        assertEquals(Step.STOP, next(INSTAGRAM, last = INSTAGRAM))
    }

    /** A different app than the cache is still a decision — the cache may be from before the lock. */
    @Test
    fun `a different app than the one remembered is decided`() {
        assertEquals(Step.DECIDE, next(INSTAGRAM, last = "com.android.chrome"))
    }

    /** Our screens are never blocked, and our cover is a window too. */
    @Test
    fun `our own window ends the looking`() {
        assertEquals(Step.STOP, next(OWN))
        assertEquals(Step.STOP, next(OWN, look = UnlockLook.MAX_LOOKS))
    }

    /** The keyguard leaving, a shade pulled straight down: those sit over an app and name none. */
    @Test
    fun `the keyguard or a shade in front is looked past, not decided`() {
        assertEquals(Step.AGAIN, next("com.android.systemui", transient = true))
        assertEquals(Step.AGAIN, next(null))
    }

    @Test
    fun `the looking ends after the last look`() {
        assertEquals(Step.AGAIN, next(null, look = UnlockLook.MAX_LOOKS - 1))
        assertEquals(Step.STOP, next(null, look = UnlockLook.MAX_LOOKS))
        assertEquals(Step.STOP, next("com.android.systemui", transient = true, look = UnlockLook.MAX_LOOKS))
        // ...but a readable app on the last look is still decided.
        assertEquals(Step.DECIDE, next(INSTAGRAM, look = UnlockLook.MAX_LOOKS))
    }

    /** Short enough to be gone before a finger finds the picture; long enough to see the keyguard go. */
    @Test
    fun `the looks fit inside a second and a half`() {
        val total = UnlockLook.FIRST_LOOK_MS + (UnlockLook.MAX_LOOKS - 1) * UnlockLook.LOOK_EVERY_MS
        assertTrue("looks last $total ms", total in 800L..1_500L)
        assertTrue(UnlockLook.FIRST_LOOK_MS < UnlockLook.LOOK_EVERY_MS)
    }

    private companion object {
        const val OWN = "com.appblocker"
        const val INSTAGRAM = "com.instagram.android"
    }
}
