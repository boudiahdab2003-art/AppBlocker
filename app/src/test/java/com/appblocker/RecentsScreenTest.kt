package com.appblocker

import com.appblocker.service.BlockWhy
import com.appblocker.service.CoverGate
import com.appblocker.service.DiscoverFeed
import com.appblocker.service.GeminiTempChat
import com.appblocker.service.LowBatteryLock
import com.appblocker.service.RecentsScreen
import com.appblocker.service.RecentsScreen.Box
import com.appblocker.service.UltraSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What Recents keeps of a blocked screen — invariant 126.
 *
 * 4 Dec 2026: Recents showed him the image he had tapped in Instagram, because Android's picture of
 * a task is taken without the cover drawn over it. These pin the rules that decide which card to
 * hide and where its picture is. The geometry is his phone's, from his screenshot: 1080 wide, two
 * columns, each card a little under half the screen wide and twice as tall, the name above.
 */
class RecentsScreenTest {

    private val width = 1080
    private val title = Box(60, 400, 300, 450)
    private val card = Box(40, 380, 505, 1400)

    // ---- what is hidden -------------------------------------------------------------------------

    @Test
    fun `apps blocked for what they show are hidden, the Allowlist and the 5 percent lock are not`() {
        assertTrue(RecentsScreen.hidesFor(BlockWhy.INSTAGRAM))
        assertTrue(RecentsScreen.hidesFor(BlockWhy.STRICT))
        assertTrue(RecentsScreen.hidesFor(BlockWhy.QUICK))
        assertTrue(RecentsScreen.hidesFor(BlockWhy.LOCKOUT))
        // Hiding every app he did not list would hide Recents itself.
        assertFalse(RecentsScreen.hidesFor(BlockWhy.ALLOWLIST))
        assertFalse(RecentsScreen.hidesFor(BlockWhy.LOW_BATTERY))
    }

    @Test
    fun `a cover over what is on the screen marks the picture`() {
        assertTrue(RecentsScreen.coverTaints(BlockWhy.INSTAGRAM, "com.instagram.android", isAppBlock = true))
        assertTrue(RecentsScreen.coverTaints(null, CoverGate.WEB_KEY, isAppBlock = false))
        assertTrue(RecentsScreen.coverTaints(BlockWhy.SHORTS, CoverGate.SHORTS_KEY, isAppBlock = false))
        assertTrue(RecentsScreen.coverTaints(BlockWhy.DISCOVER, DiscoverFeed.KEY, isAppBlock = false))
        assertTrue(RecentsScreen.coverTaints(BlockWhy.GEMINI_TEMP, GeminiTempChat.KEY, isAppBlock = false))
    }

    @Test
    fun `a cover over a control, or for a reason about the app rather than its screen, does not`() {
        assertFalse(RecentsScreen.coverTaints(null, null, isAppBlock = false))
        assertFalse(RecentsScreen.coverTaints(BlockWhy.UNKNOWN, "strict_guard", isAppBlock = false))
        assertFalse(RecentsScreen.coverTaints(BlockWhy.UNKNOWN, "purchase", isAppBlock = false))
        assertFalse(RecentsScreen.coverTaints(BlockWhy.ULTRA_SAVER, UltraSaver.KEY, isAppBlock = false))
        assertFalse(RecentsScreen.coverTaints(BlockWhy.LOW_BATTERY, LowBatteryLock.KEY, isAppBlock = true))
        assertFalse(RecentsScreen.coverTaints(BlockWhy.ALLOWLIST, "com.some.game", isAppBlock = true))
    }

    // ---- names ----------------------------------------------------------------------------------

    @Test
    fun `names are compared trimmed, single-spaced and in lower case`() {
        assertEquals("instagram", RecentsScreen.key("  Instagram "))
        assertEquals("mi browser", RecentsScreen.key("Mi\n  Browser"))
        assertNull(RecentsScreen.key(null))
        assertNull(RecentsScreen.key(" X "))
    }

    @Test
    fun `a card names an app by its name, or its name and more after a separator`() {
        val hidden = setOf("instagram", "chrome")
        assertTrue(RecentsScreen.names("instagram", hidden))
        assertTrue(RecentsScreen.names("instagram, 2 minutes ago", hidden))
        assertTrue(RecentsScreen.names("chrome remote desktop", hidden))
        assertFalse(RecentsScreen.names("instagrammer", hidden))
        assertFalse(RecentsScreen.names("threads", hidden))
        assertFalse(RecentsScreen.names(null, hidden))
    }

    @Test
    fun `Recents is recognised by Xiaomi's launcher and its clear-all button only`() {
        assertTrue(RecentsScreen.isRecentsHost("com.miui.home"))
        assertFalse(RecentsScreen.isRecentsHost("com.google.android.apps.nexuslauncher"))
        assertFalse(RecentsScreen.isRecentsHost(null))
        assertTrue(RecentsScreen.isRecentsMarker("com.miui.home:id/clearAnimView"))
        assertFalse(RecentsScreen.isRecentsMarker("com.miui.home:id/workspace"))
        assertTrue(RecentsScreen.isRecentsWindowClass("com.miui.home.recents.RecentsActivity"))
        assertFalse(RecentsScreen.isRecentsWindowClass("com.miui.home.launcher.Launcher"))
    }

    // ---- where the picture is -------------------------------------------------------------------

    @Test
    fun `a card is tall, and about half the screen wide`() {
        assertTrue(RecentsScreen.isWholeCard(card, width))
        // Arranged horizontally the cards are wider, and still taller than wide.
        assertTrue(RecentsScreen.isWholeCard(Box(150, 300, 930, 1900), width))
        // The whole list, a home-screen icon cell and a title line are not cards.
        assertFalse(RecentsScreen.isWholeCard(Box(0, 0, 1080, 2400), width))
        assertFalse(RecentsScreen.isWholeCard(Box(0, 300, 270, 600), width))
        assertFalse(RecentsScreen.isWholeCard(title, width))
        assertFalse(RecentsScreen.isWholeCard(Box(0, 0, 0, 0), width))
    }

    @Test
    fun `the card that holds the name is found, and its picture starts under the name`() {
        val found = RecentsScreen.cardFor(title, listOf(card), width)
        assertEquals(card, found)
        assertEquals(Box(40, 450, 505, 1400), RecentsScreen.patchFor(title, card))
    }

    @Test
    fun `a picture just below its name is covered whole`() {
        val label = Box(60, 330, 300, 380)
        val below = Box(40, 400, 505, 1400)
        assertEquals(below, RecentsScreen.cardFor(label, listOf(below), width))
        assertEquals(below, RecentsScreen.patchFor(label, below))
    }

    /** The column the card sits in is card-shaped too; the smallest one is the card. */
    @Test
    fun `the smallest candidate wins, so a column never stands in for its card`() {
        val column = Box(40, 0, 520, 2400)
        assertEquals(card, RecentsScreen.cardFor(title, listOf(column, card), width))
    }

    @Test
    fun `a card in the other column or the next row is not this name's card`() {
        val otherColumn = Box(560, 380, 1040, 1400)
        val nextRow = Box(40, 1500, 505, 2500)
        assertNull(RecentsScreen.cardFor(title, listOf(otherColumn, nextRow), width))
    }

    /** Not finding a card is counted (`recents … odd`) and shows the picture — it never guesses. */
    @Test
    fun `no card shape means no patch`() {
        assertNull(RecentsScreen.cardFor(title, listOf(Box(0, 0, 1080, 2400), Box(0, 300, 270, 600)), width))
        assertNull(RecentsScreen.cardFor(Box(0, 0, 0, 0), listOf(card), width))
        assertNull(RecentsScreen.cardFor(title, listOf(card), 0))
    }

    @Test
    fun `a sliver too thin to hide anything is not a patch`() {
        assertNull(RecentsScreen.patchFor(title, Box(40, 380, 505, 520)))
    }
}
