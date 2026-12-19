package com.appblocker

import com.appblocker.data.BlockLayouts
import com.appblocker.data.BlockThemes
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
}
