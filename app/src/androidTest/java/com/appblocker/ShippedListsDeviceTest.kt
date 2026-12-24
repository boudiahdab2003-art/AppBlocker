package com.appblocker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.service.AiStoryRequest
import com.appblocker.service.BrowserAddress
import com.appblocker.service.SoftWords
import com.appblocker.service.WebContentFilter
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The web filter built from the files inside the installed app (invariant 136). The unit tests read
 * the same files from the source folder, which says nothing about what was packed or whether
 * Android can open it.
 */
@RunWith(AndroidJUnit4::class)
class ShippedListsDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** [WebContentFilter.get] keeps a filter only when every one of its files loaded whole. */
    @Test fun everyListLoads() {
        val first = WebContentFilter.get(context)
        Thread.sleep(6_000) // an incomplete one is reused for five seconds, then built again
        assertSame("a list failed to load", first, WebContentFilter.get(context))
    }

    /** The phrases of invariant 151, as they were packed. Which ones they are is not checked here. */
    @Test fun theStoryPhrasesAreWhole() {
        val list = SoftWords.of(context.assets.open("soft_words.bin").use { it.readBytes() })
        assertTrue("${list?.size}", list != null && list.size > 700 && list.ways >= 20)
    }

    @Test fun aSearchIsReadAndAnOrdinaryOneIsNot() {
        val f = WebContentFilter.get(context)
        assertNotNull(f.checkUrlAdult("https://www.google.com/search?q=bordell+essen", false, true))
        assertNull(f.checkUrlAdult("https://www.google.com/search?q=was+soll+ich+essen", false, true))
    }

    /** Android has regular expressions of its own, and the Arabic rules of invariant 152 are written in them. */
    @Test fun arabicIsReadTheSameHere() {
        val f = WebContentFilter.get(context)
        fun page(text: String) = f.check(
            text, BrowserAddress.Unreadable, userKeywords = emptyList(), siteKeywords = emptyList(),
            adultPack = true, blockAdult = true,
        )
        assertNotNull(page("صور والسكس"))
        assertNull(page("تمارين السكس باك"))
        assertNotNull(page("السكس باكستاني"))
        assertNotNull(AiStoryRequest.find("ابدأ بقصة جنسية"))
        assertNull(AiStoryRequest.find("شو قصة الجنسية الكندية"))
    }
}
