package com.appblocker

import com.appblocker.service.AdultHostList
import com.appblocker.service.AdultSearchWords
import com.appblocker.service.BrowserAddress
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

/**
 * The big site list and the search words (invariant 136). The sites here are the ones already
 * readable in `adult_domains.txt`, or made up: a test that spelled out what is in the hashed list
 * would undo the reason it is hashed.
 */
class AdultHostListTest {

    private fun shipped(name: String) = File("src/main/assets/$name").readLines()
        .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    private val bytes: ByteArray by lazy { File("src/main/assets/adult_hosts.bin").readBytes() }
    private val hosts: AdultHostList by lazy { AdultHostList.of(bytes)!! }
    private val search: AdultSearchWords by lazy { AdultSearchWords(shipped("adult_search_words.txt")) }

    /** The filter as the phone builds it, from the files it ships with. */
    private val filter: WebContentFilter by lazy {
        WebContentFilter(
            shipped("adult_domains.txt"), shipped("adult_keywords.txt"),
            shipped("adult_words_pack.txt").map(WebContentFilter::normalizeArabic),
            shipped("danger_words.txt"), EnglishStrings, hosts, search,
        )
    }

    private fun listOfNames(vararg names: String): AdultHostList {
        val keys = names.map { n ->
            MessageDigest.getInstance("SHA-256").digest(n.toByteArray()).copyOf(AdultHostList.WIDTH)
        }.sortedBy { k -> k.joinToString("") { "%02x".format(it) } }
        return AdultHostList.of(keys.fold(ByteArray(0)) { a, k -> a + k })!!
    }

    @Test fun `a listed site matches by itself and under any name in front of it`() {
        val l = listOfNames("listed.de", "other.example", "third.com")
        for (h in listOf("listed.de", "www.listed.de", "essen.m.listed.de", "third.com")) {
            assertNotNull("$h must match", l.match(h))
        }
        for (h in listOf("notlisted.de", "listed.de.example.org", "listed.com", "de", "", null)) {
            assertNull("$h must not match", l.match(h))
        }
    }

    @Test fun `a list that is cut short is a failure, not an empty answer`() {
        assertNull(AdultHostList.of(ByteArray(0)))
        assertNull(AdultHostList.of(ByteArray(AdultHostList.WIDTH + 1)))
    }

    @Test fun `the host is found however the address is written`() {
        for (a in listOf(
            "listed.de", "https://listed.de/x?y=1", "http://user@listed.de:8080/", "LISTED.de#top",
            " listed.de. ",
        )) assertEquals(a, "listed.de", WebAddress.hostIn(a))
        for (a in listOf("two words.de", "escort", "", "https://")) assertNull(a, WebAddress.hostIn(a))
    }

    @Test fun `the shipped list is whole, sorted and big`() {
        assertTrue("only ${hosts.size} sites", hosts.size > 100_000)
        var last = -1L
        for (i in 0 until hosts.size) {
            var v = 0L
            for (j in 0 until AdultHostList.WIDTH) {
                v = (v shl 8) or (bytes[i * AdultHostList.WIDTH + j].toLong() and 0xff)
            }
            assertTrue("entry $i is out of order or twice", v > last)
            last = v
        }
    }

    /**
     * ⚠️ The guard that matters most. The list comes from files written by strangers, and one wrong
     * entry locks his browser for hours over his bank or his university.
     */
    @Test fun `no everyday site is listed`() {
        // The last one is a help site too. The older lists do block it, because its name holds the
        // word it argues against ("porn" anywhere in an address); this list must not add to that.
        for (h in EVERYDAY + "yourbrainonporn.com") assertNull("$h must NOT be listed", hosts.match(h))
    }

    @Test fun `everyday addresses and searches stay open`() {
        for (u in EVERYDAY.map { "https://www.$it/" } + listOf(
            "https://www.google.com/search?q=ford+escort+kaufen+essen",
            "https://www.google.com/search?q=puff+pastry+recipe",
            "https://www.google.com/search?q=sex+chromosomes",
            "https://www.google.com/search?q=safe+sex",
            "https://www.google.com/search?q=prostitution+gesetz+deutschland",
            "https://www.google.com/search?q=hurensohn+bedeutung",
            "https://www.google.com/search?q=was+soll+ich+heute+essen",
            "https://www.google.com/search?q=massage+essen",
            "https://www.google.com/search?q=essex+university",
            "https://www.spiegel.de/panorama/razzia-in-bordell-in-essen-a-123.html",
            "https://www.waz.de/staedte/essen/prostituierte-escort-prozess",
            "https://www.kleinanzeigen.de/s-autos/ford-escort/k0c216",
        )) assertNull("$u must stay open", filter.checkUrlAdult(u, true, true))
    }

    @Test fun `searching for paid sex is blocked in German, English and Arabic`() {
        for (q in listOf(
            "nutten+essen", "huren", "escort+kassel", "escort", "Escort-Service", "puff+in+der+n%C3%A4he",
            "bordell+essen", "laufhaus", "sex+essen", "sex", "hookers+near+me", "erotische+massage+kassel",
            "%D8%B9%D8%A7%D9%87%D8%B1%D8%A7%D8%AA", "tg+treffen", "laufh%C3%A4user",
        )) {
            assertNotNull("$q (google)", filter.checkUrlAdult("https://www.google.com/search?q=$q", false, true))
            assertNotNull("$q (duck)", filter.checkUrlAdult("duckduckgo.com/?t=h_&q=$q&ia=web", false, true))
        }
    }

    /** Every letter typed into the bar arrives here, and a hit locks the browser for hours. */
    @Test fun `a search half typed is not a search yet`() {
        for (t in listOf("escort", "puff", "sex", "hure", "huren", "nutte", "escort f", "sex chrom")) {
            assertNull("\"$t\" may still become something else", search.match(t))
        }
        for (t in listOf("nutten essen", "escort in kassel", "tg treffen", "puff in der nähe")) {
            assertNotNull("\"$t\" already says it", search.match(t))
        }
    }

    @Test fun `the switch for adult sites is the switch for these too`() {
        val u = "https://www.google.com/search?q=nutten+essen"
        assertNull(filter.checkUrlAdult(u, adultPack = true, blockAdult = false))
    }

    @Test fun `a page or a chat that uses the words is not blocked`() {
        for (text in listOf(
            "Razzia im Bordell: Prostituierte befragt, der Escort Service bestreitet alles",
            "du hurensohn, was willst du essen", "Ich biete keine erotische Massage an",
            "Ungeschützte Sexkontakte sind ein Risiko", "Ford Escort zu verkaufen in Essen",
        )) assertNull(
            text,
            filter.check(text, BrowserAddress.Unreadable, emptyList(), emptyList(), true, true),
        )
    }

    @Test fun `the search words are cleanly written and name no site`() {
        val lines = shipped("adult_search_words.txt")
        assertEquals("twice", emptySet<String>(), lines.groupBy { it }.filterValues { it.size > 1 }.keys)
        assertEquals("not lowercase", emptyList<String>(), lines.filter { it != it.lowercase() })
        assertEquals("a site name", emptyList<String>(), lines.filter { '.' in it })
        assertFalse("the word of the news and the help lines", "prostitution" in lines)
    }

    private companion object {
        /** Everyday life in Germany, and what is needed on a bad day: help sites above all. */
        val EVERYDAY = listOf(
            "google.com", "google.de", "youtube.com", "gmail.com", "microsoft.com", "live.com",
            "office.com", "bing.com", "apple.com", "icloud.com", "mozilla.org", "duckduckgo.com",
            "yahoo.com", "ecosia.org", "github.com", "cloudflare.com", "stackoverflow.com",
            "wikipedia.org", "claude.ai", "anthropic.com", "openai.com", "whatsapp.com",
            "reddit.com", "x.com", "tumblr.com", "wordpress.com", "blogspot.com", "imgur.com",
            "medium.com", "spotify.com", "netflix.com", "twitch.tv", "discord.com", "telegram.org",
            "amazon.com", "amazon.de", "ebay.de", "kleinanzeigen.de", "paypal.com", "zalando.de",
            "otto.de", "idealo.de", "lidl.de", "aldi-nord.de", "rewe.de", "dm.de", "rossmann.de",
            "booking.com", "airbnb.com", "airbnb.de", "sparkasse.de", "commerzbank.de",
            "deutsche-bank.de", "n26.com", "revolut.com", "ing.de", "dkb.de", "dhl.de",
            "deutschepost.de", "myhermes.de", "bahn.de", "telekom.de", "vodafone.de", "o2online.de",
            "arbeitsagentur.de", "auswaertiges-amt.de", "bund.de", "berlin.de", "koeln.de",
            "essen.de", "kassel.de", "muenchen.de", "hamburg.de", "tu-berlin.de", "uni-koeln.de",
            "uni-kassel.de", "uni-due.de", "lmu.de", "uni-hamburg.de", "uni-assist.de", "bafoeg-digital.de", "tk.de", "aok.de",
            "doctolib.de", "jameda.de", "apotheken-umschau.de", "netdoktor.de", "gesundheit.gv.at",
            "spiegel.de", "tagesschau.de", "zeit.de", "bild.de", "waz.de", "hna.de", "n-tv.de",
            "t-online.de", "web.de", "gmx.net", "chefkoch.de", "wetter.com", "dict.cc", "leo.org",
            "deepl.com", "springer.com", "sciencedirect.com", "nature.com", "acs.org", "nih.gov",
            "chemie.de", "aljazeera.net", "bbc.com", "cnn.com", "nofap.com", "fightthenewdrug.org",
            "aidshilfe.de", "profamilia.de", "telefonseelsorge.de", "loveline.de", "liebesleben.de",
            "bzga.de", "hilfetelefon.de", "suchthotline.info",
        )
    }
}
