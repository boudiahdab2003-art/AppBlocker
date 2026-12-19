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

    /**
     * "Make longer" on a 50-day lock used to open on 30 days and show an end date 20 days too early,
     * while confirming it changed nothing.
     */
    @Test
    fun `make longer offers only lengths that end later`() {
        val day = 24 * 60 * 60_000L
        assertEquals(ItemLocks.DAY_CHOICES, ItemLocks.longerChoices(0L))
        assertEquals(30, ItemLocks.startingChoice(0L))
        assertEquals(listOf(90, 180, 365), ItemLocks.longerChoices(50 * day))
        assertEquals(90, ItemLocks.startingChoice(50 * day))
        assertEquals(30, ItemLocks.startingChoice(5 * day))
        for (left in listOf(0L, 5 * day, 30 * day, 50 * day, 364 * day)) {
            assertTrue(ItemLocks.startingChoice(left) * day > left)
        }
    }
}

