package com.appblocker

import com.appblocker.data.BlockLayouts
import com.appblocker.data.BlockLookDefaults
import com.appblocker.data.BlockThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * **Invariant 119 — new installs start on Tide + Focus (29 Nov 2026).** His words: "can you make it
 * the default for new installs too", then "Tide + Focus". An updated install that never chose keeps
 * the look it has always had.
 */
class BlockLookDefaultsTest {

    private fun source(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }?.readText()
            ?: error("cannot find $path from ${File(".").absolutePath}")

    @Test
    fun `a new install starts on Tide with the breathing Focus layout`() {
        assertEquals(BlockLookDefaults.Look("tide", "focus"), BlockLookDefaults.forInstall(freshInstall = true))
        // Tide's rings exist only in a layout that centres the app.
        assertTrue(BlockLayouts.byId("focus").appCentred)
        assertTrue(BlockThemes.OPTIONS.single { it.id == "tide" }.breathColor != null)
    }

    @Test
    fun `an updated install that never chose keeps what it always showed`() {
        assertEquals(BlockLookDefaults.Look("midnight", "editorial"), BlockLookDefaults.forInstall(freshInstall = false))
        for (look in listOf(BlockLookDefaults.NEW_INSTALL, BlockLookDefaults.UPDATED_INSTALL)) {
            assertTrue(look.theme, BlockThemes.OPTIONS.any { it.id == look.theme })
            assertTrue(look.layout, BlockLayouts.OPTIONS.any { it.id == look.layout })
        }
    }

    @Test
    fun `new means never updated, and unknown means updated`() {
        assertTrue(BlockLookDefaults.isFreshInstall(1_795_000_000_000L, 1_795_000_000_000L))
        assertFalse(BlockLookDefaults.isFreshInstall(1_790_000_000_000L, 1_795_000_000_000L))
        assertFalse("when in doubt, keep the old look", BlockLookDefaults.isFreshInstall(0L, 0L))
    }

    @Test
    fun `the look is settled once, only where nothing was ever stored`() {
        val store = source("data/SettingsStore.kt")
        val theme = store.substringAfter("fun blockTheme(context: Context): String =").substringBefore("\n\n")
        assertTrue("getString(KEY_BLOCK_THEME, null) ?: BlockLookDefaults.settle(context).theme" in theme)
        assertFalse("no fixed default left in the getter", "\"midnight\"" in theme)
        val layout = store.substringAfter("fun blockLayout(context: Context): String =").substringBefore("\n\n")
        assertTrue("getString(KEY_BLOCK_LAYOUT, null) ?: BlockLookDefaults.settle(context).layout" in layout)
        val settle = source("data/BlockLookDefaults.kt").substringAfter("fun settle(")
        // A person's own choice is never overwritten: each value is written only when absent.
        assertTrue("if (!SettingsStore.hasBlockTheme(context)) SettingsStore.setBlockTheme(" in settle)
        assertTrue("if (!SettingsStore.hasBlockLayout(context)) SettingsStore.setBlockLayout(" in settle)
        assertTrue("isFreshInstall(info.firstInstallTime, info.lastUpdateTime)" in settle)
    }
}
