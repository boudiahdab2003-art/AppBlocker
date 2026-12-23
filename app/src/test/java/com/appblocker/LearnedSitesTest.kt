package com.appblocker

import com.appblocker.data.LearnedSites
import com.appblocker.data.LearnedSites.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** How a website gets on the list the phone keeps for itself, and stays off it once he took it off (invariant 149). */
class LearnedSitesTest {

    private val site = "site.example"
    private val chrome = "com.android.chrome"
    private val firefox = "org.mozilla.firefox"
    private val nothing = Book(emptySet(), emptyMap())

    private fun Book.hit(site: String, browser: String, freed: Set<String> = emptySet()) =
        LearnedSites.after(this, freed, site, browser)

    @Test
    fun `the second browser makes it learned, and the evidence has done its job`() {
        val once = nothing.hit(site, chrome)
        assertEquals(Book(emptySet(), mapOf(site to setOf(chrome))), once)
        assertEquals("the same browser again proves nothing", once, once.hit(site, chrome))
        assertEquals(Book(setOf(site), emptyMap()), once.hit(site, firefox))
        // Another site's evidence is its own.
        assertEquals(setOf(chrome), once.hit("other.example", firefox).evidence[site])
    }

    /** Its pages still trip the words, so without this it would be back within the day. */
    @Test
    fun `a site he took off is not learned again, nor a part of it`() {
        for (name in listOf(site, "forum.$site")) {
            assertEquals(name, nothing, nothing.hit(name, chrome, freed = setOf(site)).hit(name, firefox, freed = setOf(site)))
        }
        // Only that one: a name that merely ends like it is another website.
        val other = "not$site"
        assertEquals(setOf(other), nothing.hit(other, chrome, setOf(site)).hit(other, firefox, setOf(site)).learned)
    }

    /** Being blocked is itself a hit, and it used to put the parts of a learned site on the list one by one. */
    @Test
    fun `a part of a learned site adds nothing`() {
        val known = Book(setOf(site), emptyMap())
        for (name in listOf(site, "forum.$site")) assertEquals(known, known.hit(name, chrome).hit(name, firefox))
        assertEquals(setOf(site, "not$site"), known.hit("not$site", chrome).hit("not$site", firefox).learned)
    }

    /**
     * The watcher used to store its own copy of the list, read when it started: a site taken off on the screen
     * would have stayed blocked, and come back for good with the next one it learned.
     */
    @Test
    fun `the watcher only reads the list, and reads it again when it changes`() {
        val watcher = listOf("src/main", "app/src/main")
            .map { File("$it/java/com/appblocker/service/BlockerAccessibilityService.kt") }.first { it.isFile }
            .readText().replace("\r\n", "\n")
        val writes = Regex("""(?<!val )\blearnedDomains = (.+)""").findAll(watcher).map { it.groupValues[1] }
            .filter { it != "learnedDomains," }.toList() // handing it on by name
        assertEquals(List(2) { "SettingsStore.learnedDomains(this)" }, writes)
        assertTrue(Regex("""SettingsStore\.KEY_LEARNED_DOMAINS ->\s+learnedDomains = """).containsMatchIn(watcher))
    }
}
