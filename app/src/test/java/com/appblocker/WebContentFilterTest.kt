package com.appblocker

import com.appblocker.service.BrowserAddress
import com.appblocker.service.KNOWN_BROWSERS
import com.appblocker.service.KNOWN_READABLE_BROWSERS
import com.appblocker.service.WebContentFilter
import com.appblocker.service.isOmniboxId
import com.appblocker.service.isUnsupportedBrowser
import com.appblocker.service.isStartPageId
import com.appblocker.service.looksLikeHost
import com.appblocker.service.looseAddress
import com.appblocker.service.soleHost
import com.appblocker.service.typedPortion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The word/site matcher is the most-fixed code in the app — v1.70 (false-positive blocks:
 * "it blocks and really there is nothing"), v1.88 (a bare "porn" covering non-sexual apps),
 * v1.89 (social sites blocking pages that merely mention the app) and v1.133 (a block screen for
 * *opening Chrome*, off the owner's own history in the start page) were all matching fixes, each
 * found on the phone rather than in a test. These pin the resulting rules down.
 *
 * [WebContentFilter.check] is pure, so no Context or Robolectric is needed.
 */
class WebContentFilterTest {

    private fun filter(
        domains: List<String> = emptyList(),
        adultKeywords: List<String> = emptyList(),
        pack: List<String> = emptyList(),
        danger: List<String> = emptyList(),
    ) = WebContentFilter(domains, adultKeywords, pack, danger, EnglishStrings)

    // The three answers the address bar can give, short enough to read at a glance in a call.
    private fun at(url: String) = BrowserAddress.At(url)
    private val blank = BrowserAddress.Blank
    private val unreadable = BrowserAddress.Unreadable

    // ---- user keywords: the URL, not a passing mention (v1.89) --------------------------

    @Test fun userKeywordMatchesTheUrl() {
        val hit = filter().check(
            // Not Instagram: banned outright before any keyword is asked (invariant 112).
            text = "some page text", address = at("reddit.com/r/all"),
            userKeywords = listOf("reddit"), siteKeywords = emptyList(),
            adultPack = false, blockAdult = false,
        )
        assertEquals("reddit", hit?.word)
    }

    @Test fun userKeywordIgnoresAPageThatMerelyMentionsIt() {
        val hit = filter().check(
            text = "an article about instagram and its effects", address = at("bbc.com/news/tech"),
            userKeywords = listOf("instagram"), siteKeywords = emptyList(),
            adultPack = false, blockAdult = false,
        )
        assertNull(hit)
    }

    /** No readable omnibox (fullscreen video, a non-browser app) must never become a bypass. */
    @Test fun withoutAUrlTheKeywordFallsBackToPageText() {
        val hit = filter().check(
            text = "instagram", address = unreadable,
            userKeywords = listOf("instagram"), siteKeywords = emptyList(),
            adultPack = false, blockAdult = false,
        )
        assertNotNull(hit)
    }

    // ---- blocked-app websites: URL only, never page text (v1.89) ------------------------

    @Test fun siteKeywordBlocksTheSiteItself() {
        val hit = filter().check(
            text = "feed", address = at("https://www.facebook.com/"),
            userKeywords = emptyList(), siteKeywords = listOf("facebook"),
            adultPack = false, blockAdult = false,
        )
        assertTrue(hit?.site == true)
    }

    @Test fun siteKeywordIsSkippedEntirelyWithoutAUrl() {
        val hit = filter().check(
            text = "i was reading about facebook today", address = unreadable,
            userKeywords = emptyList(), siteKeywords = listOf("facebook"),
            adultPack = false, blockAdult = false,
        )
        assertNull(hit)
    }

    @Test fun siteKeywordDoesNotFireOnAPageMentioningTheName() {
        val hit = filter().check(
            text = "facebook facebook facebook", address = at("news.ycombinator.com"),
            userKeywords = emptyList(), siteKeywords = listOf("facebook"),
            adultPack = false, blockAdult = false,
        )
        assertNull(hit)
    }

    // ---- checkUrl: the undebounced address-bar path -------------------------------------

    /**
     * The fast path must reach the verdict the full scan would have reached a quarter-second
     * later — arriving sooner may not change what happens, or a site blocks one way and not the
     * other depending only on how quickly the page settled.
     *
     * Near-tautological while [WebContentFilter.check] delegates to checkUrl, and deliberately
     * kept anyway: it is the tripwire for the obvious future "fix" of re-implementing one of the
     * two in place. It cannot catch a bug the two share — the per-case tests below do that.
     */
    @Test fun checkUrlAgreesWithTheFullCheckOnEveryUrlCase() {
        val f = filter(pack = listOf("anal"))
        val words = listOf("instagram")
        val sites = listOf("facebook")
        for (url in listOf(
            "instagram.com/reels/xyz", "m.instagram.com/reels", "https://www.facebook.com/",
            "instagrammers.example.com", "news.ycombinator.com", "wikipedia.org/wiki/cat",
            "facebook.com/marketplace", "  ",
        )) {
            val fast = f.checkUrl(url, words, sites)
            val full = f.check(
                text = url, address = at(url), userKeywords = words, siteKeywords = sites,
                adultPack = false, blockAdult = false,
            )
            assertEquals(url, full?.title, fast?.title)
            assertEquals(url, full?.word, fast?.word)
            assertEquals(url, full?.site, fast?.site)
        }
    }

    @Test fun checkUrlBlocksABlockedAppsSite() {
        val hit = filter().checkUrl("instagram.com/reels/xyz", emptyList(), listOf("instagram"))
        assertTrue(hit?.site == true)
    }

    /** A typed word must still read as NOT a site, because that is what arms the app lockout —
     *  the fast path must not turn a word block into the gentler website block. */
    @Test fun checkUrlMarksAUserKeywordAsNotASite() {
        // Not Instagram: that one is banned outright before any keyword is asked (invariant 112).
        val hit = filter().checkUrl("reddit.com/r/xyz", listOf("reddit"), emptyList())
        assertEquals("reddit", hit?.word)
        assertFalse(hit!!.site)
    }

    @Test fun checkUrlLeavesUnrelatedSitesAlone() {
        val f = filter()
        assertNull(f.checkUrl("wikipedia.org/wiki/cat", listOf("instagram"), listOf("facebook")))
        assertNull(f.checkUrl("instagrammers.example.com", emptyList(), listOf("instagram")))
        assertNull(f.checkUrl("   ", listOf("instagram"), listOf("facebook")))
    }

    // ---- checkUrlAdult: the adult layers on the fast path -------------------------------

    @Test fun checkUrlAdultCatchesAPackWordInTheAddress() {
        val hit = filter(pack = listOf("anal"))
            .checkUrlAdult("x.com/anal/1", adultPack = true, blockAdult = false)
        assertEquals("anal", hit?.word)
    }

    @Test fun checkUrlAdultCatchesAListedSite() {
        val hit = filter(domains = listOf("example-adult.com"))
            .checkUrlAdult("https://example-adult.com/x", adultPack = false, blockAdult = true)
        assertNotNull(hit)
    }

    /** Same whole-word rule as the page scan — the v1.70 false-positive class must not come
     *  back through a second door. */
    @Test fun checkUrlAdultKeepsWholeWordMatching() {
        val f = filter(pack = listOf("anal"))
        assertNull(f.checkUrlAdult("en.wikipedia.org/wiki/analysis", adultPack = true, blockAdult = false))
    }

    @Test fun checkUrlAdultRespectsBothSwitches() {
        val f = filter(domains = listOf("example-adult.com"), pack = listOf("anal"))
        assertNull(f.checkUrlAdult("example-adult.com/anal", adultPack = false, blockAdult = false))
        assertNull(f.checkUrlAdult("wikipedia.org", adultPack = true, blockAdult = true))
    }

    // ---- looksLikeHost: "he actually went there" vs "he is still typing" ----------------

    @Test fun aLoadedAddressLooksLikeAHost() {
        assertTrue(looksLikeHost("instagram.com"))
        assertTrue(looksLikeHost("https://www.instagram.com/reels/x"))
        assertTrue(looksLikeHost("m.instagram.com"))
    }

    /** The owner asked for the fast block to wait until he has really gone to the site, so
     *  half-typed text and searches must read as "not yet". Declining costs nothing: the page
     *  scan still catches a blocked word typed into the address bar. */
    @Test fun typingAndSearchingDoNotLookLikeAHost() {
        assertFalse(looksLikeHost("instagram"))              // mid-word, no dot yet
        assertFalse(looksLikeHost("instagram."))             // still typing the suffix
        assertFalse(looksLikeHost("how to quit instagram"))  // a search
        assertFalse(looksLikeHost(""))
        assertFalse(looksLikeHost("   "))
    }

    // ---- isOmniboxId: which browsers the address bar can be found in ---------------------

    /**
     * **Why this rule is a suffix.** Blocking a site (rather than a word) is matched against the
     * address bar only — never the page text — so if the address bar can't be found, website
     * blocking doesn't degrade, it goes *silent*. The lookup used to be the single literal
     * `"<pkg>:id/url_bar"`, which is Chrome's; every other browser therefore opened blocked
     * sites freely, with nothing on screen to say so. The owner found it in Brave.
     *
     * The id carries the browser's own package as its prefix, so matching the tail is what makes
     * one rule cover all of them.
     */
    @Test fun everyChromiumForkAddressBarIsRecognised() {
        for (pkg in listOf("com.android.chrome", "com.brave.browser", "com.microsoft.emmx",
            "com.opera.browser", "com.vivaldi.browser")) {
            assertTrue(pkg, isOmniboxId("$pkg:id/url_bar"))
        }
        assertTrue(isOmniboxId("com.sec.android.app.sbrowser:id/location_bar_edit_text"))
        assertTrue(isOmniboxId("org.mozilla.firefox:id/mozac_browser_toolbar_url_view"))
    }

    /** `endsWith`, not `contains` — the toolbar is full of views named around the url bar, and
     *  treating the scrim or the wrapper as the address would feed junk to the site matcher. */
    @Test fun viewsMerelyNamedAroundTheAddressBarAreNotIt() {
        assertFalse(isOmniboxId("com.brave.browser:id/url_bar_scrim"))
        assertFalse(isOmniboxId("com.brave.browser:id/url_bar_container"))
        assertFalse(isOmniboxId("com.android.chrome:id/search_box_text"))
        assertFalse(isOmniboxId(""))
    }

    // ---- tier 4: reading a toolbar that is a label rather than a field ------------------------

    /**
     * **The rule that replaces editability**, and the reason tier 4 is allowed to exist.
     *
     * Tier 3 only trusts an *editable* node, on the argument that a page's links are not editable
     * and a browser's address bar is the only editable field in its chrome. Mi Browser's address
     * is a label in a bottom bar, so nothing matched and website blocking was silently off there —
     * the owner's screenshot of instagram.com open with Instagram blocked.
     *
     * Dropping editability lets a toolbar label through, and would equally let a suggestion list
     * or a bookmarks panel through — which would raise a cover over a page the user is not on.
     * A toolbar shows the current address once; those lists show several. So disagreement must
     * answer nothing, and that is what these pin.
     */
    @Test fun oneAddressInTheChromeIsTheAddress() {
        assertEquals("instagram.com", soleHost(listOf("instagram.com")))
    }

    @Test fun theSameAddressTwiceIsStillOneAddress() {
        // A toolbar label plus a chip/tab title showing the same site is one reading, not a
        // disagreement — grouping by host rather than by string is what keeps this readable.
        assertEquals("instagram.com", soleHost(listOf("instagram.com", "https://instagram.com/")))
    }

    /** The suggestion-list case. Two different sites on screen means we do not know which one the
     *  user is on, and guessing is the over-block this whole area exists to avoid. */
    @Test fun twoDifferentAddressesAnswerNothing() {
        assertNull(soleHost(listOf("instagram.com", "reddit.com")))
        assertNull(soleHost(listOf("instagram.com", "reddit.com", "news.ycombinator.com")))
    }

    @Test fun nothingHostShapedAnswersNothing() {
        assertNull(soleHost(emptyList()))
        assertNull(soleHost(listOf("Search or type URL", "Bookmarks", "")))
    }

    /** Non-address chrome text alongside one real address must not count as disagreement — it is
     *  filtered by shape first, or every browser with a "Home" button would answer null. */
    @Test fun labelsThatArentAddressesAreIgnoredRatherThanCountedAgainstIt() {
        assertEquals(
            "instagram.com",
            soleHost(listOf("Home", "instagram.com", "Tabs", "Search or type URL")),
        )
    }

    // ---- Chrome finishes the address for you (21 Aug 2026) ------------------------------

    /**
     * Reported as: *"the app is blocking my browsers even without opening any blocked link, and
     * saying the link is blocked because the app is blocked"* — while typing a search, in Chrome.
     *
     * Chrome inline-autocompletes the omnibox out of his own history: two letters in, the node's
     * text is the whole address with the completed half selected. The site layer read that as
     * where he was, and covered the screen for a page he never opened.
     */
    @Test fun chromesInlineAutocompleteIsNotSomethingTheUserTyped() {
        // "yo" typed, "utube.com" completed and selected.
        assertEquals("yo", typedPortion("youtube.com", 2, 11))
    }

    /** Tapping the bar on a loaded page selects the WHOLE address. That is the real address and
     *  must keep matching — a completion always has something typed in front of it. */
    @Test fun selectAllIsTheRealAddressNotACompletion() {
        assertEquals("youtube.com", typedPortion("youtube.com", 0, 11))
    }

    /** Every way of failing to read the selection keeps today's behaviour, which is the blocking
     *  direction: a failed measurement is never permission (invariant 4). */
    @Test fun anUnreadableSelectionChangesNothing() {
        assertEquals("youtube.com", typedPortion("youtube.com", -1, -1))   // not reported
        assertEquals("youtube.com", typedPortion("youtube.com", 5, 5))     // collapsed cursor
        assertEquals("youtube.com", typedPortion("youtube.com", 4, 2))     // backwards
        assertEquals("youtube.com", typedPortion("youtube.com", 2, 99))    // past the end
        assertEquals("youtube.com", typedPortion("youtube.com", -3, 7))    // negative start
    }

    /** He typed the site himself — the completion adds nothing, and it still blocks. */
    @Test fun typingTheWholeSiteIsStillHisOwnText() {
        assertEquals("instagram.com", typedPortion("instagram.com", 13, 13))
        assertEquals("instagram", typedPortion("instagram.com", 9, 13))
    }

    /**
     * The whole report, at the layer that raised the cover: the completed address is not a site
     * he is on, and the address he really goes to still is.
     */
    @Test fun aHalfTypedSearchDoesNotBlockButTheSiteStillDoes() {
        val f = filter()
        val words = listOf("youtube")
        assertNull(f.check("start page", at("yo"), emptyList(), words, false, false))
        assertTrue(f.check("feed", at("youtube.com"), emptyList(), words, false, false)?.site == true)
    }

    // ---- a bar we could NAME outranks one we only recognised by its shape ----------------

    /**
     * Invariant 20 said only the id-matched tiers may *answer* `Blank`. It did not say they
     * outrank the others, so the text tiers kept walking after tier 1 had found the bar empty and
     * a lone bookmark row was returned as the address — the start page back in front of the site
     * layer through a different door.
     */
    @Test fun aBlankBarRefusesTheTextShapedTiers() {
        assertNull(looseAddress(blankBar = true, startPage = false, editableHost = "youtube.com",
            chromeLabels = listOf("reddit.com")))
    }

    /** Chrome's new tab page carries no `url_bar` at all — the fakebox is the same statement. */
    @Test fun aStartPageSearchBoxRefusesThemToo() {
        assertNull(looseAddress(blankBar = false, startPage = true, editableHost = null,
            chromeLabels = listOf("youtube.com")))
    }

    /** With no bar found either way, the tiers answer exactly as they did before, in order. */
    @Test fun withNoBarFoundTheTextTiersStillAnswerInOrder() {
        assertEquals(
            "instagram.com",
            looseAddress(false, false, editableHost = "instagram.com",
                chromeLabels = listOf("reddit.com")),
        )
        assertEquals(
            "reddit.com",
            looseAddress(false, false, editableHost = null, chromeLabels = listOf("reddit.com")),
        )
        assertNull(looseAddress(false, false, null, listOf("a.com", "b.com")))
        assertNull(looseAddress(false, false, null, emptyList()))
    }

    /**
     * **The two lists that must agree.** `KNOWN_READABLE_BROWSERS` is the claim "we can read this
     * browser's address bar", and the only thing that makes the claim true is [isOmniboxId]
     * recognising that browser's toolbar id. Naming a browser in one and not the other is how the
     * pair goes wrong, and it fails in the silent direction: the browser stops being blanket-
     * blocked *and* cannot actually be filtered, so it becomes the one thing this whole area keeps
     * producing — a browser with no blocking and nothing on screen to say so.
     *
     * Chromium's `url_bar` covers all but two, which are asserted by name.
     */
    @Test fun everyBrowserClaimedReadableHasAnOmniboxIdWeRecognise() {
        val exceptions = mapOf(
            "com.sec.android.app.sbrowser" to "location_bar_edit_text",
            "com.sec.android.app.sbrowser.beta" to "location_bar_edit_text",
            "org.mozilla.firefox" to "mozac_browser_toolbar_url_view",
            "org.mozilla.firefox_beta" to "mozac_browser_toolbar_url_view",
            "org.mozilla.fenix" to "mozac_browser_toolbar_url_view",
            "org.mozilla.focus" to "mozac_browser_toolbar_url_view",
        )
        for (pkg in KNOWN_READABLE_BROWSERS) {
            val id = "$pkg:id/${exceptions[pkg] ?: "url_bar"}"
            assertTrue("$pkg is claimed readable but $id is not recognised", isOmniboxId(id))
        }
    }

    /** A seed that has been emptied silently reintroduces the original bug: every browser
     *  "unsupported", so every browser blanket-blocked when that switch is on. */
    @Test fun theReadableSeedStillHasChromeAndBrave() {
        assertTrue("com.android.chrome" in KNOWN_READABLE_BROWSERS)
        assertTrue("com.brave.browser" in KNOWN_READABLE_BROWSERS)
    }

    /**
     * **The OEM browsers, named one at a time on purpose.**
     *
     * On a Huawei, Oppo/OnePlus or Vivo the built-in browser is usually the phone's default, which
     * puts it in the strict set with no list's help — and while it was in neither readable list it
     * was blanket-blocked with no way out, because a blocked browser sits under our own cover and
     * can never be read well enough to promote itself. The phone's own browser, permanently
     * blocked, on every brand except the two the owner happens to own.
     *
     * The general pairing tests above would still pass if this whole group were deleted, since
     * they only check the entries that *are* there. Naming them individually is what makes a
     * tidy-up fail loudly instead of quietly re-blocking those phones.
     */
    @Test fun theReadableSeedCoversTheOemBrowsers() {
        for (pkg in listOf(
            "com.huawei.browser", "com.hihonor.browser",
            "com.heytap.browser", "com.nearme.browser", "com.coloros.browser",
            "com.vivo.browser",
            "com.mi.globalbrowser", "com.miui.browser",
            "com.sec.android.app.sbrowser",
        )) {
            assertTrue("$pkg must be seeded readable or that phone's browser is blocked outright",
                pkg in KNOWN_READABLE_BROWSERS)
        }
    }

    /**
     * **A browser claimed readable must also be one the app can find.**
     *
     * `KNOWN_READABLE_BROWSERS` only ever *exempts* a package from the blanket block; it is
     * `KNOWN_BROWSERS` that gets a package detected in the first place. A name in the first and
     * not the second is a package the app has an opinion about and no way to notice — which is
     * how `com.mi.globalbrowser` sat in one list and not the other. Harmless today only because
     * the loose query happened to find it.
     */
    @Test fun everyReadableBrowserIsAlsoOneWeKnowToLookFor() {
        for (pkg in KNOWN_READABLE_BROWSERS) {
            assertTrue("$pkg is claimed readable but is not in KNOWN_BROWSERS", pkg in KNOWN_BROWSERS)
        }
    }

    /**
     * **Mi Video hides a browser, and stays blocked outright (invariant 98).** The owner found its
     * web pages unfiltered: it was in no list, so nothing treated it as a browser. It must be found
     * as one, never be seeded readable, and stay unsupported even once this phone has learned an
     * address from it — the learned list is exactly what would otherwise let it out.
     */
    @Test fun miVideoIsBlockedOutrightEvenAfterAnAddressIsRead() {
        for (pkg in listOf("com.miui.videoplayer", "com.miui.video")) {
            assertTrue("$pkg must be found as a browser", pkg in KNOWN_BROWSERS)
            assertFalse("$pkg must not be seeded readable", pkg in KNOWN_READABLE_BROWSERS)
            assertTrue(isUnsupportedBrowser(pkg, isRealBrowser = true, learnedReadable = emptySet()))
            assertTrue("a learned address must not promote $pkg",
                isUnsupportedBrowser(pkg, isRealBrowser = true, learnedReadable = setOf(pkg)))
        }
        // The rule it bypasses still holds for everything else.
        assertFalse(isUnsupportedBrowser("com.android.chrome", isRealBrowser = true, learnedReadable = emptySet()))
        assertFalse(isUnsupportedBrowser("org.example.browser", isRealBrowser = true, learnedReadable = setOf("org.example.browser")))
        assertTrue(isUnsupportedBrowser("org.example.browser", isRealBrowser = true, learnedReadable = emptySet()))
        assertFalse(isUnsupportedBrowser("com.miui.videoplayer", isRealBrowser = false, learnedReadable = emptySet()))
    }

    // ---- whole-word matching: the v1.70 false-positive class ----------------------------

    @Test fun packWordDoesNotFireInsideALongerInnocentWord() {
        val f = filter(pack = listOf("anal"))
        assertNull(f.check("data analysis results", unreadable, emptyList(), emptyList(), true, false))
        assertNull(f.check("banal conversation", unreadable, emptyList(), emptyList(), true, false))
    }

    @Test fun packWordFiresAsAWholeWord() {
        val hit = filter(pack = listOf("anal"))
            .check("anal", unreadable, emptyList(), emptyList(), true, false)
        assertEquals("anal", hit?.word)
    }

    /** '.' and '/' are boundaries, so a bare domain word still matches inside a URL. */
    @Test fun dotsAndSlashesCountAsWordBoundaries() {
        val hit = filter().check(
            text = "reels feed", address = at("m.instagram.com/reels/xyz"),
            userKeywords = listOf("instagram"), siteKeywords = emptyList(),
            adultPack = false, blockAdult = false,
        )
        assertNotNull(hit)
    }

    @Test fun keywordDoesNotFireGluedToAnotherWord() {
        val hit = filter().check(
            text = "a blog", address = at("instagrammers.example.com"),
            userKeywords = listOf("instagram"), siteKeywords = emptyList(),
            adultPack = false, blockAdult = false,
        )
        assertNull(hit)
    }

    // ---- Arabic spelling variants fold to the one stored form ---------------------------

    @Test fun arabicAlefVariantsMatchTheStoredForm() {
        // stored "احلام"; the text uses the hamza form "أحلام"
        val hit = filter(pack = listOf("احلام"))
            .check("أحلام", unreadable, emptyList(), emptyList(), true, false)
        assertNotNull(hit)
    }

    @Test fun arabicDiacriticsAndTatweelAreIgnored() {
        val hit = filter(pack = listOf("كلمه"))
            .check("كــلمة", unreadable, emptyList(), emptyList(), true, false)
        assertNotNull(hit)
    }

    // ---- layers and switches -------------------------------------------------------------

    @Test fun blankTextNeverBlocks() {
        assertNull(filter(pack = listOf("anal")).check("   ", unreadable, listOf("x"), listOf("y"), true, true))
    }

    @Test fun packOnlyAppliesWhenTheSwitchIsOn() {
        val f = filter(pack = listOf("anal"))
        assertNull(f.check("anal", unreadable, emptyList(), emptyList(), false, false))
        assertNotNull(f.check("anal", unreadable, emptyList(), emptyList(), true, false))
    }

    @Test fun adultListsOnlyApplyWhenTheSwitchIsOn() {
        val f = filter(domains = listOf("example-adult.com"), adultKeywords = listOf("xxxsearch"))
        assertNull(f.check("example-adult.com", unreadable, emptyList(), emptyList(), false, false))
        assertNotNull(f.check("example-adult.com", unreadable, emptyList(), emptyList(), false, true))
        assertNotNull(f.check("xxxsearch", unreadable, emptyList(), emptyList(), false, true))
    }

    /** A user keyword wins over the pack, so the message names the word the user chose. */
    @Test fun userKeywordTakesPriorityOverThePack() {
        val hit = filter(pack = listOf("anal")).check(
            text = "anal reddit", address = unreadable,
            userKeywords = listOf("reddit"), siteKeywords = emptyList(),
            adultPack = true, blockAdult = false,
        )
        assertEquals("reddit", hit?.word)
    }

    // ---- the start-page search box, matched the way the address bar is ------------------

    /**
     * The second route to "there is no page here", for the moment Chrome's toolbar has no
     * address bar in the tree at all and the address has moved into the page as a fakebox.
     * Suffix-matched for the same reason [isOmniboxId] is: the id carries the browser's own
     * package, so the tail is what covers the whole Chromium fork family at once.
     */
    @Test fun everyChromiumForkStartPageBoxIsRecognised() {
        for (pkg in listOf("com.android.chrome", "com.brave.browser", "com.microsoft.emmx")) {
            assertTrue(pkg, isStartPageId("$pkg:id/search_box_text"))
        }
    }

    /** Same `endsWith` discipline as the omnibox ids — a neighbouring view must not qualify. */
    @Test fun viewsMerelyNamedAroundTheStartPageBoxAreNotIt() {
        assertFalse(isStartPageId("com.android.chrome:id/search_box_text_container"))
        assertFalse(isStartPageId("com.android.chrome:id/url_bar"))
        assertFalse(isStartPageId("com.android.chrome:id/tile_view_title"))
    }

    // ---- the start page is not a page (v1.133) -------------------------------------------
    //
    // Reported as: opened Chrome, had not typed anything, "it looks like a porn content". A blank
    // address bar was indistinguishable from an unreadable one, so the whole screen was matched —
    // and a browser start page is made of the user's own history: most-visited tiles, the
    // suggestion list, recently closed tabs, the feed.

    @Test fun aBlankAddressBarMeansTheAdultListsMatchNothing() {
        val f = filter(domains = listOf("pornhub.com"), adultKeywords = listOf("porn"))
        assertNull(f.check("pornhub.com free porn", blank, emptyList(), emptyList(), false, true))
    }

    @Test fun aBlankAddressBarMeansThePackMatchesNothingEither() {
        val f = filter(pack = listOf("xnxx"))
        assertNull(f.check("xnxx most visited", blank, emptyList(), emptyList(), true, false))
    }

    /** Same rule, same reason: a suggestion out of his history is not a site he is on. */
    @Test fun aBlankAddressBarMeansTheUsersOwnWordsMatchNothingEither() {
        val f = filter()
        assertNull(f.check("instagram.com recently closed", blank, listOf("instagram"), emptyList(), false, false))
    }

    /**
     * The safety argument for all three above, and the reason declining costs nothing: the moment
     * he types, the bar carries that text and the caller hands it over as an address.
     */
    @Test fun typingIntoTheEmptyBarIsStillCaught() {
        val f = filter(adultKeywords = listOf("porn"), pack = listOf("xnxx"))
        assertNotNull(f.check("porn videos", at("porn videos"), emptyList(), emptyList(), false, true))
        assertNotNull(f.check("xnxx", at("xnxx"), emptyList(), emptyList(), true, false))
        assertNotNull(
            f.check("instagram", at("instagram"), listOf("instagram"), emptyList(), false, false),
        )
    }

    // ---- an address list may only be matched against an address --------------------------

    @Test fun theAdultSearchListNoLongerFiresOnAPageThatMerelyMentionsIt() {
        val f = filter(adultKeywords = listOf("porn"))
        val hit = f.check(
            text = "a news article about porn addiction and how to quit",
            address = at("news.example.com/health"),
            userKeywords = emptyList(), siteKeywords = emptyList(),
            adultPack = false, blockAdult = true,
        )
        assertNull(hit)
    }

    @Test fun theAdultSiteListNoLongerFiresOnAPageThatOnlyLinksToOne() {
        val f = filter(domains = listOf("pornhub.com"))
        val hit = f.check(
            text = "sites we block for you: pornhub.com, xvideos.com",
            address = at("news.example.com/health"),
            userKeywords = emptyList(), siteKeywords = emptyList(),
            adultPack = false, blockAdult = true,
        )
        assertNull(hit)
    }

    @Test fun theAdultListsStillCatchTheAddressItself() {
        val f = filter(domains = listOf("pornhub.com"), adultKeywords = listOf("porn"))
        assertNotNull(f.check("whatever", at("pornhub.com/x"), emptyList(), emptyList(), false, true))
        assertNotNull(f.check("whatever", at("freeporntube.example"), emptyList(), emptyList(), false, true))
    }

    /**
     * **The no-bypass case.** No address bar could be read at all — a fullscreen video, a browser
     * none of the tiers recognise — so the address lists fall back to the page text exactly as
     * they always have. A failed measurement is not permission (invariant 4), and scrolling the
     * toolbar away must never become the way out.
     */
    @Test fun withNoAddressBarTheAdultListsStillReadThePage() {
        val f = filter(domains = listOf("pornhub.com"), adultKeywords = listOf("porn"))
        assertNotNull(f.check("watch porn now", unreadable, emptyList(), emptyList(), false, true))
        assertNotNull(f.check("pornhub.com player", unreadable, emptyList(), emptyList(), false, true))
    }

    /**
     * The word pack keeps reading the page, which is what makes narrowing the other two safe: an
     * adult page that never names itself in its address is still caught by its own vocabulary.
     */
    @Test fun theWordPackStillReadsThePageOfARealSite() {
        val f = filter(pack = listOf("anal"))
        val hit = f.check(
            text = "anal", address = at("some-random-host.example/watch"),
            userKeywords = emptyList(), siteKeywords = emptyList(),
            adultPack = true, blockAdult = false,
        )
        assertEquals("anal", hit?.word)
    }

    // ---- a block the owner can read, and a report that can be acted on -------------------

    /** "That search or page looks like adult content" named nothing, so when it fired on his
     *  start page neither of us could say which word had done it. */
    @Test fun theAdultListsNameWhatTheyFound() {
        val f = filter(domains = listOf("pornhub.com"), adultKeywords = listOf("porn"))
        val search = f.check("watch porn now", unreadable, emptyList(), emptyList(), false, true)
        assertEquals("porn", search?.word)
        assertTrue(search!!.message.contains("porn"))
        val site = f.check("pornhub.com player", unreadable, emptyList(), emptyList(), false, true)
        assertEquals("pornhub.com", site?.word)
        assertTrue(site!!.message.contains("pornhub.com"))
    }

    /** The log has to tell a word the owner chose from a list he never touched — the cover for
     *  opening Chrome recorded `why=word`, which points the next fix at the wrong layer. */
    @Test fun onlyTheBuiltInAdultLayersAreMarkedAdult() {
        val f = filter(domains = listOf("pornhub.com"), adultKeywords = listOf("porn"), pack = listOf("anal"))
        assertTrue(f.check("watch porn", unreadable, emptyList(), emptyList(), false, true)!!.adult)
        assertTrue(f.check("pornhub.com", unreadable, emptyList(), emptyList(), false, true)!!.adult)
        assertTrue(f.check("anal", unreadable, emptyList(), emptyList(), true, false)!!.adult)
        assertFalse(f.check("reddit", unreadable, listOf("reddit"), emptyList(), false, false)!!.adult)
        assertFalse(f.checkUrl("facebook.com", emptyList(), listOf("facebook"))!!.adult)
    }

    // ---- the shipped word packs themselves -----------------------------------------------

    /**
     * The packs are hand-curated text files (see the header in adult_words_pack.txt). Sloppy
     * entries — stray spaces, capitals, duplicates — are exactly what produced the v1.70
     * false positives, and the loader lowercases/trims silently, so nothing else would notice.
     * Unit tests run from the module directory, so the assets are just files here.
     */
    @Test fun shippedPacksAreCleanlyCurated() {
        for (name in listOf("adult_words_pack.txt", "adult_keywords.txt", "adult_domains.txt")) {
            val file = File("src/main/assets/$name")
            assertTrue("Missing asset $name", file.exists())
            val entries = file.readLines()
                .map { it.substringBefore('#') }
                .filter { it.isNotBlank() }
            val untrimmed = entries.filter { it != it.trim() }
            assertEquals("$name: entries with stray whitespace", emptyList<String>(), untrimmed)
            val upper = entries.filter { it != it.lowercase() }
            assertEquals("$name: entries that aren't lowercase", emptyList<String>(), upper)
            val dupes = entries.map { it.trim() }.groupBy { it }.filterValues { it.size > 1 }.keys
            assertEquals("$name: duplicate entries", emptySet<String>(), dupes)
            assertFalse("$name is empty", entries.isEmpty())
        }
    }

    /**
     * **The words used to talk about porn are not porn.**
     *
     * The owner was blocked on YouTube and inside other blocker apps, because the pack carried the
     * general nouns and adjectives — "pornography", "porno", Arabic "اباحية" — and those are the
     * vocabulary of an anti-porn store listing, a news piece, a sermon, a recovery video. The pack
     * was blocking the material that argues against the thing it exists to block.
     *
     * Pinned as a test because this is the easiest kind of entry to add back "for coverage": each
     * of these looks like an obvious omission until you remember where it actually appears. The
     * compounds asserted below are what carries the coverage instead — nobody writes "free porn"
     * except to find it.
     */
    @Test fun thePackHasNoGeneralWordsForPornItself() {
        val entries = File("src/main/assets/adult_words_pack.txt").readLines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
        val general = listOf(
            "porn", "porno", "pornos", "pornography", "pornographic",
            "بورنو", "اباحي", "اباحية", "الاباحي", "الاباحية", "اباحيات",
        )
        assertEquals(
            "these describe porn rather than being it, and blocked people discussing it",
            emptyList<String>(),
            general.filter { it in entries },
        )
        // …and the specific side is still doing the work.
        for (kept in listOf("pornhub", "free porn", "porn video", "افلام اباحية", "سكس")) {
            assertTrue("$kept must stay in the pack", kept in entries)
        }
    }

    /**
     * **A brand name on its own is a thing people talk about, not a thing they're looking at.**
     *
     * Same failure as the general nouns above, one step along: the pack is matched against **page
     * text**, not only the address, so a bare "onlyfans" blocked any page that merely mentioned
     * it — a news article, a review, a thread about quitting, a recovery video. The word is how
     * the subject is discussed, and blocking discussion of the thing is not blocking the thing.
     *
     * Protection is not lost, and that is what makes the removal safe rather than a concession:
     * **`onlyfans.com` is still on the adult domain list**, so the site itself is blocked by
     * address, and the phrases people type when they are actually looking for the content are
     * still pack words. Only the bare mention stopped firing.
     */
    /**
     * The pack's third rule (9 Nov 2026): a name, an everyday insult or a meme is not evidence.
     * His words: "some of them are just everywhere … ones in arabic that could be names in english
     * like alex". The insults and memes moved to the danger hour's list rather than vanishing.
     */
    @Test fun namesInsultsAndMemesAreNotPackWords() {
        fun read(name: String) = File("src/main/assets/$name").readLines()
            .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        val pack = read("adult_words_pack.txt")
        val danger = read("danger_words.txt")
        for (gone in listOf("الكس", "البزاز", "زبر", "beeg", "motherless", "joi")) {
            assertFalse("$gone is a name or an ordinary word and must stay out of the pack", gone in pack)
        }
        for (moved in listOf("كس", "زب", "زبي", "fap", "gooning", "jizz", "dildo", "gangbang", "big dick")) {
            assertFalse("$moved is in every chat; it belongs to the danger hour only", moved in pack)
            assertTrue("$moved must still block during the danger hour", moved in danger)
        }
        // The explicit side is still doing the work, all day.
        for (kept in listOf("لحس كس", "مص زب", "gangbang porn", "big dick porn", "beeg.com", "سكس", "blowjob")) {
            assertTrue("$kept must stay in the pack", kept in pack)
        }
        // A page that names Alex in Arabic is not a blocked page.
        val f = filter(pack = pack.map { WebContentFilter.normalizeArabic(it) }, danger = danger)
        assertNull(
            f.check(
                "الكس فيرغسون مدرب كبير", BrowserAddress.Unreadable,
                userKeywords = emptyList(), siteKeywords = emptyList(),
                adultPack = true, blockAdult = true,
            ),
        )
    }

    @Test fun bareBrandNamesAreNotPackWords() {
        val entries = File("src/main/assets/adult_words_pack.txt").readLines()
            .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        assertFalse(
            "a bare brand name blocks every page that mentions it, including ones arguing " +
                "against it — the site is blocked by domain instead",
            "onlyfans" in entries,
        )
        // The searches somebody makes to FIND the content stay blocked…
        for (kept in listOf("onlyfans leak", "onlyfans leaks")) {
            assertTrue("$kept must stay in the pack", kept in entries)
        }
        // …and so does the site itself, which is the protection that actually matters.
        val domains = File("src/main/assets/adult_domains.txt").readLines()
            .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
        assertTrue("onlyfans.com must stay on the domain list", "onlyfans.com" in domains)
    }
    // ---- the danger zone's wider net ------------------------------------------------------

    @Test
    fun `an ordinary word is not blocked on an ordinary day`() {
        // The half that makes the feature honest. These words are ORDINARY - blocking them all
        // the time would be the false-positive era this file's header is a monument to.
        assertNull(
            filter(danger = listOf("bikini")).check(
                text = "she wore a bikini to the beach",
                address = BrowserAddress.Unreadable,
                userKeywords = emptyList(), siteKeywords = emptyList(),
                adultPack = true, blockAdult = true,
            ),
        )
    }

    @Test
    fun `the same ordinary word is blocked inside the hour`() {
        val hit = filter(danger = listOf("bikini")).check(
            text = "she wore a bikini to the beach",
            address = BrowserAddress.Unreadable,
            userKeywords = emptyList(), siteKeywords = emptyList(),
            adultPack = true, blockAdult = true,
            wideList = true,
        )
        assertNotNull(hit)
        assertEquals("Danger zone", hit!!.title)
        // Says WHY an ordinary word blocked, so it reads as the hour rather than as a bug.
        assertTrue(hit.message.contains("normally wouldn't be"))
    }

    @Test
    fun `the wider net is whole-word, never a substring`() {
        // "cam" inside "came", "leak" inside "leakage". A substring match on ordinary words is
        // exactly the kind of block that would discredit the whole idea on its first day.
        for (text in listOf("he came home", "there was a leakage", "the scampi was good")) {
            assertNull(
                text,
                filter(danger = listOf("cam", "leak", "camp")).check(
                    text = text,
                    address = BrowserAddress.Unreadable,
                    userKeywords = emptyList(), siteKeywords = emptyList(),
                    adultPack = true, blockAdult = true,
                    wideList = true,
                ),
            )
        }
    }

    @Test
    fun `the shipped list keeps help-seeking words out`() {
        // The rule stated at the top of danger_words.txt, checked against the file rather than
        // trusted. Blocking these in the exact hour someone might reach for them would be the
        // worst thing this app could do.
        val file = File("src/main/assets/danger_words.txt")
        assertTrue("danger_words.txt is missing", file.exists())
        val words = file.readLines()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        assertTrue("the list should not be empty", words.isNotEmpty())
        for (w in listOf("recovery", "quit", "addiction", "therapy", "support", "help", "counsel")) {
            assertFalse("a help-seeking word must never be in danger_words.txt: $w", w in words)
        }
        for (w in words) {
            assertFalse("a danger word must not contain a comment marker: $w", w.contains("#"))
        }
        assertEquals("the list should have no duplicates", words.size, words.toSet().size)
        assertTrue("everything must be lowercase", words.all { it == it.lowercase() })
    }

    @Test
    fun `the family the owner named is on one list or the other`() {
        // He said on 26 Aug 2026 that cuckold/BNWO is the one he falls for every time. Most of
        // that vocabulary is in the always-on pack and blocks every day; the soft framing and the
        // abbreviations are in the wider net because they could never be safe all day. This test
        // does not care WHICH list a term is on — it cares that a future trim of either one
        // cannot quietly drop the thing he specifically asked to be protected from.
        val pack = File("src/main/assets/adult_words_pack.txt").readLines()
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val danger = File("src/main/assets/danger_words.txt").readLines()
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val covered = (pack + danger).toSet()
        for (w in listOf(
            "cuckold", "cuck", "cuckquean", "hotwife", "hot wife", "wittol",
            "bnwo", "blacked", "blackedraw", "bbc", "interracial", "black owned",
            "queen of spades", "qos", "snowbunny", "snow bunny", "black bull", "bull",
            "netorare", "ntr", "sissy", "chastity", "humiliation", "cheating wife",
        )) {
            assertTrue("the owner named this family: $w is on neither list", w in covered)
        }
    }

    @Test
    fun `the soft half of that family only fires while the wider net is on`() {
        // **The half of this that matters.** "bbc", "blacked", "bull", "stag" and "interracial"
        // are real words with ordinary lives — the BBC's news site most obviously. They earn
        // their place in danger_words.txt precisely because that list is off almost all the time
        // and only arms after the phone has already established what is going on.
        //
        // If any of them ever leaked into the always-on pack, he would be blocked out of a news
        // article on a perfectly good day, and that is how an app stops being trusted. So this
        // asserts both directions: silent normally, blocking during the hour.
        val danger = File("src/main/assets/danger_words.txt").readLines()
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val pack = File("src/main/assets/adult_words_pack.txt").readLines()
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val f = filter(pack = pack, danger = danger)
        for (text in listOf(
            "bbc news at ten",
            "the screen blacked out for a second",
            "the bull market continued",
            "a stag do in edinburgh",
            "interracial marriage rates are rising",
        )) {
            assertNull(
                "must be silent on an ordinary day: $text",
                f.check(
                    text, address = BrowserAddress.Unreadable,
                    userKeywords = emptyList(), siteKeywords = emptyList(),
                    adultPack = true, blockAdult = true,
                    wideList = false,
                ),
            )
            assertNotNull(
                "must block once the zone is armed: $text",
                f.check(
                    text, address = BrowserAddress.Unreadable,
                    userKeywords = emptyList(), siteKeywords = emptyList(),
                    adultPack = true, blockAdult = true,
                    wideList = true,
                ),
            )
        }
    }

    @Test
    fun `the wider net keeps out ordinary app furniture`() {
        // While the zone is armed the watcher scans EVERY app, not just browsers - browsers are
        // already shut for the hour, so that is where the wider list does its work. Which means a
        // word that appears in an ordinary app's own interface covers that app: "Gallery" and
        // "Album" are headings in every photo app on earth, and blocking his camera roll during
        // a bad hour is not protection, it is the app looking broken at the worst moment.
        //
        // These were all in the first draft of the list and were taken out for this reason. The
        // test exists so the next person adding words meets the argument.
        val file = File("src/main/assets/danger_words.txt")
        val words = file.readLines()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toSet()
        val furniture = listOf(
            "gallery", "album", "collection", "archive", "figure", "file", "files",
            "photo", "photos", "image", "images", "video", "videos", "camera", "search",
            "settings", "profile", "account", "message", "messages", "chat", "home",
        )
        for (w in furniture) {
            assertFalse("too generic for a list that scans every app: $w", w in words)
        }
    }

    @Test
    fun `a learned site is blocked even with the adult lists switched off`() {
        // It was established by this phone catching it in two different browsers, not shipped by
        // me as a guess - so turning the adult switches off must not quietly discard it.
        val hit = filter().checkUrlAdult(
            "https://example-adult.test/page",
            adultPack = false, blockAdult = false,
            learnedDomains = setOf("example-adult.test"),
        )
        assertNotNull(hit)
        assertEquals("Blocked site", hit!!.title)
        assertTrue(hit.message.contains("two different browsers"))
    }

    @Test
    fun `nothing is learned by default`() {
        assertNull(filter().checkUrlAdult("https://example.com", adultPack = false, blockAdult = false))
    }

    @Test
    fun `talking about porn is never blocked, even inside the danger hour`() {
        // The owner caught this: "why porn is a blocked word its weird it can be everywhere and
        // doesnt say anything". adult_keywords.txt is matched as a plain SUBSTRING and its header
        // promises every entry is unambiguous "inside innocent text" - a promise about a URL,
        // where the word only appears because somebody went somewhere. In page text it matches an
        // anti-porn app, a news piece, a thread about quitting.
        //
        // Widening it for the hour broke the rule adult_words_pack.txt was trimmed three times to
        // establish, AND danger_words.txt's own promise that help-seeking material is never
        // blocked - in the hour someone is most likely to reach for it.
        val f = filter(adultKeywords = listOf("porn"), danger = listOf("sexy"))
        for (innocent in listOf(
            "this app blocks porn and helps you quit",
            "a news article about porn addiction recovery",
            "forum thread: how i stopped watching porn",
        )) {
            assertNull(
                innocent,
                f.check(
                    text = innocent,
                    address = BrowserAddress.Unreadable,
                    userKeywords = emptyList(), siteKeywords = emptyList(),
                    // blockAdult = false is how the watcher calls this for a NON-browser
                    // app, which is where the zone's widening actually applied - browsers
                    // are shut outright for the hour. (For a browser whose toolbar cannot be
                    // read, blockAdult = true, the address lists have always fallen back to
                    // page text on purpose - invariant 4, a failed measurement is not
                    // permission. That is older than this and is not what was wrong.)
                    adultPack = true, blockAdult = false,
                    wideList = true,
                ),
            )
        }
    }

    @Test
    fun `the same word still blocks in an address, where it means something`() {
        // The layer is not weakened - it is put back where its own guarantee holds.
        assertNotNull(
            filter(adultKeywords = listOf("porn"))
                .checkUrlAdult("https://freeporntube.test/x", adultPack = false, blockAdult = true),
        )
    }


    /**
     * **A search query is not a sentence — it is a URL, and the separator is "+".**
     *
     * More than half the always-on pack is multi-word ("big black cock", "cuckold stories",
     * "hot wife porn"). Every one of them is matched whole-word against the raw address, where
     * the space he typed has become "+" or "%20" — so the entry never fires on the fast
     * address-bar path, and the block falls back to the page-text walk it was written to beat.
     */
    @Test fun `a multi word entry matches a search url where the space became a plus`() {
        val f = filter(pack = listOf("big black cock"))
        assertNotNull(f.checkUrlAdult("https://google.com/search?q=big+black+cock", true, false))
        assertNotNull(f.checkUrlAdult("https://google.com/search?q=big%20black%20cock", true, false))
    }

    @Test fun `a user keyword matches a search url where the space became a plus`() {
        val f = filter()
        assertNotNull(f.checkUrl("google.com/search?q=hot+wife", listOf("hot wife"), emptyList()))
    }


    // ---- the widened site list (26 Aug 2026) ----------------------------------------------

    private fun shipped(name: String) = File("src/main/assets/$name").readLines()
        .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }

    /**
     * **Every domain entry must carry a dot.**
     *
     * Domains are matched as a plain SUBSTRING, and when no address can be read at all they
     * fall back to the page text (see [check]). A bare "kink" or "fux" would then fire inside
     * ordinary words on any screen. The dot is what keeps an entry meaning "this site" rather
     * than "this string" — it is the whole reason the list can be matched loosely and safely.
     */
    @Test fun `every adult domain is a hostname, not a bare word`() {
        val bare = shipped("adult_domains.txt").filter { "." !in it }
        assertEquals("domain entries without a dot", emptyList<String>(), bare)
    }

    /**
     * The widening, proved against the REAL shipped files rather than a hand-made list — the
     * point of the change was the sites whose names give nothing away, so a test built from
     * invented entries would prove nothing about what actually ships.
     */
    @Test fun `the shipped lists block the sites that do not name themselves`() {
        val f = WebContentFilter(
            shipped("adult_domains.txt"), shipped("adult_keywords.txt"),
            shipped("adult_words_pack.txt"), shipped("danger_words.txt"), EnglishStrings,
        )
        for (url in listOf(
            "https://spankbang.com/x", "https://coomer.su/user/1", "https://erome.com/a/x",
            "https://jable.tv/videos/x", "https://camsoda.com/x", "https://literotica.com/s/x",
            "https://e621.net/posts", "https://cuckoldplace.com/forum", "https://fansly.com/x",
            "https://mrdeepfakes.com/x", "https://sxyprn.com/x", "https://4tube.com/x",
        )) {
            assertNotNull("$url must be blocked", f.checkUrlAdult(url, true, true))
        }
    }

    /**
     * The other half, and the one this file exists for: widening the site list must not have
     * cost a single ordinary page. Run against the owner's own start page, a bank, a news site
     * and — the case v1.88 was about — material that argues AGAINST porn.
     */
    @Test fun `widening the site list blocked nothing ordinary`() {
        val f = WebContentFilter(
            shipped("adult_domains.txt"), shipped("adult_keywords.txt"),
            shipped("adult_words_pack.txt"), shipped("danger_words.txt"), EnglishStrings,
        )
        for (url in listOf(
            "https://www.google.com/", "https://github.com/boudiahdab2003-art/AppBlocker",
            "https://en.wikipedia.org/wiki/Nifty_Fifty", "https://www.thinking.com/",
            "https://analytics.google.com/", "https://developer.android.com/reference",
            "https://www.bbc.com/news", "https://nofap.com/", "https://www.java.com/en/",
            "https://fightthenewdrug.org/", "https://www.womenshealth.gov/",
        )) {
            assertNull("$url must NOT be blocked", f.checkUrlAdult(url, true, true))
        }
    }


    // ---- the three shared matchers, which had no direct tests at all ------------------------

    /**
     * ⚠️ **A typed search reaches the address bar percent-encoded, and a non-Latin one stayed
     * that way.** `spacedUrl` restored `+` and `%20` so multi-word entries could fire on the
     * address, and handled nothing else — so an Arabic search arrived as raw `%D8%..` bytes that
     * no pack word matches and `normalizeArabic` cannot fold, because no Arabic characters are
     * left in it to fold. The owner is an Arabic speaker, and the address layer exists precisely
     * to beat the page-text walk that would otherwise be the only thing left.
     */
    @Test
    fun `a percent-encoded search is decoded before it is matched`() {
        // Arabic for "cat" — an ordinary word, standing in for the shape of the encoding.
        val arabic = "قطة"
        val encoded = "example.com/search?q=%D9%82%D8%B7%D8%A9"
        assertTrue(
            "an encoded non-Latin term must survive spacedUrl as its own characters",
            WebContentFilter.spacedUrl(encoded).contains(arabic),
        )
    }

    /** `+` means space and `%2B` means a literal plus, so the order of the two steps matters. */
    @Test
    fun `an escaped plus does not become a space`() {
        assertEquals("a b", WebContentFilter.spacedUrl("a+b"))
        assertEquals("a b", WebContentFilter.spacedUrl("a%20b"))
        assertEquals("c++", WebContentFilter.spacedUrl("c%2B%2B"))
    }

    /** A matcher on the blocking path may not throw, whatever a browser puts in the bar. */
    @Test
    fun `a malformed escape is left alone rather than throwing`() {
        assertEquals("100% off", WebContentFilter.spacedUrl("100% off"))
        assertEquals("ends with %", WebContentFilter.spacedUrl("ends with %"))
        assertEquals("%zz", WebContentFilter.spacedUrl("%zz"))
        assertEquals("%2", WebContentFilter.spacedUrl("%2"))
    }

    /**
     * ⚠️ **`containsWord` is shared with the watcher's off-switch guard** — its KDoc says so:
     * "Files" must not fire inside "Profiles". It is the lowest-level rule in the whole blocking
     * decision and it had no test of its own.
     */
    @Test
    fun `whole-word matching refuses a glued match on either side`() {
        assertTrue(WebContentFilter.containsWord("the files app", "files"))
        assertTrue(WebContentFilter.containsWord("files", "files"))
        assertTrue(WebContentFilter.containsWord("open files.", "files"))
        assertFalse("glued after", WebContentFilter.containsWord("profiles", "files"))
        assertFalse("glued before", WebContentFilter.containsWord("filesystem", "files"))
        assertFalse("empty never matches", WebContentFilter.containsWord("anything", ""))
        // A later occurrence still counts when an earlier one was glued — the loop must not stop
        // at the first hit it rejects.
        assertTrue(WebContentFilter.containsWord("profiles and files", "files"))
    }

    /** The folding the pack is stored in: one written form has to catch its spelling variants. */
    @Test
    fun `arabic folding makes one stored spelling catch its variants`() {
        val plain = WebContentFilter.normalizeArabic("احمد")
        assertEquals(plain, WebContentFilter.normalizeArabic("أحمد"))
        assertEquals(plain, WebContentFilter.normalizeArabic("إحمد"))
        assertEquals(plain, WebContentFilter.normalizeArabic("آحمد"))
        // Tatweel and diacritics are dropped rather than folded to something else.
        assertEquals(plain, WebContentFilter.normalizeArabic("اـحمد"))
        assertEquals(plain, WebContentFilter.normalizeArabic("اَحمد"))
        // Latin text is untouched, or every English entry would fold too.
        assertEquals("hello world", WebContentFilter.normalizeArabic("hello world"))
    }

    /**
     * The two halves together: folding happens AFTER decoding, so a variant spelling typed into
     * a search box still lands on the stored form. Neither step is any use without the other.
     */
    @Test
    fun `a decoded arabic search folds to the stored spelling`() {
        val stored = WebContentFilter.normalizeArabic("احمد")
        val typed = WebContentFilter.normalizeArabic(
            WebContentFilter.spacedUrl("example.com/?q=%D8%A3%D8%AD%D9%85%D8%AF"),
        )
        assertTrue("folded search must contain the stored form", typed.contains(stored))
    }

    // ---- learned domains: the two paths have to agree, and only about the ADDRESS -----------

    /**
     * ⚠️ **A host this phone learned for itself was blocked by one path and not the other.**
     *
     * `checkUrlAdult` has always taken `learnedDomains` and the undebounced address check has
     * always passed them; `check` — the full scan — never had the parameter at all. So a learned
     * host was blocked while the toolbar could be read and NOT blocked when it could not, which is
     * exactly the case the debounced scan exists to cover. An under-block in the one feature built
     * to catch what the shipped lists miss.
     */
    @Test
    fun `a learned host is blocked by the full scan as well as the fast path`() {
        val f = filter()
        val learned = setOf("learned-example.com")
        val url = "learned-example.com/page"

        val fast = f.checkUrlAdult(url, adultPack = true, blockAdult = true, learnedDomains = learned)
        val full = f.check(
            text = "some ordinary page text",
            address = BrowserAddress.At(url),
            userKeywords = emptyList(),
            siteKeywords = emptyList(),
            adultPack = true,
            blockAdult = true,
            learnedDomains = learned,
        )
        assertNotNull("the fast path must still block a learned host", fast)
        assertNotNull("and so must the full scan, or a hidden toolbar is the way out", full)
        assertEquals(fast?.title, full?.title)
    }

    /** It was looked for anywhere inside the address: a search for the site was the site, and a short
     *  name was found in the middle of longer ones. */
    @Test
    fun `a learned host is the site itself, not its name inside another address`() {
        val learned = setOf("learned-example.com")
        val f = filter()
        for (on in listOf(
            "learned-example.com", "https://www.learned-example.com/a?b=c", "de.learned-example.com/x",
            "learned-example.com:8443",
        )) assertNotNull(on, f.checkUrlAdult(on, adultPack = true, blockAdult = true, learnedDomains = learned))
        for (off in listOf(
            "google.com/search?q=learned-example.com", "notlearned-example.com/page",
            "learned-example.com.example.org", "learned-example.community", "why is learned-example.com bad",
        )) assertNull(off, f.checkUrlAdult(off, adultPack = true, blockAdult = true, learnedDomains = learned))
    }

    /** The wider list holds ordinary words, which is fine for an hour and not for a site that is then
     *  blocked for good, so its hits say which list they came from. */
    @Test
    fun `only the wider list marks its hits as wide`() {
        val f = filter(pack = listOf("explicit"), danger = listOf("ordinary"))
        fun hit(text: String) = f.check(
            text, BrowserAddress.At("example.org"), emptyList(), emptyList(),
            adultPack = true, blockAdult = true, wideList = true,
        )
        assertTrue(hit("an ordinary page")!!.wide)
        assertFalse(hit("an explicit page")!!.wide)
    }

    /**
     * ⚠️ **And it must stay an ADDRESS rule.** A learned host is a place, not a subject,
     * so running them over page text would cover any page that merely mentions the site — the
     * over-block this file has been trimmed three times to remove, and the reason the no-address
     * fallback below the host branch deliberately does not get them.
     */
    @Test
    fun `a learned host does not fire on a page that merely mentions it`() {
        val f = filter()
        assertNull(
            "a page naming the site, with no address readable, must not be covered",
            f.check(
                text = "an article about learned-example.com and why to avoid it",
                address = BrowserAddress.Unreadable,
                userKeywords = emptyList(),
                siteKeywords = emptyList(),
                adultPack = true,
                blockAdult = true,
                learnedDomains = setOf("learned-example.com"),
            ),
        )
    }
}
