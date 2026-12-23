package com.appblocker

import com.appblocker.data.BugReport
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * **Bug shapes, enforced against the source rather than described in a document.**
 *
 * Every rule here was already written down before it was broken. `docs/BLOCKING_INVARIANTS.md` has
 * said since its first version that the recurring failure is *"the rule had been written down as a
 * fact about one screen and never grepped for"* — and then invariants 32-35 happened anyway, on
 * 29 Aug 2026, in code that was three days old. Two of the four had a correct sibling implementation
 * sitting forty lines away in the same file.
 *
 * So these are not comments. They read the shipped `.kt` files and fail the build when a shape comes
 * back. A prose invariant tells the next reader what to do; this tells them they got it wrong.
 *
 * ⚠️ **When one of these fails, the fix is almost never to widen the test.** It is the same
 * temptation `BugReportTest`'s key tripwire warns about: the check exists precisely because the
 * mistake looks reasonable at the moment you are making it. If a genuinely correct new case does not
 * fit, add it to that check's allow-list *with the reason written down*, the way the existing
 * entries are.
 */
class CodeShapeTest {

    private fun source(path: String): File =
        listOf(File("src/main/java/com/appblocker/$path"), File("app/src/main/java/com/appblocker/$path"))
            .firstOrNull { it.isFile }
            ?: error("cannot find $path from ${File(".").absolutePath}")

    private fun sourceTree(): List<File> =
        listOf(File("src/main/java/com/appblocker"), File("app/src/main/java/com/appblocker"))
            .firstOrNull { it.isDirectory }
            ?.walkTopDown()?.filter { it.isFile && it.extension == "kt" }?.toList()
            ?: error("cannot find the source tree from ${File(".").absolutePath}")

    // ---- invariant 35 ------------------------------------------------------------------------

    /**
     * **A self-rescheduling loop may not re-arm itself from inside its own error handler.**
     *
     * `recheckRunnable` re-posted itself as the last line inside `guarded("recheck")`, so one
     * swallowed throw ended the 30-second mid-use loop for good — taking limit crossings, schedule
     * starts, Pomodoro flips and stale-cover releases with it, silently, until the next foreground
     * change happened to re-arm it. `heartbeatRunnable`, forty lines above in the same file, had
     * always re-posted *outside* its guard. Two answers to one question, in one file.
     *
     * The scan is deliberately crude: find every `postDelayed(this`, walk back up counting braces,
     * and fail if the enclosing block was opened by a `guarded(` or a `runCatching {`.
     */
    @Test
    fun `a runnable never re-posts itself inside a guard`() {
        val offenders = mutableListOf<String>()
        for (file in sourceTree()) {
            val text = file.readText()
            var from = 0
            while (true) {
                val at = text.indexOf("postDelayed(this", from)
                if (at < 0) break
                from = at + 1
                // Walk backwards to the innermost unclosed `{`, then look at what opened it.
                var depth = 0
                var i = at
                while (i > 0) {
                    i--
                    when (text[i]) {
                        '}' -> depth++
                        '{' -> if (depth == 0) break else depth--
                    }
                }
                // What opened that brace? `guarded(` / `runCatching` with no brace between it and
                // the `{`, so a multi-line `guarded(\n ctx, "x"\n) {` is caught too, and an
                // unrelated earlier guard in the same function is not.
                val opener = text.substring(maxOf(0, i - 200), i)
                if (Regex("""(guarded\s*\(|runCatching)[^{}]*$""").containsMatchIn(opener)) {
                    offenders += "${file.name}: ${text.take(at).count { it == '\n' } + 1}"
                }
            }
        }
        assertEquals(
            "A runnable re-posts itself inside a guarded/runCatching block. One swallowed throw " +
                "then ends the loop permanently — see invariant 35, and heartbeatRunnable for the " +
                "shape that is correct: capture the decision inside the guard, re-post outside it.",
            emptyList<String>(), offenders,
        )
    }

    // ---- invariant 32 ------------------------------------------------------------------------

    /**
     * **The two update-pause flags may only be moved through the one atomic door.**
     *
     * They are a pair: `updatePausePending` is the intent, `updatePaused` is the decision. Written
     * separately they can survive half-applied, and — the part that actually bit — the Reactivate
     * tap cleared the decision while leaving the intent, which every later service connect re-read.
     * Blocking switched itself back off on the next boot, update or space switch, with the
     * accessibility switch still reading ON.
     *
     * `SettingsStore.writeUpdatePause` is the only correct way to move them. This fails if a new
     * call site reaches for either single-flag setter again, which is exactly how the bug would
     * come back: writing one of them looks obviously right in isolation.
     */
    @Test
    fun `the update-pause flags are only written through writeUpdatePause`() {
        val allowed = setOf("SettingsStore.kt", "UpdatePause.kt")
        val offenders = sourceTree()
            .filter { it.name !in allowed }
            .filter { f ->
                val t = f.readText()
                t.contains("setUpdatePaused(") || t.contains("setUpdatePausePending(")
            }
            .map { it.name }
        assertEquals(
            "Something writes one update-pause flag on its own. They are a pair — use " +
                "SettingsStore.writeUpdatePause, or UpdatePause.reactivate for the Reactivate tap. " +
                "See invariant 32: an instruction must not outlive the decision it asked for.",
            emptyList<String>(), offenders,
        )
    }

    /**
     * **Invariant 92: blocking does not pause after an update.** His choice on 25 Oct 2026, after an
     * evening of unblocked Instagram that the pause most likely caused. The flags survive only so a
     * pause an older build left can be lifted; nothing may raise one again.
     */
    @Test
    fun `nothing arms the update pause`() {
        val offenders = sourceTree()
            .filter { f ->
                val t = f.readText()
                t.contains("setUpdatePausePending(context, true)") ||
                    Regex("""PauseState\(\s*paused\s*=\s*true""").containsMatchIn(t) ||
                    Regex("""PauseState\(\s*true\s*,""").containsMatchIn(t)
            }
            .map { it.name }
        assertEquals(
            "Something arms the after-update pause again. He asked for it to be gone (invariant 92); " +
                "bring it back only on his word.",
            emptyList<String>(), offenders,
        )
    }

    // ---- invariants 94 and 96 ----------------------------------------------------------------

    /**
     * **Spotify must be left out before the loose browser test can claim them.** That
     * test counts every app that opens an https link, and an app that opens its own (Spotify) can
     * be in it; `shouldScanPkg` returned true for it before `WordSkip` was ever asked.
     */
    @Test
    fun `a named word-check exception is decided before the loose browser test`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val gate = text.substringAfter("private fun shouldScanPkg(", "").substringBefore("\n    }")
        val exception = gate.indexOf("WordSkip.ALWAYS")
        val browser = gate.indexOf("if (pkg in browserPackages) return true")
        assertTrue("shouldScanPkg is gone or reshaped; this check is reading nothing", browser > 0)
        assertTrue(
            "shouldScanPkg must leave WordSkip.ALWAYS out before `pkg in browserPackages` returns " +
                "true, or an app that opens its own links is read for words despite the exception.",
            exception in 0 until browser,
        )
    }

    // ---- invariant 91 ------------------------------------------------------------------------

    /**
     * **The after-update pause is never again answered by a notification alone.**
     *
     * `ProtectionState.PAUSED -> ProtectionNotifier.notifyPaused(context, force)` was the whole of
     * it: no episode, no line, no report. On 24 Oct 2026 he used Instagram unblocked from after work
     * until 2 am, and the only trace was two days of silence. The watchdog's PAUSED branch must time
     * the pause and be able to file it while it lasts.
     */
    @Test
    fun `the watchdog times the pause and reports it while it lasts`() {
        val text = source("service/ProtectionWatchdog.kt").readText()
        val branch = text.substringAfter("ProtectionState.PAUSED -> {", missingDelimiterValue = "")
            .substringBefore("\n            }")
        assertTrue(
            "The PAUSED branch of checkAndNotify must file the pause while it lasts " +
                "(maybeReportOngoing with OngoingReport.Kind.PAUSED), not only notify. Invariant 91.",
            "OngoingReport.Kind.PAUSED" in branch,
        )
        assertTrue(
            "checkAndNotify must open a PauseLog episode whenever the state is PAUSED. Invariant 91.",
            Regex("""state == ProtectionState.PAUSED\)\s*\{\s*PauseLog.begin""").containsMatchIn(text),
        )
    }

    // ---- invariants 9 and 26 -----------------------------------------------------------------

    /**
     * **The liveness stamps may not be measured with a clock the phone can move.**
     *
     * `ServiceHealth`'s write-throttle subtracted two `System.currentTimeMillis()` readings. After
     * the wall clock moved backwards — which phones do at start-up, before they have checked the
     * time — that subtraction is negative forever, `health_last_event_at` stopped advancing, and
     * `protectionState` then measured against a stamp from the future and answered OK. The one
     * detector written for "it says it's on and blocks nothing" went blind, in the file whose whole
     * job is to notice that.
     *
     * Storing a wall-clock instant is fine and necessary — a report has to say *when*. **Subtracting
     * two of them is the mistake**, and that is what this looks for.
     */
    @Test
    fun `ServiceHealth never does wall-clock arithmetic`() {
        val text = source("data/ServiceHealth.kt").readText()
        val code = text.lines().filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
        val bad = code.filter { Regex("""System\.currentTimeMillis\(\)\s*-|-\s*System\.currentTimeMillis\(\)""").containsMatchIn(it) }
        assertEquals(
            "ServiceHealth subtracts wall-clock readings. A backward clock change then freezes the " +
                "stamp the whole watchdog reads — use SystemClock.elapsedRealtime for any interval " +
                "(invariant 9). Storing an instant is fine; measuring with one is not.",
            emptyList<String>(), bad,
        )
    }

    // ---- invariant 34 ------------------------------------------------------------------------

    /**
     * **The browser sets that gate a protection are never read raw.**
     *
     * `realBrowserPackages` was allowed to be empty on the stated grounds that an empty set "costs
     * only the blunt block, never filtering". That was true when written, and stopped being true
     * when the danger zone (v1.139) and the DNS-filter browser shutdown (v1.142) started gating on
     * it. One swallowed PackageManager failure at connect then switched off two whole protections
     * for the life of the service.
     *
     * Reads go through `isRealBrowserPkg`, which re-detects an empty set rather than believing it.
     */
    @Test
    fun `nothing tests realBrowserPackages membership directly`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val direct = Regex("""\bin\s+realBrowserPackages""").findAll(text)
            .map { text.take(it.range.first).count { c -> c == '\n' } + 1 }
            .filterNot { line ->
                // The accessor's own membership test is the one legitimate use.
                val body = text.lines().subList(maxOf(0, line - 12), line).joinToString("\n")
                body.contains("private fun isRealBrowserPkg")
            }
            .toList()
        assertTrue(
            "A block decision reads realBrowserPackages directly, at line(s) $direct. An empty set " +
                "is an unanswered question, not a 'no' — go through isRealBrowserPkg. Invariant 34.",
            direct.isEmpty(),
        )
    }

    // ---- invariant 36 ------------------------------------------------------------------------

    /**
     * **Every background job the watcher owns is cancelled when the screen goes off.**
     *
     * A job outlives the moment it was started for. `shortsScanJob` was the one thing `onScreenOff`
     * never stopped, so locking the phone mid-Shorts let a scan finish *after* the whole cleanup had
     * run and raise a cover with nothing left to take it down — a cover stranded over whatever was
     * on screen at the next unlock (v1.98). The Shorts *exit* added on 30 Aug 2026 is the same shape
     * with a sharper edge: left running, it would keep pressing BACK into a phone that had just been
     * locked.
     *
     * `onDestroy` needs no equivalent check — every one of these is launched on `scope`, and it
     * calls `scope.cancel()`. Screen-off is the case that has to name them one by one, because the
     * service keeps running and there is nothing structural to catch an omission.
     *
     * ⚠️ Adding a job and *not* listing it here is exactly the mistake this catches, so a new job
     * belongs in `onScreenOff`, not in this test's exceptions. There are none.
     */
    @Test
    fun `every background job is cancelled when the screen goes off`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val jobs = Regex("""@Volatile\s+private\s+var\s+(\w+):\s*Job\?""")
            .findAll(text).map { it.groupValues[1] }.toList()
        assertTrue(
            "Expected to find the watcher's Job fields; the declaration shape must have changed, " +
                "which means this check is no longer looking at anything.",
            jobs.size >= 3,
        )
        val screenOff = text.substringAfter("private fun onScreenOff()").substringBefore("\n    }")
        val unstopped = jobs.filterNot { screenOff.contains("$it?.cancel()") }
        assertTrue(
            "onScreenOff does not cancel $unstopped. A job that outlives screen-off finishes after " +
                "the cleanup it was meant to be part of — raising a cover nothing will take down, " +
                "or pressing BACK into a locked phone. Cancel it there; do not add it here.",
            unstopped.isEmpty(),
        )
        assertTrue(
            "onDestroy must cancel the scope: it is what makes enumerating jobs there unnecessary.",
            text.substringAfter("override fun onDestroy()").contains("scope.cancel()"),
        )
    }

    // ---- the dedupe key's own inputs ---------------------------------------------------------

    /**
     * **Every context key a `dedupeKey` reads must survive `sanitizeContext`.**
     *
     * `dedupeKey` builds an outage's identity out of `context["outageAt"]`, and the sanitiser that
     * runs one step earlier dropped that key because it was never added to `ALLOWED_CONTEXT_KEYS`.
     * So every outage on every phone keyed as `outage:`, and `enqueue` discarded the second one as
     * a duplicate of the first — the app could report one stoppage for the life of the install,
     * while `OutageLog` exists precisely to measure how *often* blocking stops. Nothing failed: the
     * report was built correctly, then quietly lost the field that made it distinguishable, which
     * is the same shape as the `context`/`recentBlocks` loss `BugReportQueue` already documents.
     *
     * The key's own comment said the start stamp "is what makes them distinguishable at all". It
     * was right, and unenforced. This is the enforcement, and it covers keys not yet written.
     */
    @Test
    fun `a dedupe key never reads a field the sanitiser strips`() {
        val text = source("data/BugReport.kt").readText()
        val key = text.substringAfter("fun dedupeKey()").substringBefore("\n    }")
        val read = Regex("""context\["(\w+)"\]""").findAll(key).map { it.groupValues[1] }.toList()
        assertTrue(
            "Expected dedupeKey to read at least one context field; if it no longer does, this " +
                "check is looking at nothing and should be removed rather than left passing.",
            read.isNotEmpty(),
        )
        val allowed = BugReport.ALLOWED_CONTEXT_KEYS + BugReport.PROFILE_CONTEXT_KEYS
        val stripped = read.filterNot { it in allowed }
        assertTrue(
            "dedupeKey reads $stripped, which sanitizeContext removes before the key is built. " +
                "Every report of that kind will share one key and the queue will drop all but the " +
                "first as duplicates. Add the key to ALLOWED_CONTEXT_KEYS with its reason — do " +
                "not stop keying on it.",
            stripped.isEmpty(),
        )
    }
    /**
     * **Every field the report builder writes must survive `sanitizeContext`.**
     *
     * The check above guards only the keys `dedupeKey` reads. The general rule was available when
     * it was written and was not taken: a `field("x")` in `BugReportSender` whose name is on no
     * allow-list is built correctly and then thrown away one step later — silently, with the
     * report still arriving and still looking complete.
     *
     * It happened again immediately. `installId`, `space`, `scheduleCount`, `graceRecovers` and
     * `revivesHelped` — the two fields that separate the Second Space install from the main one,
     * and the two instruments the recovery investigation was waiting on — shipped in v1.152 and
     * v1.153 and reached no report at all. Reports #63-#80 carry `revives: 92/0` and nothing to
     * read it against. A release's worth of measurement produced no measurement, and the loss was
     * only visible by counting rows in a table that looked full.
     *
     * A wrong key here is not a crash and not a visibly broken report; it is a number nobody
     * collected, found weeks later. This covers the keys not yet written.
     */
    @Test
    fun `every reported field survives the sanitiser`() {
        val text = source("service/BugReportSender.kt").readText()
        val written = text.split("field(\"").drop(1).map { it.substringBefore(Char(34)) }
        assertTrue(
            "Expected BugReportSender to write its fields through field(\"name\"). If that helper " +
                "has been renamed, this check is reading nothing and must be rewritten rather " +
                "than left passing.",
            written.size > 20,
        )
        val allowed = BugReport.ALLOWED_CONTEXT_KEYS + BugReport.PROFILE_CONTEXT_KEYS
        val stripped = written.filterNot { it in allowed }.distinct()
        assertTrue(
            "BugReportSender writes $stripped, which sanitizeContext strips before the report is " +
                "sent. Nothing fails: the report still arrives and still looks complete, so the " +
                "number is simply never collected. Add each key to ALLOWED_CONTEXT_KEYS with the " +
                "reason it is safe to send — do not stop writing the field.",
            stripped.isEmpty(),
        )
    }

    // ---- invariant 36 ------------------------------------------------------------------------

    /**
     * **`flush` may not run twice at once.**
     *
     * Found on 1 Sep 2026 in the first reports ever delivered through the new relay. Thirteen
     * arrived and four were exact duplicates — and not a random four: the *back* of the queue,
     * 1.145 and 1.146, while 1.141-1.144 at the front came through once each. That is the
     * signature of a second flush reading `pending()` partway through the first, because
     * `markSent` only removes a report *after* its POST returns.
     *
     * It is not cosmetic. `MAX_PER_DAY` is 12, and every duplicate spends one — so on the one day
     * a six-day backlog went out, a third of his daily budget was burnt re-sending reports we
     * already had, and real ones stayed queued behind them.
     *
     * `MainActivity` calls `flush` on resume, so two resumes inside one slow drain is an ordinary
     * Tuesday, not a race you have to go looking for. The guard must be claimed *before* the
     * launch and released in a `finally`, or one throw wedges reporting off until the next boot.
     */
    @Test
    fun `flush claims a guard before launching and releases it in a finally`() {
        val text = source("service/BugReportSender.kt").readText()
        val body = text.substringAfter("fun flush(context: Context) {", "")
        assertTrue("BugReportSender no longer has a flush(context) to check", body.isNotEmpty())
        val beforeLaunch = body.substringBefore("scope.launch", "")

        assertTrue(
            "flush must claim a re-entrancy guard with compareAndSet BEFORE scope.launch, or two " +
                "app resumes drain the same queue snapshot and every report still in flight is " +
                "sent twice — spending the daily cap on duplicates.",
            "compareAndSet(false, true)" in beforeLaunch,
        )
        assertTrue(
            "flush's guard must be released in a finally block. Released on the happy path only, " +
                "one swallowed throw leaves it claimed forever and no report is ever sent again.",
            Regex("""finally\s*\{[^}]*\.set\(false\)""").containsMatchIn(body),
        )
    }
    // ---- invariant 37 ------------------------------------------------------------------------

    /**
     * **Opening and closing an outage episode must happen under a lock.**
     *
     * The same 1 Sep 2026 backlog that exposed invariant 36 showed a *second* duplicate, in a
     * different place: the phone's own stoppage log listed `at=Mon 21:02 down=14min
     * noticedAfter=2min` twice, identical in every field. Two closes of one episode.
     *
     * `begin` and `end` are both check-then-act on `KEY_OPEN_STARTED` — read the key, decide,
     * then write. Nothing held a lock between the read and the write, and **seven** independent
     * things call `ProtectionWatchdog.checkAndNotify`: the boot receiver, the notification
     * listener, the alarm receiver, the WorkManager job, the quick-block tile, the UI on resume
     * and the service itself. Two of them landing together is ordinary, not exotic.
     *
     * The cost is not one ugly line. `end` also bumps `KEY_TOTAL_COUNT` and `KEY_TOTAL_MS`, so a
     * double close inflates the two figures the whole outage investigation is being judged on —
     * it reports more stoppages and more lost time than actually happened. A log that overstates
     * the problem is as useless as one that hides it.
     */
    @Test
    fun `an outage episode is opened and closed under a lock`() {
        // SwitchOffLog is the same check-then-act on its own open key, reached from the same
        // checkAndNotify by the same seven callers (invariant 70), so it answers to the same rule.
        for (file in listOf("OutageLog", "SwitchOffLog")) {
            val text = source("data/$file.kt").readText()
            for (name in listOf("begin", "end")) {
                val start = text.indexOf("    fun $name(")
                assertTrue("$file no longer has a $name( to check", start >= 0)
                val tail = text.substring(start)
                val body = tail.substringBefore(System.lineSeparator() + "    fun ", tail)
                val guard = Regex("""synchronized\s*\(""").containsMatchIn(body) ||
                    Regex("""lock\.with""").containsMatchIn(body)
                assertTrue(
                    "$file.$name touches KEY_OPEN_STARTED without holding a lock. It is a " +
                        "check-then-act, and seven separate callers reach it, so two can open or " +
                        "close the same episode at once — which duplicates the line in his log AND " +
                        "double-counts the totals.",
                    guard,
                )
            }
        }
    }
    // ---- invariant 38 ------------------------------------------------------------------------

    /**
     * **A backlog is sent newest first, and `flush` must go through `sendOrder` to do it.**
     *
     * `MAX_PER_DAY` is 12. On 2 Sep 2026 exactly twelve reports went out and eleven stayed queued,
     * oldest first — so what arrived described the previous week while the stoppage he had just
     * watched happen sat behind them. He asked whether it had arrived. It had not.
     *
     * The ordering itself is pinned by `BugReportQueueOrderTest`; this stops `flush` quietly going
     * back to iterating `pending()` directly, which is the shape that produced the wrong order and
     * reads perfectly naturally.
     */
    @Test
    fun `flush drains the queue through sendOrder`() {
        val text = source("service/BugReportSender.kt").readText()
        val start = text.indexOf("    fun flush(context: Context) {")
        assertTrue("BugReportSender no longer has a flush(context) to check", start >= 0)
        val tail = text.substring(start)
        val body = tail.substringBefore(System.lineSeparator() + "    fun ", tail)
        assertTrue(
            "flush must iterate BugReportQueue.sendOrder(...), not pending() directly, or a " +
                "backlog spends the whole daily cap on the oldest reports and the ones describing " +
                "what the phone is doing now wait days.",
            "sendOrder(" in body,
        )
    }
    // ---- invariant 39 ------------------------------------------------------------------------

    /**
     * **Everything the rules flow carries needs a fallback for the window before it emits.**
     *
     * `RuleSnapshot` closed that hole for app rules in v1.143 and the reasoning was written down
     * carefully. It was never applied to the other three things arriving on the same `combine`
     * flow — the Strict session, the blocked words, the schedules — so all three stayed empty
     * for the same window, beside a file explaining exactly why empty is not an answer.
     *
     * The Strict session is the one that bit. `strictRemaining()` read five zeroed fields, so
     * `SessionClock` returned 0 and Strict Mode was simply not enforced on every bind. On the
     * owner's phone that is his main protection — his block log is mostly `why=strict` — and
     * the 2 Sep 2026 reports show 67 revives in two days, each one reopening it.
     *
     * This is the third time the shape has recurred (invariant 11, RuleSnapshot, here). Grep for
     * it rather than trusting the next reader to remember the file.
     */
    @Test
    fun `strictRemaining consults the Strict snapshot`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val start = text.indexOf("    private fun strictRemaining()")
        assertTrue("the service no longer has a strictRemaining() to check", start >= 0)
        val tail = text.substring(start)
        val body = tail.substringBefore(System.lineSeparator() + "    private fun ", tail)
        assertTrue(
            "strictRemaining must go through StrictSnapshot.sessionFor. Reading the five focus " +
                "fields directly means Strict is unenforced from every bind until Room's first " +
                "emission, and the report only ever counted that window, never closed it.",
            "StrictSnapshot.sessionFor(" in body,
        )
    }
    // ---- invariant 40 ------------------------------------------------------------------------

    /**
     * **Nothing decides anything from the raw `userKeywords` or `schedules` fields.**
     *
     * The companion to invariant 39. Rules, the Strict session, the blocked words and the
     * schedules all arrive on one `combine` flow, so all four are empty until it first emits —
     * and empty is not an answer, it is "we have not been told". `activeKeywords()` and
     * `activeSchedules()` fall back to the last known value for that window; reading the fields
     * directly walks straight back into the hole.
     *
     * The allow-list is the places that legitimately touch the raw field: its declaration, the
     * flow assigning it, the snapshot write, and the accessor itself.
     */
    @Test
    fun `the block decision reads keywords and schedules through the accessors`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()

        // The two places a decision is actually made from these fields. Named exactly, because a
        // word-frequency scan over this file is hopeless: "schedules" appears in a dozen comments
        // and a debug log, and a check that cries wolf gets widened until it means nothing.
        assertTrue(
            "the BlockInputs built in blockReason must pass schedules = activeSchedules(). " +
                "Passing the raw field leaves every schedule unenforced from each bind until " +
                "Room's first emission.",
            "schedules = activeSchedules()," in text,
        )
        assertTrue(
            "the word scanners must take their list from activeKeywords(). Reading userKeywords " +
                "directly leaves keyword and site blocking off for that same window.",
            "else activeKeywords()" in text,
        )
        assertEquals(
            "both word scanners must go through activeKeywords(), not just one of them.",
            2,
            Regex("""else activeKeywords\(\)""").findAll(text).count(),
        )
        assertTrue(
            "activeKeywords()/activeSchedules() must actually consult the snapshots, or they are " +
                "just the raw fields under a longer name.",
            "keywordSnapshot.toList()" in text && "schedules.ifEmpty { scheduleSnapshot }" in text,
        )
    }
    // ---- invariant 41 ------------------------------------------------------------------------

    /**
     * **Every caller of the watchdog says who it is.**
     *
     * `calledBy` is what lets a closed episode record whether blocking came back on its own or
     * only once the app was opened — the question the whole recovery effort rests on. It has a
     * default, so a new call site that forgets compiles perfectly and silently files its
     * recoveries as `unknown`, quietly diluting the one measurement that matters.
     */
    @Test
    fun `every watchdog call says who is asking`() {
        val offenders = sourceTree()
            .filter { it.name != "ProtectionWatchdog.kt" }
            .flatMap { f -> f.readText().lines().map { f.name to it } }
            .filter { (_, line) -> "checkAndNotify(" in line && "calledBy" !in line }
            .map { (name, line) -> "$name: ${line.trim()}" }
        assertEquals(
            "these call the watchdog without saying who is asking, so any recovery they observe " +
                "is filed as \"unknown\":" +
                offenders.joinToString(System.lineSeparator(), System.lineSeparator()),
            emptyList<String>(),
            offenders,
        )
    }
    /**
     * **Every profile key the report acts on must be one the phone actually produces.**
     *
     * `DeviceProfile` writes the rows with `put("keepAlive", ...)`; `BugReport` decides from
     * `context["keepAlive"]` whether the phone is healthy, what to mark with a cross and what fix
     * to print. The name is spelled by hand at both ends and nothing joins them, so a rename on
     * the producing side does not break a build, does not throw, and does not empty the report --
     * the row simply stops matching, every phone reads healthy, and the report that exists to
     * catch a wrong guess about a phone becomes a report that can never catch one.
     *
     * A silent, permanent blindness is the worst failure this file guards against, and it is the
     * one that leaves the least evidence.
     */
    @Test
    fun `the report only acts on profile keys the device profile writes`() {
        val produced = source("data/DeviceProfile.kt").readText()
            .split("put(").drop(1)
            .map { it.trimStart().removePrefix("\n").trim().substringBefore(",").trim() }
            .filter { it.startsWith("\"") }
            .map { it.trim('"') }
            .toSet()
        assertTrue(
            "no put(\"key\", ...) rows found in DeviceProfile; this check is reading nothing",
            produced.size >= 5,
        )
        val report = source("data/BugReport.kt").readText()
        // The keys the report makes a DECISION from, not every string it happens to contain.
        val consumed = (
            Regex("""context\["(\w+)"\]""").findAll(report).map { it.groupValues[1] } +
                Regex("""key == "(\w+)"""").findAll(report).map { it.groupValues[1] } +
                Regex(""""(\w+)" in todo""").findAll(report).map { it.groupValues[1] }
            ).toSet()
        val profileish = consumed.filter { it in PROFILE_ONLY }
        assertTrue("expected the report to read some profile rows", profileish.isNotEmpty())
        val orphans = profileish.filterNot { it in produced }
        assertEquals(
            "these profile keys are read by BugReport and written by nothing in DeviceProfile, " +
                "so the row silently stops matching and every phone reports healthy: $orphans",
            emptyList<String>(),
            orphans,
        )
    }

    /** The profile rows the report reasons about, named here so the check above cannot drift. */
    private val PROFILE_ONLY = setOf(
        "uninstallGuard", "keepAlive", "browsersClaimUnproven", "uninstallHandler",
        "accessibilityScreen", "brand", "browsersKnown", "browsersClaimedReadable",
    )

    /**
     * **The daily cap may delay a report. It may never refuse one.**
     *
     * `enqueue` used to return false when `remainingToday` was spent, so a report was destroyed at
     * the door instead of being held — while `flush` already enforces the same cap per report on
     * the way out, and its own comment promises "what does not go out stays queued for tomorrow,
     * which is the intended cost". The changelog told the owner the same thing in his own words.
     * Both were false.
     *
     * It cost exactly the measurement the day was spent building: on 4 Sep 2026 two releases and a
     * backlog spent the twelve, and the first report from the build written to answer the open
     * question was refused here and is gone. There is no recovering it — that is what makes this a
     * check rather than a paragraph.
     *
     * A throttle may delay evidence. It may not delete it. The queue's own `MAX_PENDING` is what
     * bounds growth, and it drops the oldest rather than the newest.
     */
    @Test
    fun `the daily cap never refuses a report at the door`() {
        val text = source("data/BugReportQueue.kt").readText()
        val body = text.substringAfter("fun enqueue(", "").substringBefore("\n    }")
        assertTrue("BugReportQueue no longer has an enqueue to check", body.isNotEmpty())
        assertFalse(
            "enqueue consults the daily cap, so a report created once the day's sends are spent " +
                "is thrown away instead of waiting for tomorrow. The cap belongs in flush, which " +
                "already applies it per report on the way out. Delete the check here.",
            "remainingToday" in body || "MAX_PER_DAY" in body,
        )
    }

    /** And the send path must keep applying it, or the cap stops existing altogether. */
    @Test
    fun `the daily cap is still applied when sending`() {
        val text = source("service/BugReportSender.kt").readText()
        val at = text.indexOf("BugReportQueue.sendOrder(")
        assertTrue("flush no longer drains the queue in sendOrder; rewrite this check", at >= 0)
        val loop = text.substring(at, minOf(text.length, at + 600))
        assertTrue(
            "the send loop must stop once remainingToday is spent, or removing the check from " +
                "enqueue leaves no cap at all.",
            "remainingToday" in loop,
        )
    }

    // ---- invariant 44 ------------------------------------------------------------------------

    /**
     * **The watcher must close its own outage the moment Android binds it again.**
     *
     * `OutageLog.end` has one caller, `ProtectionWatchdog.checkAndNotify`, and `checkAndNotify`
     * had six — the boot receiver, the worker, the alarm, the notification listener, the tile and
     * the app's own resume. Not one of them was the watcher. So an episode stayed open until an
     * *outside* observer happened to run, and every one of those but the 25-minute alarm is a
     * WorkManager job, including the five-minute stalled repeat, on a phone reporting
     * `workerSilent: 140` and climbing.
     *
     * `outageMin` was therefore not how long blocking was down. It was how long until something
     * noticed it was back, and the difference went into the total the owner is shown: on
     * 4 Sep 2026 three episodes ran 15, 36 and 55 minutes against detection times of 2, 7 and 10.
     *
     * `onServiceConnected` running IS blocking coming back. Take that line out and the app is
     * back to guessing from the outside, silently, with every number still looking plausible.
     */
    @Test
    fun `the watcher closes its own outage when it is bound again`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val connect = text.substringAfter("override fun onServiceConnected() {", "")
        assertTrue("onServiceConnected is gone; this check is reading nothing", connect.isNotEmpty())
        val body = connect.substringBefore("override fun ")
        assertTrue(
            "onServiceConnected must tell the watchdog blocking is back " +
                "(ProtectionWatchdog.noteWatcherAlive with EndedBy.REBOUND). Without it the " +
                "episode stays open until some WorkManager job happens to look, and every " +
                "duration in the stoppage history is inflated by that wait.",
            "noteWatcherAlive" in body && "EndedBy.REBOUND" in body,
        )
    }

    /**
     * **And every such call says which honest ending it is.**
     *
     * The point of the entry point is to separate durations the app measured itself from ones it
     * inferred after the fact. A call that let the parameter fall to `unknown` would put an
     * accurate duration in the same bucket as the guesses, which is worse than not measuring:
     * the comparison the next release is judged on is exactly between those two buckets.
     */
    @Test
    fun `every watcher-alive call names how the outage ended`() {
        val calls = sourceTree()
            .filter { it.name != "ProtectionWatchdog.kt" }
            .flatMap { f ->
                f.readText().split("noteWatcherAlive(").drop(1)
                    .map { f.name to it.substringBefore(")").trim() }
            }
        assertTrue("nothing calls noteWatcherAlive; this check is reading nothing", calls.isNotEmpty())
        val offenders = calls
            .filterNot { (_, args) -> "EndedBy." in args && "EndedBy.UNKNOWN" !in args }
            .map { (name, args) -> "$name: noteWatcherAlive($args)" }
        assertEquals(
            "these close an outage without saying how it ended, so a duration the app measured " +
                "itself is filed with the ones it only inferred:" +
                offenders.joinToString(System.lineSeparator(), System.lineSeparator()),
            emptyList<String>(),
            offenders,
        )
    }

    // ---- invariant 42 ------------------------------------------------------------------------

    /**
     * **The revive verdict is only taken when an event could actually have arrived.**
     *
     * `revivesHelped` exists to answer whether the app's only self-repair does anything, and the
     * recovery plan is built on that answer. The nudge fires after three minutes of silence, and
     * the commonest cause of three minutes of silence is a phone nobody is holding — so judging
     * on a dark screen scores `futile` for a reason unrelated to the repair, systematically, and
     * would read as "the repair does nothing". Wrong, and wrong in the confident direction.
     *
     * Same rule as `probeScreen`: a state where the answer is not knowable is not evidence. Guard
     * removed, the number keeps being produced and quietly stops meaning anything, which is the
     * one failure a measurement must not have.
     */
    @Test
    fun `the revive verdict waits for a screen that could produce an event`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val call = text.indexOf("ServiceHealth.recordReviveOutcome(")
        assertTrue("the revive outcome is no longer recorded at all", call >= 0)
        val before = text.substring(0, call)
        assertTrue(
            "recordReviveOutcome must sit behind canObserveEvents(), or a sleeping phone is " +
                "counted as evidence that the self-repair failed.",
            before.substringAfterLast("if (").startsWith("canObserveEvents()") ||
                "if (canObserveEvents()) {" in before.takeLast(600),
        )
    }
    // ---- invariant 43 ------------------------------------------------------------------------

    /**
     * **Nothing outside `CoverGate` works out for itself when the dismiss grace ends.**
     *
     * Two places used to. One added to `DISMISS_GRACE_MS`, one subtracted from
     * `DISMISS_GRACE_STUCK_MS`, and each was correct only because of a property of the branch it
     * happened to sit in — one because its branch had set `viaBack = true` two lines earlier,
     * the other because its branch was reachable only from the HOME path. Neither said so.
     *
     * That is a rule copied into three places, which `CoverGate`'s own file header says is how
     * this logic got broken twice before it was extracted. If the grace rule moves, a hand-rolled
     * copy does not move with it: it keeps scheduling for a window that no longer exists, and the
     * app goes quiet again in exactly the gap this was written to close. `graceRemainingMs` is
     * the one answer; ask it.
     */
    @Test
    fun `only CoverGate decides when the dismiss grace ends`() {
        // Allow-listed, with the reason, the way this file's header requires.
        //
        // SilenceLog.isLate is not scheduling anything — it thresholds a decline to decide
        // whether it was the suspicious kind, and its boundary is deliberately the SHORT grace.
        // SilenceLogTest pins that: measured from the long one, the dial would read zero through
        // exactly the bug it exists to show. It has to name the constant.
        val allowed = listOf("fun isLate(")

        val offenders = sourceTree()
            .filter { it.name != "CoverGate.kt" }
            .flatMap { f -> f.readText().lines().withIndex().map { (i, l) -> Triple(f.name, i + 1, l) } }
            .filter { (_, _, line) ->
                val mentions = "DISMISS_GRACE_MS" in line || "DISMISS_GRACE_STUCK_MS" in line
                // A comment explaining why the constant is NOT used here is the opposite of the
                // problem, so it is not one.
                mentions && !line.trimStart().startsWith("//") &&
                    !line.trimStart().startsWith("*") && allowed.none { it in line }
            }
            .map { (name, n, line) -> "$name:$n ${line.trim()}" }

        assertEquals(
            "these work out the end of the dismiss grace themselves instead of asking " +
                "CoverGate.graceRemainingMs, so they silently stop agreeing with it:" +
                offenders.joinToString(System.lineSeparator(), System.lineSeparator()),
            emptyList<String>(),
            offenders,
        )
    }

    // ---- invariant 45 ------------------------------------------------------------------------

    /**
     * **The fallback the watcher enforces from must not be written only by the watcher.**
     *
     * Four snapshots defend the seconds between a bind and Room's first emission, and on
     * 5 Sep 2026 all four were written from one place: the service's own collector. The watcher on
     * the owner's phone dies around thirty times a day, so every rule changed while it was dead —
     * including an app auto-blocked by `NewAppWatcher`, which does not run in the service at all —
     * reached Room and nothing else. The next bind then enforced the previous state through the
     * exact window the snapshot exists to cover.
     *
     * Same family as invariant 11 and the sanitiser check: a value built correctly in one place and
     * silently absent one step later. The registration hangs off `BlockerDatabase.get` because that
     * is the one door every writer already goes through, present and future.
     */
    @Test
    fun `the pre-Room fallbacks are maintained from the database, not from the watcher`() {
        // Comments stripped first. Proving this check could fail was what found that it could
        // not: the registration was commented out and the check stayed green, because the words
        // were still in the file. A check satisfied by a comment describing the thing is the same
        // bug as the one it is guarding against.
        val live = source("data/BlockerDatabase.kt").readText().lines()
            .map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
        assertTrue(
            "BlockerDatabase.get must call Snapshots.start, or the snapshot is a side effect of " +
                "watching and goes stale exactly when the watcher is not there to write it.",
            live.any { "Snapshots.start(" in it },
        )
    }

    /**
     * **One failing snapshot may not take the other three with it.**
     *
     * `refresh` wrote all four fallbacks inside a single `runCatching`, so a throw reading the
     * first — a DAO query, a corrupt row, a disk error — silently skipped the rest and logged one
     * line that did not say which. Those four snapshots are the only enforcement in the window
     * between the watcher binding and Room's first emission, so three of them going stale because
     * the first read failed is the bug this object exists to prevent, arriving by another door.
     *
     * `BugReportSender.appContext` had the identical shape and fixed it with a per-field `field()`
     * helper, writing the lesson in a comment that was never grepped for. This is that grep, kept.
     */
    @Test
    fun `each snapshot is refreshed under its own guard`() {
        val text = source("data/Snapshots.kt").readText()
        val live = text.lines().map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
        val writes = live.count { Regex("SettingsStore\\.set\\w+Snapshot\\(").containsMatchIn(it) }
        val guards = live.count { it.startsWith("step(") }
        assertTrue("Snapshots writes no snapshot at all; this check proves nothing", writes > 0)
        assertEquals(
            "every snapshot write must sit in its own guarded step, or one failure silently " +
                "leaves the others stale: $writes writes, $guards steps",
            writes,
            guards,
        )
        // ⚠️ This assertion started life as a regex for "the whole body in one runCatching" and
        // fired on the CORRECT code: the one legitimate `runCatching` — around
        // `BlockerDatabase.get` — sits right after `val app`, which is exactly what that pattern
        // described. Counting is the honest version of the same question, and it caught its own
        // author because it failed loudly rather than passing for the wrong reason.
        val body = source("data/Snapshots.kt").readText()
            .substringAfter("suspend fun refresh(")
            .substringBefore(Char(10) + "    }")
        assertEquals(
            "refresh may hold exactly one runCatching — the database lookup. Any other means a " +
                "snapshot write is guarded by something other than its own step(), which is how " +
                "one failure came to take the other three with it.",
            1,
            Regex("runCatching").findAll(body).count(),
        )
    }

    /**
     * **Every table a snapshot is derived from has to be a table the observer watches.**
     *
     * A fifth snapshot added without its table in `WATCHED` would be refreshed only while the
     * service happens to be alive, which is the whole bug back again — and it would look correct,
     * because the service still writes it. So the two lists are compared rather than trusted.
     */
    @Test
    fun `every table a snapshot is read from is watched for changes`() {
        val text = source("data/Snapshots.kt").readText()
        val quote = Char(34)
        val watched = text.substringAfter("WATCHED = arrayOf(").substringBefore(")")
            .split(quote).filterIndexed { i, _ -> i % 2 == 1 }.toSet()
        assertTrue("Snapshots.WATCHED could not be read", watched.isNotEmpty())

        val daos = text.split("db.").drop(1)
            .map { it.substringBefore("(") }
            .filter { it.endsWith("Dao") && it.all { c -> c.isLetter() } }
            .toSet()
        assertTrue("Snapshots reads no DAO at all, so this check proves nothing", daos.isNotEmpty())

        val missing = daos.mapNotNull { dao ->
            val file = "data/" + dao.replaceFirstChar { c -> c.uppercaseChar() } + ".kt"
            val table = source(file).readText().substringAfter("FROM ")
                .takeWhile { c -> c.isLetterOrDigit() || c == '_' }
            if (table.isNotEmpty() && table !in watched) "$dao -> $table" else null
        }.sorted()

        assertEquals(
            "these tables feed a snapshot but are not in Snapshots.WATCHED, so a change to them " +
                "would not refresh the fallback and the next restart would enforce stale rules: " +
                missing,
            emptyList<String>(),
            missing,
        )
    }

    /**
     * **The blind counter has to be the blind case, or it is just a second copy of the other one.**
     *
     * `unreadyDecisions` counts entering the window and is ordinary; `unreadyBlind` counts entering
     * it with an empty snapshot and is the only half that means blocking was lost. Recorded
     * unconditionally the pair says the same thing twice, and the report goes back to leading with
     * a fault on a healthy phone — which is the reading it was split up to end.
     */
    @Test
    fun `the blind counter is only recorded when the snapshot is actually empty`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val at = text.indexOf("SilenceLog.UNREADY_BLIND")
        assertTrue("UNREADY_BLIND is never recorded by the watcher", at > 0)
        assertTrue(
            "UNREADY_BLIND must sit behind blockedSnapshot.isEmpty(): recorded on every entry " +
                "into the unready window it is a duplicate of unreadyDecisions, and the one " +
                "number that says protection was actually lost stops meaning anything.",
            "blockedSnapshot.isEmpty()" in text.substring(maxOf(0, at - 300), at),
        )
        // An empty copy that WAS written is an answer ("nothing is blocked"). Counted as blind, it
        // put nine losses that never happened at the top of a new space's every report.
        assertTrue(
            "UNREADY_BLIND must also ask whether the snapshot was ever written",
            "!blockedSnapshotKnown" in text.substring(maxOf(0, at - 300), at),
        )
        val refresh = source("data/Snapshots.kt").readText()
        assertTrue(
            "an empty snapshot has to be written once, or it can never be told from a missing one",
            "|| !blockedSnapshotKnown" in text && "|| !SettingsStore.hasBlockedSnapshot(app)" in refresh,
        )
    }

    /**
     * **Invariant 11 again, one layer up: the flag that says "loaded" is raised after everything it
     * speaks for.** The rules, the Strict session, the words and the schedules arrive together, and
     * every reader picks the live copy or the snapshot by this one flag. It was raised after the first
     * of the four, from another thread than the one deciding, so for a moment after every rebind the
     * other three read as "none".
     */
    @Test
    fun `the watcher says its rules are loaded only once all of them are`() {
        val flow = code(source("service/BlockerAccessibilityService.kt").readText())
            .substringAfter("val firstEmission = !rulesLoaded", "").substringBefore("if (firstEmission)")
        val raised = flow.indexOf("rulesLoaded = true")
        assertTrue("the rule flow no longer raises rulesLoaded; this check is reading nothing", raised > 0)
        val late = listOf(
            "rules = ", "focusRealtimeStart = ", "focusRealtimeEnd = ", "focusWallStart = ",
            "focusWallEnd = ", "focusBootCount = ", "userKeywords = ", "schedules = ",
        ).filter { field -> Regex("(?m)^\\s*" + Regex.escape(field)).find(flow)?.let { it.range.first < raised } != true }
        assertEquals("these are still the old values when rulesLoaded goes up", emptyList<String>(), late)
    }

    // ---- invariant 46 ------------------------------------------------------------------------

    /**
     * **The rebound-wake instrument must count only rebinds that ended a real stoppage.**
     *
     * `reboundWake` is the one measurement that decides whether the fifteen-to-twenty minutes a
     * stoppage now genuinely lasts is fixable at all: warm says something woke our process and the
     * reconnection followed (a lever), cold says the reconnection created us (Android alone).
     * Recorded on every `onServiceConnected` it would be dominated by boots and updates, which are
     * not recoveries, and it would read "cold" for a reason that has nothing to do with the
     * question. Same rule as `recordReviveOutcome` sitting behind `canObserveEvents()`: a state
     * where the answer is not knowable is not evidence.
     */
    @Test
    fun `the rebound wake is only recorded when a rebind ended an outage`() {
        val text = source("service/ProtectionWatchdog.kt").readText()
        assertTrue(
            "recordReboundWake is never called, so reboundWake can only ever read 0/0",
            "ServiceHealth.recordReboundWake(" in text,
        )
        // Bounded by the two ends of the ?.let branch rather than by a character count: the first
        // version of this check measured 400 characters back from the call and went red because a
        // five-line comment had been written above it. A check that a comment can break is a check
        // that will be widened until it means nothing.
        val branch = text.substringAfter("OutageLog.end(").substringBefore("reportOutage(")
        assertTrue(
            "recordReboundWake must sit inside the OutageLog.end(...)?.let branch, behind an " +
                "EndedBy.REBOUND test — outside it, every boot and update counts as a recovery.",
            "recordReboundWake(" in branch && "EndedBy.REBOUND" in branch,
        )
    }

    // ---- invariants 72 and 74 ----------------------------------------------------------------

    /** The source without comment lines — a shape check a comment can satisfy is decoration. */
    private fun code(text: String): String = text.lines()
        .filterNot { line ->
            val t = line.trim()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/**")
        }
        .joinToString("\n")

    /** The text inside the brace at [open] up to its match, nested braces respected. */
    private fun braceBody(text: String, open: Int): String {
        var depth = 0
        for (i in open until text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return text.substring(open + 1, i)
            }
        }
        return text.substring(open + 1)
    }

    /** The argument text of every call to [call] (which ends in `(`), nested parentheses respected. */
    private fun callArgs(text: String, call: String): List<String> {
        val out = mutableListOf<String>()
        var from = 0
        while (true) {
            val at = text.indexOf(call, from)
            if (at < 0) break
            var depth = 1
            var i = at + call.length
            while (i < text.length && depth > 0) {
                when (text[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                i++
            }
            out += text.substring(at + call.length, maxOf(at + call.length, i - 1))
            from = i
        }
        return out
    }

    /**
     * **Invariant 72: every stoppage that opens asks Android who closed the process — as it opens.**
     *
     * 48 stoppages and 60 deaths went by with no line able to say what killed the watcher, while
     * Android had recorded it every time. It is asked at the opening because the record rotates: a
     * call that leaves `killedBy` to its default files `?` for ever, and nothing would look broken.
     */
    @Test
    fun `every stoppage that opens records who closed the process`() {
        val text = code(source("service/ProtectionWatchdog.kt").readText())
        for (call in listOf("OutageLog.begin(", "SwitchOffLog.begin(")) {
            val calls = callArgs(text, call)
            assertTrue("$call is no longer made by the watchdog; this check is reading nothing", calls.isNotEmpty())
            calls.forEach { args ->
                assertTrue(
                    "$call$args) does not pass killedBy, so every such stoppage would record '?' " +
                        "for who closed the process — see invariant 72.",
                    Regex("""killedBy\s*=""").containsMatchIn(args),
                )
            }
        }
        assertTrue(
            "the watchdog no longer reads Android's exit record, so killedBy can only ever be '?'",
            "ProcessExits.read(" in text && "ProcessExits.killedBy(" in text,
        )
    }

    /**
     * **Invariant 74: a rebind that followed AppBlocker's own screen is not filed as Android
     * recovering alone.** On 14 Sep 2026 a six-hour stoppage ended the second he opened the app and
     * was filed `rebound`. Both witnesses — our own repair's claim (invariant 82) and the owner's own
     * open — must be asked, and the screen must leave the stamp the second one reads.
     */
    @Test
    fun `a rebind that followed our own screen is not filed as unassisted`() {
        val text = code(source("service/ProtectionWatchdog.kt").readText())
        val alive = text.substringAfter("fun noteWatcherAlive(", "").substringBefore("\n    }")
        assertTrue("noteWatcherAlive is gone; this check is reading nothing", alive.isNotEmpty())
        assertTrue("noteWatcherAlive must pass a rebind through reboundEnding", "reboundEnding(" in alive)
        val ending = text.substringAfter("private fun reboundEnding(", "").substringBefore("\n    }")
        assertTrue(
            "reboundEnding must ask both witnesses",
            "SelfToggleLog.claimRebind(" in ending && "OwnUi.openedWithin(" in ending,
        )
        // Since invariant 78 the answer is filed by OutageLog.rebindEnding, whose order (the install,
        // then our own screen, then a plain rebind) OutageLogTest pins. What only this file can show is
        // that the install and both witnesses actually reach it.
        val filed = callArgs(ending, "OutageLog.rebindEnding(")
        assertEquals("reboundEnding must file its answer through OutageLog.rebindEnding once", 1, filed.size)
        assertTrue(
            "reboundEnding must hand rebindEnding whether an install landed, and both witnesses",
            "updateLandedDuringOpenEpisode(" in filed.single() && "followedOwnScreen = opened" in filed.single(),
        )
        for (file in listOf("MainActivity.kt")) {
            val resume = code(source(file).readText())
                .substringAfter("override fun onResume()", "").substringBefore("override fun ")
            assertTrue(
                "$file no longer stamps OwnUi.resumedAtRt in onResume, so a rebind it caused " +
                    "reads as Android recovering on its own",
                "OwnUi.resumedAtRt" in resume,
            )
        }
    }

    // ---- invariant 78 ------------------------------------------------------------------------

    /**
     * **Invariant 78: a new version notices its own install before the watcher closes a stoppage.**
     *
     * Report #131's stoppage was closed by v1.165's first `onServiceConnected`, the minute it was
     * installed, and filed as Android recovering alone. What lets the close know it followed an install
     * — the update stamp, and the pending pause that makes it `paused` — is written by
     * `UpdatePause.checkVersionChange`. Run after the close, it is written too late to be read.
     */
    @Test
    fun `a new version notices its own install before the watcher closes a stoppage`() {
        val connect = code(source("service/BlockerAccessibilityService.kt").readText())
            .substringAfter("override fun onServiceConnected() {", "")
            .substringBefore("override fun ")
        assertTrue("onServiceConnected is gone; this check is reading nothing", connect.isNotEmpty())
        val version = connect.indexOf("UpdatePause.checkVersionChange(")
        val close = connect.indexOf("noteWatcherAlive(")
        assertTrue("onServiceConnected no longer checks for a version change", version >= 0)
        assertTrue("onServiceConnected no longer closes its own stoppage", close >= 0)
        assertTrue(
            "UpdatePause.checkVersionChange must run before noteWatcherAlive, or a stoppage our own " +
                "install ended is filed as Android recovering alone, and never as paused",
            version < close,
        )
    }

    /**
     * **And the close says whether blocking really came back.** A fixed `ProtectionState.OK` reports
     * every close by the watcher as `recovered` — including #131's, where the update pause had just
     * switched blocking off ("Blocking stopped and has now come back" above `protection PAUSED`).
     */
    @Test
    fun `the watcher's close reads the update pause rather than assuming a recovery`() {
        val text = code(source("service/ProtectionWatchdog.kt").readText())
        val alive = text.substringAfter("fun noteWatcherAlive(", "").substringBefore("\n    }")
        assertTrue("noteWatcherAlive is gone; this check is reading nothing", alive.isNotEmpty())
        val closes = callArgs(alive, "endOpenOutage(")
        assertEquals("noteWatcherAlive must close the open stoppage exactly once", 1, closes.size)
        assertFalse(
            "noteWatcherAlive passes a fixed ProtectionState.OK, so a close under the update pause " +
                "reads as a recovery",
            "ProtectionState.OK" in closes.single(),
        )
        assertTrue(
            "the close must take its state from watcherBackState, with both update-pause flags",
            "watcherBackState(" in closes.single() && "SettingsStore.updatePauseState(" in closes.single(),
        )
    }

    /** **Invariant 72, extended by report #131: a signalled death keeps its signal.** */
    @Test
    fun `the exit reader keeps the signal of a signalled death`() {
        val read = code(source("data/ProcessExits.kt").readText())
            .substringAfter("fun read(", "").substringBefore("\n    }")
        assertTrue("ProcessExits.read is gone; this check is reading nothing", read.isNotEmpty())
        assertTrue(
            "ProcessExits.read no longer passes the status through signalOf, so `signaled` loses the " +
                "one detail Android gives it",
            "signalOf(" in read && "it.status" in read,
        )
    }

    // ---- invariant 82 ------------------------------------------------------------------------

    /**
     * **Invariant 82: a killed watcher is answered by switching its own entry off and on — silently,
     * from the stalled branch only, and with the alert held while it works.** Proven on his phone on
     * 22 Sep 2026: HyperOS never restarts a killed watcher, and the off-and-on brings it back within a
     * second. Anywhere but the stalled branch it could cut off a watcher that is working.
     */
    @Test
    fun `a killed watcher is answered by the silent repair, from the stalled branch only`() {
        val text = code(source("service/ProtectionWatchdog.kt").readText())
        val stalled = text.substringAfter("ProtectionState.STALLED -> {", "")
            .substringBefore("ProtectionState.PAUSED ->")
        assertTrue("the STALLED branch is gone; this check is reading nothing", stalled.isNotEmpty())
        val repair = stalled.indexOf("SelfToggle.maybeRepair(")
        val alert = stalled.indexOf("ProtectionNotifier.notifyStalled(")
        assertTrue("the stalled branch no longer tries the silent repair", repair >= 0)
        assertTrue("the stalled branch no longer alerts at all", alert >= 0)
        assertTrue("the alert must come after the repair has had its say", alert > repair)
        assertTrue(
            "the alert must wait while a repair is under way, or he is told about a stoppage that is " +
                "already over",
            "if (!repairing) ProtectionNotifier.notifyStalled(" in stalled,
        )
        val calls = sourceTree().sumOf { f -> code(f.readText()).split("SelfToggle.maybeRepair(").size - 1 }
        assertEquals("SelfToggle.maybeRepair is called from more than the stalled branch", 1, calls)
        val act = code(source("service/SelfToggle.kt").readText())
        assertTrue("the repair must stay out of the Play build", "Dist.SELF_TOGGLE" in act)
    }

    /**
     * **The switch can be left off by our hand only until the next check runs.** The attempt and its
     * marker are committed before the off write, the on write sits in a `finally`, and every check
     * finishes an interrupted toggle — and stands aside during a live one — before it reads anything,
     * or our own OFF is filed as his switch-off and alerted about.
     */
    @Test
    fun `the silent repair can never leave the switch off`() {
        val log = code(source("data/SelfToggleLog.kt").readText())
        val mark = log.substringAfter("fun markAttempt(", "").substringBefore("\n    fun ")
        assertTrue("markAttempt is gone; this check is reading nothing", mark.isNotEmpty())
        assertTrue("markAttempt must commit(): the next check may run in another process", ".commit()" in mark)
        val act = code(source("service/SelfToggle.kt").readText())
        val toggle = act.substringAfter("private fun toggle(", "").substringBefore("\n    private fun ")
        assertTrue("toggle is gone; this check is reading nothing", toggle.isNotEmpty())
        assertTrue(
            "the on write must be in a finally",
            "finally {" in toggle && "writeOn(" in toggle.substringAfter("finally {"),
        )
        val repair = act.substringAfter("fun maybeRepair(", "").substringBefore("\n    private fun ")
        val marked = repair.indexOf("SelfToggleLog.markAttempt(")
        val started = repair.indexOf("thread(")
        assertTrue("the attempt must be marked before the toggle starts", marked in 0 until started)
        val check = code(source("service/ProtectionWatchdog.kt").readText())
            .substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        val finish = check.indexOf("SelfToggle.finishInterrupted(")
        assertTrue("checkAndNotify no longer finishes an interrupted toggle", finish >= 0)
        listOf("!OwnSpace.inFront(", "read(context, startGraceMs = startGraceMs)", "SwitchOffLog.begin(").forEach { later ->
            val at = check.indexOf(later)
            assertTrue("$later is gone from checkAndNotify; this check is reading nothing", at >= 0)
            assertTrue("$later runs before an interrupted toggle is finished", at > finish)
        }
    }

    /**
     * **The watcher feeds its own dead-man alarm** — on connect and every heartbeat — and takes it
     * down on an orderly unbind. Without the pushes the alarm fires on a healthy phone; without the
     * cancel every space switch starts a pointless check in the space behind.
     */
    @Test
    fun `the watcher feeds its dead-man alarm and cancels it when unbound on purpose`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        val connect = text.substringAfter("override fun onServiceConnected() {", "").substringBefore("override fun ")
        val heartbeat = text.substringAfter("private val heartbeatRunnable", "").substringBefore("handler.postDelayed(this")
        val destroy = text.substringAfter("override fun onDestroy() {", "").substringBefore("companion object")
        assertTrue("onServiceConnected must arm the dead-man alarm", "WatcherDeadMan.arm(" in connect)
        assertTrue("the heartbeat must push the dead-man alarm", "WatcherDeadMan.arm(" in heartbeat)
        assertTrue("onDestroy must cancel the dead-man alarm", "WatcherDeadMan.cancel(" in destroy)
    }

    /**
     * **The two repairs he asked to be rid of stay gone** (22 Sep 2026): the reinstall ("it annoys me
     * and doesn't work") and the reopen ("it interrupts my call"). Neither ever brought blocking back
     * on his phone. A repair that takes over the screen or installs anything needs his word first.
     */
    @Test
    fun `the reinstall and the reopen stay gone`() {
        val banned = listOf("SelfReinstall", "SelfRestore", "RestoreActivity", "reinstallSelf(")
        val found = sourceTree().flatMap { f ->
            val c = code(f.readText())
            banned.filter { it in c }.map { "${f.name}: $it" }
        }
        assertEquals("a removed repair is back - ask him first", emptyList<String>(), found)
    }

    /**
     * **A late answer to the removed repair reinstall never clears the auto-install marker.** It never
     * set the marker, so clearing it could switch the pause off for an update of his own in flight.
     */
    @Test
    fun `a late repair result never touches the auto-install marker`() {
        val receiver = code(source("service/InstallResultReceiver.kt").readText())
            .substringAfter("private fun onResult(", "").substringBefore("\n    }")
        val routed = receiver.indexOf("LEGACY_PURPOSE_REPAIR")
        val cleared = receiver.indexOf("setAutoInstalled(")
        assertTrue(
            "a repair result must be turned away before the update path clears the marker",
            routed in 0 until cleared,
        )
    }

    /**
     * **A comeback the repair caused is filed as the repair, whoever notices it first.** Our own action
     * read as the fault ending by itself is invariant 78's shape.
     */
    @Test
    fun `a comeback the repair caused is filed as the repair`() {
        val text = code(source("service/ProtectionWatchdog.kt").readText())
        val ending = text.substringAfter("private fun reboundEnding(", "").substringBefore("\n    }")
        assertTrue("reboundEnding must claim the repair", "SelfToggleLog.claimRebind(" in ending)
        val filed = callArgs(ending, "OutageLog.rebindEnding(")
        assertTrue(
            "rebindEnding must be told whether the repair was claimed",
            filed.singleOrNull()?.contains("repaired = repaired") == true,
        )
        val check = text.substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        val leaving = check.substringAfter("if (state != ProtectionState.STALLED) {", "")
            .substringBefore("endOpenOutage(")
        assertTrue(
            "a check that finds blocking back must claim a pending repair before closing",
            "SelfToggleLog.claimRebind(" in leaving && "EndedBy.AFTER_REPAIR" in leaving,
        )
    }

    // ---- invariant 80 ------------------------------------------------------------------------

    /**
     * **Invariant 80: everything the watcher posts to its own thread runs inside the guard.** An
     * exception that escapes a posted runnable kills the process like one escaping a callback does,
     * and on HyperOS a crashed watcher stays down until he switches it off and on. On 18 Sep 2026 an
     * Android 16 emulator showed it happen: `redecideAfterRulesArrived`, posted bare on every rebind,
     * read the screen, the read threw a SecurityException, and the watcher sat under "Crashed
     * services". Five other posted lambdas were bare too; every named runnable already guarded itself.
     */
    @Test
    fun `everything the watcher posts to its thread is guarded`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        val lambdas = Regex("""handler\.post(?:Delayed)?\s*\(?\s*\{""").findAll(text).toList()
        assertTrue("the watcher posts no lambdas; this check is reading nothing", lambdas.size >= 5)
        val bare = lambdas.mapNotNull { m ->
            val body = text.substring(m.range.last + 1).trimStart()
            if (body.startsWith("guarded(") || body.startsWith("runCatching")) null else body.take(70)
        }
        assertEquals(
            "these posted lambdas run outside the watcher's guard, so one throw ends all blocking:" +
                bare.joinToString(System.lineSeparator(), System.lineSeparator()),
            emptyList<String>(), bare,
        )
        val runnables = Regex("""val (\w+) = (?:object : Runnable|Runnable) \{""").findAll(text).toList()
        assertTrue("the watcher has no named runnables; this check is reading nothing", runnables.size >= 5)
        val unguarded = runnables
            .filter { "guarded(" !in text.substring(it.range.last + 1).substringBefore("\n    }") }
            .map { it.groupValues[1] }
        assertEquals("these runnables run outside the watcher's guard", emptyList<String>(), unguarded)
    }

    // ---- invariant 79 ------------------------------------------------------------------------

    /**
     * **Invariant 79: another space in front is not a stoppage.** Android binds accessibility services
     * only for the user on screen, so while the owner is in Second Space this copy's watcher is unbound
     * on purpose. Judged anyway, every visit on 16–18 Sep 2026 became a stoppage, an alert in a shade he
     * could not see and a reopen that could never show — and those failed reopens had stood the repair
     * down for a day when a real stoppage cost him 35 minutes. So the guard comes before anything the
     * check reads, opens, closes, alerts or reopens, and it counts what it silences.
     */
    @Test
    fun `a check judges nothing while another space is in front`() {
        val text = code(source("service/ProtectionWatchdog.kt").readText())
        val body = text.substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        assertTrue("checkAndNotify is gone; this check is reading nothing", body.isNotEmpty())
        val guard = body.indexOf("!OwnSpace.inFront(")
        assertTrue("checkAndNotify no longer stands down when its own space is behind", guard >= 0)
        val branch = body.substring(guard).substringAfter("{").substringBefore("}")
        assertTrue(
            "the away branch must count what it silences and end the check there: $branch",
            "ServiceHealth.recordAwayCheck(" in branch && "return@guarded" in branch,
        )
        listOf(
            "read(context, startGraceMs = startGraceMs)", "endOpenOutage(", "SwitchOffLog.begin(", "OutageLog.begin(",
            "ProtectionNotifier.", "SelfToggle.maybeRepair(", "SelfToggle.maybeSwitchOn(",
        ).forEach { later ->
            val at = body.indexOf(later)
            assertTrue("$later is gone from checkAndNotify; this check is reading nothing", at >= 0)
            assertTrue("$later runs before the space guard, so a Second Space visit is judged", at > guard)
        }
    }

    // ---- invariant 83 ------------------------------------------------------------------------

    /**
     * **Invariant 83: coming back from the other space is not a stoppage either.** Android binds the
     * watcher of a space that has come back only some seconds after it is in front, and a check inside
     * that gap — AppBlocker's own screen resuming as he comes back — files a stoppage, runs the silent
     * repair, and credits Android's own rebind to it: the best fit for #196 (23 Sep 2026), reproduced
     * in its exact shape on the Android 16 emulator on 24 Sep. Every part of the wait lives in code
     * no JVM test can run, so its shape is held here: the watcher records at its unbind whether its
     * space was behind, and forgets it once bound; the check starts the wait only after its space
     * guard and before it reads; the one reading hands the wait to the verdict AND to the deferral;
     * and a return's deferral lights the short fuse, because the WorkManager re-check is what his
     * phone keeps not running.
     */
    @Test
    fun `a return from the other space is waited out, not judged`() {
        val watcher = code(source("service/BlockerAccessibilityService.kt").readText())
        val destroy = watcher.substringAfter("override fun onDestroy() {", "").substringBefore("companion object")
        val connect = watcher.substringAfter("override fun onServiceConnected() {", "").substringBefore("override fun ")
        assertTrue("onDestroy is gone; this check is reading nothing", destroy.isNotEmpty())
        assertTrue("onServiceConnected is gone; this check is reading nothing", connect.isNotEmpty())
        val unbind = callArgs(destroy, "SpaceReturn.noteUnbind(")
        assertEquals("onDestroy must record, once, whether its space was behind", 1, unbind.size)
        assertTrue(
            "the unbind must pass Android's own answer to whether another space is in front: ${unbind.single()}",
            "!OwnSpace.inFront(" in unbind.single(),
        )
        assertTrue("onServiceConnected must end the wait: the watcher is back", "SpaceReturn.noteBound(" in connect)

        val watchdog = code(source("service/ProtectionWatchdog.kt").readText())
        val check = watchdog.substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        val guard = check.indexOf("!OwnSpace.inFront(")
        val start = check.indexOf("SpaceReturn.noteInFront(")
        val read = check.indexOf("read(context, startGraceMs = startGraceMs)")
        assertTrue("checkAndNotify lost its guard or its reading; this check is reading nothing", guard >= 0 && read >= 0)
        assertTrue("checkAndNotify no longer starts a return's wait", start >= 0)
        assertTrue("the wait must start after the space guard, or a check run while he is away starts it", start > guard)
        assertTrue("the wait must start before the reading, or the check that sees the return judges it", start < read)
        val starts = sourceTree().sumOf { f -> code(f.readText()).split("SpaceReturn.noteInFront(").size - 1 }
        assertEquals("a return's wait is started from more than the watchdog's check", 1, starts)

        val reading = watchdog.substringAfter("internal fun read(", "").substringBefore("\n    }")
        assertTrue("read() no longer asks how long ago the space came back", "SpaceReturn.sinceReturnMs(" in reading)
        val verdict = callArgs(reading, "protectionVerdict(")
        val pending = callArgs(reading, "bindPending(")
        assertEquals("read() must ask for one verdict and one pending bind", listOf(1, 1), listOf(verdict.size, pending.size))
        assertTrue("the verdict must be given the return: ${verdict.single()}", "msSinceSpaceReturn = sinceReturn" in verdict.single())
        assertTrue("the deferral must be given the same return: ${pending.single()}", "sinceReturn" in pending.single())

        val deferral = check.substringAfter("if (reading.bindPending", "").substringBefore("return@guarded")
        assertTrue("the deferral branch is gone; this check is reading nothing", deferral.isNotEmpty())
        assertTrue(
            "a return's deferral must light the short fuse: $deferral",
            "if (reading.sinceSpaceReturnMs != null) WatcherDeadMan.armSoon(" in deferral,
        )
    }

    // ---- invariant 84 ------------------------------------------------------------------------

    /**
     * **Invariant 84: a switch found OFF is written back on — silently, from the OFF branch only, with
     * the alert held while it takes effect.** His choice of 28 Sep 2026 ("Turn back on, always"), after
     * a Saturday morning with the switch off and nobody able to say how. The refusals live in
     * `SelfEnableLog.decide` and are pinned in `SelfEnableLogTest`; held here is that the write is
     * handed every one of their inputs, and that it runs after the switch-off period is opened, so the
     * guard reading of the unbind that turned the switch off exists to be read.
     */
    @Test
    fun `a switch found off is written back on, from the OFF branch only`() {
        val watchdog = code(source("service/ProtectionWatchdog.kt").readText())
        val check = watchdog.substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        val off = check.substringAfter("ProtectionState.OFF -> {", "").substringBefore("ProtectionState.STALLED ->")
        assertTrue("the OFF branch is gone; this check is reading nothing", off.isNotEmpty())
        assertTrue("the OFF branch no longer switches the watcher back on", "SelfToggle.maybeSwitchOn(" in off)
        assertTrue(
            "the alert must wait while the switch is being written back on",
            "if (!switching) ProtectionNotifier.notifyDisabled(" in off,
        )
        val opened = check.indexOf("SwitchOffLog.begin(")
        val branch = check.indexOf("ProtectionState.OFF -> {")
        assertTrue("the switch-off period must be opened before the write reads its guard", opened in 0 until branch)
        val calls = sourceTree().sumOf { f -> code(f.readText()).split("SelfToggle.maybeSwitchOn(").size - 1 }
        assertEquals("SelfToggle.maybeSwitchOn is called from more than the OFF branch", 1, calls)

        val act = code(source("service/SelfToggle.kt").readText())
        val fn = act.substringAfter("fun maybeSwitchOn(", "").substringBefore("\n    private fun ")
        assertTrue("maybeSwitchOn is gone; this check is reading nothing", fn.isNotEmpty())
        val decide = callArgs(fn, "SelfEnableLog.decide(")
        assertEquals("maybeSwitchOn must ask decide once", 1, decide.size)
        listOf(
            "everRan = ", "guardArmedNow = OffSwitchGuard.armed(",
            "guardArmedWhenOff = SwitchOffLog.openGuardArmed(", "permitted = permitted(",
        ).forEach { assertTrue("decide must be told $it: ${decide.single()}", it in decide.single()) }
        val marked = fn.indexOf("SelfEnableLog.markAttempt(")
        val written = fn.indexOf("writeOn(")
        assertTrue("the write must be marked before it is made, or its rebind finds nothing to claim", marked in 0 until written)
        assertTrue("the write must stay out of the Play build", "Dist.SELF_TOGGLE" in act)
    }

    /**
     * **A switch turned off brings the next check forward** (invariant 84). `onDestroy` used to cancel
     * the dead-man alarm on every orderly unbind, which left the switch-on waiting for the quarter-hour
     * worker his phone throttles. A space switch — the switch still on — still cancels it.
     */
    @Test
    fun `a switch turned off lights the short fuse, a space switch does not`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        val destroy = text.substringAfter("override fun onDestroy() {", "").substringBefore("companion object")
        val decision = destroy.substringAfter("AccessibilityUtil.isEnabled(", "").substringBefore("ServiceHealth.recordUnbind(")
        assertTrue("onDestroy no longer asks whether the switch is on", decision.isNotEmpty())
        val cancel = decision.indexOf("WatcherDeadMan.cancel(")
        val soon = decision.indexOf("WatcherDeadMan.armSoon(")
        assertTrue("onDestroy must cancel while on and arm soon when off: $decision", cancel in 0 until soon)
        assertTrue("an unreadable switch must count as on, the old behaviour", ".getOrDefault(true)" in decision)
    }

    /**
     * **The wait after our own switch-on is a pending bind, in the verdict AND the deferral**
     * (invariant 84), and it lights the short fuse like a return's does. Without it, a check in the
     * 40–50 s the watcher took after a restart files a stoppage over our own write.
     */
    @Test
    fun `our own switch-on is waited out, not judged`() {
        val watchdog = code(source("service/ProtectionWatchdog.kt").readText())
        val reading = watchdog.substringAfter("internal fun read(", "").substringBefore("\n    }")
        assertTrue("read() no longer asks how long ago we switched it on", "SelfEnableLog.sinceWriteMs(" in reading)
        val verdict = callArgs(reading, "protectionVerdict(")
        val pending = callArgs(reading, "bindPending(")
        assertTrue("the verdict must be given the switch-on: $verdict", verdict.single().contains("msSinceSwitchOn = sinceSwitchOn"))
        assertTrue("the deferral must be given the same switch-on: $pending", pending.single().contains("sinceSwitchOn"))
        val check = watchdog.substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        val deferral = check.substringAfter("if (reading.bindPending", "").substringBefore("return@guarded")
        assertTrue(
            "a switch-on's deferral must light the short fuse: $deferral",
            "if (reading.sinceSwitchOnMs != null) WatcherDeadMan.armSoon(" in deferral,
        )
        val grace = code(source("service/ProtectionState.kt").readText())
            .substringAfter("internal fun bindGraceHolds(", "").substringBefore("\n\n")
        assertTrue("bindGraceHolds must honour the switch-on: $grace", "SWITCH_ON_GRACE_MS" in grace)
    }

    /** **A comeback our switch-on caused is filed as ours, whoever notices it first** (invariant 84). */
    @Test
    fun `a comeback the switch-on caused is filed as the switch-on`() {
        val text = code(source("service/ProtectionWatchdog.kt").readText())
        val alive = text.substringAfter("fun noteWatcherAlive(", "").substringBefore("\n    }")
        assertTrue("noteWatcherAlive must claim the switch-on", "SelfEnableLog.claimRebind(" in alive)
        assertTrue("noteWatcherAlive must file it as ours", "EndedBy.SWITCHED_BACK_ON" in alive)
        val check = text.substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        val closing = check.substringAfter("SwitchOffLog.begin(", "").substringBefore("when (state)")
        assertTrue(
            "a check that finds the watcher back must claim a pending switch-on before closing the period",
            "SelfEnableLog.claimRebind(" in closing && "EndedBy.SWITCHED_BACK_ON" in closing,
        )
        // ⚠️ Judged on its own window: on the repair's 30 s, a rebind after a restart (40–50 s on the
        // emulator, 28 Sep 2026) filed our own write as futile and the period as `rebound`.
        val judged = callArgs(code(source("data/SelfEnableLog.kt").readText()), "SelfToggleLog.judge(")
        assertEquals("SelfEnableLog must judge through the repair's one rule, once", 1, judged.size)
        assertTrue(
            "the switch-on must be judged on its own window: ${judged.single()}",
            "windowMs = JUDGE_WINDOW_MS" in judged.single() && "staleMs = STALE_PENDING_MS" in judged.single(),
        )
    }

    /**
     * **Nothing the app files by itself leaves the phone without a yes** (his choice, 28 Sep 2026,
     * after a stranger's PC emulator sent its profile unasked). Every automatic shape asks
     * `automatic(context)` first; until the yes, the flush sends only what he sent himself; only the
     * note he types asks `enabled()` alone.
     */
    @Test
    fun `an install sends nothing by itself without a yes`() {
        val text = code(source("service/BugReportSender.kt").readText())
        listOf("fun report(", "fun reportDeviceProfile(", "fun reportOutage(", "fun reportWeekly(").forEach { head ->
            val body = text.substringAfter(head, "").substringAfter("{").trimStart()
            assertTrue("$head is gone; this check is reading nothing", body.isNotEmpty())
            assertTrue("$head must ask for a yes first: ${body.take(60)}", body.startsWith("if (!automatic(context)) return"))
        }
        val note = text.substringAfter("fun reportNote(", "").substringAfter("{").trimStart()
        assertTrue("the note he sends himself needs no yes: ${note.take(60)}", note.startsWith("if (!enabled()) return"))
        val flush = text.substringAfter("fun flush(", "").substringBefore("\n    private fun ")
        assertTrue("flush must hold back what he did not send himself", "if (!mayAll && !report.sentByOwner) continue" in flush)
        val automatic = text.substringAfter("fun automatic(", "").substringBefore("\n")
        assertTrue("automatic() must ask ReportConsent: $automatic", "ReportConsent.automaticAllowed(" in automatic)
    }

    /**
     * **A report field read from the watchdog's reading says `?` when the report took none** — never
     * a number. On 23 Sep 2026 three profile reports took no reading and printed `processAgeMin 0`,
     * the one value the key exists to single out: a process that has just started (#191's was eight
     * hours old). Its neighbours always said `?`; it alone fell back to `0L`. The 6 Sep sweep of the
     * reporting layer's sentinels came before the key did.
     */
    @Test
    fun `a report field read from the watchdog says a question mark when there was no reading`() {
        val text = code(source("service/BugReportSender.kt").readText())
        val fields = Regex("""field\("(\w+)"\)\s*\{""").findAll(text)
            .map { m -> m.groupValues[1] to braceBody(text, m.range.last) }
            .filter { (_, body) -> "reading?." in body }
            .toList()
        assertTrue("fewer than 3 fields read the reading; this check is reading nothing", fields.size >= 3)
        val numbered = fields
            .filter { (_, body) -> "\"?\"" !in body || Regex("""\?:\s*-?\d""").containsMatchIn(body) }
            .map { it.first }
        assertEquals("these fields print a number when the report took no reading", emptyList<String>(), numbered)
    }

    // ---- invariant 86 ------------------------------------------------------------------------

    /**
     * **Invariant 86: only the app in front's own events re-read it.** A status-bar tick, the
     * keyboard or a notification used to cost a window lookup and a full page walk of a screen that
     * had not changed — with "check every app" on, a walk after almost every tick (10 Oct 2026, "my
     * battery is draining a lot"). The rule is [com.appblocker.service.ContentEvents]; this pins the
     * wiring, which no JVM test can reach.
     */
    @Test
    fun `content events from elsewhere do not re-read the app in front`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        val handler = text.substringAfter("private fun handleEvent(", "").substringBefore("\n    private fun ")
        assertTrue("handleEvent is gone; this check is reading nothing", handler.isNotEmpty())
        assertTrue(
            "content events must be routed through ContentEvents.route, or every status-bar tick " +
                "re-reads the app in front again",
            "ContentEvents.route(pkg, lastForegroundPkg, ::isTransientSurface)" in handler,
        )
        // The page and address scans are armed from the front app's own branch only. Once each:
        // a second call is a second branch arming them, which is the waste coming back.
        listOf("scheduleUrlScan()", "scheduleWebScan()").forEach {
            assertEquals("$it must be armed only for the app in front's own events", 1, handler.split(it).size - 1)
        }
        val elsewhere = text.substringAfter("private fun contentChangedElsewhere(", "").substringBefore("\n    }")
        assertTrue("contentChangedElsewhere is gone; this check is reading nothing", elsewhere.isNotEmpty())
        listOf("scheduleUrlScan()", "scheduleWebScan()").forEach {
            assertFalse("contentChangedElsewhere must not re-read the app in front ($it)", it in elsewhere)
        }
        // What it must keep: the guard reads the real screen, and the Shorts clean-up must not wait
        // for YouTube's own next event.
        assertTrue("an event from elsewhere must still run the settings guard", "handleSettingsGuard(" in elsewhere)
        assertTrue("an event from elsewhere must still run the Shorts clean-up", "scheduleShortsScan()" in elsewhere)
    }

    // ---- invariant 87 ------------------------------------------------------------------------

    /**
     * **Invariant 87: the skip list reaches the watcher on every path, and only through the scan
     * gate.** A setting refreshed by one of its three paths is invariant 29's shape: seeded at connect,
     * kept fresh by the prefs listener, and re-read by the once-a-minute backstop in case the listener
     * is dropped. And it is consulted in `shouldScanPkg`, the one gate the event scans and the blind
     * scans share, so no second scanning policy grows beside it. The write holds the Strict rule.
     */
    @Test
    fun `the word skip list is read on every path and decided in one place`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        val reads = Regex("""wordSkipApps = SettingsStore\.wordSkipApps\(this\)""").findAll(text).count()
        assertEquals("wordSkipApps must be read at connect, by the prefs listener and by the backstop", 3, reads)
        val backstop = text.substringAfter("private fun refreshCachedSettingsIfStale()", "").substringBefore("\n    }")
        assertTrue("the backstop must re-read wordSkipApps", "SettingsStore.wordSkipApps(this)" in backstop)
        val listener = text.substringAfter("prefsListener = SharedPreferences.OnSharedPreferenceChangeListener", "")
            .substringBefore(".also {")
        assertTrue("the prefs listener must refresh wordSkipApps", "SettingsStore.KEY_WORD_SKIP_APPS" in listener)
        val gate = text.substringAfter("private fun shouldScanPkg(", "").substringBefore("\n    }")
        assertTrue("shouldScanPkg is gone; this check is reading nothing", gate.isNotEmpty())
        assertTrue(
            "shouldScanPkg must ask WordSkip with the real browser answer and the danger hour",
            "WordSkip.skips(pkg, wordSkipApps, isBrowser = pkg in browserPackages, dangerZoneOn = dangerZoneRemaining() > 0L)" in gate,
        )
        assertEquals("the skip list is decided in shouldScanPkg only", 1, text.split("WordSkip.skips(").size - 1)
        val vm = code(source("ui/WebFilterViewModel.kt").readText())
        val write = vm.substringAfter("fun setWordSkipApps(", "").substringBefore("\n    }")
        assertTrue("the skip list's write must apply the Strict rule", "WordSkip.allowed(" in write && "strictRemaining(" in write)
    }

    // ---- invariant 85 ------------------------------------------------------------------------

    /**
     * **Invariant 88: the dead-man alarm is pushed once a minute, by the heartbeat — screen on or
     * off.** 10 Oct 2026, his request, "slow the check": v1.171's screen-on pushes every five seconds
     * (invariant 85) cost twelve AlarmManager calls a minute and he chose the battery. This pins both
     * halves: the pusher stays gone, and the two places that must still push it (connect and the
     * heartbeat) still do — an alarm nobody pushes goes off every two minutes on a healthy phone.
     */
    @Test
    fun `the dead-man alarm is pushed by the heartbeat alone`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        listOf("deadManRunnable", "restartDeadManPush").forEach {
            assertFalse("$it is back: the seconds-apart pushes he turned down for battery (invariant 88)", it in text)
        }
        // ACTION_SCREEN_ON was banned outright here because invariant 85's pusher started on it. One use
        // is allowed, and only one (12 Dec 2026 bug hunt, invariant 125): a wake with no keyguard starts
        // the after-unlock looks — at most UnlockLook.MAX_LOOKS reads, once per wake, no repeating timer
        // and no alarm. Its branch must stay exactly that; any other screen-on code is the pusher back.
        assertEquals(
            "ACTION_SCREEN_ON may appear only in the unlock receiver (its addAction and its one branch)",
            2,
            Regex("ACTION_SCREEN_ON").findAll(text).count(),
        )
        val screenOn = text.substringAfter("Intent.ACTION_SCREEN_ON ->", "").substringBefore("startUnlockLooks()")
        assertTrue(
            "the SCREEN_ON branch must only start the after-unlock looks: $screenOn",
            screenOn.isNotEmpty() && screenOn.trim() == "if (UnlockLook.lookOnScreenOn(keyguardLocked()))",
        )
        val connect = text.substringAfter("override fun onServiceConnected() {", "").substringBefore("override fun ")
        assertTrue("onServiceConnected must push the dead-man alarm", "WatcherDeadMan.arm(applicationContext)" in connect)
        val heartbeat = text.substringAfter("private val heartbeatRunnable", "").substringBefore("handler.postDelayed(this")
        assertTrue("the heartbeat is gone; this check is reading nothing", heartbeat.isNotEmpty())
        assertTrue("the heartbeat must push the dead-man alarm", "WatcherDeadMan.arm(applicationContext)" in heartbeat)
        val arm = code(source("service/WatcherDeadMan.kt").readText())
            .substringAfter("fun arm(", "").substringBefore("\n")
        assertTrue("arm() must push the alarm the full two minutes: $arm", "set(context, DELAY_MS)" in arm)
    }

    /**
     * **Invariant 89: our App-info page is bounced whenever the guard stands, not only in Strict.**
     * 16 Oct 2026, his choice "Guard it always", after his phone's own record showed a Force stop
     * from that page, outside any session, ending protection in Second Space until the next
     * morning. A `strict &&` back in front of this arm reopens Force stop on every ordinary day.
     */
    @Test
    fun `our app info page is guarded outside strict too`() {
        val guard = code(source("service/BlockerAccessibilityService.kt").readText())
            .substringAfter("private fun handleSettingsGuard(", "").substringBefore("private fun ")
        assertTrue("handleSettingsGuard is gone; this check is reading nothing", guard.isNotEmpty())
        val arm = guard.lines().firstOrNull { "BlockWhy.GUARD_APPINFO" in it }.orEmpty()
        assertTrue("the App-info arm is gone from the guard: '$arm'", "ourOwnAppInfoPage(cn, text)" in arm)
        assertFalse("the App-info arm is gated again (invariant 89): $arm", "strict" in arm)
    }

    /**
     * **Invariant 85: the dead-man check judges on the wait it served.** The receiver waits
     * `bindWaitMs` in its own process and hands the same number to the check, and the check hands it
     * to the verdict AND to the deferral — or the check either judges a process no wait covered, or
     * defers for the full twenty seconds the wait was there to cut.
     */
    @Test
    fun `the dead-man check judges on the wait it served`() {
        val receiver = code(source("service/WatcherDeadMan.kt").readText())
            .substringAfter("class WatcherDeadManReceiver", "")
        assertTrue("the receiver is gone; this check is reading nothing", receiver.isNotEmpty())
        assertTrue("the wait must come from bindWaitMs", "val grace = WatcherDeadMan.bindWaitMs(" in receiver)
        assertTrue("the receiver must wait out the grace it chose", "val wait = grace + 1_000L - age" in receiver)
        assertTrue("the check must be told the grace that was waited", "startGraceMs = grace)" in receiver)
        val watchdog = code(source("service/ProtectionWatchdog.kt").readText())
        val check = watchdog.substringAfter("fun checkAndNotify(", "").substringBefore("fun noteWatcherAlive(")
        assertTrue("checkAndNotify must read with the grace it was given", "read(context, startGraceMs = startGraceMs)" in check)
        val read = watchdog.substringAfter("internal fun read(", "").substringBefore("fun checkAndNotify(")
        val verdict = read.substringAfter("protectionVerdict(", "").substringBefore(")\n")
        assertTrue("the verdict must be given the start grace", "startGraceMs = startGraceMs" in verdict)
        val pending = read.substringAfter("bindPending = bindPending(", "").substringBefore("\n")
        assertTrue("the deferral must be given the same start grace: $pending", pending.trimEnd().endsWith("startGraceMs),"))
    }

    // ---- invariant 70 ------------------------------------------------------------------------

    /**
     * **Invariant 70: an unbind never records an unknown front app as a known one.** `how=` is the one
     * clue that can tell "he switched it off" from "the phone did", and the watcher wrote a front app it
     * did not know — its cache is emptied when the screen goes off, and a bind can find only the
     * launcher — as "Settings was not in front", so a report could say another app was in front about a
     * moment nobody saw. `SwitchOffLog.classify` already reads null as unknown; this keeps the watcher
     * handing it null (15 Sep 2026).
     */
    @Test
    fun `an unbind never records an unknown front app as a known one`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        val calls = callArgs(text, "ServiceHealth.recordUnbind(")
        assertTrue("the watcher no longer records its unbind; this check is reading nothing", calls.isNotEmpty())
        calls.forEach { args ->
            val front = args.lines().firstOrNull { "settingsInFront" in it }.orEmpty()
            assertTrue("recordUnbind no longer passes settingsInFront; this check is reading nothing", front.isNotEmpty())
            assertTrue(
                "recordUnbind must read the front app null-safely and leave an unknown one null ($front): " +
                    "SwitchOffLog reads null as unknown, and a default turns it into 'another app was in front'",
                "?." in front && "?:" !in front,
            )
        }
    }

    // ---- invariants 75 and 76 ----------------------------------------------------------------

    /**
     * **Invariant 75: the usage walk has one set of rules, and they end a stretch when use ends.**
     * `walkForeground` must feed `StretchWalker` rather than keep its own resumed-to-paused map — the
     * inline map is exactly the version that counted an app whose pause never arrived as in use until
     * the window closed. The walk was once three drifting copies; this keeps it one.
     */
    @Test
    fun `the usage walk uses the one tested set of stretch rules`() {
        val text = code(source("service/UsageTracker.kt").readText())
        val walk = text.substringAfter("private fun walkForeground(", "").substringBefore("\n    }")
        assertTrue("walkForeground is gone; this check is reading nothing", walk.isNotEmpty())
        assertTrue(
            "walkForeground must feed StretchWalker, the tested rules for when a stretch of use ends " +
                "(invariant 75); an inline resumed/paused map counts a missing pause as hours of use",
            "StretchWalker(" in walk && "fgStart" !in walk,
        )
        // A stop is matched to the screen that paused (15 Sep 2026). The walker's own tests pass the
        // screen explicitly, so only this can see the walk stop handing it over — and without it
        // every stop ends whatever stretch its app has open.
        assertTrue(
            "walkForeground must hand StretchWalker each event's screen (e.className): Android writes a " +
                "screen's stop after the next screen's resume, so a stop not matched to its own screen " +
                "ends the stretch of the screen now in front (invariant 75)",
            Regex("""walker\.onEvent\(\s*e\.eventType\s*,\s*e\.packageName\s*,\s*e\.className\s*,\s*e\.timeStamp\s*\)""")
                .containsMatchIn(walk),
        )
    }

    /**
     * **Invariant 76: when Android reconnects the notification listener, AppBlocker repairs itself
     * without waiting for a notification.** With Notification access granted, Android restarted a
     * force-stopped AppBlocker within a second (API 35 emulator, 14 Sep 2026) — but the force stop had
     * also cancelled every alarm and job, and the only health check lived in onNotificationPosted.
     */
    @Test
    fun `a reconnected notification listener re-arms the scheduler and checks blocking`() {
        val text = code(source("service/NotificationCountListener.kt").readText())
        val connect = text.substringAfter("override fun onListenerConnected()", "").substringBefore("override fun ")
        assertTrue("onListenerConnected is gone; this check is reading nothing", connect.isNotEmpty())
        assertTrue(
            "onListenerConnected must re-arm the scheduler — a force stop cancelled every alarm and job",
            "ProtectionScheduler.ensureScheduled(" in connect,
        )
        assertTrue(
            "onListenerConnected must schedule its own health check rather than wait for a notification",
            "postDelayed(connectCheck" in connect,
        )
        val check = text.substringAfter("private val connectCheck", "").substringBefore("\n    }")
        assertTrue("the connect check must run the watchdog", "ProtectionWatchdog.checkAndNotify(" in check)
    }

    /**
     * **A share of a total may not be written separately from the total.**
     *
     * `timed_ms` is the part of the unprotected total the watcher measured itself. In its own
     * `edit()` it could be committed while the total's was not — a share larger than the whole, or
     * a total that grew without it — and the report would print the contradiction as fact. Invariant
     * 37 is the same lesson from the other direction: the double close that overstated these very
     * numbers happened because one transition was recorded twice.
     */
    @Test
    fun `the timed share is written in the same edit as the total it is part of`() {
        val text = source("data/OutageLog.kt").readText()
        val edit = text.substringAfter("KEY_TOTAL_COUNT, p.getInt").substringBefore(".apply()")
        assertTrue(
            "KEY_TIMED_MS and KEY_TIMED_COUNT must be set in the same edit() as KEY_TOTAL_MS, or " +
                "the share and the total it is a share of can disagree.",
            "KEY_TIMED_MS" in edit && "KEY_TIMED_COUNT" in edit,
        )
    }

    // ---- invariant 47 ------------------------------------------------------------------------

    /**
     * **The two screen probes may not work out "is this state judgeable" for themselves.**
     *
     * They did, four lines apart, and both made the same mistake on the same half: a null
     * `KeyguardManager` was read as "not locked" while a null `PowerManager` correctly meant
     * "cannot tell". One rule, two copies, one of them wrong — the shape `CoverGate` and the
     * report's `profileRowIsBad` were both extracted for. `screenIsJudgeable` is the answer now,
     * and the nulls must reach it unflattened, because flattening them at the call site *was* the
     * bug.
     */
    @Test
    fun `nothing decides for itself whether the screen state is judgeable`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val offenders = text.lines().withIndex()
            .filter { (_, l) ->
                val bare = l.trim()
                val reads = "isKeyguardLocked" in bare || "isInteractive" in bare
                // The two one-line accessors that exist to hand the raw nullable straight over are
                // the intended readers; a comment about them is not a reader at all.
                reads && !bare.startsWith("//") && !bare.startsWith("*") &&
                    !bare.startsWith("private fun interactive()") &&
                    !bare.startsWith("private fun keyguardLocked()") &&
                    !bare.startsWith("(getSystemService(")
            }
            .map { (i, l) -> "${i + 1} ${l.trim()}" }

        assertEquals(
            "these read the screen services directly instead of passing the raw nullables to " +
                "screenIsJudgeable, which is how the two probes came to disagree about what a " +
                "missing service means: " + offenders,
            emptyList<String>(),
            offenders,
        )
    }

    // ---- invariants 75 and 77, 15 Sep 2026 (later) ------------------------------------------

    /**
     * **Invariant 75: the usage walk reads from before its window.** An app already in front when a
     * window opens was resumed before it. Read from the window's start, that app counted nothing until
     * it was left and opened again: the app he was in when a stoppage began, a film still playing at
     * midnight. The walker's tests feed events from before the window by hand, so only this can see
     * the query stop reaching back, or the lead-in shrink to nothing.
     */
    @Test
    fun `the usage walk reads from before its window`() {
        val text = code(source("service/UsageTracker.kt").readText())
        val walk = text.substringAfter("private fun walkForeground(", "").substringBefore("\n    }")
        assertTrue("walkForeground is gone; this check is reading nothing", walk.isNotEmpty())
        assertTrue(
            "walkForeground must read from before its window, usm.queryEvents(start - LEAD_IN_MS, end), " +
                "or the app already in front when the window opens counts nothing (invariant 75)",
            Regex("""queryEvents\(\s*start\s*-\s*LEAD_IN_MS\s*,\s*end\s*\)""").containsMatchIn(walk),
        )
        val hours = Regex("""const val LEAD_IN_MS\s*=\s*(\d+)\s*\*\s*3_600_000L""")
            .find(text)?.groupValues?.get(1)?.toIntOrNull()
        assertTrue(
            "LEAD_IN_MS must be written as whole hours and be at least one: a stretch of use that began " +
                "longer ago than the lead-in is missed at the window's start (found: $hours)",
            hours != null && hours >= 1,
        )
    }

    /**
     * **Invariant 77: the first stamp of a boot stands.** A comeback after a force stop inside
     * `isBoot`'s ten minutes delivers a second `BOOT_COMPLETED` in the same boot, and `heard` used to
     * overwrite the boot's real lag with the later one. The rule is `BootAuditTest`'s; this keeps
     * `heard` asking it, and obeying the answer, before it writes.
     */
    @Test
    fun `the boot stamp asks whether an earlier one stands before writing`() {
        val text = code(source("data/BootAudit.kt").readText())
        val heard = text.substringAfter("fun heard(context: Context)", "").substringBefore("\n    }")
        assertTrue("BootAudit.heard is gone; this check is reading nothing", heard.isNotEmpty())
        val ask = heard.indexOf("keepsEarlierStamp(")
        val write = heard.indexOf(".putLong(KEY_HEARD_RT")
        assertTrue("heard no longer asks keepsEarlierStamp before stamping", ask >= 0)
        assertTrue("heard no longer writes the stamp; this check is reading nothing", write >= 0)
        assertTrue("heard must ask whether an earlier stamp stands before it writes", ask < write)
        assertTrue(
            "heard asks keepsEarlierStamp but does not return on its answer before writing",
            Regex("""if\s*\(\s*keep\s*\)\s*return@runCatching""").containsMatchIn(heard.substring(ask, write)),
        )
    }

    // ---- the Blocking tab's live state, 15 Sep 2026 -----------------------------------------

    /**
     * **The Blocking tab follows settings that change while it is showing.** It re-read Quick Block's
     * pause only on resume, and the Quick Settings tile changes that pause from the pulled-down shade,
     * which does not pause the activity: on the API 35 emulator on 15 Sep 2026 the tile paused Quick
     * Block and the card went on saying Stop and Active. A re-read keyed on the resume tick alone is the
     * shape; and the listener only works while the setting is written through the key it listens for.
     */
    @Test
    fun `the Blocking tab follows settings that change while it is showing`() {
        val screen = code(source("ui/BlockingScreen.kt").readText())
        val resumeOnly = screen.lines().filter {
            Regex("""LaunchedEffect\(\s*perms\s*\)""").containsMatchIn(it) && "SettingsStore." in it
        }
        assertEquals(
            "these re-read a setting only on resume, so a change made while the tab is showing (the Quick " +
                "Settings tile) is not seen until he leaves and comes back; key them on settingsTick too",
            emptyList<String>(),
            resumeOnly.map { it.trim() },
        )
        val followed = screen.substringAfter("settingsTick(", "").substringBefore(")")
        assertTrue("BlockingScreen no longer listens for settings changes", followed.isNotEmpty())
        assertTrue(
            "the Quick Block pause is not among the settings the tab follows: $followed",
            "KEY_QUICK_BLOCK_PAUSED" in followed,
        )
        val store = code(source("data/SettingsStore.kt").readText())
        assertEquals(
            "the Quick Block pause must be read and written only through KEY_QUICK_BLOCK_PAUSED, the key " +
                "the tab listens for",
            1,
            store.split("\"quick_block_paused\"").size - 1,
        )
    }

    // ---- invariant 48 ------------------------------------------------------------------------

    /**
     * **`BootAudit.heard` must be the first call in `BootReceiver`.**
     *
     * Everything else the receiver does reaches `BootAudit.noteRun`, which looks for the stamp
     * `heard` writes. Called later, the receiver records its own boot as one it missed — an
     * instrument reporting the exact opposite of what happened, and reporting it about the one
     * question it exists to answer. Compared by position among the call sites, not by character
     * distance: the last check written this way went red because somebody added a comment.
     */
    @Test
    fun `the boot receiver stamps before it does anything else`() {
        val body = source("service/BootReceiver.kt").readText()
            .substringAfter("override fun onReceive")
        val calls = listOf(
            "BootAudit.heard(",
            "UpdatePause.checkVersionChange(",
            "ProtectionScheduler.",
            "ProtectionWatchdog.checkAndNotify(",
        ).mapNotNull { c -> body.indexOf(c).takeIf { it >= 0 }?.let { c to it } }

        val stamp = calls.firstOrNull { it.first == "BootAudit.heard(" }
        assertTrue("BootReceiver never calls BootAudit.heard", stamp != null)
        val later = calls.filter { it.second < stamp!!.second }.map { it.first }
        assertEquals(
            "these run before BootAudit.heard, so the receiver records its own boot as missed: " +
                later,
            emptyList<String>(),
            later,
        )
    }

    /**
     * **Invariant 77: the boot receiver asks whether this is a boot before stamping one.**
     *
     * Since Android 15 a force-stopped app is sent `BOOT_COMPLETED` when it next starts, with no
     * restart at all — 0.2 s after `am force-stop` on the Android 16 emulator. Stamped as a boot, the
     * "how long after the restart" figure was written hours into one (`bootHeard 58531s`, under a
     * ✅), and the check that followed was filed as the boot's. The question must come before the
     * stamp it decides, the stamp must depend on it, and so must what the check is filed as. The
     * rule itself — can't tell is a boot, a late start after a force stop is not — is
     * `BootAuditTest`'s.
     */
    @Test
    fun `the boot receiver asks whether this is a boot before stamping one`() {
        val body = code(source("service/BootReceiver.kt").readText()).substringAfter("override fun onReceive", "")
        assertTrue("onReceive is gone; this check is reading nothing", body.isNotEmpty())
        val ask = body.indexOf("BootAudit.isBoot(")
        val stamp = body.indexOf("BootAudit.heard(")
        assertTrue("BootReceiver no longer asks whether this BOOT_COMPLETED is a boot", ask >= 0)
        assertTrue("BootReceiver never stamps a boot", stamp >= 0)
        assertTrue("the question must be asked before the stamp it decides", ask < stamp)
        val stampLine = body.lines().first { "BootAudit.heard(" in it }
        assertTrue("the stamp does not depend on the answer: $stampLine", "(boot)" in stampLine)
        val filing = body.substringAfter("val calledBy =", "").substringBefore("ProtectionWatchdog.checkAndNotify(")
        assertTrue(
            "a check after a force stop is filed as the boot's: $filing",
            "!boot" in filing && "EndedBy.BACKGROUND" in filing && "EndedBy.BOOT" in filing,
        )
        assertTrue(
            "the check does not use the filing decided above",
            callArgs(body, "ProtectionWatchdog.checkAndNotify(").any { "calledBy = calledBy" in it },
        )
    }

    /**
     * **One reader of "did the last send succeed".**
     *
     * There were two, forty lines apart, and only one was right: `queueFact` treated any recorded
     * result as a failure, so a working channel with a throttled backlog printed "could not be
     * delivered" in red directly under "the last report was delivered". Invariant 47's shape, and
     * the sibling reader is always where the disagreement lives.
     */
    @Test
    fun `only one rule decides whether the last send succeeded`() {
        val text = source("data/HealthFacts.kt").readText()
        val offenders = text.lines().withIndex()
            .filter { (_, l) ->
                val bare = l.trim()
                "lastSendResult" in bare && !bare.startsWith("//") && !bare.startsWith("*") &&
                    // the field itself, and the one call that asks the question
                    !bare.startsWith("val lastSendResult") &&
                    "lastSendSucceeded(" !in bare &&
                    "val result = r.lastSendResult" !in bare
            }
            .map { (i, l) -> "${i + 1} ${l.trim()}" }
        assertEquals(
            "these read lastSendResult directly instead of asking lastSendSucceeded, which is " +
                "how one report came to call the same channel working and broken at once: " +
                offenders,
            emptyList<String>(),
            offenders,
        )
    }

    /**
     * **The cost of a stoppage has to be asked for where both ends of it are known.**
     *
     * `usedDuringMin` is minutes of real use during the outage, and it is the number that showed
     * every stoppage on record happened on an untouched phone. Read at report time instead it
     * spans the wrong window entirely — the 5 Sep six-hour episode reported `usedMinutes 0`
     * measured across the ONE minute since the phone woke, which is true and answers nothing. So
     * the probe is supplied by `OutageLog.end`'s caller, at the close.
     */
    @Test
    fun `the outage cost is measured at the close, from the episode's own window`() {
        val watchdog = source("service/ProtectionWatchdog.kt").readText()
        val call = watchdog.substringAfter("OutageLog.end(").substringBefore("?.let")
        assertTrue(
            "ProtectionWatchdog must pass a usedMinutes probe to OutageLog.end, or every episode " +
                "records UNKNOWN_USE and the one number worth having is never taken.",
            "usedMinutes" in call && "totalMinutesInRange" in call,
        )
        assertTrue(
            "the probe must check usage access first: without it a phone that cannot answer " +
                "records 0, which reads as \"this stoppage cost nothing\".",
            "hasUsageAccess" in call,
        )
    }

    // ---- invariant 49 ------------------------------------------------------------------------

    /**
     * **The blind fallback may only run while the watcher is already silent, and only on a lit
     * unlocked screen.**
     *
     * `coverBlindly` asks Android what is in front instead of waiting for an accessibility event.
     * That is the whole point of it — and it is a binder query on the heartbeat, so running it on
     * a healthy phone would be a real battery cost for an answer the event path already gave, and
     * the owner's standing constraint is "keep the battery as it is". Called unconditionally this
     * stops being a safety net and becomes a second, slower blocker running all day.
     *
     * Both gates live on the same line in the heartbeat's silence branch, so this checks the call
     * site rather than the method.
     */
    @Test
    fun `the blind fallback only runs during a silence spell on a lit screen`() {
        val text = source("service/BlockerAccessibilityService.kt").readText()
        val calls = text.lines().map { it.trim() }.filter {
            "coverBlindly()" in it && !it.startsWith("*") && !it.startsWith("//") &&
                // the declaration is not a call site
                !it.startsWith("private fun")
        }
        assertEquals("coverBlindly must have exactly one call site: $calls", 1, calls.size)
        assertTrue(
            "coverBlindly must be gated on canObserveEvents(), or it queries usage stats on a " +
                "dark screen every minute for an answer that cannot matter.",
            "canObserveEvents()" in calls.first(),
        )
        // The silence branch is the `else` of the "events are flowing again" test, so the call has
        // to sit after `silenceSpellOpen = true` and before the revive block.
        val spell = text.indexOf("silenceSpellOpen = true")
        val call = text.indexOf("coverBlindly()")
        assertTrue("coverBlindly is never called", call > 0)
        assertTrue(
            "coverBlindly must sit inside the silence branch (after silenceSpellOpen = true), " +
                "or it runs while events are arriving normally.",
            spell in 1 until call,
        )
    }

    /**
     * **The fallback decides WHAT is in front, never WHETHER to block it.**
     *
     * `handleAppBlock` holds the policy — Strict, Quick Block, the update pause, the rules, the
     * snapshots. A second path that reached its own verdict would be a second copy of every rule
     * in this app, and copies of one rule disagreeing is the shape that has produced a finding in
     * every release this week.
     */
    @Test
    fun `the blind fallback asks handleAppBlock rather than deciding for itself`() {
        // Bounded by the next method's KDoc rather than by the next `private fun`: the method
        // after this one is introduced by a doc comment, so the naive boundary swallowed it and
        // the check failed on somebody else's showBlockScreen. Third time this week a source
        // check has been wrong about where a method ends — bound on the doc boundary.
        val body = source("service/BlockerAccessibilityService.kt").readText()
            .substringAfter("private fun coverBlindly()")
            .substringBefore(Char(10) + "    /**")
        assertTrue("coverBlindly must route through handleAppBlock", "handleAppBlock(" in body)
        // ⚠️ **A remedy may not count its own attempts as its results.** `blindLooks` counts the
        // fallback running, which it does once a minute through any silence spell whether or not
        // there was anything to block — so alone it climbs on a phone this has never helped, and
        // it was written down as the acceptance test for the whole fix. `revives` reported 67
        // successes out of 67 while the fault it treated carried on for weeks; this is that same
        // mistake inside the counter built to judge the replacement for it. The outcome has to be
        // read from the overlay either side of the decision.
        assertTrue(
            "coverBlindly must record BLIND_COVERS, or the only number judging this fix counts " +
                "attempts rather than results.",
            "BLIND_COVERS" in body,
        )
        assertTrue(
            "BLIND_COVERS must be conditional on the overlay changing state across " +
                "handleAppBlock, or it is a second copy of blindLooks under a better name.",
            "coveredBefore" in body && "!coveredBefore && overlay.isShowing" in body,
        )
        // Both layers or neither. Page scanning is armed only by an event too, so a deaf watcher
        // stops looking at pages as completely as it stops looking at apps — and on this phone the
        // site layer is the one that catches most things. Covering only the app half would look
        // like a fix while leaving the bigger hole open.
        // All three, because the event path arms all three together (`scheduleUrlScan`,
        // `scheduleWebScan`, `scheduleShortsScan` on one line of onAccessibilityEvent). A subset
        // leaves a hole shaped like whichever was left out, and the first draft of this fix
        // restored only the middle one.
        // ⚠️ And the scans run once per screen per spell, not once a minute. A page cannot
        // change without an accessibility event and a silence spell is the absence of those, so a
        // repeat scan of the same screen can only find what the first one found — at the cost of a
        // full node walk, on a healthy phone, every minute the owner reads something static. The
        // package changing is the one thing that IS new, and the one a deaf watcher would
        // otherwise miss, so the scans follow the package rather than the clock.
        assertTrue(
            "the blind scans must be gated on the foreground package having changed, or a quiet " +
                "phone pays for a full page scan every minute for nothing.",
            "front != lastBlindScanPkg" in body,
        )
        // ⚠️ And the LOOK counter has to sit behind the same gate. blindLooks and blindCovers are
        // read as a pair; counting looks per tick and covers per screen makes the ratio describe
        // how long he read an article rather than whether the net helped, which is invariant 53
        // again in the other half of the same pair.
        // ⚠️ The first version of this check could not fail: it asked whether `firstLookHere`
        // appeared anywhere before the record, and the flag is DECLARED before it either way. A
        // check satisfied by a variable's declaration is the same class of hole as one satisfied
        // by a comment. Structural instead — the gate must open before the record and not close
        // in between, which no amount of moving the declaration can fake.
        val beforeLooks = body.substringBefore("SilenceLog.BLIND_LOOKS")
        val gate = beforeLooks.lastIndexOf("if (firstLookHere) {")
        assertTrue(
            "BLIND_LOOKS must be recorded INSIDE the firstLookHere gate, or it counts ticks " +
                "while BLIND_COVERS counts screens and the pair stops meaning anything.",
            gate >= 0 && "}" !in beforeLooks.substring(gate),
        )
        listOf("scheduleUrlScan()", "scheduleWebScan()", "scheduleShortsScan()").forEach {
            assertTrue(
                "coverBlindly must re-arm $it as well, or that layer stays blind for the whole " +
                    "silence spell while the others recover.",
                it in body,
            )
        }
        assertTrue(
            "the page scan must keep the event path's own gate (shouldScanPkg, and a cover " +
                "already up owns the screen), or this becomes a second scanning policy.",
            "shouldScanPkg(" in body && "overlay.isShowing" in body,
        )
        listOf("blockReason(", "showBlockScreen(", "overlay.remove()").forEach {
            assertFalse(
                "coverBlindly calls $it directly, which puts a second copy of the blocking " +
                    "decision beside the real one.",
                it in body,
            )
        }
    }

    // ---- invariant 51 ------------------------------------------------------------------------

    /**
     * **A rebind must repair the whole scheduler, not the alarm alone.**
     *
     * `onServiceConnected` called `ensureAlarmScheduled`, so the periodic check and the update
     * check could only be re-enqueued by `BootReceiver` or by the owner opening the app — the two
     * rarest events on his phone — while a rebind, by far the commonest (`unbindSeen: 41` in four
     * days), could not touch them. On a phone whose reports say `workerSilent: 185`, the scheduler
     * is exactly the thing that keeps not running.
     */
    @Test
    fun `a rebind re-arms the whole scheduler`() {
        val body = source("service/BlockerAccessibilityService.kt").readText()
            .substringAfter("override fun onServiceConnected()")
            .substringBefore(Char(10) + "    /**")
        val live = body.lines().map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
        assertTrue(
            "onServiceConnected must call ProtectionScheduler.ensureScheduled. The alarm alone " +
                "leaves the periodic check and the update check repairable only by a boot or by " +
                "the app being opened, which are the two things that happen least.",
            live.any { "ProtectionScheduler.ensureScheduled(" in it },
        )
    }

    // ---- invariant 52 ------------------------------------------------------------------------

    /**
     * **A profile report has to carry the standing questions.**
     *
     * It is the report filed on every app open, including on a phone where nothing has gone
     * wrong — which is exactly the phone whose counters say whether the last fix worked. It used
     * to carry `PROFILE_CONTEXT_KEYS` alone, so `blindLooks`, `revivesHelped`, `bootHeard`,
     * `graceRecovers` and the outage totals were visible only alongside a stoppage. On 6 Sep 2026
     * the owner restarted his phone, it kept working, and nothing in any report could say so.
     *
     * `takeReading = false` is the other half: it stops `appContext` taking a usage walk of its
     * own. Both are checked, because dropping either turns this into the bug it replaced.
     *
     * ⚠️ **This check used to be named "and takes no reading", and that was not true.** It pinned
     * the flag and the flag was never the whole cost: `healthLines(context, watch = null)` on the
     * line below made `HealthReader.read` take its own `ProtectionWatchdog.read`, so every app
     * resume since v1.148 walked the usage-event stream and then threw the report away at the
     * queue's dedupe. **A check that verifies the flag while the thing it names happens by another
     * route is worse than no check** — it is the reason nobody looked. The third assertion is the
     * one that actually holds the promise: the key is asked for before the report is built.
     */
    @Test
    fun `a profile report carries the standing questions and is skipped before it is built`() {
        val body = source("service/BugReportSender.kt").readText()
            .substringAfter("fun reportDeviceProfile(")
            .substringBefore(Char(10) + "    /**")
        val live = body.lines().map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
            .joinToString(" ")
        assertTrue(
            "reportDeviceProfile must include appContext, or every instrument built to answer a " +
                "standing question is invisible on a phone that is working.",
            "appContext(" in live,
        )
        assertTrue(
            "it must pass takeReading = false, or appContext takes the watchdog's usage walk.",
            "takeReading = false" in live,
        )
        val asked = live.indexOf("BugReportQueue.alreadyHave(")
        val built = live.indexOf("BugReport.fromProfile(")
        assertTrue(
            "reportDeviceProfile must ask BugReportQueue.alreadyHave before building anything. " +
                "enqueue can only refuse a report that already exists, and building one takes " +
                "the usage walk on every single app resume.",
            asked >= 0,
        )
        assertTrue(
            "the check must come BEFORE the report is constructed, or it saves nothing at all: " +
                "alreadyHave at $asked, fromProfile at $built",
            built < 0 || asked < built,
        )
    }

    // ---- invariant 58 ------------------------------------------------------------------------

    /**
     * The body of one function, comment lines removed.
     *
     * ⚠️ Two things learned the hard way. A shape check satisfied by a *commented-out* call has
     * happened twice in this repo, so comments come out before anything is looked for. And the
     * end of a function is its own four-space `}` — bounding on "the next `private fun`" swallows
     * whatever sits between, which here is an enum and three more methods, and the count-based
     * assertions below would then be counting somebody else's code.
     */
    private fun liveBody(path: String, after: String): String =
        source(path).readText()
            .substringAfter(after)
            .substringBefore(Char(10) + "    }")
            .lines().map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
            .joinToString(" ")

    /**
     * **Only the debounced page scan may record a latency as SETTLED, and it must.**
     *
     * `BlockLatency` blends nothing now, and the whole value of that rests on one thing being true
     * at four call sites: the two paths that decide in the event's own turn say INSTANT, and the
     * one that deliberately waits 250-950ms before it starts work says SETTLED. Wrong in either
     * direction and the histogram silently goes back to being a mixture — a settled cover filed as
     * instant drags the verdict down with waiting time, an instant one filed as settled hides real
     * slowness. Nothing throws, nothing looks wrong, and the number simply resumes meaning what it
     * meant on 6 Sep 2026: it was read as blocking getting slower and reported to the owner as
     * such, and it was path mix.
     *
     * `BlockLatency.Start` exists so a duration cannot be recorded without naming its path. This is
     * the other half — that the names are the right way round.
     */
    @Test
    fun `only the debounced scan records a settled latency`() {
        val live = source("service/BlockerAccessibilityService.kt").readText()
            .lines().map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
        val settled = live.filter { "BlockLatency.Path.SETTLED" in it }
        assertEquals(
            "exactly one place may claim a settled latency, and it is the web-scan runnable: " +
                settled,
            1,
            settled.size,
        )
        assertTrue(
            "the settled start must be the one handed to scanWebContent, the only path that " +
                "waits before it works: " + settled.first(),
            "scanWebContent(" in settled.first(),
        )
        val instant = live.filter { "BlockLatency.Path.INSTANT" in it }
        assertTrue(
            "the app-block and address-bar paths must record as INSTANT: $instant",
            instant.size >= 3 &&
                instant.any { "handleAppBlock(" in it } &&
                instant.any { "scanBrowserUrl(" in it },
        )
    }

    /**
     * **Only an address read from the screen may block without reading the page.**
     *
     * The site fast path added on 6 Sep 2026 decides from the host alone and never reads the page,
     * which is the whole saving. But `rememberedBrowserAddress` answers from memory when the
     * toolbar is hidden, and that memory is good for `URL_MEMORY_MS` — ten minutes. Letting a
     * recalled address decide *with no page text beside it* is judging from two failed
     * measurements at once, and it could cover a page he had already moved to. The old order made
     * that unreachable by accident, because a blank page returned before the filter ever ran.
     *
     * A recalled address still reaches the full `check` with the page text, exactly as before the
     * fast path existed. It simply may not answer alone.
     */
    @Test
    fun `only a live address decides a block without the page`() {
        val body = liveBody(
            "service/BlockerAccessibilityService.kt",
            "private suspend fun scanWebContent(",
        )
        assertTrue(
            "scanWebContent must still take a URL-only fast path, or the page walk it skips is back",
            "val urlHit" in body,
        )
        val decl = body.substringAfter("val urlHit").substringBefore("}")
        assertTrue(
            "the URL-only verdict must be gated on the address having been read live — a " +
                "remembered one may not decide without the page: $decl",
            "read.live" in decl,
        )
    }

    /**
     * **The keyword scanner and the uninstall guard agree on what an app-management screen is.**
     *
     * `KEYWORD_SCAN_EXCLUDED` exists so a blocked word that is also an *app name* cannot cover the
     * screen the owner manages his phone from — Settings → Apps lists every app installed. It was
     * `setOf("com.android.systemui", "com.android.settings")`, AOSP's two, while
     * `GuardPackages.GUARD` in the same companion object already knew that **Xiaomi routes app
     * management through `com.miui.securitycenter`** and said so in its own KDoc. Two lists, one
     * question, and the shorter one was the one on the hot path — so on the owner's own phone that
     * screen and all eight package installers were keyword scanned.
     *
     * The danger zone makes it sharper: `danger_words.txt` is 353 deliberately ordinary words
     * matched against every app for an hour, and a list of every app on the phone is the likeliest
     * place for one of them to appear.
     *
     * ⚠️ **This is the shape `docs/BLOCKING_INVARIANTS.md` opens by naming** — a rule written down
     * as a fact about one screen, with the correct sibling twenty lines away in the same file.
     */
    @Test
    fun `the keyword scanner excludes every screen the guard calls app management`() {
        val live = source("service/BlockerAccessibilityService.kt").readText()
            .lines().map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
        val decl = live.firstOrNull { it.startsWith("private val KEYWORD_SCAN_EXCLUDED") }
        assertTrue("KEYWORD_SCAN_EXCLUDED must still exist", decl != null)
        assertTrue(
            "KEYWORD_SCAN_EXCLUDED must be derived from the guard's own set, not listed again — " +
                "a second list of management screens is how the Xiaomi one got left out: $decl",
            "GuardPackages.GUARD" in decl!! || "GUARD_PACKAGES" in decl,
        )
        assertFalse(
            "it must not spell package names of its own beyond the system-UI one: $decl",
            Regex("\"com\\.android\\.settings\"|\"com\\.miui\\.").containsMatchIn(decl),
        )
    }

    /**
     * **A site is remembered from the address the hit was found at** (invariant 142).
     *
     * `recordSiteEvidence` was handed `lastBrowserHost`, the last address read in that browser: the
     * page he had been on when the address could no longer be read, or whatever he was typing. Two
     * browsers later that site was blocked for good. And the wider list's ordinary words may not
     * teach the phone anything, because they are only meant to count for an hour or a day.
     */
    @Test
    fun `what the phone learns comes from the address that was hit`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        val calls = Regex("(?<!fun )recordSiteEvidence\\(([^\n]*)\\)").findAll(text).map { it.groupValues[1] }.toList()
        assertEquals(listOf("pkg, url", "pkg, address.urlOrNull"), calls)
        assertTrue("if (!hit.wide) recordSiteEvidence(pkg, address.urlOrNull)" in text)
        val store = code(source("data/SettingsStore.kt").readText())
        for (reader in listOf("fun siteEvidence(", "fun learnedDomains(")) {
            assertTrue(
                "$reader must drop what an older version should never have learned",
                "DangerZone.siteFor(" in store.substringAfter(reader, "").substringBefore("internal fun set"),
            )
        }
    }

    /**
     * **The profile dedupe key is spelled once.**
     *
     * `BugReportSender` asks the queue whether it already has this profile *before* building one,
     * because building one takes the usage-stream walk on every app resume (invariant 61). That
     * check is worth nothing if the key it asks about is not the key `enqueue` will compute, so
     * `dedupeKey` calls `BugReport.profileKey` rather than spelling `"profile:…"` again.
     *
     * ⚠️ **A unit test cannot hold this.** Asserting `dedupeKey() == profileKey(...)` passes by
     * construction while one calls the other — swapping `profileKey`'s format left that assertion
     * green, which is how this check came to exist. The thing that can actually regress is the
     * *shape*: someone restores the inline string, both spellings compile, and they drift apart in
     * silence. Third ornamental check caught this week by putting the bug back.
     */
    @Test
    fun `the profile dedupe key is not spelled twice`() {
        val text = source("data/BugReport.kt").readText()
        val live = text.lines().map { it.trim() }
            .filterNot { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }
        val spellings = live.filter { "\"profile:" in it }
        assertEquals(
            "the \"profile:\" format may appear exactly once, inside profileKey — a second " +
                "spelling is a rule with two copies, and the queue would go on refusing a report " +
                "the caller thought it had already checked for: $spellings",
            1,
            spellings.size,
        )
        assertTrue(
            "the one spelling must be profileKey's own body: " + spellings.first(),
            "fun profileKey(" in spellings.first(),
        )
        assertTrue(
            "dedupeKey must call profileKey rather than build the string itself",
            live.any { "isProfile ->" in it && "profileKey(" in it },
        )
    }

    /**
     * **The page scan reads the address before it reads the page, and asks for the rules once.**
     *
     * For a site cover — most of what this app raises — the verdict comes from the host alone, and
     * the 400-node text walk that used to run first was matched and thrown away; on a start page
     * both walks finished before `check` returned null on its own first line. The order *is* the
     * saving, so the order is what has to be held. `autoSocialKeywords()` rides in the same check
     * because it was called twice in this one function, each call walking every rule for the same
     * answer — the same shape, forty lines apart.
     */
    @Test
    fun `the page scan reads the address before the page and the rules once`() {
        val body = liveBody(
            "service/BlockerAccessibilityService.kt",
            "private suspend fun scanWebContent(",
        )
        val addressAt = body.indexOf("rememberedBrowserAddress(")
        val textAt = body.indexOf("extractVisibleText(")
        assertTrue("scanWebContent must still read an address", addressAt >= 0)
        assertTrue("scanWebContent must still be able to read the page", textAt >= 0)
        assertTrue(
            "the address must be read first, or every site cover pays a page walk it discards",
            addressAt < textAt,
        )
        assertTrue(
            "the page walk must be conditional on the address not having answered already",
            "urlHit != null" in body.substring(0, textAt),
        )
        assertEquals(
            "autoSocialKeywords() must be read once per scan, not once per verdict",
            1,
            Regex("autoSocialKeywords\\(\\)").findAll(body).count(),
        )
    }

    // ---- invariant 130 -----------------------------------------------------------------------

    /**
     * **"Block unsupported browsers" has no switch, and no switch may come back.**
     *
     * His words on 12 Dec 2026: "the unsupported browsers should always be blocked i shouldnt be able
     * to turn off the option". A setting that still exists can be written by something — a template, a
     * restore, a toggle a later redesign brings back — so the rule is held where it is cheapest to
     * break: nothing in the shipped code may read or write a preference for it, the decision may not
     * take an input that could turn it off, and no template may carry it as an option.
     */
    @Test
    fun `unsupported browsers have no switch`() {
        val offenders = sourceTree().filter { f ->
            val c = code(f.readText())
            "blockUnsupportedBrowsers(" in c || "setBlockUnsupportedBrowsers(" in c ||
                "\"block_unsupported_browsers\"" in c
        }.map { it.name }
        assertTrue("a setting for the unsupported-browser block is back in $offenders", offenders.isEmpty())

        val decision = code(source("service/BlockDecision.kt").readText())
        assertTrue(
            "BlockInputs must not take anything that switches the unsupported-browser block off",
            "unsupportedBrowserBlockingActive" !in decision,
        )
        assertTrue(
            "the unsupported-browser branch must depend on nothing but isUnsupportedBrowser",
            "if (i.isUnsupportedBrowser) {" in decision,
        )
        assertTrue(
            "templates must not offer the unsupported-browser block as an option",
            "UNSUPPORTED(" !in code(source("ui/Templates.kt").readText()),
        )
    }

    // ---- invariant 133 -----------------------------------------------------------------------

    /**
     * **The block screen's pieces always finish fading in, and the backdrop never fades with
     * them.** 16 Dec 2026, his words: the logo, the quote and the rest fade in one after another
     * (v1.207, replacing v1.206's shade). Three things must never quietly go: the backstop that puts
     * every piece in place whatever happened to its animation (without it, a stalled fade is a block
     * screen with no words and no visible Got it), the reset that stops a reused cover starting
     * blank, and the rule that the BACKDROP is not animated by it — what is covered is covered from
     * the first frame. A redraw of a cover already up must not fade in again either.
     */
    @Test
    fun `the block screen's fade-in always finishes and never fades the backdrop`() {
        val overlay = code(source("service/BlockOverlay.kt").readText())
        val entrance = overlay.substringAfter("private fun playEntrance(", "").substringBefore("\n    private ")
        assertTrue("BlockOverlay no longer has a playEntrance to check", entrance.isNotEmpty())
        assertTrue(
            "the fade-in must book its backstop (entranceDone) — without it a stalled animation " +
                "leaves the block screen with no words and no visible way out",
            "postDelayed(entranceDone" in entrance,
        )
        assertTrue(
            "the fade-in must leave the backdrop alone: the root is what covers the app, and it " +
                "covers from the first frame — fade the pieces on it, never the root itself",
            "root.animate()" !in entrance && "root.alpha" !in entrance,
        )
        val finish = overlay.substringAfter("private fun finishEntrance(", "").substringBefore("\n    private ")
        assertTrue("finishEntrance must put every piece fully visible", "alpha = 1f" in finish)
        val backstop = overlay.substringAfter("private val entranceDone = Runnable {", "").substringBefore("\n")
        assertTrue("the backstop must finish the entrance", "finishEntrance(" in backstop)
        val settle = overlay.substringAfter("private fun settle(", "").substringBefore("\n    private ")
        assertTrue(
            "a reused cover must never start half-faded: settle() finishes the entrance",
            "finishEntrance(root)" in settle,
        )
        val show = overlay.substringAfter("fun show(", "").substringBefore("\n    fun ")
        assertTrue(
            "the fade-in runs only when the cover is attached — a cover already up and redrawn " +
                "fading in again reads as a second block",
            "if (entering) playEntrance(" in show,
        )
        // v1.208 (his words: "Its very hard to see the fade in sometime"): the animations start on
        // the first frame really drawn, not at attach, where a quote fit skipping frames used to
        // play them unseen. That start needs its own backstop, and must leave the backdrop alone too.
        assertTrue(
            "the pieces must start from the first drawn frame (the pre-draw listener in show), " +
                "not at attach — started at attach, skipped frames played the fade unseen",
            "startEntrance(root)" in show,
        )
        val start = overlay.substringAfter("private fun startEntrance(", "").substringBefore("\n    private ")
        assertTrue("BlockOverlay no longer has a startEntrance to check", start.isNotEmpty())
        assertTrue("the started entrance must book its backstop (entranceDone)", "postDelayed(entranceDone" in start)
        assertTrue(
            "the started entrance must leave the backdrop alone",
            "root.animate()" !in start && "root.alpha" !in start,
        )
    }

    // ---- invariant 134 -----------------------------------------------------------------------

    /**
     * **The time check-in card never takes a touch and never sits on a block screen.** It is drawn
     * over the app he is using: a card that took touches would freeze the strip under it for five
     * seconds, and one left up when a cover goes up would sit ON the block screen — an accessibility
     * overlay stacks above the cover. And it always leaves, whatever its exit animation does.
     */
    @Test
    fun `the check-in card stays out of the way`() {
        val banner = code(source("service/SocialNudgeBanner.kt").readText())
        val params = banner.substringAfter("private fun params()", "").substringBefore("\n    private ")
        assertTrue("SocialNudgeBanner no longer has a params() to check", params.isNotEmpty())
        assertTrue(
            "the card must be an accessibility overlay: on Android 12+ an ordinary overlay this " +
                "opaque swallows the touches under it",
            "TYPE_ACCESSIBILITY_OVERLAY" in params,
        )
        assertTrue("the card must never take a touch", "FLAG_NOT_TOUCHABLE" in params)
        assertTrue(
            "the card must leave by itself even if its exit animation never ends",
            "postDelayed(removeNow" in banner,
        )

        val watcher = code(source("service/BlockerAccessibilityService.kt").readText())
        val beforeCover = watcher.substringBefore("val drawn = overlay.show(").takeLast(400)
        assertTrue("the card must come down before a cover goes up", "nudgeBanner.remove()" in beforeCover)
        val screenOff = watcher.substringAfter("private fun onScreenOff()", "").substringBefore("\n    private fun ")
        assertTrue("the card must go with the screen", "nudgeBanner.remove()" in screenOff)
        val tick = watcher.substringAfter("private fun socialNudgeTick()", "").substringBefore("\n    private fun ")
        assertTrue("BlockerAccessibilityService no longer has a socialNudgeTick to check", tick.isNotEmpty())
        assertTrue("a card must never be raised over a cover", "overlay.isShowing" in tick)
    }

    // ---- invariant 138 -----------------------------------------------------------------------

    /**
     * **Invariant 138: the mid-use check is armed through one door.**
     *
     * It shares its timer with the look booked for the end of a dismiss grace. Five places removed the
     * timer and posted their own, and the commonest runs a few lines after the booking is made, so the
     * booking was gone as soon as it existed while the flag beside it still said it stood. A blocked
     * app that sends no more events was then left uncovered for up to thirty seconds.
     */
    @Test
    fun `the mid-use re-check is armed and cancelled in one place each`() {
        val text = code(source("service/BlockerAccessibilityService.kt").readText())
        fun body(name: String) = text.substringAfter("private fun $name(", "").substringBefore("\n    }")
        val arm = body("armRecheck")
        val cancel = body("cancelRecheck")
        assertTrue("armRecheck must ask CoverGate when to look", "CoverGate.nextLookMs(" in arm)
        assertTrue("cancelRecheck must forget the booking with the timer", "graceRecheckAt = 0L" in cancel)
        val touches = Regex("""\w+\(recheckRunnable\b""")
        assertEquals(
            "something arms or removes recheckRunnable without armRecheck / cancelRecheck",
            touches.findAll(arm + cancel).count(), touches.findAll(text).count(),
        )
        val loop = text.substringAfter("private val recheckRunnable = object : Runnable {", "")
            .substringBefore("\n    }")
        assertTrue("the loop must go on after a swallowed error", "armRecheck(again)" in loop.substringAfter("} finally {", ""))
        assertFalse("the loop must not post itself past armRecheck", "postDelayed(" in loop)
    }

    /**
     * **Invariant 147: a finger's sideways place is read together with the writing direction.** Compose turns
     * a page round for Arabic, but not a finger's x and not what a Canvas draws. Both readers there were got
     * it wrong: the bars on Insights and the swipe on a schedule (`RightToLeftTest`).
     */
    @Test
    fun `a finger's x is not read without the writing direction`() {
        val sideways = Regex("""detectHorizontalDragGestures|detectDragGestures|\.draggable\(|\bposition\.x\b""")
        val readers = sourceTree().filter { sideways.containsMatchIn(code(it.readText())) }
        assertTrue("this check no longer finds the two files it is about", readers.size >= 2)
        assertEquals(
            "reads a finger's x and never asks for LocalLayoutDirection",
            emptyList<String>(),
            readers.filterNot { "LocalLayoutDirection.current" in it.readText() }.map { it.name },
        )
    }

    /**
     * **Invariant 147: a finger is measured on something that stands still.** On an element that moves with the
     * finger, a step both of them made is no movement, and Compose passes no such event on. The card of a
     * schedule lost every second step that way. In a chain of modifiers, what reads the finger comes first.
     */
    @Test
    fun `a finger is not measured on what it moves`() {
        val reads = Regex("""\.(pointerInput|draggable|anchoredDraggable|swipeable)\(""")
        val moves = Regex("""\.(offset|absoluteOffset|graphicsLayer)\s*\{""")
        var found = 0
        val wrong = sourceTree().flatMap { file ->
            val text = code(file.readText())
            reads.findAll(text).filter {
                found++
                moves.containsMatchIn(text.substring(0, it.range.first).substringAfterLast("Modifier"))
            }.map { file.name }
        }
        assertTrue("this check no longer finds anything that reads a finger", found >= 3)
        assertEquals("moves first and reads the finger after it, in one chain", emptyList<String>(), wrong)
    }

    /**
     * **The Schedules tile scrolls to "New schedule".** It scrolls by list position, and the number
     * was left at 4 when "I'm struggling" went in above it (v1.204), so for two releases the tile
     * scrolled to the tiles themselves. Counted here instead of remembered.
     */
    @Test
    fun `the Schedules tile scrolls to New schedule`() {
        val screen = source("ui/BlockingScreen.kt").readText()
        val index = Regex("""NEW_SCHEDULE_INDEX = (\d+)""").find(screen)?.groupValues?.get(1)?.toInt()
        val above = screen.substringBefore("        // New schedule").lines().count {
            it.startsWith("        item {") || it.startsWith("        item(") || it.startsWith("        items(")
        }
        assertEquals(
            "NEW_SCHEDULE_INDEX must be the number of list items above \"New schedule\" in BlockingScreen",
            above, index,
        )
    }
}
