package com.appblocker

import android.view.WindowManager
import com.appblocker.data.BlockThemes
import com.appblocker.service.CoverWindow
import com.appblocker.ui.BreathingRingsView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 118 — the "Tide" block screen and an edge-to-edge cover (29 Nov 2026).** His ask:
 * "can you update the style of the blocking screen"; shown three looks side by side, he picked Tide.
 */
class BlockScreenTideTest {

    private fun source(path: String): String =
        listOf(File("src/main/$path"), File("app/src/main/$path"))
            .firstOrNull { it.isFile }?.readText()
            ?: error("cannot find $path from ${File(".").absolutePath}")

    // ---- the breath ---------------------------------------------------------------------------------

    @Test
    fun `one breath is four seconds in and six out, eased at both ends`() {
        assertEquals(10_000L, BreathingRingsView.BREATH_MS)
        assertEquals(4_000L, (BreathingRingsView.BREATH_MS * BreathingRingsView.INHALE_FRACTION).toLong())
        val start = BreathingRingsView.breathAt(0f)
        assertTrue(start.inhaling)
        assertEquals(0f, start.amount, 1e-4f)
        val top = BreathingRingsView.breathAt(BreathingRingsView.INHALE_FRACTION)
        assertFalse("the out-breath begins at the top", top.inhaling)
        assertEquals(1f, top.amount, 1e-4f)
        assertEquals(0f, BreathingRingsView.breathAt(1f).amount, 1e-4f)
    }

    @Test
    fun `the rings never jump`() {
        var last = BreathingRingsView.breathAt(0f).amount
        for (i in 1..1000) {
            val now = BreathingRingsView.breathAt(i / 1000f).amount
            assertTrue("jump at ${i / 1000f}: $last -> $now", kotlin.math.abs(now - last) < 0.01f)
            last = now
        }
        // In on the in-breath, out on the out-breath.
        assertTrue(BreathingRingsView.breathAt(0.2f).amount < BreathingRingsView.breathAt(0.3f).amount)
        assertTrue(BreathingRingsView.breathAt(0.6f).amount > BreathingRingsView.breathAt(0.8f).amount)
    }

    // ---- the theme ----------------------------------------------------------------------------------

    @Test
    fun `Tide breathes and quiets the app's colour, and no other theme changed`() {
        val tide = BlockThemes.OPTIONS.single { it.id == "tide" }
        assertEquals(0xFF7FD8D1.toInt(), tide.breathColor)
        assertTrue(tide.iconSaturation < 1f)
        BlockThemes.OPTIONS.filter { it.id != "tide" }.forEach {
            assertNull("${it.id} must not breathe", it.breathColor)
            assertEquals("${it.id} keeps the app's colour", 1f, it.iconSaturation, 0f)
        }
        assertEquals(listOf("midnight", "aurora", "paper", "ink", "tide"), BlockThemes.OPTIONS.map { it.id })
    }

    @Test
    fun `only Focus carries the rings, hidden until a theme asks`() {
        val focus = source("res/layout/overlay_block_focus.xml")
        val rings = focus.substringAfter("android:id=\"@+id/overlay_breath\"").substringBefore("/>")
        assertTrue("android:visibility=\"gone\"" in rings)
        val cue = focus.substringAfter("android:id=\"@+id/overlay_breath_cue\"").substringBefore("/>")
        assertTrue("android:visibility=\"gone\"" in cue)
        assertTrue("the cue is meant to be read", Regex("textSize=\"(\\d+)sp\"").find(cue)!!.groupValues[1].toInt() >= 16)
        val renderer = source("java/com/appblocker/service/BlockScreenRenderer.kt")
        val breath = renderer.substringAfter("private fun applyBreath(").substringBefore("\n    }")
        assertTrue("a theme without a breath hides the rings", "rings.visibility = View.GONE" in breath)
        // A reused cover keeps its views: the grey icon must not outlive the theme that made it.
        assertTrue("if (t.iconSaturation >= 1f) null" in renderer)
    }

    /** Seen in the picker on the emulator, 29 Nov 2026: our mark was a dark square on Tide's rings. */
    @Test
    fun `the cover and its preview clip the icon the same way`() {
        val overlay = source("java/com/appblocker/service/BlockOverlay.kt")
        assertTrue("BlockScreenRenderer.prepareIcon(context, it)" in overlay)
        assertFalse("one place clips the icon, not two", "outline.setOval" in overlay)
        val picker = source("java/com/appblocker/ui/BlockThemePickerScreen.kt")
        assertTrue(".also { BlockScreenRenderer.prepareIcon(ctx, it) }" in picker)
        val renderer = source("java/com/appblocker/service/BlockScreenRenderer.kt")
        assertTrue("outline.setOval(0, 0, view.width, view.height)" in renderer.substringAfter("fun prepareIcon("))
    }

    // ---- edge to edge -------------------------------------------------------------------------------

    /** Seen on the Android 16 emulator, 29 Nov 2026: YouTube's logo showed above the cover. */
    @Test
    fun `the cover reaches the top edge, camera strip included`() {
        assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, CoverWindow.cutoutMode(36))
        assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, CoverWindow.cutoutMode(30))
        assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES, CoverWindow.cutoutMode(28))
        assertNull(CoverWindow.cutoutMode(27))
        val overlay = source("java/com/appblocker/service/BlockOverlay.kt")
        val set = overlay.indexOf("params.layoutInDisplayCutoutMode = mode")
        assertTrue("the cover must ask for the cut-out", set > 0)
        assertTrue("before the window is added", set < overlay.indexOf("windowManager.addView(it, params)"))
        // Nothing of ours may then land under the camera: every layout keeps its top padding.
        for (layout in listOf("overlay_block", "overlay_block_focus", "overlay_block_quote", "overlay_block_scoreboard")) {
            val top = Regex("paddingTop=\"(\\d+)dp\"").find(source("res/layout/$layout.xml"))!!.groupValues[1].toInt()
            assertTrue("$layout top padding $top dp", top >= 56)
        }
    }
}
