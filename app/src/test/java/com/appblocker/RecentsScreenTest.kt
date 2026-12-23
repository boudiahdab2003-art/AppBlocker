package com.appblocker

import com.appblocker.data.BugReport
import com.appblocker.service.BlockWhy
import com.appblocker.service.CoverGate
import com.appblocker.service.DiscoverFeed
import com.appblocker.service.GeminiTempChat
import com.appblocker.service.LowBatteryLock
import com.appblocker.service.RecentsScreen
import com.appblocker.service.RecentsScreen.Box
import com.appblocker.service.RecentsScreen.Named
import com.appblocker.service.RecentsScreen.Verdict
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

    // ---- cards the edge of the screen cuts off --------------------------------------------------

    private val screen = Box(0, 0, width, 2400)

    /** A name in sight, inside [cardBox] in a list as big as the screen, the way a launcher nests them. */
    private fun named(
        name: Box,
        vararg around: Box,
        byText: Boolean = true,
        inSight: Boolean = true,
        frame: Box = screen,
    ) = Named(name, byText, inSight, candidates = around.toList() + frame, around = around.toList(), frame = frame)

    private fun judge(n: Named) = RecentsScreen.judge(n, width)

    @Test
    fun `a whole card is judged as it always was`() {
        assertEquals(Verdict(Box(40, 450, 505, 1400)), judge(named(title, card)))
    }

    /**
     * The third row on his phone, always cut by the bottom of the screen: 465 wide and only 500 of its
     * 1020 pixels in sight. Not "tall", so it was counted as odd and its picture was left showing.
     */
    @Test
    fun `a card cut off by the bottom of the screen is hidden`() {
        val name = Box(60, 1920, 300, 1970)
        assertEquals(Verdict(Box(40, 1970, 505, 2400)), judge(named(name, Box(40, 1900, 505, 2400))))
    }

    /** The row the name sits in reaches the edge as well; the card is the larger of the two. */
    @Test
    fun `the row around the name does not stand in for the cut card`() {
        val name = Box(60, 2100, 300, 2150)
        val row = Box(40, 2080, 505, 2400)
        val cut = Box(30, 2060, 515, 2400)
        assertEquals(Verdict(Box(30, 2150, 515, 2400)), judge(named(name, row, cut)))
    }

    @Test
    fun `a list that ends above the edge of the screen cuts its cards off there`() {
        val list = Box(0, 200, width, 2100)
        val name = Box(60, 1720, 300, 1770)
        val cut = Box(40, 1700, 505, 2100)
        assertEquals(Verdict(Box(40, 1770, 505, 2100)), judge(named(name, cut, frame = list)))
        // Measured against the whole screen the same box ends in the middle of nowhere.
        assertEquals(Verdict(odd = true), judge(named(name, cut)))
    }

    /** Scrolled up, the name goes out of sight first, and nothing else says whose the picture is. */
    @Test
    fun `a card whose name has scrolled off the top is hidden whole`() {
        val gone = Box(60, 0, 300, 0)
        val cut = Box(40, 0, 505, 400)
        assertEquals(Verdict(cut), judge(named(gone, cut, inSight = false)))
        val almostWhole = Box(40, 0, 505, 900)
        assertEquals(Verdict(almostWhole), judge(named(gone, almostWhole, inSight = false)))
    }

    /** Below the fold, and the app's own icon on a home page behind Recents: nothing in sight. */
    @Test
    fun `a name out of sight with no card in sight around it is not odd`() {
        assertEquals(Verdict(), judge(named(Box(0, 0, 0, 0), inSight = false)))
        assertEquals(Verdict(), judge(named(Box(0, 0, 0, 0), Box(300, 900, 540, 1100), inSight = false)))
    }

    /** Arranged horizontally, the cards on either side of the middle one show only an edge. */
    @Test
    fun `a card cut off by the side of the screen is hidden however little of it shows`() {
        val left = Box(0, 300, 110, 1900)
        assertEquals(Verdict(left), judge(named(Box(0, 0, 0, 0), left, inSight = false)))
        val right = Box(1000, 300, 1080, 1900)
        assertEquals(Verdict(Box(1000, 370, 1080, 1900)), judge(named(Box(1010, 320, 1080, 370), right)))
    }

    @Test
    fun `a card named by its description is covered whole, cut off or not`() {
        val cut = Box(40, 1900, 505, 2400)
        assertEquals(Verdict(cut), judge(named(cut, byText = false)))
        assertEquals(Verdict(card), judge(named(card, byText = false)))
    }

    /** The columns the cards sit in run from one end to the other. Taking one for a card would put a
     *  panel over every card in it. */
    @Test
    fun `a column is never a card, whole or cut off`() {
        val column = Box(40, 0, 520, 2400)
        assertFalse(RecentsScreen.isWholeCard(column, width))
        assertFalse(RecentsScreen.isCutCard(column, screen, width))
        assertFalse(RecentsScreen.isCutCard(screen, screen, width))
        assertEquals(Verdict(), judge(named(Box(0, 0, 0, 0), column, inSight = false)))
    }

    @Test
    fun `the shape of a card is only forgiven at an edge`() {
        assertTrue(RecentsScreen.isCutCard(Box(40, 1900, 505, 2400), screen, width))
        assertFalse(RecentsScreen.isCutCard(Box(40, 1000, 505, 1500), screen, width))
        // A line of text at the bottom, and a widget in the corner.
        assertFalse(RecentsScreen.isCutCard(Box(40, 2320, 505, 2400), screen, width))
        assertFalse(RecentsScreen.isCutCard(Box(0, 300, 200, 700), screen, width))
        assertFalse(RecentsScreen.isCutCard(Box(40, 1900, 505, 2400), Box(0, 0, 0, 0), width))
    }

    /** "Odd" has to go on meaning that a picture may be showing, or the count says nothing. */
    @Test
    fun `a name with no room under it for a picture is not odd`() {
        val name = Box(60, 2320, 300, 2370)
        assertEquals(Verdict(), judge(named(name, Box(40, 2310, 505, 2400))))
        assertEquals(Verdict(odd = true), judge(named(title, Box(0, 300, 270, 600))))
    }

    /** What the report carries about a card nobody here can see: where the boxes are, in percent. */
    @Test
    fun `the shape in the report is numbers only and fits its ruler`() {
        val shape = RecentsScreen.shapeOf(named(title, card, Box(40, 460, 505, 1400)), screen)
        assertEquals("name 5,16,27,18 in 0,0,100,100: 0,0,100,100 3,15,46,58 3,19,46,58", shape)
        assertEquals(shape, BugReport.sanitizeContext(mapOf("recentsShape" to shape))["recentsShape"])
        val far = List(9) { Box(width + it, 2400 + it, 2 * width, 4800) }.toTypedArray()
        val longest = RecentsScreen.shapeOf(named(Box(width, 2400, 2 * width, 4800), *far, frame = screen), screen)
        assertEquals(longest, BugReport.sanitizeContext(mapOf("recentsShape" to longest))["recentsShape"])
        val counts = "12345 seen 1234 hid 1234 odd"
        assertEquals(counts, BugReport.sanitizeContext(mapOf("recents" to counts))["recents"])
    }
}
