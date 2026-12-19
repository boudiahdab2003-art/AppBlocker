package com.appblocker

import com.appblocker.data.BlockArrangement
import com.appblocker.data.BlockLayouts
import com.appblocker.data.BlockThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies the redesigned block screen family (Sanctuary, Monolith, Editorial, Scoreboard, Quote):
 * - all three flagship styles are available in [BlockLayouts.OPTIONS]
 * - every readable text label across all five overlay layouts stays at or above 16 sp
 * - every layout caps reading width on tablets/landscape and keeps camera-cutout clearance
 * - Paper light mode has dark ink / icon ring contrast (no white-on-white regressions)
 * - entrance animations respect the system "Remove animations" setting
 */
class BlockScreenDesignTest {

    private fun mainFile(path: String): String =
        listOf(File("src/main/$path"), File("app/src/main/$path"))
            .firstOrNull { it.isFile }?.readText()
            ?: error("cannot find $path from ${File(".").absolutePath}")

    private val allLayoutFiles = listOf(
        "overlay_block",
        "overlay_block_focus",
        "overlay_block_monolith",
        "overlay_block_quote",
        "overlay_block_scoreboard",
    )

    @Test
    fun `all three flagship designs are included in BlockLayouts`() {
        val ids = BlockLayouts.OPTIONS.map { it.id }
        assertTrue("Sanctuary (focus) missing", "focus" in ids)
        assertTrue("Monolith missing", "monolith" in ids)
        assertTrue("Editorial missing", "editorial" in ids)
        assertTrue("Scoreboard missing", "scoreboard" in ids)
        assertTrue("Quote missing", "quote" in ids)
        assertTrue("Monolith should mark isMonolithCard", BlockLayouts.byId("monolith").isMonolithCard)
        assertTrue("Monolith should use contrastButton", BlockLayouts.byId("monolith").contrastButton)
    }

    @Test
    fun `every readable text size across all block layouts is at least 16sp`() {
        val textSizeRegex = Regex("""android:textSize="(\d+(?:\.\d+)?)sp"""")
        for (name in allLayoutFiles) {
            val xml = mainFile("res/layout/$name.xml")
            val matches = textSizeRegex.findAll(xml).toList()
            assertTrue("$name has no textSize declarations", matches.isNotEmpty())
            for (m in matches) {
                val sp = m.groupValues[1].toFloat()
                assertTrue("$name declares ${sp}sp (< 16sp)", sp >= 16f)
            }
        }
    }

    @Test
    fun `every block layout caps tablet width, clears the cutout, and keeps both exit controls`() {
        val padTopRegex = Regex("""android:paddingTop="(\d+)dp"""")
        for (name in allLayoutFiles) {
            val xml = mainFile("res/layout/$name.xml")
            assertTrue("$name missing MaxWidthLinearLayout", "com.appblocker.ui.MaxWidthLinearLayout" in xml)
            assertTrue("$name missing overlay_scroll", "@+id/overlay_scroll" in xml)
            assertTrue("$name missing overlay_close", "@+id/overlay_close" in xml)
            assertTrue("$name missing overlay_coach", "@+id/overlay_coach" in xml)
            val topDp = padTopRegex.find(xml)?.groupValues?.get(1)?.toInt() ?: 0
            assertTrue("$name paddingTop=$topDp dp (< 56dp)", topDp >= 56)
        }
    }

    @Test
    fun `Paper light theme keeps dark ink, dark icon ring, and localized fallback screen`() {
        val paper = BlockThemes.OPTIONS.single { it.id == "paper" }
        assertTrue("Paper must be marked isLight", paper.isLight)
        // Dark ink luminance check (RGB channels well under mid-grey).
        fun luma(c: Int): Int = ((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)
        assertTrue("Paper primaryText must be dark", luma(paper.primaryText) < 600)
        assertTrue("Paper coachText must be dark", luma(paper.coachText) < 600)
        assertTrue("Paper iconRing must use dark pigment", luma(paper.iconRing) < 600)

        val fallback = mainFile("java/com/appblocker/ui/BlockScreenActivity.kt")
        assertTrue("Fallback must honour theme.isLight", "darkTheme = !theme.isLight" in fallback)
        assertFalse("Fallback must not hardcode English MINUTES RECLAIMED TODAY", "MINUTES RECLAIMED TODAY" in fallback)
        assertTrue("Fallback must use R.string.block_minutes_reclaimed", "R.string.block_minutes_reclaimed" in fallback)
    }

    @Test
    fun `block overlay entrance respects remove animations setting`() {
        val overlay = mainFile("java/com/appblocker/service/BlockOverlay.kt")
        val playEntrance = overlay.substringAfter("private fun playEntrance(").substringBefore("\n    private ")
        assertTrue(
            "playEntrance must check ValueAnimator.areAnimatorsEnabled()",
            "areAnimatorsEnabled()" in playEntrance,
        )
    }

    @Test
    fun `Sanctuary places Tide breathing cue under the dial and allows hiding reclaimed minutes`() {
        val focusXml = mainFile("res/layout/overlay_block_focus.xml")
        val headerBlock = focusXml.substringAfter("@+id/overlay_header_group").substringBefore("@+id/el_app")
        val appBlock = focusXml.substringAfter("@+id/el_app").substringBefore("@+id/el_quote")
        assertFalse("breath cue must not sit in the top header row", "@+id/overlay_breath_cue" in headerBlock)
        assertTrue("breath cue must sit centred under the dial inside el_app", "@+id/overlay_breath_cue" in appBlock)
        assertTrue("Sanctuary must expose NUMBER so Pieces can toggle reclaimed minutes", BlockArrangement.Element.NUMBER in BlockLayouts.byId("focus").elements)
    }

    @Test
    fun `Pieces list matches each layout's real visual order and preview aligns top-start`() {
        val sanctuaryOrder = BlockLayouts.byId("focus").orderedPieces(BlockArrangement.DEFAULT)
        assertTrue(
            "Sanctuary must list APP before QUOTE in Pieces: $sanctuaryOrder",
            sanctuaryOrder.indexOf(BlockArrangement.Element.APP) < sanctuaryOrder.indexOf(BlockArrangement.Element.QUOTE),
        )
        val monolithOrder = BlockLayouts.byId("monolith").orderedPieces(BlockArrangement.DEFAULT)
        assertEquals(
            listOf(
                BlockArrangement.Element.KICKER,
                BlockArrangement.Element.APP,
                BlockArrangement.Element.QUOTE,
                BlockArrangement.Element.NUMBER,
            ),
            monolithOrder,
        )
        val picker = mainFile("java/com/appblocker/ui/BlockThemePickerScreen.kt")
        assertTrue(
            "BlockScreenPreview must anchor the oversized AndroidView at the left edge it is scaled towards",
            "wrapContentSize(AbsoluteAlignment.TopLeft, unbounded = true)" in picker,
        )
    }

    /**
     * Every "Move up" / "Move down" the editor offers has to change what is on screen, on every
     * layout and from every order it can reach. Sanctuary's one possible swap (quote above app)
     * happens to spell the enum's own order, which used to mean "never touched" — so it did nothing.
     */
    @Test
    fun `every move the Pieces editor offers really changes the order shown`() {
        val stuck = mutableListOf<String>()
        for (layout in BlockLayouts.OPTIONS) {
            val seen = mutableSetOf<List<BlockArrangement.Element>>()
            val queue = ArrayDeque(listOf(BlockArrangement.DEFAULT))
            while (queue.isNotEmpty()) {
                val now = queue.removeFirst()
                val shown = layout.orderedPieces(now)
                if (!seen.add(shown)) continue
                val movable = shown.filter { it !in layout.pinnedElements }
                movable.forEachIndexed { i, piece ->
                    for (delta in listOf(-1, 1)) {
                        val other = movable.getOrNull(i + delta) ?: continue
                        val next = layout.moved(now, piece, delta)
                        val after = layout.orderedPieces(next).filter { it !in layout.pinnedElements }
                        val expected = movable.toMutableList().also { it[i] = other; it[i + delta] = piece }
                        if (after != expected) stuck += "${layout.id}: $movable, $piece by $delta gave $after"
                        queue.addLast(next)
                    }
                }
            }
        }
        assertTrue("moves that do nothing or the wrong thing:\n" + stuck.joinToString("\n"), stuck.isEmpty())
    }

    /** A moved order survives saving, and an arrangement saved by 1.208 or older still reads the same. */
    @Test
    fun `a moved order is remembered and older saved arrangements still load`() {
        val focus = BlockLayouts.byId("focus")
        val moved = focus.moved(BlockArrangement.DEFAULT, BlockArrangement.Element.APP, 1)
        val back = BlockArrangement.parse(BlockArrangement.format(moved))
        assertEquals(moved, back)
        assertEquals(
            listOf(BlockArrangement.Element.QUOTE, BlockArrangement.Element.APP),
            focus.orderedPieces(back).filter { it !in focus.pinnedElements },
        )
        // 1.208 wrote the enum's order for "never moved": each layout must keep its own order.
        val old = BlockArrangement.parse("KICKER,NUMBER,QUOTE,APP|NUMBER|DEFAULT|APP:LARGER|LEFT")
        for (layout in BlockLayouts.OPTIONS) assertEquals(layout.defaultOrder, layout.orderedPieces(old))
        assertEquals(BlockArrangement.DEFAULT, BlockArrangement.parse(BlockArrangement.format(BlockArrangement.DEFAULT)))
        // An order he did change in 1.208 counted for every layout, and still does.
        val oldMoved = BlockArrangement.parse("KICKER,QUOTE,APP,NUMBER||DEFAULT||DEFAULT")
        assertEquals(
            listOf(BlockArrangement.Element.QUOTE, BlockArrangement.Element.APP),
            focus.orderedPieces(oldMoved).filter { it !in focus.pinnedElements },
        )
    }

    /** Swapping two pieces on one look must not rearrange the other looks behind his back. */
    @Test
    fun `an order made on one layout leaves the others alone`() {
        for (layout in BlockLayouts.OPTIONS) {
            val first = layout.defaultOrder.first { it !in layout.pinnedElements }
            val moved = layout.moved(BlockArrangement.DEFAULT, first, 1)
            assertFalse("${layout.id} did not move", layout.orderedPieces(moved) == layout.defaultOrder)
            for (other in BlockLayouts.OPTIONS.filter { it.id != layout.id }) {
                assertEquals("moving on ${layout.id} rearranged ${other.id}", other.defaultOrder, other.orderedPieces(moved))
            }
        }
    }
}

