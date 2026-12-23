package com.appblocker

import com.appblocker.data.AppCategory
import com.appblocker.data.PanicLock
import com.appblocker.data.QuickSession
import com.appblocker.data.UsageBucket
import com.appblocker.data.bucket
import com.appblocker.service.BugReportSender
import com.appblocker.service.ProtectionNotifier
import com.appblocker.service.QuickBlockTileService
import com.appblocker.ui.sameDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar

/**
 * **What the app says about itself** (the bug hunt of 23 Dec 2026). None of these stopped a block;
 * each told him something that was not so, on the screens he goes by.
 */
class ShownTruthTest {

    private val min = 60_000L
    private val hour = 60 * min

    // ---- "I'm struggling" --------------------------------------------------------------------

    /** One social app locked for a fortnight used to make the red button say "Locked until 14:35". */
    @Test
    fun `the struggling button only says locked when everything is`() {
        val three = setOf("a", "b", "c")
        assertEquals(PanicLock.Now(0, 0L), PanicLock.now(three, emptyMap()))
        assertEquals(PanicLock.Now(1, 0L), PanicLock.now(three, mapOf("a" to 14 * 24 * hour)))
        assertEquals(
            "until the first of them opens, not the last",
            PanicLock.Now(3, 7 * hour),
            PanicLock.now(three, mapOf("a" to 14 * 24 * hour, "b" to 7 * hour, "c" to 7 * hour + min)),
        )
        assertEquals("another app's lock says nothing about these", PanicLock.Now(0, 0L), PanicLock.now(three, mapOf("z" to hour)))
        assertEquals("a list that could not be read is not \"all locked\"", PanicLock.Now(0, 0L), PanicLock.now(emptySet(), mapOf("a" to hour)))
    }

    // ---- the Quick Settings tile ---------------------------------------------------------------

    @Test
    fun `the tile goes by the watcher's rule, a running session included`() {
        val idle = QuickSession.State(active = false, blockingNow = false, remainingMillis = 0L, label = "")
        val working = QuickSession.State(active = true, blockingNow = true, remainingMillis = hour, label = "Time left")
        val resting = working.copy(blockingNow = false, label = "Break")
        fun lit(session: QuickSession.State, paused: Boolean, strict: Boolean = false, configured: Boolean = true) =
            QuickBlockTileService.active(strict, configured, session, paused)

        assertTrue(lit(idle, paused = false))
        assertFalse(lit(idle, paused = true))
        assertTrue("a Timer blocks through the pause", lit(working, paused = true))
        assertFalse("a break is a break", lit(resting, paused = false))
        assertTrue("Strict beats every pause", lit(resting, paused = true, strict = true))
        assertFalse("nothing chosen, nothing on", lit(idle, paused = false, configured = false))
    }

    // ---- Insights ------------------------------------------------------------------------------

    /** Compared by name until the names changed; then YouTube and Reddit counted as "neutral". */
    @Test
    fun `social media and video are distracting, work is productive`() {
        for (c in listOf(AppCategory.SOCIAL, AppCategory.ENTERTAINMENT, AppCategory.GAMES)) {
            assertEquals(c.name, UsageBucket.DISTRACTING, c.bucket)
        }
        for (c in listOf(AppCategory.PRODUCTIVITY, AppCategory.EDUCATION, AppCategory.HEALTH_FITNESS)) {
            assertEquals(c.name, UsageBucket.PRODUCTIVE, c.bucket)
        }
        assertEquals(UsageBucket.NEUTRAL, AppCategory.OTHER.bucket)
        val card = ui("InsightsCards.kt")
        assertTrue("it.category.bucket" in card)
        assertFalse("a category is not its label", "when (c.label)" in card)
    }

    @Test
    fun `insights looks again when he comes back to it`() {
        val screen = ui("InsightsScreen.kt")
        assertTrue("LaunchedEffect(tick) { if (tick > 0) vm.refresh() }" in screen)
        assertFalse("LaunchedEffect(Unit) { vm.refresh() }" in screen)
    }

    // ---- when something ends ---------------------------------------------------------------------

    @Test
    fun `a day is a calendar day, not twenty-four hours`() {
        val evening = at(2026, Calendar.DECEMBER, 23, 23, 30)
        assertTrue(sameDay(evening, evening + 20 * min))
        assertFalse(sameDay(evening, evening + 40 * min))
        assertFalse("the same date a year on", sameDay(evening, at(2027, Calendar.DECEMBER, 23, 23, 30)))
    }

    /** A session until Friday said "Strict until 22:15", and "add an hour" named an hour from now. */
    @Test
    fun `an end time is written in one place and read back from the session`() {
        for (file in listOf("StatusHero.kt", "PanicButton.kt")) {
            val text = ui(file)
            assertTrue(file, "soonText(context" in text)
            assertFalse("$file formats a clock by itself", "HOUR_OF_DAY), cal" in text || "DateFormat." in text)
        }
        assertTrue("StrictSessions.remainingMs(context.applicationContext)" in ui("StatusHero.kt"))
    }

    // ---- pages opened from outside ---------------------------------------------------------------

    /** A flag that stayed up opened the page for the first tap only, and again after each PIN entry. */
    @Test
    fun `a tap from outside is used once`() {
        val root = ui("AppRoot.kt")
        assertEquals("each of the three pages puts its request down", 3, Regex("; onRequestTaken\\(\\)").findAll(root).count())
        assertFalse("the coach's request must live and die with its page", "coachOpen" in root)
        val main = source("MainActivity.kt")
        for (extra in listOf("EXTRA_OPEN_PERMISSIONS", "EXTRA_OPEN_REPAIR", "EXTRA_OPEN_COACH", "EXTRA_FIX_SWITCH")) {
            assertTrue("$extra stays on the intent", "intent.removeExtra($extra)" in main)
        }
    }

    @Test
    fun `the network page keeps looking while it is open`() {
        val page = ui("NetworkFilterScreen.kt")
        assertTrue("repeatOnLifecycle(Lifecycle.State.RESUMED)" in page)
        assertFalse("val state = stateOverride ?: NetworkFilter.read(context).state" in page)
    }

    // ---- notifications ---------------------------------------------------------------------------

    /** Two of them were both number 1004, so "installed" replaced "was off for 9 h" or the reverse. */
    @Test
    fun `no two notifications share a number`() {
        val found = tree().flatMap { f ->
            Regex("""const val (NOTIF\w*ID\w*|NOTIFICATION_ID\w*) = (\d+)""").findAll(f.readText())
                .map { "${f.name}:${it.groupValues[1]}" to it.groupValues[2].toInt() }.toList()
        }
        assertTrue("found only $found", found.size >= 8)
        assertEquals("$found", found.size, found.map { it.second }.toSet().size)
    }

    /** The test button's own notification was taken down by the health check that says all is well. */
    @Test
    fun `the test notification is not the one a healthy check clears`() {
        val notifier = source("service/ProtectionNotifier.kt")
        val test = notifier.substringAfter("fun notifyTest(").substringBefore("\n    }")
        assertTrue("manager.notify(NOTIF_ID_TEST" in test)
        val cancel = notifier.substringAfter("fun cancel(context: Context)").substringBefore("\n    }")
        assertFalse("NOTIF_ID_TEST" in cancel)
    }

    @Test
    fun `a clock set back does not silence the alert`() {
        val now = 1_800_000_000_000L
        assertTrue(ProtectionNotifier.recentlyNotified(now - 5 * min, now))
        assertTrue(ProtectionNotifier.recentlyNotified(now, now))
        assertFalse(ProtectionNotifier.recentlyNotified(now - 5 * hour, now))
        assertFalse("last shown \"tomorrow\"", ProtectionNotifier.recentlyNotified(now + 26 * hour, now))
        assertFalse("never shown", ProtectionNotifier.recentlyNotified(0L, now))
    }

    // ---- the weekly report -----------------------------------------------------------------------

    @Test
    fun `new year does not split a week in two`() {
        assertEquals("2026-W53", BugReportSender.weekOf(at(2026, Calendar.DECEMBER, 31)))
        assertEquals("2026-W53", BugReportSender.weekOf(at(2027, Calendar.JANUARY, 1)))
        assertEquals("2027-W01", BugReportSender.weekOf(at(2027, Calendar.JANUARY, 4)))
        assertEquals("2025-W01", BugReportSender.weekOf(at(2024, Calendar.DECEMBER, 30)))
        assertEquals("2026-W52", BugReportSender.weekOf(at(2026, Calendar.DECEMBER, 23)))
    }

    // ---- privacy ---------------------------------------------------------------------------------

    /** The counter page promised the coach was told nothing, for a month after he chose otherwise. */
    @Test
    fun `the counter page says what the coach is told`() {
        assertTrue("the coach is told the streak", "recoveryPromptText(" in source("data/AiCoach.kt"))
        val en = EnglishStrings.get(R.string.counter_privacy)
        assertTrue(en, "AI Coach is told" in en)
        assertTrue(en, "journal stays on this phone" in en)
        val ar = EnglishStrings.read(EnglishStrings.resourceFile("values-ar")).first.getValue("counter_privacy")
        assertTrue(ar, "المدرّب الذكي" in ar && "إلا" in ar)
        // The sentence is on the page on the day of a reset too, when the record must not be (CleanCounterTest).
        assertFalse(en, "longest" in en || "record" in en)
        assertFalse(ar, "أطول" in ar)
        val help = ui("InstructionsScreen.kt")
        assertFalse("told nothing about" in help)
        assertTrue("never your journal" in help)
    }

    /** This page said nothing is sent anywhere, and then that no app is ever named. A report names none from
     *  his lists; the coach is told some, and hears about words only how many there are. */
    @Test
    fun `the page about the blocker says who is told what`() {
        val page = ui("DiagnosticsScreen.kt")
        assertFalse("Nothing on this page is sent anywhere" in page)
        assertFalse("sites and apps are never sent" in page)
        assertTrue("never the words, websites or apps on your lists" in page)
        assertTrue("The AI Coach is told which apps are on this phone" in page)
        assertFalse("adult words leave a site's name behind too", "never a history" in page)

        val coach = source("data/AiCoach.kt")
        assertTrue("the coach is told apps by name", "rules.take(8).joinToString { it.appLabel }" in coach)
        val words = Regex("""blockedKeywordDao\(\)""").findAll(coach).toList()
        assertTrue(words.isNotEmpty())
        for (w in words) assertTrue("only how many", coach.startsWith(".getAll().first().size", w.range.last + 1))
    }

    /**
     * **Everything that can leave the phone, and the pages that say so.** The first-start page said the
     * coach gets "your screen-time numbers and your settings", the account page "on this phone only", and
     * no text said that the names of all his apps go out once to be sorted. A new way out fails here
     * first: write it into the policy and the two languages, then add it to the list.
     */
    @Test
    fun `every way out of the phone is told`() {
        val connects = tree().filter { "openConnection(" in it.readText() }.map { it.name }.toSet()
        assertEquals("one of these talks to GitHub, one to the relay, one carries reports",
            setOf("Updater.kt", "AiCoach.kt", "BugReportSender.kt"), connects)
        val askers = tree().filter { "callGemini(" in it.readText() }.map { it.name }.toSet()
        assertEquals(setOf("AiCoach.kt", "AiSuggestions.kt", "AiCategorizer.kt"), askers)

        val policy = listOf(File("../docs/privacy-policy.md"), File("docs/privacy-policy.md")).first { it.isFile }.readText()
        assertTrue("the app sorter", "once for each app on your phone, by name" in policy)
        for (told in listOf("your **name**", "**goals**", "**mood check-ins**", "**counter**", "**blocking setup**", "**chat messages**")) {
            assertTrue(told, told in policy)
        }
        val en = EnglishStrings.read(EnglishStrings.resourceFile("values")).first
        val ar = EnglishStrings.read(EnglishStrings.resourceFile("values-ar")).first
        for (told in listOf("name", "apps on your phone", "block", "screen time", "goals", "moods", "counter")) {
            assertTrue(told, told in en.getValue("disclosure_coach_body"))
        }
        for (told in listOf("باسمك", "التطبيقات التي على هاتفك", "وتحظر", "وقت شاشتك", "أهدافك", "حالتك", "عدّادك")) {
            assertTrue(told, told in ar.getValue("disclosure_coach_body"))
        }
        assertTrue("AI Coach is told" in en.getValue("account_no_account_body"))
        assertTrue("المدرّب" in ar.getValue("account_no_account_body"))
        assertFalse("the coach is told the name", "stays on this phone" in en.getValue("onboarding_name_body"))
    }

    /** Words are looked for in every app from the start, and three texts said "in browsers only". */
    @Test
    fun `the first page says that text is read outside browsers`() {
        assertTrue("from the start", "getBoolean(KEY_KEYWORDS_EVERYWHERE, true)" in source("data/SettingsStore.kt"))
        val policy = listOf(File("../docs/privacy-policy.md"), File("docs/privacy-policy.md")).first { it.isFile }.readText()
        assertTrue("in browsers **and in other apps**" in policy)
        for ((dir, only) in listOf("values" to listOf("browsers only", "only looks at which app"), "values-ar" to listOf("المتصفحات فقط", "خارج المتصفحات"))) {
            val strings = EnglishStrings.read(EnglishStrings.resourceFile(dir)).first
            for (key in listOf("accessibility_description", "disclosure_browser_title", "disclosure_browser_body")) {
                for (o in only) assertFalse("$dir/$key", o in strings.getValue(key))
            }
        }
        assertTrue("in other apps too" in EnglishStrings.read(EnglishStrings.resourceFile("values")).first.getValue("disclosure_browser_body"))
    }

    /** Things the help page said that stopped being so. */
    @Test
    fun `the help page describes this version`() {
        val help = ui("InstructionsScreen.kt")
        for (old in listOf("blocking pauses until you reactivate", "never back into the blocked app", "Goals live at the top", "turns it on automatically",
            "Turning the pack off means", "A blocked website is gentler",
            "extras, like blocking YouTube Shorts", "so you keep your browser",
            "words are read from the page in any browser")) {
            assertFalse(old, old in help)
        }
        // A website he typed in is a word to the filter and locks the browser; a blocked app's own website is
        // the gentle one. The page once said it of every website.
        assertTrue("A website you added yourself counts as a word" in help)
        val filter = source("service/WebContentFilter.kt").substringAfter("fun checkUrl(").substringBefore("\n    }\n")
        assertFalse("his own words", "site = true" in filter.substringAfter("in userKeywords)").substringBefore("in siteKeywords)"))
        assertTrue("a blocked app's website", "site = true" in filter.substringAfter("in siteKeywords)"))
        assertTrue("only a site hit spares the browser",
            source("service/BlockerAccessibilityService.kt").split("if (!hit.site) addKeywordLockout(pkg, hit.word)").size == 3)
    }

    // ---- both languages ----------------------------------------------------------------------------

    /** What the watcher itself writes on a block screen never passes a screen the translation test reads. */
    @Test
    fun `the block screen and the tile speak the app's language`() {
        val watcher = source("service/BlockerAccessibilityService.kt")
        for (english in listOf("is blocked\"", "\"This is blocked", "\"your schedule\"", "schedule\"")) {
            assertFalse(english, watcher.lines().any { english in it && !it.trim().startsWith("//") && !it.trim().startsWith("*") && "/**" !in it })
        }
        val filter = source("service/WebContentFilter.kt")
        assertFalse("a hit's words come from the string table", Regex("""Hit\(\s*"[A-Z]""").containsMatchIn(filter))
        assertFalse("-> \"On\"" in source("service/QuickBlockTileService.kt"))
        assertEquals("your “Focus” schedule", EnglishStrings.get(R.string.block_schedule_named, "Focus"))
        val manifest = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }.readText()
        assertFalse("a label written into the manifest cannot be translated", Regex("""android:label="[^@]""").containsMatchIn(manifest))
    }

    // ---- the watcher's bookkeeping -----------------------------------------------------------------

    /** Tidying up after an ended session wrote an empty row over whatever was there — a new one too. */
    @Test
    fun `an ended session is cleared by its own deadline`() {
        for (f in tree()) {
            assertFalse("${f.name} empties the row whatever is in it", Regex("""\.set\(FocusState\(id = 0\)\)""").containsMatchIn(f.readText()))
        }
        assertTrue("clearEnded(" in ui("FocusViewModel.kt"))
        assertTrue("clearEnded(" in source("service/BlockerAccessibilityService.kt"))
        val sql = source("data/FocusDao.kt").substringBefore("suspend fun clearEnded(").substringAfterLast("@Query")
        assertTrue("AND endTimeMillis = :wallEnd" in sql && "AND realtimeEndMillis = :realtimeEnd" in sql)
    }

    /** One guard around both meant a phone that throws for the first never asked for the second. */
    @Test
    fun `each location source is asked for on its own`() {
        val body = source("service/BlockerAccessibilityService.kt")
            .substringAfter("private fun ensureLocationUpdates()").substringBefore("\n    }\n")
        val guards = Regex("""runCatching \{""").findAll(body).map { it.range.first }.toList() + body.length
        val blocks = guards.zipWithNext { a, b -> body.substring(a, b) }.filter { "requestLocationUpdates(" in it }
        assertEquals(2, blocks.size)
        for (b in blocks) assertFalse(b, "LocationManager.NETWORK_PROVIDER, 30" in b && "LocationManager.GPS_PROVIDER, 30" in b)
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 12, minute: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(y, m, d, h, minute) }.timeInMillis

    private fun ui(name: String) = source("ui/$name")

    private fun source(path: String): String =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .first { it.isFile }.readText().replace("\r\n", "\n")

    private fun tree(): List<File> =
        listOf(File("src/main/java/com/appblocker"), File("app/src/main/java/com/appblocker")).first { it.isDirectory }
            .walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
}
