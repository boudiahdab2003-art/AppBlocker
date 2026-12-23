package com.appblocker

import com.appblocker.data.AppRule
import com.appblocker.data.BlockMode
import com.appblocker.data.ListEdit
import com.appblocker.data.QuickSession
import com.appblocker.data.ScheduleType
import com.appblocker.data.SiteWord
import com.appblocker.data.StrictEdits
import com.appblocker.service.WebContentFilter
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule that decides which blocked words Strict Mode can afford to let go of.
 *
 * The owner asked for exactly one thing: "if the word is a website that is already blocked, let me
 * remove it even in Strict Mode". Everything here exists to make sure "already blocked" means what
 * it says — a word is only removable when some OTHER live rule blocks every address that word
 * blocked, so the removal cannot open anything.
 */
class StrictEditsTest {

    private val instagramBlocked = listOf(
        AppRule("com.instagram.android", "Instagram", isBlocked = true),
    )
    private val instagramWords = StrictEdits.liveSiteWords(
        instagramBlocked, allowlistMode = false, enforcing = true,
    )

    // --- the coverage rule -------------------------------------------------------------------

    @Test
    fun `a word equal to a live site word is covered`() {
        assertEquals("Instagram", StrictEdits.coveredBy("instagram", instagramWords))
    }

    @Test
    fun `a narrower word is covered - the site word still matches inside it`() {
        assertEquals("Instagram", StrictEdits.coveredBy("instagram.com", instagramWords))
        assertEquals("Instagram", StrictEdits.coveredBy("www.instagram.com/reels", instagramWords))
    }

    @Test
    fun `a BROADER word is not covered - it blocks addresses the site word never would`() {
        // "insta" would block insta.example.com; "instagram" would not. Removing it loses that.
        assertNull(StrictEdits.coveredBy("insta", instagramWords))
        assertNull(StrictEdits.coveredBy("gram", instagramWords))
    }

    @Test
    fun `a word the site word cannot match inside is not covered`() {
        // "instagram" never matches "instagrammers" (glued to a letter), so it covers nothing here.
        assertNull(StrictEdits.coveredBy("instagrammers", instagramWords))
    }

    @Test
    fun `an unrelated word is never covered`() {
        assertNull(StrictEdits.coveredBy("casino", instagramWords))
    }

    @Test
    fun `a short domain does not false-match inside a longer word`() {
        val twitter = StrictEdits.liveSiteWords(
            listOf(AppRule("com.twitter.android", "X (Twitter)", isBlocked = true)),
            allowlistMode = false, enforcing = true,
        )
        // "t.co" is one of X's site words; "chat.com" must not read as covered by it.
        assertNull(StrictEdits.coveredBy("chat.com", twitter))
        assertEquals("X (Twitter)", StrictEdits.coveredBy("t.co/abc", twitter))
    }

    @Test
    fun `covered by a later entry in the list, not just the first`() {
        assertEquals("Instagram", StrictEdits.coveredBy("ig.me/x", instagramWords))
    }

    @Test
    fun `with no live site words nothing is covered`() {
        assertNull(StrictEdits.coveredBy("instagram", emptyList()))
    }

    @Test
    fun `blank words are not covered`() {
        assertNull(StrictEdits.coveredBy("", instagramWords))
        assertNull(StrictEdits.coveredBy("   ", instagramWords))
    }

    @Test
    fun `case and spacing do not decide it`() {
        assertEquals("Instagram", StrictEdits.coveredBy("  InstaGram.COM  ", instagramWords))
        assertEquals(
            "Instagram",
            StrictEdits.coveredBy("instagram", listOf(SiteWord(" INSTAGRAM ", "Instagram"))),
        )
    }

    @Test
    fun `coveringSiteWord names the word and the app, for the row and the dialog`() {
        val hit = StrictEdits.coveringSiteWord("instagram.com", instagramWords)
        assertEquals("instagram", hit?.word)
        assertEquals("Instagram", hit?.appLabel)
    }

    /**
     * The promise the rule makes, checked against the matcher that has to keep it: every address a
     * covered word blocked is still blocked by the site word alone. This is what stops the rule
     * and [WebContentFilter.checkUrl] drifting apart if either is ever touched.
     */
    @Test
    fun `a covered word never blocked an address its site word does not`() {
        val filter = WebContentFilter(emptyList(), emptyList(), emptyList(), emptyList(), EnglishStrings)
        val addresses = listOf(
            "instagram.com", "www.instagram.com/reels", "m.instagram.com/p/abc",
            "instagram.com.evil.example", "example.com/instagram.com", "notinstagram.com",
            "ig.me/u/x", "example.com", "instagrammers.example.com",
        )
        for (word in listOf("instagram", "instagram.com", "www.instagram.com/reels", "ig.me")) {
            val covering = StrictEdits.coveringSiteWord(word, instagramWords) ?: continue
            for (url in addresses) {
                val byWord = filter.checkUrl(url, listOf(word), emptyList()) != null
                val bySite = filter.checkUrl(url, emptyList(), listOf(covering.word)) != null
                assertTrue(
                    "removing “$word” would unblock $url — it is not really covered",
                    !byWord || bySite,
                )
            }
        }
    }

    @Test
    fun `an uncovered word has an address that proves it - the word itself`() {
        val filter = WebContentFilter(emptyList(), emptyList(), emptyList(), emptyList(), EnglishStrings)
        val word = "insta"
        assertNull(StrictEdits.coveringSiteWord(word, instagramWords))
        assertTrue(filter.checkUrl(word, listOf(word), emptyList()) != null)
        assertNull(filter.checkUrl(word, emptyList(), listOf("instagram")))
    }

    // --- which site words are live --------------------------------------------------------

    @Test
    fun `a blocked social app contributes all of its website words`() {
        assertEquals(listOf("instagram", "ig.me"), instagramWords.map { it.word })
        assertTrue(instagramWords.all { it.appLabel == "Instagram" })
    }

    @Test
    fun `an app that is not blocked contributes nothing`() {
        val rules = listOf(AppRule("com.instagram.android", "Instagram", isBlocked = false))
        assertTrue(StrictEdits.liveSiteWords(rules, false, true).isEmpty())
    }

    @Test
    fun `a daily-limit rule contributes nothing - it is not a block`() {
        val rules = listOf(
            AppRule("com.instagram.android", "Instagram", isBlocked = true, mode = BlockMode.LIMIT),
        )
        assertTrue(StrictEdits.liveSiteWords(rules, false, true).isEmpty())
    }

    @Test
    fun `an app with no known website contributes nothing`() {
        val rules = listOf(AppRule("com.example.notes", "Notes", isBlocked = true))
        assertTrue(StrictEdits.liveSiteWords(rules, false, true).isEmpty())
    }

    @Test
    fun `allowlist mode has no site words, so no word is removable`() {
        assertTrue(StrictEdits.liveSiteWords(instagramBlocked, allowlistMode = true, enforcing = true).isEmpty())
    }

    @Test
    fun `nothing enforcing means no site words`() {
        assertTrue(StrictEdits.liveSiteWords(instagramBlocked, allowlistMode = false, enforcing = false).isEmpty())
    }

    @Test
    fun `the lite builds and YouTube carry their websites too`() {
        val rules = listOf(
            AppRule("com.instagram.lite", "Instagram Lite", isBlocked = true),
            AppRule("com.google.android.youtube", "YouTube", isBlocked = true),
        )
        val words = StrictEdits.liveSiteWords(rules, false, true).map { it.word }
        assertTrue(words.containsAll(listOf("instagram", "ig.me", "youtube", "youtu.be")))
    }

    // --- what a write is allowed to do ------------------------------------------------------

    @Test
    fun `outside a session every removal goes through`() {
        val allowed = StrictEdits.allowedDeletions(
            current = setOf("instagram", "casino"), target = setOf("instagram"),
            strict = false, siteWords = emptyList(),
        )
        assertEquals(setOf("casino"), allowed)
    }

    @Test
    fun `during a session only covered words may go`() {
        val allowed = StrictEdits.allowedDeletions(
            current = setOf("instagram", "casino"), target = emptySet(),
            strict = true, siteWords = instagramWords,
        )
        assertEquals(setOf("instagram"), allowed)
    }

    @Test
    fun `a staged save cannot delete a word it never saw`() {
        // The editor was opened when only "casino" existed; "betting" was added elsewhere since.
        val allowed = StrictEdits.allowedDeletions(
            current = setOf("casino", "betting"), target = setOf("casino"),
            strict = true, siteWords = instagramWords,
        )
        assertTrue(allowed.isEmpty())
    }

    @Test
    fun `additions are never touched by the deletion rule`() {
        val allowed = StrictEdits.allowedDeletions(
            current = setOf("casino"), target = setOf("casino", "poker"),
            strict = true, siteWords = emptyList(),
        )
        assertTrue(allowed.isEmpty())
    }

    @Test
    fun `outside a session the app selections are committed as staged`() {
        val (blocked, allowed) = StrictEdits.allowedSelections(
            currentBlocked = setOf("a", "b"), currentAllowed = setOf("c"),
            targetBlocked = setOf("a"), targetAllowed = setOf("c", "d"),
            strict = false, allowlistMode = false,
        )
        assertEquals(setOf("a"), blocked)
        assertEquals(setOf("c", "d"), allowed)
    }

    @Test
    fun `a stale save cannot un-block an app during a session`() {
        val (blocked, _) = StrictEdits.allowedSelections(
            currentBlocked = setOf("a", "b"), currentAllowed = emptySet(),
            targetBlocked = setOf("a"), targetAllowed = emptySet(),
            strict = true, allowlistMode = false,
        )
        assertEquals(setOf("a", "b"), blocked)
    }

    @Test
    fun `blocking more during a session still goes through`() {
        val (blocked, _) = StrictEdits.allowedSelections(
            currentBlocked = setOf("a"), currentAllowed = emptySet(),
            targetBlocked = setOf("a", "b"), targetAllowed = emptySet(),
            strict = true, allowlistMode = false,
        )
        assertEquals(setOf("a", "b"), blocked)
    }

    /** Invariant 97: the Allowlist is outside Strict — his choice, 25 Oct 2026. */
    @Test
    fun `in allowlist mode a session lets you allow more apps`() {
        val (_, allowed) = StrictEdits.allowedSelections(
            currentBlocked = emptySet(), currentAllowed = setOf("a"),
            targetBlocked = emptySet(), targetAllowed = setOf("a", "b"),
            strict = true, allowlistMode = true,
        )
        assertEquals(setOf("a", "b"), allowed)
    }

    /** …and that is only safe because the blocklist still cannot lose an app, in either mode. */
    @Test
    fun `in allowlist mode a session still cannot un-block an app`() {
        val (blocked, _) = StrictEdits.allowedSelections(
            currentBlocked = setOf("insta"), currentAllowed = emptySet(),
            targetBlocked = emptySet(), targetAllowed = setOf("insta"),
            strict = true, allowlistMode = true,
        )
        assertEquals(setOf("insta"), blocked)
    }

    @Test
    fun `during Strict a blocked app's website stays blocked in allowlist mode`() {
        assertTrue(
            StrictEdits.liveSiteWords(instagramBlocked, allowlistMode = true, enforcing = true, strict = true)
                .isNotEmpty(),
        )
    }

    @Test
    fun `a locked app's website is blocked whatever Quick Block is doing`() {
        val pkg = instagramBlocked.first { it.isBlocked }.packageName
        assertTrue(
            StrictEdits.liveSiteWords(instagramBlocked, allowlistMode = true, enforcing = false, locked = setOf(pkg))
                .isNotEmpty(),
        )
    }

    @Test
    fun `in allowlist mode a session still lets you take an app off the allowed list`() {
        val (_, allowed) = StrictEdits.allowedSelections(
            currentBlocked = emptySet(), currentAllowed = setOf("a", "b"),
            targetBlocked = emptySet(), targetAllowed = setOf("a"),
            strict = true, allowlistMode = true,
        )
        assertEquals(setOf("a"), allowed)
    }

    // --- the shared "is Quick Block enforcing" answer ------------------------------------------

    private fun idle() = QuickSession.State(false, false, 0L, "")
    private fun working() = QuickSession.State(true, true, 60_000L, "Work")
    private fun onBreak() = QuickSession.State(true, false, 60_000L, "Break")

    @Test
    fun `Strict beats every pause there is`() {
        assertTrue(
            QuickSession.enforcing(
                strictRemainingMs = 1L, updatePaused = true,
                session = onBreak(), quickBlockPaused = true,
            )
        )
    }

    @Test
    fun `the after-update pause stops enforcement when no session is running`() {
        assertFalse(QuickSession.enforcing(0L, updatePaused = true, session = idle(), quickBlockPaused = false))
    }

    @Test
    fun `a running session enforces during work and not during a break`() {
        assertTrue(QuickSession.enforcing(0L, false, working(), quickBlockPaused = true))
        assertFalse(QuickSession.enforcing(0L, false, onBreak(), quickBlockPaused = false))
    }

    @Test
    fun `with no session it comes down to the manual pause`() {
        assertTrue(QuickSession.enforcing(0L, false, idle(), quickBlockPaused = false))
        assertFalse(QuickSession.enforcing(0L, false, idle(), quickBlockPaused = true))
    }

    // ---- what Save writes (invariant 140) ----------------------------------------------------

    /** A newly installed app is blocked by itself while the editor is open. Save used to hand over
     *  the editor's whole list, and the app that was not on it was unblocked by nobody. */
    @Test
    fun `an app blocked while the editor was open stays blocked`() {
        val shown = setOf("a", "b")
        val left = setOf("a", "b", "c") // he ticked c
        assertEquals(setOf("a", "b", "new", "c"), ListEdit(shown, left).on(setOf("a", "b", "new")))
    }

    /** One tap before the list of apps had finished loading froze a half-empty list, and Save then
     *  unblocked everything that had not been on it yet. */
    @Test
    fun `a tap before the list has loaded changes only that one app`() {
        assertEquals(setOf("a", "b", "c", "d"), ListEdit(emptySet(), setOf("d")).on(setOf("a", "b", "c")))
        // The words were worse: saved before they had loaded, the list was empty and all of them went.
        assertEquals(setOf("a", "b", "c"), ListEdit(emptySet(), emptySet()).on(setOf("a", "b", "c")))
    }

    @Test
    fun `what he unticked goes, and nothing else does`() {
        assertEquals(setOf("a", "new"), ListEdit(setOf("a", "b"), setOf("a")).on(setOf("a", "b", "new")))
        // Already gone, or already there: nothing to do.
        assertEquals(setOf("a"), ListEdit(setOf("a", "b"), setOf("a")).on(setOf("a")))
        assertEquals(setOf("a", "b"), ListEdit.add("b").on(setOf("a", "b")))
        assertEquals(setOf("a"), ListEdit.remove("b").on(setOf("a", "b")))
    }

    /** The editor keeps following the stored list after the first tap: each time that changes, his
     *  own changes are put on top of the new one, and Save then writes exactly those. */
    @Test
    fun `the editor keeps his changes on top of a list that is still arriving`() {
        var shown = setOf("preblocked")
        var staged = shown + "tapped" // before the installed apps were in
        val loaded = setOf("preblocked", "a", "b")
        staged = ListEdit(shown, staged).on(loaded)
        shown = loaded
        assertEquals(setOf("preblocked", "a", "b", "tapped"), staged)
        staged = staged - "a"
        assertEquals(setOf("preblocked", "b", "tapped"), ListEdit(shown, staged).on(loaded))
    }

    /** Strict and the locks decide after the change is made to the stored list, as they always did. */
    @Test
    fun `during Strict an untick is still refused`() {
        val now = setOf("a", "b")
        val (blocked, _) = StrictEdits.allowedSelections(
            currentBlocked = now, currentAllowed = emptySet(),
            targetBlocked = ListEdit(now, setOf("a", "c")).on(now), targetAllowed = emptySet(),
            strict = true, allowlistMode = false,
        )
        assertEquals(setOf("a", "b", "c"), blocked)
    }

    /** The boxes that find an app were locked with the unticking, so during Strict the one thing he
     *  was still allowed to do in these lists, blocking another app, meant scrolling for it. */
    @Test
    fun `an app can be searched for during Strict`() {
        for (screen in listOf("BlockEditorScreen", "TemplateEditorScreen")) {
            val text = listOf(
                File("src/main/java/com/appblocker/ui/$screen.kt"),
                File("app/src/main/java/com/appblocker/ui/$screen.kt"),
            ).first { it.isFile }.readText()
            val box = text.substringAfter("value = query", "").substringBefore("modifier =")
            assertTrue("$screen has no search box to check", box.isNotEmpty())
            assertTrue("$screen locks its search box during Strict", "enabled = true" in box)
        }
    }

    // ---- schedules ---------------------------------------------------------------------------------

    /** Every kind but the Usage limit, which is outside Strict by the owner's choice (invariant 97). */
    @Test fun anExistingScheduleHoldsDuringStrict() {
        for (type in ScheduleType.entries) {
            assertTrue("$type outside a session", StrictEdits.mayWeaken(type, strict = false))
            assertEquals("$type in one", type == ScheduleType.USAGE_LIMIT, StrictEdits.mayWeaken(type, strict = true))
        }
    }

    /**
     * The rule is on the writes. Buttons only know what the screen last drew: a delete question that is
     * already open went through in the middle of a session.
     */
    @Test fun everyScheduleWriteAsksStrictItself() {
        val s = File("src/main/java/com/appblocker/ui/ScheduleViewModel.kt").readText()
        fun body(name: String) = s.substringAfter("    fun $name(").substringBefore("\n    fun ").substringBefore("/**")
        assertTrue("schedule.id == 0L || mayWeaken(schedule)" in body("save"))
        assertTrue("enabled || mayWeaken(schedule)" in body("setEnabled"))
        assertTrue("if (mayWeaken(schedule)) dao.delete(schedule)" in body("delete"))
        assertEquals("a write that asks nobody", 3, Regex("dao\\.(upsert|delete)\\(schedule").findAll(s.replace("placeDao.", "")).count())
        for (screen in listOf("BlockingSchedules", "ScheduleEditorScreen")) {
            val ui = File("src/main/java/com/appblocker/ui/$screen.kt").readText()
            assertTrue("$screen shows the same rule", "StrictEdits.mayWeaken(" in ui)
        }
    }
}
