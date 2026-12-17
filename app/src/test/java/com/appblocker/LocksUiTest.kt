package com.appblocker

import com.appblocker.data.ItemLocks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pins the Locks screen redesign ("Calm Vault Cards" — Direction A):
 * - pure elapsed-share calculation on [ItemLocks.Lock]
 * - design guarantees: no tiny text (< 16sp), tablet width cap, AppCard surfaces, reduced-motion
 *   respect, and no harsh error-red styling.
 */
class LocksUiTest {

    private fun screenSource(): String =
        listOf(
            File("src/main/java/com/appblocker/ui/LocksScreen.kt"),
            File("app/src/main/java/com/appblocker/ui/LocksScreen.kt"),
        ).first { it.isFile }.readText()

    @Test
    fun `progressAt returns elapsed fraction and null once expired`() {
        val lock = ItemLocks.Lock(
            kind = ItemLocks.Kind.APP,
            key = "com.example.app",
            rtStart = 1_000L,
            rtEnd = 1_000L + 10_000L,
            wallStart = 100_000L,
            wallEnd = 110_000L,
            bootCount = 3,
        )
        assertEquals(0f, ItemLocks.progressAt(lock, 3, 1_000L, 100_000L)!!, 0.001f)
        assertEquals(0.4f, ItemLocks.progressAt(lock, 3, 5_000L, 104_000L)!!, 0.001f)
        assertNull(ItemLocks.progressAt(lock, 3, 11_000L, 110_000L))
    }

    @Test
    fun `LocksScreen uses 16sp+ text, tablet width cap, AppCard, and respects reduced motion`() {
        val src = screenSource()
        assertFalse("no 14sp bodySmall on Locks", "typography.bodySmall" in src)
        assertFalse("no 14sp labelMedium on Locks", "typography.labelMedium" in src)
        assertFalse("no 13sp labelSmall on Locks", "typography.labelSmall" in src)
        assertFalse("no harsh red error colour on Locks", "colorScheme.error" in src)
        assertTrue("uses shared pageWidth cap for tablets", ".pageWidth()" in src)
        assertTrue("uses shared AppCard surface", "AppCard(" in src)
        assertTrue("respects phone Remove animations setting", "animationsEnabled()" in src)
    }
}
