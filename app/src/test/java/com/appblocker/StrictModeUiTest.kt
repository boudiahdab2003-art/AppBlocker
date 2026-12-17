package com.appblocker

import com.appblocker.ui.sessionProgressOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pins the Strict Mode redesign ("Calm Shield Card" — Direction A):
 * - pure session progress calculation for the active shield bar
 * - design guarantees: no tiny text (< 16sp), no punitive red error styling, tablet width cap,
 *   and reduced-motion respect.
 */
class StrictModeUiTest {

    private fun screenSource(): String =
        listOf(
            File("src/main/java/com/appblocker/ui/StrictModeScreen.kt"),
            File("app/src/main/java/com/appblocker/ui/StrictModeScreen.kt"),
        ).first { it.isFile }.readText()

    @Test
    fun `sessionProgressOf returns null when inactive`() {
        assertNull(sessionProgressOf(elapsedMs = 60_000L, remainingMs = 0L))
        assertNull(sessionProgressOf(elapsedMs = 0L, remainingMs = -1_000L))
    }

    @Test
    fun `sessionProgressOf computes elapsed share cleanly including after extensions`() {
        assertEquals(0f, sessionProgressOf(elapsedMs = 0L, remainingMs = 3_600_000L)!!, 0.0001f)
        assertEquals(0.5f, sessionProgressOf(elapsedMs = 1_800_000L, remainingMs = 1_800_000L)!!, 0.0001f)
        // Extended by +1h after 20 min elapsed: 20m / (20m + 100m) = 1/6.
        assertEquals(
            1f / 6f,
            sessionProgressOf(elapsedMs = 20 * 60_000L, remainingMs = 100 * 60_000L)!!,
            0.0001f,
        )
        // Negative elapsed (clock hiccup) clamps cleanly to 0 rather than producing a negative bar.
        assertEquals(0f, sessionProgressOf(elapsedMs = -5_000L, remainingMs = 60_000L)!!, 0.0001f)
    }

    @Test
    fun `StrictModeScreen keeps text 16sp or larger, stays calm, and respects reduced motion`() {
        val src = screenSource()
        assertFalse("no 14sp bodySmall on Strict Mode", "typography.bodySmall" in src)
        assertFalse("no 14sp labelMedium on Strict Mode", "typography.labelMedium" in src)
        assertFalse("no 13sp labelSmall on Strict Mode", "typography.labelSmall" in src)
        assertFalse("no harsh red error colour on Strict Mode", "colorScheme.error" in src)
        assertTrue("uses shared pageWidth cap for tablets", ".pageWidth()" in src)
        assertTrue("respects phone Remove animations setting", "animationsEnabled()" in src)
        assertTrue("uses theme status colours for dark and light contrast", "appStatusColors()" in src)
    }
}
