package com.appblocker

import com.appblocker.service.AdultSearchWords
import com.appblocker.service.BrowserAddress
import com.appblocker.service.WebContentFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URLEncoder

/**
 * Arabic writes "and", "with", "to", "on", "the" and "this" onto the word that follows (invariant 152).
 *
 * The pack is matched whole-word, so a listed word behind one of them was never seen. Those forms are
 * entries in `adult_words_pack.txt` and not a rule in the code: glued to a listed word the same letters
 * often make an ordinary one. Both sides are held here, against the files the phone ships.
 */
class ArabicFormsTest {

    private fun shipped(name: String) = File("src/main/assets/$name").readLines()
        .map { it.trim().lowercase() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    private val pack = shipped("adult_words_pack.txt").map(WebContentFilter::normalizeArabic)

    private val filter: WebContentFilter = WebContentFilter(
        shipped("adult_domains.txt"), shipped("adult_keywords.txt"), pack,
        shipped("danger_words.txt").map(WebContentFilter::normalizeArabic), EnglishStrings,
        searchWords = AdultSearchWords(shipped("adult_search_words.txt")),
    )

    private fun page(text: String, armedHour: Boolean = false) = filter.check(
        text, BrowserAddress.Unreadable, userKeywords = emptyList(), siteKeywords = emptyList(),
        adultPack = true, blockAdult = true, wideList = armedHour,
    )?.word

    private fun address(url: String) = filter.checkUrlAdult(url, adultPack = true, blockAdult = true)?.word

    /** The way a search stands in the address bar once it is sent. */
    private fun search(typed: String) = address("https://www.google.com/search?q=" + URLEncoder.encode(typed, "UTF-8"))

    private val listed = listOf(
        "صورها والسكس موجود", "موقع للسكس", "كله عن بالسكس", "فيديو هالسكس", "الصور السكسية",
        "نيك وسكس", "بنات وسكس", "قصة والنيك", "تحب بالنيك", "واحد ينيكها", "والزب كبير", "وكسك", "بزبه",
        "صور ومقاطع ساخنة", "قصص وافلام محارم", "في كسي", "لحس كسي", "افلام سيكس", "سيكس عربي",
        "صور سيكس", "افلام شيميل", "بنات متعريات",
    )

    private val ordinary = mapOf(
        "the trunk of a car" to "حطيت الغراض بطبون السيارة و طبون السيارة مفتوح",
        "the Earl of Wessex" to "الامير ادوارد ايرل وسكس وزوجته",
        "couscous" to "طبخت اممي اليوم كسكسي باللحم",
        "where are you" to "وينيك من الصبح ما بترد",
        "Alexei" to "قال لكسي ان القطار تأخر",
        "clad in marble" to "كسي المسجد بالرخام الابيض",
        "Schimmel, a scholar" to "انه ماري شيميل مستشرقة المانية",
        "Six Flags" to "مدينة سيكس فلاغز",
        "a horse called Six Pence" to "فاز الحصان سيكس بنس",
        "bare rock" to "منطقة صخور متعرية",
        "a six pack" to "تمارين سكس باك",
        "the six pack" to "عضلات السكس باك و برنامج للسكس باك",
        "Rainbow Six" to "لعبة رينبو سكس سيج",
        "a mountain in Switzerland" to "جبل هاوت سكس",
    )

    @Test fun `a listed word is found with the little words written onto it`() {
        for (text in listed) {
            assertNotNull("on a page: $text", page(text))
            assertNotNull("in a search: $text", search(text))
        }
    }

    @Test fun `an ordinary word that only looks like one is left alone`() {
        for ((what, text) in ordinary) {
            assertNull("on a page: $what", page(text))
            assertNull("in a search: $what", search(text))
        }
    }

    @Test fun `words that are ordinary together, also the way an address writes them`() {
        for (space in listOf("_", "-", "%20", "+")) {
            assertNull(space, address("https://ar.wikipedia.org/wiki/" + listOf("توم", "رينبو", "سكس", "سيج").joinToString(space)))
        }
    }

    @Test fun `only those words are let off, not the text around them`() {
        for (text in listOf("سكس باك و افلام سكس", "سكس باكستاني", "رينبو سكسي", "سكس رينبو", "سكس\nباك")) {
            assertNotNull(text, page(text))
        }
        // What is left on either side does not become a new phrase.
        assertNotNull(page("افلام جنس"))
        assertNull(page("افلام سكس باك جنس"))
    }

    @Test fun `a word too ordinary for a page still counts as a search, and in the armed hour`() {
        for (word in listOf("سيكس", "كسي", "طبون", "شيميل", "متعرية", "كس", "زب")) {
            assertNull("on a page: $word", page("كلمة $word هنا"))
            assertNotNull("in a search: $word", search(word))
            assertNotNull("in the armed hour: $word", page("كلمة $word هنا", armedHour = true))
        }
        for (typed in listOf("نيك", "نيك بنات", "افلام نيك", "عاريات")) assertNotNull(typed, search(typed))
        // Nick is a name, and these are other people's searches.
        for (typed in listOf(
            "افلام نيك نولتي", "نيك كيدج", "تمارين سيكس باك في البيت", "طبون سيارة المانيا", "نيك كايف برلين", "بيانو شيميل المانيا",
        )) {
            assertNull(typed, search(typed))
        }
    }

    /** The address bar hands over every letter, and a hit shuts the browser for hours. */
    @Test fun `a search that is still being typed waits until it can mean nothing else`() {
        for (typed in listOf("سيكس", "سيكس با", "نيك", "طبون")) assertNull(typed, address(typed))
        assertNotNull(address("نيك بنات"))
    }

    /** Arabic has two or three spellings for the same letter, and people mix them. */
    @Test fun `a word somebody added is found in every spelling of it`() {
        for ((added, met) in listOf("أغنية" to "اسمع اغنيه جديده", "اغنيه" to "اسمع أغنية جديدة", "قهوى" to "قهوي الصباح")) {
            val hit = filter.check(
                met, BrowserAddress.Unreadable, userKeywords = listOf(added), siteKeywords = emptyList(),
                adultPack = false, blockAdult = false,
            )
            assertEquals("on a page", added, hit?.word)
            val address = "https://www.google.com/search?q=" + URLEncoder.encode(met, "UTF-8")
            assertEquals("in a search", added, filter.checkUrl(address, listOf(added), emptyList())?.word)
        }
    }

    /** The armed hour's list was folded and the page was not, so a dozen of its Arabic words had never matched. */
    @Test fun `every entry finds itself, in the pack and in the armed hour`() {
        assertEquals(emptyList<String>(), pack.filter { !it.startsWith("!") && page("a $it b") == null })
        assertEquals(emptyList<String>(), shipped("danger_words.txt").filter { page("a $it b", armedHour = true) == null })
    }

    @Test fun `the forms that make another word are never entries`() {
        val never = ("وسكس وسيكس السيكس كسكس كسكسي كسكسيه وينيك بينيك لكسي بكسي وكسي بكسك بكسها لزبك لزبه " +
            "طبون بطبون لطبون سيكس كسي نيك كس زب والديوث المتعريه الازبار").split(" ")
        assertEquals(emptyList<String>(), never.filter { it in pack })
    }

    @Test fun `every line of words that are ordinary together holds a listed one`() {
        val together = pack.filter { it.startsWith("!") }.map { it.drop(1) }
        assertTrue(together.isNotEmpty())
        assertEquals(emptyList<String>(), together.filter { line -> " " !in line || line.split(" ").none { it in pack } })
    }
}
