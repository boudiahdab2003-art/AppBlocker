package com.appblocker

import com.appblocker.data.BlockedThing
import com.appblocker.service.CoverGate
import com.appblocker.service.DiscoverFeed
import com.appblocker.service.GeminiTempChat
import com.appblocker.service.LowBatteryLock
import com.appblocker.service.UltraSaver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** A block that is not an app's has a name of its own, in Insights and for the coach. */
class BlockedThingTest {

    private val watcher = source("service/BlockerAccessibilityService.kt")

    /**
     * Read off the watcher, because that is where a new key is born. "ultra-saver", "strict_guard",
     * "purchase", "shorts" and "discover" each reached Insights as if they were the name of an app.
     */
    @Test
    fun `every key the watcher counts under is in the list`() {
        val constants = mapOf(
            "CoverGate.WEB_KEY" to CoverGate.WEB_KEY,
            "CoverGate.SHORTS_KEY" to CoverGate.SHORTS_KEY,
            "GeminiTempChat.KEY" to GeminiTempChat.KEY,
            "DiscoverFeed.KEY" to DiscoverFeed.KEY,
            "UltraSaver.KEY" to UltraSaver.KEY,
            "LowBatteryLock.KEY" to LowBatteryLock.KEY,
        )
        val given = Regex("""\bcounterKey = ([^,\n]+)""").findAll(watcher).map { it.groupValues[1].trim() }.toList()
        assertTrue("the watcher no longer looks the way this test reads it: $given", given.size >= 10)
        for (expression in given) {
            // `pkg` is the app itself, and `counterKey` a function handing its own argument on.
            val parts = Regex(""""[^"]+"|[A-Z]\w+\.\w*KEY""").findAll(expression).map { it.value }.toList()
            if (parts.isEmpty()) {
                assertTrue("what is $expression?", expression in setOf("pkg", "counterKey"))
                continue
            }
            for (part in parts) {
                val key = if (part.startsWith('"')) part.trim('"') else constants[part]
                assertNotNull("$part is new: name it here and in BlockedThing", key)
                assertNotNull("$key has no name in BlockedThing", BlockedThing.of(key!!))
            }
        }
    }

    @Test
    fun `an app keeps its own name`() {
        assertNull(BlockedThing.of("com.google.android.youtube"))
        assertNull(BlockedThing.of(""))
    }

    @Test
    fun `each has one name, and nobody keeps a second list`() {
        val names = BlockedThing.entries.map { EnglishStrings.get(it.nameRes) }
        assertEquals(names.size, names.toSet().size)
        assertEquals(BlockedThing.entries.size, BlockedThing.entries.map { it.key }.toSet().size)
        for (file in listOf("ui/InsightsViewModel.kt", "data/AiCoach.kt")) {
            val text = source(file)
            assertTrue(file, "BlockedThing.of(" in text)
            assertFalse("$file names a key by itself", "\"strict_guard\"" in text || "\"web\" ->" in text)
        }
    }

    private fun source(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .first { it.isFile }.readText().replace("\r\n", "\n")
}
