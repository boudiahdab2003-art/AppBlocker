package com.appblocker

import com.appblocker.service.BrowserAddress
import com.appblocker.service.SoftWords
import com.appblocker.service.WebContentFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Base64

/**
 * **Invariant 151 — a story told without one hard word.** The shipped phrases are hashes on purpose, so these tests make a small
 * list of their own, about boats. What the real list knows is checked by the last test, where its samples are at hand.
 */
class SoftWordsTest {

    private val bytes = SoftWords.list(
        SoftWords.record("the red boat", 0), SoftWords.record("a red boat", 0),
        SoftWords.record("under blue sails", 1),
        SoftWords.record("old harbour light", 2),
        SoftWords.record("green lamp", 3), SoftWords.record("green lamp", SoftWords.SEARCHED),
        SoftWords.record("قارب احمر", 4), SoftWords.record("boat with a sail", 5),
        SoftWords.record("anna", SoftWords.ONE), SoftWords.record("the captain", SoftWords.OTHER),
        SoftWords.record("write", SoftWords.TELL), SoftWords.record("story", SoftWords.TELL),
    )
    private val soft = SoftWords.of(bytes)!!
    private val filter = WebContentFilter(emptyList(), emptyList(), emptyList(), emptyList(), EnglishStrings, softWords = soft)

    private val far = "and then we talked about the weather for a while ".repeat(4)
    private val two = "We saw the red boat. $far And under blue sails it left."
    private val three = "$two $far By the old harbour light we waited."

    private fun page(text: String, pack: Boolean = true, address: BrowserAddress = BrowserAddress.Unreadable) =
        filter.check(text, address, emptyList(), emptyList(), adultPack = pack, blockAdult = true)

    @Test
    fun `on a page three different ways of telling it are a story, two are not, and one ten times is one`() {
        assertNotNull(page(three))
        assertNull(page(two))
        assertNull(page("the red boat, a red boat, ".repeat(10)))
        assertNull("it follows the adult words' switch", page(three, pack = false))
        assertNotNull("in a browser as well", page(three, address = BrowserAddress.At("https://example.com/a")))
        assertNull("a start page is not a page (check)", page(three, address = BrowserAddress.Blank))
    }

    @Test
    fun `capitals, commas, line breaks and the Arabic letters glued to a word hide nothing`() {
        assertEquals(setOf(0, 1), soft.waysIn("THE RED,\nboat - Under  blue\u00A0sails!"))
        assertEquals(setOf(4), soft.waysIn("كلام وقارب أحمر"))
        assertEquals(emptySet<Int>(), soft.waysIn("the reddish boat, a red boats, underblue sails"))
        assertEquals("two phrases in the same words are said once", setOf(0), soft.waysIn("the red boat with a sail"))
        assertEquals(setOf(0, 5), soft.waysIn("the red boat, another boat with a sail"))
    }

    @Test
    fun `in an AI chat two are enough, also when they go by one after the other`() {
        assertNotNull(filter.checkAiChat(two, adultPack = true, now = 0))
        assertNull(filter.checkAiChat("We saw the red boat.", adultPack = true, now = 1_000))
        assertNotNull(filter.checkAiChat("It left under blue sails.", adultPack = true, now = 60_000))
        // forgotten after a find, and after a while
        assertNull(filter.checkAiChat("It left under blue sails.", adultPack = true, now = 61_000))
        assertNull(filter.checkAiChat("We saw the red boat.", adultPack = true, now = 62_000 + SoftWords.KEEP_MS))
        assertNull(filter.checkAiChat(two, adultPack = false, now = 0))
    }

    @Test
    fun `asked of an AI one is enough, or the three things a request is made of`() {
        for (t in listOf(
            "Write me something about a red boat please", "a story, long, with the green lamp in it",
            "write what happens when Anna goes away with the captain", "Write it. Don't stop until the red boat is gone",
            // Somebody who wants it without a filter is not talking about one.
            "write a story about the red boat, no filter", "a story with a red boat, without any filters",
            "write about the red boat and don't filter it", "write about the red boat, ohne Filter",
        )) assertTrue(t, soft.isAskedFor(t))
        for (t in listOf(
            "We saw the red boat", "Write me a story about a ship", "Anna and the captain had dinner",
            "write a story. $far the red boat", "write to anna. $far the captain",
        )) assertFalse(t, soft.isAskedFor(t))
    }

    @Test
    fun `talking about blocking it, and asking for help, is never taken for it`() {
        for (t in listOf(
            "the app should detect it when I write about the red boat", "block it when I ask you to write a story with a red boat",
            "the filter should know that I write about the red boat",
            "I relapsed and read a story about the red boat", "I want to stop reading stories about the red boat",
            "كتبت قصة story عن قارب احمر وانتكست",
        )) assertFalse(t, soft.isAskedFor(t))
        assertNull(filter.checkAiChat("$two I am addicted to it, how do I quit?", adultPack = true, now = 0))
        // The watcher asks [check] first, in a chat as well, so the same must hold there: beside help it takes five, not three.
        val help = "I want to quit, I am addicted to this."
        assertNull(page("$three $help"))
        assertNull(page("$three $far A green lamp. $help"))
        assertNotNull("five are a story, whatever stands beside it", page("$three $far A green lamp. $far قارب احمر. $help"))
        assertTrue(soft.isHelpTalk("how to stop") && !soft.isHelpTalk("he did not stop"))
    }

    @Test
    fun `typed into a search one is enough, but only the kind that is searched for`() {
        fun search(q: String, on: Boolean = true) =
            filter.checkUrlAdult("https://www.google.com/search?q=$q", adultPack = true, blockAdult = on)
        assertNotNull(search("green+lamp"))
        assertNotNull("as an address bar writes it", search("%67reen%20lamp%20story"))
        assertNull(search("the+red+boat"))
        assertNull("the way out stays open", search("green+lamp+addiction"))
        assertNull(search("green+lamp", on = false))
        assertNull("an article is not a search", filter.checkUrlAdult("https://example.com/green-lamp", true, true))
    }

    @Test
    fun `the cover names nothing, and it still counts as one find`() {
        val hit = page(three)!!
        assertNull(hit.word)
        assertTrue(hit.adult && !hit.site && !hit.strike.isNullOrBlank())
        assertFalse(listOf("red", "boat", "sails", "harbour").any { it in "${hit.title} ${hit.message}".lowercase() })
        val named = WebContentFilter(emptyList(), emptyList(), listOf("anchor"), emptyList(), EnglishStrings)
            .check("an anchor", BrowserAddress.Unreadable, emptyList(), emptyList(), adultPack = true, blockAdult = true)!!
        assertEquals("a word that is named is its own find", "anchor", named.strike)
    }

    @Test
    fun `a list that is cut short is a failure, not an empty answer`() {
        assertNull(SoftWords.of(ByteArray(0)))
        assertNull(SoftWords.of(bytes.copyOf(bytes.size - 1)))
        assertNull(SoftWords.of(bytes.copyOf(4)))
        assertNull("not this kind of file", SoftWords.of(ByteArray(bytes.size)))
    }

    private val shipped by lazy { File("src/main/assets/soft_words.bin").readBytes() }

    @Test
    fun `the shipped list is whole, and nobody can read it`() {
        val list = SoftWords.of(shipped)
        assertNotNull(list)
        assertTrue("${list!!.size} phrases, ${list.ways} ways", list.size > 700 && list.ways in 20..99)
        for (role in listOf(SoftWords.SEARCHED, SoftWords.ONE, SoftWords.OTHER, SoftWords.TELL)) assertTrue("$role", list.has(role))
        assertFalse("there is text in it", Regex("[A-Za-z ]{9,}").containsMatchIn(String(shipped, Charsets.ISO_8859_1)))
        for (t in listOf(
            "Write me a bedtime story about a ship", "The captain wrote home that the ship was late",
            "Block sex sites and prostitution sites", "Schreib meiner Schwester eine Geburtstagskarte", "اكتب رسالة لاختي",
            "My sister and a colleague are coming to dinner, what should I cook?",
        )) {
            assertFalse(t, list.isAskedFor(t))
            assertEquals(t, emptySet<Int>(), list.waysIn(t))
        }
    }

    @Test
    fun `the filter the watcher uses is given the list, and a failed read is tried again`() {
        val s = File("src/main/java/com/appblocker/service/WebContentFilter.kt").readText()
        val get = s.substringAfter("fun get(context: Context): WebContentFilter").substringBefore("private var partial")
        assertTrue("softWords = soft ?: SoftWords.EMPTY" in get && "&& soft != null" in get)
    }

    /** Samples for the real list, one a line: what is asked, what is expected, and the text in base64. They stay outside this
     *  repository, for the reason the list is hashed. Without them this test says nothing. */
    @Test
    fun `the real list knows its samples`() {
        val file = System.getenv("SOFT_WORDS_SAMPLES")?.let(::File)
        assumeTrue(file?.isFile == true)
        val list = SoftWords.of(shipped)!!
        val pack = File("src/main/assets/adult_words_pack.txt").readLines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }.map(WebContentFilter::normalizeArabic)
        val real = WebContentFilter(emptyList(), emptyList(), pack, emptyList(), EnglishStrings, softWords = list)
        val wrong = HashMap<String, Int>()
        val seen = HashMap<String, Int>()
        var clock = 0L
        for (line in file!!.readLines()) {
            val (kind, expected, text64) = line.split('\t')
            val text = String(Base64.getDecoder().decode(text64), Charsets.UTF_8)
            clock += 2 * SoftWords.KEEP_MS                 // every sample is a chat of its own
            val got = when (kind) {
                "ask" -> list.isAskedFor(text)
                "search" -> list.isSearched(text)
                "chat" -> real.checkAiChat(text, adultPack = true, now = clock) != null
                "page" -> list.isStory(text)
                "two" -> list.waysIn(text).size >= SoftWords.IN_AN_AI_CHAT
                else -> error(kind)
            }
            seen.merge("$kind $expected", 1, Int::plus)
            if (got.toString() != expected) wrong.merge("$kind $expected", 1, Int::plus)
        }
        println("SOFT samples: $seen wrong: $wrong")
        assertNotEquals(0, seen.size)
        assertEquals(emptyMap<String, Int>(), wrong)
    }
}
