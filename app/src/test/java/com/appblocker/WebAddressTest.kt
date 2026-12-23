package com.appblocker

import com.appblocker.data.DangerZone
import com.appblocker.data.SiteWord
import com.appblocker.data.StrictEdits
import com.appblocker.data.WatcherDiagnostics
import com.appblocker.service.AdultHostList
import com.appblocker.service.GeminiInstructions
import com.appblocker.service.GeminiTempChat
import com.appblocker.service.WebAddress
import com.appblocker.service.WebContentFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Invariant 143: an address is taken apart in one place, and his own entries go through it. */
class WebAddressTest {

    private fun listOfNames(vararg names: String): AdultHostList {
        val keys = names.map { n ->
            MessageDigest.getInstance("SHA-256").digest(n.toByteArray()).copyOf(AdultHostList.WIDTH)
        }.sortedBy { k -> k.joinToString("") { "%02x".format(it) } }
        return AdultHostList.of(keys.fold(ByteArray(0)) { a, k -> a + k })!!
    }

    private val filter = WebContentFilter(
        emptyList(), emptyList(), emptyList(), emptyList(), EnglishStrings, listOfNames("listed.de", "two-part.com"),
    )

    private fun blocks(entry: String, shown: String) = filter.checkUrl(shown, listOf(entry), emptyList()) != null
    private fun listed(address: String, learned: Set<String> = emptySet()) =
        filter.checkUrlAdult(address, adultPack = false, blockAdult = true, learnedDomains = learned) != null

    // ---- what he types into "Add a word or site" -----------------------------------------

    @Test fun `a site is blocked however its address was copied`() {
        val written = listOf(
            "site.example", "Site.Example ", "www.site.example", "site.example/", "https://site.example",
            "https://www.site.example/", "http://m.site.example//",
        )
        val shown = listOf(
            "site.example", "site.example/page?x=1", "https://www.site.example/", "m.site.example/x", "old.site.example",
        )
        for (w in written) {
            for (s in shown) assertTrue("'$w' must block $s", blocks(w, s))
            for (s in listOf("notsite.example", "example.com/site", "site.org")) assertFalse("'$w' on $s", blocks(w, s))
            assertEquals("the list shows what is blocked", "site.example", WebAddress.entry(w))
        }
    }

    @Test fun `one page of a site stays one page`() {
        val w = "https://www.site.example/forum/a+b?t=%C3%A4"
        assertTrue(blocks(w, "site.example/forum/a+b?t=ä"))
        assertTrue(blocks(w, "https://m.site.example/forum/a%20b?t=%C3%A4&page=2"))
        assertFalse(blocks(w, "site.example/news"))
    }

    @Test fun `a word or a phrase is left as he wrote it`() {
        for (w in listOf("casino", "two words", "c++", "e.g.", "www", "m.sc", "50% off", "a/b", "سكس")) {
            assertEquals(w, WebAddress.entry(" $w "))
        }
    }

    /** The Strict rule has to read an entry the way the matcher does, or it frees or refuses the wrong one. */
    @Test fun `strict knows a pasted address is covered by the app's own site rule`() {
        val rules = listOf(SiteWord("m.reddit", "Reddit"), SiteWord("reddit.com", "Reddit"))
        assertEquals("Reddit", StrictEdits.coveredBy("https://www.reddit.com/", rules))
        // It blocks reddit.com as a whole, which a rule for the phone version alone does not cover.
        assertNull(StrictEdits.coveredBy("https://m.reddit.com/", rules.take(1)))
    }

    @Test fun `both boxes keep the entry as it is compared`() {
        for (name in listOf("KeywordsScreen", "BlockEditorScreen")) {
            val s = File("src/main/java/com/appblocker/ui/$name.kt").readText()
            assertTrue(name, "val w = WebAddress.entry(newWord)" in s)
        }
    }

    // ---- an address inside an address ----------------------------------------------------

    @Test fun `the site on the screen is looked up, not the one in its address`() {
        for (a in listOf(
            "listed.de/x?from=https://google.com", "https://listed.de/?u=http://news.example/a", "www.listed.de#https://a.com",
        )) {
            assertEquals(a, "listed.de", WebAddress.hostIn(a)?.removePrefix("www."))
            assertTrue(a, listed(a))
        }
    }

    @Test fun `a listed site shown through another one is still found`() {
        for (a in listOf(
            "web.archive.org/web/2020/https://listed.de/page", "proxy.example/?x=1&u=https://www.listed.de&y=2",
            "view-source:https://listed.de/", "listed-de.translate.goog/a?_x_tr_sl=en", "https://www-two--part-com.translate.goog/",
        )) assertTrue(a, listed(a))
        assertTrue(listed("web.archive.org/web/2020/https://learned.example/", learned = setOf("learned.example")))
        assertTrue("his own entry too", blocks("two-part.com", "two--part-com.translate.goog/?_x_tr_tl=de"))
    }

    @Test fun `a search for a site is not a visit to it`() {
        for (a in listOf(
            "google.com/search?q=https%3A%2F%2Flisted.de", "google.com/search?q=listed.de", "news.example/listed.de",
        )) assertFalse(a, listed(a))
    }

    @Test fun `nothing is learned from an address that names two sites`() {
        fun learns(a: String) = DangerZone.siteFor(WebAddress.onlyHostIn(a))
        assertEquals("site.example", learns("https://www.site.example/a?b=c"))
        assertEquals("site.example", learns("site.example/login?next=https%3A%2F%2Fsite.example%2Fa"))
        assertEquals("site.example", learns("site-example.translate.goog/a?_x_tr_sl=en"))
        for (a in listOf(
            "l.site.example/?u=https%3A%2F%2Fother.com%2Fa", "web.archive.org/web/2020/https://other.com/", "two words", "word",
        )) assertNull(a, learns(a))
    }

    @Test fun `gemini's pages cannot hide behind a second address`() {
        for (tail in listOf("", "?x=https://a.com", "/#://")) {
            assertTrue(GeminiTempChat.isGeminiHost("gemini.google.com/app$tail"))
            assertTrue(GeminiInstructions.isInstructionsUrl("gemini.google.com/saved-info$tail"))
        }
        assertTrue("a second account", GeminiInstructions.isInstructionsUrl("https://gemini.google.com/u/1/saved-info"))
        assertFalse(GeminiInstructions.isInstructionsUrl("gemini.google.com/u/1/app"))
        assertFalse(GeminiTempChat.isGeminiHost("a.com/?x=https://gemini.google.com/app"))
    }

    // ---- what is written down ------------------------------------------------------------

    /** "What the blocker sees" promises the site and never more. A search in the bar was kept word for word. */
    @Test fun `what he types into the bar is not recorded`() {
        for (typed in listOf("a private question", "word", "half typed sent", "why https")) {
            assertEquals(WatcherDiagnostics.SEARCH, WatcherDiagnostics.hostOf(typed))
        }
        assertEquals("site.example", WatcherDiagnostics.hostOf("site.example/a?ref=https://other.com"))
    }

    @Test fun `only one file takes an address apart`() {
        val files = File("src/main/java/com/appblocker").walkTopDown().filter { it.extension == "kt" }.toList()
        assertTrue(files.size > 100)
        val own = files.filter { it.name != "WebAddress.kt" && Regex("substring(After|Before)\\(\"://").containsMatchIn(it.readText()) }
        assertEquals("use WebAddress: '://' can also stand inside an address", emptyList<String>(), own.map { it.name })
        assertNotNull(files.firstOrNull { it.name == "WebAddress.kt" })
    }
}
