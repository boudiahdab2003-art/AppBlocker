package com.appblocker

import com.appblocker.data.AiSuggestions
import com.appblocker.data.AppCategory
import com.appblocker.data.CoachActions
import com.appblocker.data.SmartSuggestions
import com.appblocker.data.SmartSuggestions.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Invariant 113 — smart suggestions. His picks: Smart mix, no undo, top of the Blocking tab. */
class SmartSuggestionsTest {

    private val all: (String) -> Boolean = { true }

    @Test
    fun `the most used apps come first, at most three`() {
        val today = mapOf("yt" to 130, "chrome" to 40, "tiktok" to 90, "maps" to 20, "notes" to 16)
        val s = SmartSuggestions.suggest(today, emptyMap(), hour = 14, eligible = all)
        assertEquals(listOf("yt", "tiktok", "chrome"), s.map { it.pkg })
        assertTrue(s.all { it.action == Action.LOCK_HOUR })
    }

    @Test
    fun `late at night it offers the lock until morning`() {
        val s = SmartSuggestions.suggest(mapOf("tiktok" to 30), emptyMap(), hour = 23, eligible = all)
        assertEquals(Action.LOCK_TONIGHT, s.single().action)
        assertEquals(Action.LOCK_TONIGHT, SmartSuggestions.suggest(mapOf("tiktok" to 30), emptyMap(), 2, all).single().action)
        assertEquals(Action.LOCK_HOUR, SmartSuggestions.suggest(mapOf("tiktok" to 30), emptyMap(), 21, all).single().action)
    }

    @Test
    fun `a heavy week earns a daily limit of half the average`() {
        val s = SmartSuggestions.suggest(mapOf("chrome" to 5), mapOf("chrome" to 7 * 100), hour = 10, eligible = all)
        assertEquals(Action.DAILY_LIMIT, s.single().action)
        assertEquals(45, s.single().limitMinutes) // 100/2 = 50, down to a quarter hour
        assertEquals(15, SmartSuggestions.limitFor(45))
        assertEquals(60, SmartSuggestions.limitFor(400))
    }

    @Test
    fun `an app already limited is offered a lock instead`() {
        val s = SmartSuggestions.suggest(
            mapOf("chrome" to 50), mapOf("chrome" to 7 * 100), hour = 10, eligible = all, limits = mapOf("chrome" to 60),
        )
        assertEquals(Action.LOCK_HOUR, s.single().action)
    }

    /** Bug found 26 Nov: an app already blocked for the day by its limit still got a button. */
    @Test
    fun `an app that has used up its limit today is not suggested`() {
        val s = SmartSuggestions.suggest(
            mapOf("chrome" to 70, "yt" to 20), emptyMap(), hour = 10, eligible = all, limits = mapOf("chrome" to 60),
        )
        assertEquals(listOf("yt"), s.map { it.pkg })
    }

    @Test
    fun `light use and ineligible apps are never suggested`() {
        assertTrue(SmartSuggestions.suggest(mapOf("notes" to 10), mapOf("notes" to 70), 10, all).isEmpty())
        val s = SmartSuggestions.suggest(
            mapOf("launcher" to 300, "yt" to 60), emptyMap(), 10, eligible = { it != "launcher" },
        )
        assertEquals(listOf("yt"), s.map { it.pkg })
    }

    @Test
    fun `tonight's lock runs to six in the morning`() {
        assertEquals(7 * 60 * 60_000L, SmartSuggestions.msUntilMorning(23, 0))
        assertEquals(4 * 60 * 60_000L + 30 * 60_000L, SmartSuggestions.msUntilMorning(1, 30))
        assertEquals(24 * 60 * 60_000L, SmartSuggestions.msUntilMorning(6, 0))
    }

    /** Bugs found 26 Nov in the first version of the card. */
    @Test
    fun `the card reads this week, spares messages, and saves a tap even if the tab closes`() {
        val card = cardCode()
        assertTrue("\"this week\" must be the past seven days", "UsageTracker.pastWeekAppMinutes(" in card)
        // lastWeekAppMinutes is the week BEFORE this one — used only for the trend (v2).
        assertFalse("val week = UsageTracker.lastWeekAppMinutes" in card)
        assertTrue("val weekBefore = UsageTracker.lastWeekAppMinutes(context)" in card)
        assertTrue("the messaging app must never be suggested", "LowBatteryLock.smsPackage(context)" in card)
        assertFalse("a tap must not ride the screen's scope", "rememberCoroutineScope" in card)
        assertTrue("applyScope.launch" in card)
    }

    private fun cardCode(): String =
        listOf(File("src/main/java/com/appblocker/ui/SuggestionsCard.kt"), File("app/src/main/java/com/appblocker/ui/SuggestionsCard.kt"))
            .first { it.isFile }.readLines()
            .filterNot { val t = it.trim(); t.startsWith("*") || t.startsWith("//") || t.startsWith("/**") }
            .joinToString(" ")

    /** No undo (his pick): the card only ever adds locks and lowers limits. */
    @Test
    fun `the card has no way to undo`() {
        val card = listOf(File("src/main/java/com/appblocker/ui/SuggestionsCard.kt"), File("app/src/main/java/com/appblocker/ui/SuggestionsCard.kt"))
            .first { it.isFile }.readLines()
            .filterNot { val t = it.trim(); t.startsWith("*") || t.startsWith("//") || t.startsWith("/**") }
            .joinToString("\n")
        for (bad in listOf("delete(", "unlock", "Undo", "suggest_undo", "AlertDialog", "isBlocked = false", "enabled = false")) {
            assertFalse("the suggestions card must not contain '$bad'", bad in card)
        }
        // The taps go through the coach's own strengthen-only actions (invariants 114/115), where a
        // lock only lengthens and a limit only ever goes down.
        assertTrue("CoachActions.apply(" in card)
        assertEquals(30, com.appblocker.data.QuickActions.lowerLimit(45, 30))
        assertEquals(30, com.appblocker.data.QuickActions.lowerLimit(30, 45))
        assertEquals(45, com.appblocker.data.QuickActions.lowerLimit(null, 45))
    }

    // ---- v2 (invariant 115): "very very dumb" --------------------------------------------------------

    @Test
    fun `only distracting apps are ever suggested, never a messenger`() {
        assertTrue(SmartSuggestions.distracting("com.google.android.youtube", AppCategory.ENTERTAINMENT, false))
        assertTrue(SmartSuggestions.distracting("com.zhiliaoapp.musically", AppCategory.SOCIAL, false))
        assertTrue(SmartSuggestions.distracting("com.some.game", AppCategory.GAMES, false))
        assertTrue("a browser counts", SmartSuggestions.distracting("com.android.chrome", AppCategory.PRODUCTIVITY, true))
        // Filed under Social media by the category map, but needed.
        assertFalse(SmartSuggestions.distracting("com.whatsapp", AppCategory.SOCIAL, false))
        assertFalse(SmartSuggestions.distracting("org.telegram.messenger", AppCategory.SOCIAL, false))
        assertFalse(SmartSuggestions.distracting("com.google.android.apps.maps", AppCategory.TRAVEL, false))
        assertFalse(SmartSuggestions.distracting("com.bank.app", AppCategory.OTHER, false))
        assertFalse(SmartSuggestions.distracting("com.school.app", AppCategory.EDUCATION, false))
    }

    @Test
    fun `not always one hour`() {
        assertEquals(60, SmartSuggestions.lockMinutesFor(20))
        assertEquals(120, SmartSuggestions.lockMinutesFor(75))
        assertEquals(180, SmartSuggestions.lockMinutesFor(200))
        val s = SmartSuggestions.suggest(mapOf("yt" to 200, "tt" to 70), emptyMap(), hour = 14, eligible = all)
        assertEquals(listOf(180, 120), s.map { it.lockMinutes })
    }

    @Test
    fun `browsers are only offered at night`() {
        val today = mapOf("chrome" to 90, "yt" to 30)
        assertEquals(listOf("yt"), SmartSuggestions.suggest(today, emptyMap(), 14, all, browsers = setOf("chrome")).map { it.pkg })
        assertEquals(listOf("chrome", "yt"), SmartSuggestions.suggest(today, emptyMap(), 23, all, browsers = setOf("chrome")).map { it.pkg })
    }

    @Test
    fun `the coach's picks are checked before they are shown`() {
        val apps = listOf(
            CoachActions.App("com.google.android.youtube", "YouTube"),
            CoachActions.App("com.whatsapp", "WhatsApp"),
        )
        val raw = """{"suggestions":[
            {"emoji":"🌙","title":"Close YouTube for tonight","reason":"2h 40m today, most after 22:00","action":{"type":"lock_until_morning","app":"YouTube"}},
            {"emoji":"🔒","title":"Pause WhatsApp","reason":"x","action":{"type":"lock_app","app":"WhatsApp","minutes":60}},
            {"emoji":"🛡","title":"Strict until midnight","reason":"Two relapses after 23:00 this month","action":{"type":"strict","minutes":90}},
            {"emoji":"🔓","title":"Unlock everything","reason":"x","action":{"type":"unlock_all"}}
        ]}"""
        val picks = AiSuggestions.parse(raw, apps) { it == "com.google.android.youtube" }
        assertEquals(listOf(CoachActions.Type.LOCK_TONIGHT, CoachActions.Type.STRICT), picks.map { it.action.type })
        assertEquals("Close YouTube for tonight", picks[0].title)
        assertTrue(AiSuggestions.parse("not json", apps) { true }.isEmpty())
    }

    /** Measured 26 Nov 2026: the model offered "15 min/day" for an app averaging 0 minutes. */
    @Test
    fun `a limit needs a real average to cut, and must cut it`() {
        fun cand(avg: Int) = AiSuggestions.Candidate("p", "X", 10, avg, null, 1, false)
        val limit30 = CoachActions.Action(CoachActions.Type.DAILY_LIMIT, "p", "X", 30)
        assertFalse(AiSuggestions.worthIt(limit30, cand(0)))
        assertFalse(AiSuggestions.worthIt(limit30, cand(29)))
        assertFalse("a limit above the average cuts nothing", AiSuggestions.worthIt(limit30, cand(30)))
        assertTrue(AiSuggestions.worthIt(limit30, cand(90)))
        assertTrue(AiSuggestions.worthIt(CoachActions.Action(CoachActions.Type.STRICT, minutes = 60), null))
    }

    /** Measured 26 Nov 2026: at 14:10 the model offered to lock Chrome until 06:00. */
    @Test
    fun `no browser lock and no lock until morning in the middle of the day`() {
        val chrome = CoachActions.Action(CoachActions.Type.LOCK_APP, "chrome", "Chrome", 120)
        val tonight = CoachActions.Action(CoachActions.Type.LOCK_TONIGHT, "yt", "YouTube")
        val tiktok = CoachActions.Action(CoachActions.Type.LOCK_APP, "tt", "TikTok", 180)
        val browsers = setOf("chrome")
        assertFalse(AiSuggestions.suitableNow(chrome, 14, browsers))
        assertFalse(AiSuggestions.suitableNow(tonight, 14, browsers))
        assertTrue(AiSuggestions.suitableNow(tiktok, 14, browsers))
        assertTrue(AiSuggestions.suitableNow(chrome, 21, browsers))
        assertTrue(AiSuggestions.suitableNow(tonight, 23, browsers))
        assertTrue(AiSuggestions.suitableNow(tonight, 1, browsers))
    }

    // ---- v3 (invariant 117): "i didnt get any suggestions i havnt even seen them" -----------------------

    private fun fallback(
        hour: Int = 14,
        quickPaused: Boolean = false,
        quickConfigured: Boolean = true,
        hasBlockedApps: Boolean = true,
        strictRunning: Boolean = false,
        browsers: List<String> = listOf("chrome"),
    ) = SmartSuggestions.fallback(hour, quickPaused, quickConfigured, hasBlockedApps, strictRunning, browsers)

    /** His phone on 29 Nov: Quick Block paused with 17 apps on it, no Strict, mid-morning. */
    @Test
    fun `with every app already handled, a paused Quick Block comes first`() {
        val f = fallback(hour = 10, quickPaused = true)
        assertEquals(listOf(SmartSuggestions.Move.RESUME_QUICK_BLOCK, SmartSuggestions.Move.STRICT), f.map { it.move })
        assertEquals(SmartSuggestions.STRICT_DAY_MINUTES, f[1].minutes)
    }

    @Test
    fun `nothing set up means nothing to turn back on, and Strict needs apps to lock`() {
        assertEquals(listOf(SmartSuggestions.Move.STRICT), fallback(quickPaused = true, quickConfigured = false).map { it.move })
        assertTrue(fallback(hasBlockedApps = false).isEmpty())
    }

    @Test
    fun `no second Strict while one runs`() {
        assertTrue(fallback(strictRunning = true).isEmpty())
        assertEquals(listOf(SmartSuggestions.Move.RESUME_QUICK_BLOCK), fallback(quickPaused = true, strictRunning = true).map { it.move })
    }

    @Test
    fun `the browser waits for the evening, and the evening gets a longer Strict`() {
        assertTrue(fallback(hour = 19).none { it.move == SmartSuggestions.Move.BROWSER_TONIGHT })
        val evening = fallback(hour = 21)
        assertEquals(listOf(SmartSuggestions.Move.STRICT, SmartSuggestions.Move.BROWSER_TONIGHT), evening.map { it.move })
        assertEquals(SmartSuggestions.STRICT_EVENING_MINUTES, evening[0].minutes)
        assertEquals("chrome", evening[1].pkg)
        assertEquals(SmartSuggestions.Move.BROWSER_TONIGHT, fallback(hour = 2, browsers = listOf("b1", "b2")).last().move)
        assertTrue("no browser left to lock", fallback(hour = 23, browsers = emptyList()).none { it.pkg != null })
        assertEquals(3, fallback(hour = 23, quickPaused = true).size)
    }

    @Test
    fun `the coach's picks need the state they act on`() {
        val resume = CoachActions.Action(CoachActions.Type.RESUME_QUICK_BLOCK)
        val strict = CoachActions.Action(CoachActions.Type.STRICT, minutes = 60)
        assertFalse(AiSuggestions.availableNow(resume, AiSuggestions.Moves(quickPausedApps = null)))
        assertTrue(AiSuggestions.availableNow(resume, AiSuggestions.Moves(quickPausedApps = 17)))
        assertFalse(AiSuggestions.availableNow(strict, AiSuggestions.Moves(hasBlockedApps = false)))
        assertTrue(AiSuggestions.availableNow(strict, AiSuggestions.Moves()))
        // Emulator, 29 Nov: the coach offered "8-Hour Strict ... until 21:40". Cached for two hours, it
        // would have stayed on the card through the session it started.
        assertFalse(AiSuggestions.availableNow(strict, AiSuggestions.Moves(strictRunning = true)))
        assertFalse("a failed read offers nothing", AiSuggestions.Moves(hasBlockedApps = false).offerable)
        assertTrue(AiSuggestions.Moves(quickPausedApps = 17, strictRunning = true).offerable)
        assertFalse(AiSuggestions.Moves(strictRunning = true).offerable)
    }

    @Test
    fun `with no candidates the coach is told what is left`() {
        val prompt = AiSuggestions.prompt(
            name = "the user", now = 1_800_000_000_000L, candidates = emptyList(),
            recovery = "", profile = "", setup = "",
            moves = AiSuggestions.Moves(quickPausedApps = 17),
        )
        assertTrue("CANDIDATES: none right now" in prompt)
        assertTrue("the 17 apps on their Quick Block list are not being blocked at all right now" in prompt)
        assertTrue("| {\"type\": \"resume_quick_block\"}}]}" in prompt)
        assertTrue("{\"type\": \"strict\"} blocks every app" in prompt)
        val notPaused = AiSuggestions.prompt("the user", 1_800_000_000_000L, emptyList(), "", "", "")
        assertFalse("never offered while Quick Block is on", "resume_quick_block" in notPaused)
    }

    /** The bug itself: `if (rows.isEmpty()) return` drew no card at all on his phone. */
    @Test
    fun `the card always shows once it has read the phone`() {
        val card = cardCode()
        assertFalse("the card must not vanish when it has nothing", "rows.isEmpty()) return" in card)
        assertFalse("visible.isEmpty()) return" in card)
        // Since invariant 120 the status card above says "protected" or "paused" in words and holds
        // Strict / "Turn it back on"; with nothing else worth a button, this offers the coach.
        assertTrue("R.string.suggest_ask_coach_title" in card && "onTap = onOpenCoach" in card)
        assertTrue("its own rows are topped up with the moves", "(ruleRows + fallbackRows)" in card)
        assertTrue("the coach is asked with no app left", "g.candidates.isNotEmpty() || g.moves.offerable" in card)
        assertTrue("AiSuggestions.refresh(context, g.candidates, g.moves)" in card)
        assertTrue(".filter { AiSuggestions.availableNow(it.action, g.moves) }" in card)
        assertTrue("a failed read is marked, not blank", "getOrElse { Gathered(failed = true) }" in card)
        assertTrue("what it showed goes in the reports", "AiSuggestions.noteShown(context, summary(rows, g))" in card)
        val gate = File(listOf("src", "app/src").map { "$it/main/java/com/appblocker/data/AiSuggestions.kt" }.first { File(it).isFile })
            .readText().substringAfter("suspend fun refresh(").substringBefore("if (!AiCoach.coachAvailable")
        assertFalse("refresh must not refuse an empty candidate list on its own", "if (candidates.isEmpty()) return null" in gate)
    }

    @Test
    fun `the coach is told to target social media and to be specific`() {
        val prompt = AiSuggestions.prompt(
            name = "the user", now = 1_800_000_000_000L,
            candidates = listOf(AiSuggestions.Candidate("p", "TikTok", 95, 70, 40, 31, false)),
            recovery = "", profile = "", setup = "",
        )
        assertTrue("social media" in prompt)
        assertTrue("never three \"lock for 1 hour\"" in prompt)
        assertTrue("TikTok: 95 min today, 70 min/day this week, up 40% on last week, opened 31x today" in prompt)
        assertTrue("only use the apps listed under CANDIDATES" in prompt)
    }
}
