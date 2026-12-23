package com.appblocker.data

import org.json.JSONObject

/**
 * A bug report on its way off the device, and the rules about what may be in one.
 *
 * **Why this exists.** The watcher already records every error it swallowed
 * ([ServiceHealth.recordError]) and the Profile screen already says "tap to clear once you've
 * reported it" — but there was nowhere to report *to*, so the only channel was the owner noticing
 * a row and mentioning it. The failures worth catching are the ones he cannot notice:
 * `docs/BLOCKING_INVARIANTS.md` opens by saying under-blocking is invisible, because a block that
 * silently never happens looks exactly like a quiet day. Those reports have to send themselves.
 *
 * ## The privacy contract, which is the whole point of this file
 *
 * This app holds about the most sensitive data an app can: the blocked-keyword list is largely
 * adult words, and the watcher reads browser URLs and on-screen text as a matter of course. A
 * report leaving the device must therefore be built from an **allow-list** — fields named here,
 * one by one — and never by taking something and stripping the bad parts out. A block-list is a
 * bet that you thought of every leak; an allow-list is a bet that you thought of every *feature*,
 * and being wrong the second way costs a missing diagnostic rather than a published secret.
 *
 * Permitted, and this is the complete list:
 *  - app version, build flavour, Android SDK level, device manufacturer/model
 *  - the `where` tag the calling code chose (a literal like "watchdog" — never user data)
 *  - the exception's **class name**
 *  - stack frames from our own package only
 *  - whatever free text the owner typed into the report box himself
 *  - the app's own settings and counters, and **only** those named in [ALLOWED_CONTEXT_KEYS] —
 *    which layout, whether the service is running, how many blocks today. Every one is a choice
 *    the owner made or a number, never something he read, typed, visited or blocked.
 *
 * Forbidden, always: blocked keywords, quote text, URLs, on-screen text, blocked app names or
 * package names, the owner's name, location, anything from the coach conversation, **and
 * anything from Recovery** — no journal entry, and not the clean counter either. The counter
 * is only a number, but it is the number a report would be most tempting to attach and the
 * one the privacy policy promises never leaves the phone.
 *
 * **The exception message is deliberately dropped**, not sanitised. `Throwable.message` is
 * precisely where a value that caused a failure gets quoted — a regex error names the pattern, an
 * illegal-argument error names the argument — and for this app that pattern is a blocked word.
 * The class name plus our own stack frames locate a bug nearly as well and cannot carry a payload.
 * If a report is ever short of detail, add a new *named* field here; never reinstate the message.
 */
data class BugReport(
    /** Where in the app it happened — a literal chosen by the calling code. */
    val where: String,
    /** Exception class name only, or null for a report the owner typed himself. */
    val errorClass: String?,
    /** Our own stack frames, already filtered. Empty for a hand-written report. */
    val frames: List<String>,
    /** What the owner typed, if he typed anything. The one field that is user text by design. */
    val note: String?,
    val appVersion: String,
    val flavor: String,
    val androidSdk: Int,
    val device: String,
    /**
     * App *settings and counters* at the moment of the report — never content. Always run through
     * [sanitizeContext], which drops any key not on the allow-list, so this cannot become a
     * back door for the data the rest of this class is careful to exclude.
     */
    val context: Map<String, String> = emptyMap(),
    /**
     * The last few block screens raised, by shape only — see [BlockLog], which is where the
     * guarantee that these lines cannot carry content lives.
     */
    val recentBlocks: List<String> = emptyList(),
    /**
     * The stoppages this install has finished, newest first, as [OutageLog.Episode.render] lines —
     * numbers and our own literals only, never content.
     *
     * **One episode cannot show a pattern and the pattern is the whole question.** The context
     * carries the newest stoppage and the running total; those say what the last one cost and how
     * many there have been, and neither can say whether they cluster after an update, arrive at
     * the same hour, or follow every reboot. That is the shape a cause has, and it only appears
     * across episodes — so the history travels with every report, the way [recentBlocks] does.
     *
     * ⚠️ **Not the recovery journal, and never anything from it.** The clean counter and the
     * journal are the one part of this app that never leaves the phone; this is the blocker's own
     * failure log and nothing else.
     */
    val recentOutages: List<String> = emptyList(),
    /**
     * What the blocker's own numbers mean, already interpreted — see [HealthFacts].
     *
     * **The report has to answer "what went wrong" without him typing a word**, which is the
     * standard the owner set for it, and a table of raw keys never could: `serviceRunning=false`
     * rendered exactly like `theme=ink`, and the sentence explaining the difference lived on his
     * phone where the person who fixes things cannot read it.
     *
     * Carried as rendered lines rather than as [HealthFacts.Fact] objects because a report is
     * stored to disk and read back by a *later* version of the app (see [BugReportQueue]). Storing
     * the sentence means an old queued report still says what it meant, instead of being
     * re-interpreted by thresholds that have since moved.
     */
    val healthFacts: List<String> = emptyList(),
) {

    /**
     * Groups reports that are "the same bug" so a crash loop opens one issue rather than hundreds.
     *
     * Deliberately excludes [note] and every varying field: two crashes at the same place with the
     * same exception are one bug even though their timestamps differ. Hand-written reports are the
     * opposite — **every send he makes is its own report** — because he only sends one by deciding
     * to, and an act of deciding is never a duplicate of an earlier one.
     */
    fun dedupeKey(): String = when {
        // One profile per phone per build. Not per launch: the point is one report per *thing we
        // might have got wrong*, and that only changes when the phone or our guesses do.
        isProfile -> profileKey(device, appVersion)
        // One per episode, keyed on when it started. Deliberately NOT collapsed the way faults
        // are: two outages are two outages even when they look identical, and the rate is the
        // measurement being taken. The start stamp is what makes them distinguishable at all.
        isOutage -> "outage:${context["outageAt"].orEmpty()}"
        // One per episode and kind: the mid-episode report is filed once, however many checks
        // see the same stoppage or pause still going on (invariant 91).
        isOngoing -> OngoingReport.key(context["ongoingKind"].orEmpty(), context["ongoingAt"].orEmpty())
        // One per calendar week, which is the whole contract: the summary is filed on the first
        // app open of a new week and must not arrive again on the second.
        isWeekly -> "weekly:${context["weekOf"].orEmpty()}"
        // Keyed on **when he pressed Send**, not on what he wrote.
        //
        // It used to be `note.hashCode()`, which made the sentence above this method false in two
        // ways. Typing the same complaint twice produced one key and the queue dropped the second
        // — and once the box became optional, *every* empty send hashed to `0`, so the second
        // blank report he ever sent would have been discarded as a duplicate of the first. The
        // report is now meant to stand on its own without a word typed into it, which makes the
        // text exactly the wrong thing to identify it by.
        note != null -> "note:${context["noteAt"].orEmpty()}|${note.hashCode()}"
        else -> "$where|$errorClass|${frames.firstOrNull().orEmpty()}"
    }

    /**
     * A report about the phone rather than about a fault — see [DeviceProfile].
     *
     * Detected from [where] rather than carried as a field so the queue's stored format is
     * unchanged: a profile written by this version and read back by the next decodes as itself,
     * with no migration and no nullable flag to get wrong.
     */
    val isProfile: Boolean get() = where == PROFILE_WHERE && errorClass == null && note == null

    /** A report written DURING a stoppage or an after-update pause — see [OngoingReport]. Detected
     *  from [where] like the others, so the queue's stored format is unchanged. */
    val isOngoing: Boolean get() = where == ONGOING_WHERE && errorClass == null && note == null

    /** A report about an outage that has ended — see [OutageLog]. Detected the same way, and for
     *  the same reason, as [isProfile]: no new field, so the queue's stored format is unchanged. */
    val isOutage: Boolean get() = where == OUTAGE_WHERE && errorClass == null && note == null

    /**
     * **An outage-shaped report that is really a switch-off** (invariant 116). `reportSwitchOff`
     * files through [fromOutage] and keys `outageAt` as `off<start>`, which is the only mark it
     * carries. Until 29 Nov 2026 nothing read that mark: the title was built from `outageMin` /
     * `outagePreceded` / `outageDeaf`, which on a switch-off are the LAST OUTAGE ON RECORD (every
     * report carries those), and its own `off*` keys were dropped by [sanitizeContext]. Reports
     * #320–#322 were three switch-offs of 31, 74 and 244 min with 0 min of use, and all three were
     * titled "STOPPED for 120 min — after nothing, still running": the 15 Nov outage, three times.
     */
    val isSwitchOff: Boolean get() = isOutage && context["outageAt"].orEmpty().startsWith("off")

    /** Typed and sent by the owner himself ([fromNote]) — the one kind never held back by
     *  [ReportConsent]: pressing Send is the answer. */
    val sentByOwner: Boolean get() = where == OWNER_WHERE

    /** The weekly health summary. Detected from [where] like the two above, for the same reason. */
    val isWeekly: Boolean get() = where == WEEKLY_WHERE && errorClass == null && note == null

    /**
     * The issue title, carrying the version — the first question about any report is "which build
     * is this?", and an issue list where every row starts "Report:" is a list you have to open
     * one by one to read.
     */
    /**
     * Which space wrote this, for the title — empty when the report does not say (an old queued one).
     * Both of his spaces report as the same handset, so without it a Second Space stoppage and a
     * main-space one are told apart only by `installId`, and on 25 Oct 2026 they were mixed up
     * (invariant 93).
     */
    private val spaceTag: String
        get() = when (val s = context["space"]) {
            null, "" -> ""
            "0" -> " · main space"
            "10" -> " · Second Space"
            else -> " · space $s"
        }

    /** ", N min in blocked apps" when a minutes-in-blocked-apps figure is known, else empty. */
    private fun blockedPart(key: String): String =
        context[key]?.toIntOrNull()?.let { ", $it min in blocked apps" }.orEmpty()

    fun title(): String = when {
        // The verdict goes in the title because most profiles are healthy and the issue list has
        // to make the one that isn't findable without opening twenty that are.
        isProfile -> "[$appVersion$spaceTag] $device — " +
            // ⚠️ **"profile OK" is about this phone's SETUP, and it used to be the whole
            // title while the report's own first section led with a red cross about blocking.**
            // Report #114 was titled `profile OK` above "The watcher was re-checked and still
            // missing" — in a list of twenty issues that row is a green tick and never gets
            // opened. The weekly title and the typed-note title had both carried the worst finding
            // since they were written; this shape was the one that did not.
            when {
                !profileIsClean -> "PROFILE: something is wrong here"
                else -> worstProblem()?.let { "profile OK, but $it" } ?: "profile OK"
            }
        // The length and the blame go in the title on purpose: the whole point of these reports is
        // the pattern across them, and a list where every row reads "outage" would have to be
        // opened issue by issue to see the very thing being measured.
        // Says the answer in the list, so a healthy week never needs opening.
        isWeekly -> "[$appVersion$spaceTag] Week of ${context["weekOf"] ?: "?"} — " +
            (worstProblem() ?: "all healthy")
        // Says what is happening NOW, in words that cannot be read as an episode that is over.
        isOngoing -> "[$appVersion$spaceTag] " + when (context["ongoingKind"]) {
            OngoingReport.Kind.PAUSED -> "STILL PAUSED after an update for ${context["ongoingMin"] ?: "?"} min" +
                " — ${context["ongoingUsedMin"] ?: "?"} min of use${blockedPart("ongoingBlockedMin")}, blocking off"
            else -> "STILL STOPPED for ${context["ongoingMin"] ?: "?"} min" +
                " — ${context["ongoingUsedMin"] ?: "?"} min of use${blockedPart("ongoingBlockedMin")}" +
                ", the repair has not brought it back"
        }
        // Before isOutage, which it is a case of: its own keys, never the last outage's.
        isSwitchOff -> "[$appVersion$spaceTag] SWITCHED OFF for ${context["offMin"] ?: "?"} min" +
            " — ${context["offHow"] ?: "?"}" +
            (if (context["offEnded"] == OutageLog.EndedBy.SWITCHED_BACK_ON) ", switched itself back on"
            else ", back by ${context["offEnded"] ?: "?"}") +
            blockedPart("offBlockedMin")
        isOutage -> "[$appVersion$spaceTag] STOPPED for ${context["outageMin"] ?: "?"} min" +
            " — after ${context["outagePreceded"] ?: "?"}" +
            (if (context["outageDeaf"] == "true") ", still running" else ", process died") +
            blockedPart("outageBlockedMin")
        // His own words when there are any — nothing summarises a complaint better than the
        // complaint. When there are none, the title has to be earned rather than left blank: an
        // issue list of bare `[1.146]` rows would have to be opened one by one, which is exactly
        // the failure the profile and outage titles above were written to avoid.
        note != null -> "[$appVersion$spaceTag] " + noteTitle()
        else -> "[$appVersion$spaceTag] $errorClass in $where"
    }

    /**
     * What to call a report the owner sent without typing anything.
     *
     * Order of preference: what he wrote, then what he tapped, then what the app found wrong about
     * itself, then a plain statement that he sent it. The last is not a failure case — a report
     * from a phone with nothing wrong is a real and useful thing to receive, and it should say so
     * rather than pretending to a finding it does not have.
     */
    private fun noteTitle(): String {
        val typed = note?.lineSequence()?.firstOrNull()?.take(60)?.trim().orEmpty()
        if (typed.isNotEmpty()) return typed
        val chip = when (context["reportKind"]) {
            "blocked-wrongly" -> "blocked something wrongly"
            "did-not-block" -> "did NOT block something"
            "stopped-working" -> "it stopped working"
            else -> null
        }
        // The worst finding, with its markdown and marker stripped — a title is plain text.
        val worst = worstProblem()
        return when {
            chip != null && worst != null -> "$chip — $worst"
            chip != null -> "Sent from the phone — $chip"
            worst != null -> "Sent from the phone — $worst"
            else -> "Sent from the phone — nothing looks wrong"
        }
    }

    /**
     * Whether this phone answered every question the way the app assumed it would.
     *
     * Only the two that break blocking count. A missing browser or an unproven readability claim
     * is a fact about the device, not a fault — marking those as wrong would make every honest
     * profile look broken and the flag would stop meaning anything within a week.
     */
    private val profileIsClean: Boolean
        // ⚠️ **The same rule the table marks with a cross and the advice acts on**, not a third
        // copy of it. There were three, and only the table's was ever exercised — so a change to
        // one could leave the issue titled "profile OK" above a row printed with a cross beside it.
        get() = context.none { (k, v) -> profileRowIsBad(k, v) }

    /**
     * The issue body, in GitHub markdown.
     *
     * Written to be read top-down and answer the obvious follow-ups without a reply: what he said,
     * what state the app was in, what it covered recently, and where in the code it happened. The
     * sections are always present — an absent section and an empty one look identical in an issue
     * and mean opposite things, which has already cost one round trip.
     */
    fun body(): String = writtenWhen() + whatLooksWrong() + when {
        isProfile -> profileBody()
        isOutage -> outageBody()
        isOngoing -> ongoingBody()
        isWeekly -> weeklyBody()
        else -> faultBody()
    } + selfKnowledge() + outageHistory()

    /**
     * The shortest verdict that fits in a title, or null when the week was clean.
     *
     * Reads the stored health lines rather than re-deciding anything: the summary is written by
     * the phone and read weeks later, and re-running today's thresholds over an old week would
     * quietly rewrite history.
     */
    /**
     * The worst thing the phone's own health checks found, as plain text for a title.
     *
     * **One extraction, because there were three.** The weekly verdict, the typed-note title and
     * (now) the profile title all answer "what is the single worst thing on this report", and the
     * markdown-stripping was written out separately each time. Three copies of one rule is the
     * shape that has cost this project more findings than any other — and here the third copy
     * was the one that did not exist, which is how a `profile OK` title came to sit above a cross.
     */
    private fun worstProblem(): String? = HealthFacts.problemLines(healthFacts)
        .firstOrNull()?.substringAfter("**")?.substringBefore("**")?.trim()

    /**
     * The weekly summary — **the only report that is filed when nothing is wrong.**
     *
     * It exists to make silence mean something. Every other shape arrives only on trouble, so a
     * quiet tracker was indistinguishable from a broken delivery route, and in August 2026 that
     * ambiguity hid a dead route for five days while three releases of stoppage detection sent
     * nothing into it. A weekly heartbeat turns "nothing arrived" into a fact rather than a hope.
     *
     * Deliberately short. Nobody should have to read this one: the title carries the verdict, and
     * the sections that follow are the same ones every other report has.
     */
    private fun weeklyBody(): String = buildString {
        appendLine("### The week")
        appendLine()
        val skipped = context["weeksSkipped"]?.toIntOrNull() ?: 0
        if (skipped > 0) {
            // Said plainly rather than hidden: a summary is only filed when the app is opened, so
            // a gap means "he did not open it" OR "the route was down", and pretending otherwise
            // would recreate the exact ambiguity this report exists to remove.
            appendLine("⚠️ **$skipped week(s) produced no summary.** Either the app was not opened")
            appendLine("in them, or nothing sent was getting through. This one arriving says the")
            appendLine("route works now; it says nothing about which of the two it was.")
            appendLine()
        }
        appendLine("| | |")
        appendLine("|---|---|")
        appendLine("| Week of | ${context["weekOf"] ?: "?"} |")
        appendLine("| Device | $device |")
        appendLine("| Version | $appVersion ($flavor) |")
        appendLine()
        appendLine("Nothing here needs a reply. It is filed so that a week with **no** summary is")
        appendLine("a signal rather than a silence — which is the failure this whole shape exists")
        appendLine("to make visible. The verdict is in the title; the detail is below.")
    }

    /**
     * When the phone wrote this, by its own clock — the issue's date is when it ARRIVED, and a queued
     * report has arrived six days late (invariant 93). Nothing when an old report does not carry it.
     */
    private fun writtenWhen(): String {
        val date = context["localDate"] ?: return ""
        return "_Written on the phone on **$date at ${context["localTime"] ?: "?"}** (phone time)" +
            spaceTag.removePrefix(" · ").let { if (it.isEmpty()) "" else ", in the $it" } +
            ". The issue's own date is when it arrived._\n\n"
    }

    /**
     * **The finding, before anything else.**
     *
     * A report used to open on a 24-row alphabetical table in which the one alarming value was
     * indistinguishable from the choice of colour scheme, and the reader's first job was to work
     * out which row mattered. The owner's standard for this rewrite was a report so telling that
     * his own comment is optional — which means the first thing on the page has to be the answer,
     * not the evidence.
     *
     * Renders nothing at all when there are no health facts (an old queued report, or a build that
     * did not collect them) — but when there ARE facts and none of them is bad, it says so out
     * loud. A missing section and a clean bill of health must not look alike; that ambiguity is
     * the one `docs/BLOCKING_INVARIANTS.md` says already cost a whole round trip.
     */
    private fun whatLooksWrong(): String {
        if (healthFacts.isEmpty()) return ""
        val problems = HealthFacts.problemLines(healthFacts)
        return buildString {
            appendLine("### What looks wrong here")
            appendLine()
            if (problems.isEmpty()) {
                appendLine("**Nothing in the blocker's own numbers is wrong.** Every check it can")
                appendLine("run on itself came back healthy, so whatever prompted this report is")
                appendLine("not visible to the app — read the block log and the settings below.")
            } else {
                appendLine("Worst first. Each line is the app's own reading of itself, not a guess.")
                appendLine()
                problems.forEach { appendLine("- $it") }
            }
            appendLine()
        }
    }

    /**
     * Everything the blocker can say about itself, healthy lines included.
     *
     * The healthy ones earn their place for the same reason a clean device profile is still filed:
     * "the blocker is running, last thing it saw just now" is what makes the *absence* of a
     * complaint meaningful. Without them a report can only ever be read as a list of accusations.
     */
    private fun selfKnowledge(): String {
        if (healthFacts.isEmpty()) return ""
        return buildString {
            appendLine()
            appendLine("### What the blocker knows about itself")
            appendLine()
            appendLine("${HealthFacts.BAD} wrong · ${HealthFacts.OK} healthy · ${HealthFacts.PLAIN} a number, nobody's fault.")
            appendLine("Written by the phone at the moment of the report, in the order that matters.")
            appendLine()
            healthFacts.forEach { appendLine("- $it") }
        }
    }

    /**
     * Every stoppage this install has finished, appended to **whatever kind of report this is**.
     *
     * On an outage report it is the episode's own history; on a fault or a typed note it is the
     * context the sentence "it stopped working again" has never come with. One episode says what
     * the last stoppage cost. Only the list says whether they cluster after updates, land at one
     * time of day, or follow reboots — and that is the shape a cause has.
     *
     * Empty renders nothing rather than an empty heading: on a phone that has never lost blocking
     * the absence is the point, and a "(none)" block in every report would train the eye to skip
     * the section on the one where it fills up.
     */
    private fun outageHistory(): String = if (recentOutages.isEmpty()) "" else buildString {
        appendLine()
        appendLine("### Every stoppage on this install")
        appendLine()
        appendLine("Newest first, one line each. `deaf=true` was alive the whole time and stopped")
        appendLine("being spoken to; `deaf=false` was killed and never rebound. `after=` is what")
        appendLine("happened just before, `by=` is which check noticed, and `build=` is the")
        appendLine("build that was running — a run of one build is a regression, a spread is not.")
        appendLine("`backBy=` is what was running when blocking came back: **background** means it")
        appendLine("recovered with nobody looking, **app-opened** means it waited for the app to be")
        appendLine("opened. That difference is the whole of the recovery question.")
        appendLine()
        appendLine("⚠️ **`down=` does not mean the same thing on every line.** Only **rebound**")
        appendLine("(the watcher was bound again) and **heard-again** (it started being sent events")
        appendLine("again) are the app stopping its own clock at the moment blocking returned —")
        appendLine("those durations are real. **background**, **app-opened**, **glanced** and")
        appendLine("**boot** are something that came *looking*, mostly WorkManager jobs on a phone")
        appendLine("that throttles them, so those durations are the stoppage PLUS however long")
        appendLine("nothing happened to check. Read them as upper bounds and do not average the")
        appendLine("two kinds together.")
        appendLine()
        appendLine("**rebound-after-open** is timed by the watcher too, but it came within seconds")
        appendLine("of AppBlocker's own screen being opened by him, so it is NOT Android recovering")
        appendLine("alone. Never count it with **rebound**.")
        appendLine("**rebound-after-update** is the same for an AppBlocker update installed while it")
        appendLine("was down: installing replaced the process, and the new version's own start ended")
        appendLine("the stoppage. Whether blocking itself came back then depends on the update pause.")
        appendLine("**rebound-after-repair** is AppBlocker's own silent repair working: it switched")
        appendLine("its own Accessibility entry off and on, which is what makes this phone bind a")
        appendLine("killed watcher again. Timed by the watcher, and never Android recovering alone.")
        appendLine("⚠️ Plain **rebound** says WHEN the watcher was bound again, not WHO bound it.")
        appendLine("Android restarting it, him switching AppBlocker off and on, and him coming back")
        appendLine("from another space (a space switch binds every accessibility service afresh) look")
        appendLine("the same from inside the app. Never read it as Android recovering alone.")
        appendLine()
        appendLine("`killedBy=` is Android's own record of what closed the process, taken when the")
        appendLine("stoppage was noticed: the first death after the blocker's last sign of life.")
        appendLine("`none` means Android recorded no death (the deaf kind), `?` that it could not be")
        appendLine("asked, and `+earlier?` that its list was already full, so an earlier death may")
        appendLine("be missing. ⚠️ `used=` is counted from the last sign of life to the end. Where a")
        appendLine("line carries `usedWindow=`, the length beside it covers less than that (a")
        appendLine("restart came in between), so `used=` is NOT a share of `down=` or `off=`.")
        appendLine()
        appendLine("⚠️ `build=` is the build NUMBER, and it is one ahead of the 1.x version in")
        appendLine("this report's own heading: build 150 is version 1.149. They are not the same")
        appendLine("number, and reading them as the same names the wrong release.")
        appendLine()
        // Explained only where one appears, so the section does not grow a paragraph about a thing
        // most reports never contain.
        if (recentOutages.any { "SWITCHED-OFF" in it }) {
            appendLine("`SWITCHED-OFF` lines are a different failure: the accessibility switch itself")
            appendLine("read OFF, rather than ON with nothing running. They are not in any outage total.")
            appendLine("`how=` is the clue to who did it: **settings-open** means Settings was in front")
            appendLine("when the watcher was unbound (looks like a hand), **screen-off** and **elsewhere**")
            appendLine("mean it was not the toggle, and **not-running** means it went off while the")
            appendLine("blocker was not running — a restart that came back with it off. `guard=true`")
            appendLine("means the off-switch guard was up, so the accessibility page was being bounced.")
            appendLine("`off=` runs from the last sign of life until something saw the switch back on.")
            appendLine("`backBy=switched-back-on` means AppBlocker wrote the switch back on itself and")
            appendLine("the watcher was bound within two minutes (invariant 84) — not him, not the phone.")
            appendLine()
        }
        if (recentOutages.any { "  PAUSED  " in it }) {
            appendLine("`PAUSED` lines are blocking switched off by the after-update pause, waiting for")
            appendLine("Reactivate (invariant 91): the watcher running, the switch ON, nothing broken —")
            appendLine("and only the adult filter on. Not in any outage total. `used=` is the phone use")
            appendLine("that went unblocked; `backBy=reactivated` is the tap, **stopped** means the")
            appendLine("watcher died while paused and the stoppage line beside it takes over.")
            appendLine()
        }
        if (recentOutages.any { "  EXITED  " in it }) {
            appendLine("`EXITED` lines are not stoppages: they are **Android's own record of why")
            appendLine("AppBlocker's process ended**, read when this report was written. `reason=` is")
            appendLine("Android's category — **low-memory**, **freezer**, **user-requested** (Force stop,")
            appendLine("or a swipe from Recents), **other** (usually a manufacturer's own kill),")
            appendLine("**package-updated** (our own install). `sub=` is its detail — for **signaled**,")
            appendLine("the signal: `sig-9` is SIGKILL, the process killed outright; `sig-2` is the")
            appendLine("interrupt Xiaomi's storage refresh sends to anything holding a file open on")
            appendLine("shared storage. `was=` is how")
            appendLine("important Android thought the process was: **perceptible** or better means it")
            appendLine("died while still the blocker; **cached** or **empty** means it had already")
            appendLine("stopped being one and was only reclaimed. `rss=` is the memory it held at")
            appendLine("that moment. `note=` is the phone's own wording, with app names removed.")
            appendLine()
        }
        appendLine("```")
        recentOutages.forEach { appendLine(it) }
        appendLine("```")
    }

    /**
     * An outage's body: how long blocking was off, and the one field that says which of the three
     * suspected causes this was.
     *
     * Leads with the discriminator rather than the duration, because the duration is what the
     * owner feels and the discriminator is what can be acted on. The recent-blocks section stays —
     * unlike a profile, the entries either side of the gap are exactly what a reader wants.
     */
    /**
     * A report filed while blocking is still not working (invariant 91). Short on purpose: the
     * finding is the title, and the sections every report carries follow it.
     */
    private fun ongoingBody(): String = buildString {
        if (context["ongoingKind"] == OngoingReport.Kind.PAUSED) {
            appendLine("**Blocking is paused after an update, and nobody has tapped Reactivate.** The")
            appendLine("watcher is running and the switch reads ON, so nothing looks wrong on the")
            appendLine("phone — but only the adult filter is on. Each space pauses on its own; the")
            appendLine("pause in the space he is not looking at is the one that stays.")
        } else {
            appendLine("**Blocking is stopped RIGHT NOW, and the phone is being used.** The silent")
            appendLine("repair has not brought it back. This report is written mid-stoppage; the")
            appendLine("ordinary `STOPPED` report still follows when it ends.")
        }
        appendLine()
        appendLine("| | |")
        appendLine("|---|---|")
        appendLine("| Device | $device |")
        appendLine("| Android | SDK $androidSdk |")
        appendLine("| Version | $appVersion ($flavor) |")
        context.toSortedMap().forEach { (k, v) -> appendLine("| $k | `$v` |") }
        appendLine()
        appendLine("`ongoingMin` is how long it has lasted so far; `ongoingUsedMin` how much of that")
        appendLine("the phone was in use. Filed once per episode.")
        appendLine()
        appendLine("### Last blocks")
        appendLine()
        appendLine("```")
        if (recentBlocks.isEmpty()) {
            appendLine("(none recorded)")
        } else {
            recentBlocks.forEach { appendLine(it) }
        }
        appendLine("```")
    }

    private fun outageBody(): String = if (isSwitchOff) switchOffBody() else buildString {
        // The first sentence is the one that gets read, so it follows how the stoppage ended. Report
        // #131 opened "has now come back" above a table reading `protection PAUSED` (invariant 78).
        when (context["outageEnded"]) {
            "paused" -> {
                appendLine("**Blocking stopped, and the watcher is back — but blocking is not.** It is")
                appendLine("paused after an update and stays off until Reactivate is tapped. Nothing")
                appendLine("crashed — this is the failure that cannot report itself as a fault, so the")
                appendLine("app times it instead.")
            }
            "switched-off" -> {
                appendLine("**Blocking stopped, and then the accessibility switch was found OFF.** Nothing")
                appendLine("crashed — this is the failure that cannot report itself as a fault, so the")
                appendLine("app times it instead.")
            }
            else -> {
                appendLine("**Blocking stopped and has now come back.** Nothing crashed — this is the")
                appendLine("failure that cannot report itself as a fault, so the app times it instead.")
            }
        }
        appendLine("The phone was unprotected for the period below.")
        appendLine()
        appendLine("### Which failure this was")
        appendLine()
        if (context["outageDeaf"] == "true") {
            appendLine("`outageDeaf: true` — **our process was alive the whole time.** It was")
            appendLine("bound and simply stopped receiving events, so a battery manager killing")
            appendLine("the process is NOT the explanation here. Look at the watcher being")
            appendLine("dropped for being slow, or the framework failing to deliver.")
        } else {
            appendLine("`outageDeaf: false` — **the process died and was never rebound.** Android")
            appendLine("kept the accessibility switch reading ON, which is why nothing looked")
            appendLine("wrong. Check `outagePreceded`: `update` means our own install did it.")
        }
        appendLine()
        appendLine("### This outage")
        appendLine()
        appendLine("| | |")
        appendLine("|---|---|")
        appendLine("| Device | $device |")
        appendLine("| Android | SDK $androidSdk |")
        appendLine("| Version | $appVersion ($flavor) |")
        context.toSortedMap().forEach { (k, v) -> appendLine("| $k | `$v` |") }
        appendLine()
        appendLine("`outageMin` is how long it was down; `outageDetectMin` is how much of that")
        appendLine("passed before the app noticed — the second is the protection actually lost,")
        appendLine("and shortening it does not need the cause to be known.")
        appendLine()
        appendLine("`outageEnded` says how it stopped. Only **recovered** means blocking came back:")
        appendLine("**switched-off** is him doing the repair by hand, **paused** is the watcher back")
        appendLine("while an update pause keeps blocking off. Counting either as a recovery would")
        appendLine("flatter the app in the one log written to judge it.")
        appendLine()
        appendLine("### Blocks either side of the gap")
        appendLine()
        appendLine("Newest first. The useful part is the **hole**: the last cover before blocking")
        appendLine("stopped and the first one after it came back. Same format as a fault report.")
        appendLine()
        appendLine("```")
        if (recentBlocks.isEmpty()) {
            appendLine("(none recorded)")
        } else {
            recentBlocks.forEach { appendLine(it) }
        }
        appendLine("```")
    }

    /**
     * A switch-off's body (invariant 116). It must not borrow the outage body: that one opens on
     * `outageDeaf`, which on a switch-off describes a different, older episode.
     */
    private fun switchOffBody(): String = buildString {
        appendLine("**The Accessibility switch was found OFF, and the period is over.** This is not a")
        appendLine("stoppage with the switch on: the switch itself read off. Nothing crashed, so the")
        appendLine("app times it instead.")
        appendLine()
        appendLine("### This switch-off")
        appendLine()
        appendLine("| | |")
        appendLine("|---|---|")
        appendLine("| Device | $device |")
        appendLine("| Android | SDK $androidSdk |")
        appendLine("| Version | $appVersion ($flavor) |")
        context.toSortedMap().forEach { (k, v) -> appendLine("| $k | `$v` |") }
        appendLine()
        appendLine("`offMin` is how long the switch was off, from the blocker's last sign of life.")
        appendLine("`offHow` is the clue to who did it: **settings-open** looks like a hand,")
        appendLine("**not-running** means it went off while nothing of ours ran (a restart, or a")
        appendLine("force stop). `offEnded` **switched-back-on** is AppBlocker writing the switch")
        appendLine("back on itself. `offBlockedMin` is minutes in blocked apps during it. Any")
        appendLine("`outage*` key left in the table is a lifetime total, not this episode.")
        appendLine()
        appendLine("### Blocks either side of the gap")
        appendLine()
        appendLine("```")
        if (recentBlocks.isEmpty()) {
            appendLine("(none recorded)")
        } else {
            recentBlocks.forEach { appendLine(it) }
        }
        appendLine("```")
    }

    /**
     * A profile's body, which answers a different question from a fault's.
     *
     * A crash report asks "what went wrong"; this one asks "is what we assumed about this phone
     * true". So it leads with the verdict and the fix, and it does **not** carry the recent-blocks
     * or stack-frame sections — on a healthy phone those are empty, and an issue whose two biggest
     * sections say "(none)" reads as a broken report rather than a clean one.
     */
    private fun profileBody(): String = buildString {
        if (profileIsClean) {
            // ⚠️ **This sentence answers [profileIsClean]'s question, not the report's.** It read
            // "Nothing is wrong here", which was true while nothing could precede it — profiles
            // carried no health facts until v1.160. [body] now prepends [whatLooksWrong] to every
            // shape, so an unqualified all-clear sat two lines under a list of crosses. The scope
            // is the fix: [profileIsClean] and [profileRowIsBad] are correct and are untouched,
            // and "does this report have any ❌" is asked by calling the one
            // [HealthFacts.problemLines] this file already uses in three places — a fourth call,
            // not a fourth copy of the rule.
            appendLine("**Nothing the app assumed about this phone is wrong.** This is a")
            appendLine("**healthy phone reporting in** — it is worth an issue because it is")
            appendLine("evidence: a brand nobody owns, confirming that what the app assumed about")
            appendLine("it is actually true. Close it once `docs/DEVICE_MATRIX.md` has the row.")
            if (HealthFacts.problemLines(healthFacts).isNotEmpty()) {
                appendLine()
                appendLine("That verdict covers the **table below** and nothing else. The readings")
                appendLine("above are the blocker's own numbers and some of them are not healthy;")
                appendLine("both are true at once. A right guess about the handset does not make")
                appendLine("the phone well.")
            }
        } else {
            appendLine("**A guess about this phone is wrong, and blocking is weaker here because")
            appendLine("of it.** Nothing crashed and the owner of this phone cannot see it — that")
            appendLine("is what this report is for. The failing row is marked below.")
        }
        appendLine()
        appendLine("### This phone")
        appendLine()
        appendLine("| | |")
        appendLine("|---|---|")
        appendLine("| Device | $device |")
        appendLine("| Android | SDK $androidSdk |")
        appendLine("| Version | $appVersion ($flavor) |")
        context.toSortedMap().forEach { (k, v) ->
            appendLine("| $k | " + (if (profileRowIsBad(k, v)) "❌ `$v`" else "`$v`") + " |")
        }
        val todo = context.filter { (k, v) -> profileRowIsBad(k, v) }.keys
        val unproven = context["browsersClaimUnproven"].orEmpty()
            .takeIf { it.isNotBlank() && it != DeviceProfile.NONE }
        appendLine()
        appendLine("### What to do about it")
        appendLine()
        // ⚠️ **Only the rows that are actually wrong.** This used to print all three pieces of
        // guidance unconditionally, so a phone whose `uninstallGuard` read RECOGNISED was still
        // told "UNRECOGNISED — Strict Mode cannot stop an uninstall on this phone", directly under
        // a heading saying the phone was healthy. Every `profile OK` report contradicted itself,
        // and profile reports are most of them.
        if (todo.isEmpty() && unproven == null) {
            appendLine("Nothing. Every guess this app makes about this phone is right — which is")
            appendLine("the finding, and the only way that sentence ever gets written.")
        }
        if ("uninstallGuard" in todo) {
            appendLine("- `uninstallGuard` **UNRECOGNISED** — Strict Mode cannot stop an uninstall on")
            appendLine("  this phone. Add the `uninstallHandler` value to `GuardPackages.INSTALLERS`.")
        }
        if ("keepAlive" in todo) {
            appendLine("- `keepAlive` **NONE RESOLVED** — the keep-alive button opens the app's own")
            appendLine("  settings page while its label promises this brand's battery screen. Add the")
            appendLine("  real activity to this brand's `DeviceVendor` entry, and its package to")
            appendLine("  `<queries>` in AndroidManifest.xml.")
        }
        if (unproven != null) {
            appendLine("- `browsersClaimUnproven` — browsers we *claim* we can read the address bar in")
            appendLine("  and never have on this phone. Not a fault by itself; it is where the Mi")
            appendLine("  Browser bug lived for months, so it is where to look when a site block on")
            appendLine("  this brand does nothing.")
        }
    }

    /**
     * **One rule for "this row is wrong", asked by both the table and the advice.**
     *
     * They were two copies, and only the table's was ever applied — so the guidance below it
     * described failures the phone did not have. The same shape this file already carries a
     * warning about: a rule stated twice is a rule that will disagree with itself.
     */
    private fun profileRowIsBad(key: String, value: String): Boolean =
        (key == "uninstallGuard" && value == UninstallGuardVerdict.UNRECOGNISED.name) ||
            (key == "keepAlive" && value == DeviceProfile.UNRESOLVED)

    private fun faultBody(): String = buildString {
        // `isNotBlank`, not `!= null`. The text box is optional now, so an empty note is the
        // ordinary case rather than an impossible one — and quoting it produced a bare "> " above
        // every report he sent without typing, which reads as though something failed to load.
        if (!note.isNullOrBlank()) {
            appendLine("> $note".replace("\n", "\n> "))
            appendLine()
        }
        appendLine("### State")
        appendLine()
        appendLine("| | |")
        appendLine("|---|---|")
        appendLine("| Where | `$where` |")
        if (errorClass != null) appendLine("| Error | `$errorClass` |")
        appendLine("| Version | $appVersion ($flavor) |")
        appendLine("| Android | SDK $androidSdk |")
        appendLine("| Device | $device |")
        // Sorted, so the same fact is always on the same line across two reports and they can be
        // read side by side.
        context.toSortedMap().forEach { (k, v) -> appendLine("| $k | $v |") }
        appendLine()
        appendLine("### Recent blocks")
        appendLine()
        appendLine("Newest first. `why=` is the rule that raised it; `window=` is what was really")
        appendLine("on screen: `match` correct, `other` **the cover landed on the wrong app**,")
        appendLine("`blind` the tree was unreadable (we block anyway — not a fault), `n/a` no app.")
        appendLine("`ownUi=true` means it covered AppBlocker's own screen. Entries from before an")
        appendLine("update show `why=?` and never `other`, because the old format couldn't tell")
        appendLine("`other` and `blind` apart — that ambiguity is what this format replaced.")
        appendLine()
        appendLine("```")
        if (recentBlocks.isEmpty()) {
            appendLine("(none recorded — either no block screen has appeared since install,")
            appendLine(" or the block log itself is not working)")
        } else {
            recentBlocks.forEach { appendLine(it) }
        }
        appendLine("```")
        appendLine()
        appendLine("### Where in the code")
        appendLine()
        appendLine("```")
        if (frames.isEmpty()) {
            appendLine(
                if (errorClass == null) "(nothing — the owner sent this himself, it isn't a crash)"
                else "(no frames from our own package — the throw came from framework code)",
            )
        } else {
            frames.forEach { appendLine(it) }
        }
        appendLine("```")
    }

    /** The GitHub "create an issue" payload. */
    fun toJson(): String = JSONObject()
        .put("title", title())
        .put("body", body())
        .toString()

    companion object {

        /** Frames outside our own code are dropped: they are framework noise, and an OEM frame
         *  can name things we would rather not send. Capped so one deep recursion can't post a
         *  megabyte. */
        private const val OUR_PACKAGE = "com.appblocker"
        private const val MAX_FRAMES = 12

        /** A typed note is capped rather than rejected — a long one is still a real report, but
         *  an issue body is not a place for an essay pasted by accident. */
        private const val MAX_NOTE = 2000

        /**
         * The **only** context keys that may ever leave the device.
         *
         * Every one is a setting the owner chose or a count of events — "which layout", "is the
         * service on", "how many blocks today". None of them can hold content: not a keyword, not
         * a URL, not an app name, not a package name.
         *
         * This exists as a list rather than a convention because the caller that assembles the
         * map lives in the service layer where a `Context` is available, and it would be very easy
         * for a later change to add `"keyword" to lastBlockedWord` there and for nobody to notice.
         * Anything not named here is dropped, so that mistake fails safe instead of publishing.
         */
        val ALLOWED_CONTEXT_KEYS = setOf(
            // What the blocker DECLINED to do (SilenceLog) — plain counts, no package, no host,
            // no word. The report already carries what it blocked; without these it can say
            // nothing at all about the half the owner cannot see for himself.
            // What this phone is set up to block — counts and named settings only.
            "updatePaused",
            "ruleCount",
            // How many schedules exist on this phone. A count, no times and no app names.
            // Nothing knew whether the owner uses schedules at all, which is the first thing
            // worth knowing before spending a release on them.
            "scheduleCount",
            "lockouts",
            "browsersRead",
            "autoBlockNew",
            "pinSet",
            "quickSession",
            "dangerZone",
            "dangerStrikes",
            // The family DNS filter's STATE only — filtering / on-but-not-filtering / off /
            // can't-tell, and whether the guard is armed. Never the resolver's hostname and
            // never a thing it resolved: this layer sees every lookup the phone makes, so the
            // report says whether it is running and nothing whatsoever about what went through
            // it. (The key is "dnsFilter" and not something clearer on purpose - the allow-list
            // above rejects any key containing "name", which "privateDnsServerName" does.)
            "dnsFilter",
            "learnedCount",
            "deafSpells",
            "lateSkips",
            // The other half of `deafSpells`: how many of those silences the blocker came back
            // from on its own. Read the two together or neither means anything — a climbing
            // `deafSpells` beside a flat zero here says the booked return never fires and the
            // v1.153 fix is decoration. A count of our own decisions; nothing about what was on
            // screen when one was taken.
            "graceRecovers",
            "unreadyDecisions",
            "unreadyBlind",
            "blindLooks",
            "blindCovers",
            // How long blocks took to appear (BlockLatency) — a percentage, a total and a tail
            // count, and nothing about what was blocked. The report could describe every block
            // this phone raised and not one thing about how fast any of them arrived, which is
            // the only question the owner has actually asked twice.
            "blockSpeed",
            "blockSpeedToday",
            // Two counts of the app's own exit walk after a Shorts block: how often the reel was
            // confirmed shut before leaving, and how often it could not be. Says nothing about
            // what was watched — not a video id, not a channel, not a word. It exists because
            // whether BACK closes YouTube's reel is unknowable from here and has to be measured
            // on his phone.
            "shortsExit",
            // Invariants 125-126: counts of covers raised by the look after an unlock, and of
            // Recents visits recognised / with a card hidden / with a blocked name left uncovered.
            // Counts this app measured; no app name, no picture, nothing that was on the screen.
            "unlockCovers",
            "recents",
            // Where the boxes of a Recents card we failed to recognise were, in percent of the
            // screen. Numbers only: not which app, and nothing that was on the card.
            "recentsShape",
            // The watcher's own "can I still read the screen?" probe: a streak of consecutive
            // failures, and how many failures there have been in total. A count of a question the
            // app asked itself — it names nothing that was on the screen, only whether there was
            // one it could read. This is the number that says whether the fifteen-minute detector
            // is firing at all on his phone, which nothing else can answer.
            "probeStreak",
            // Whether `onDestroy` ever ran: an orderly unbind versus a process that vanished.
            // Two entirely different causes that look identical from outside, separated by one
            // boolean.
            "unbindSeen",
            // Which of the three detectors found the last outage — "unbound" / "probe" / "stale".
            // Without it a shorter detection gap cannot be attributed to anything.
            "outageDetectedBy",
            // How many times the alarm found WorkManager had stopped running. Every other
            // background check in this app is a WorkManager job, so this is the first number
            // anyone has had about whether that scheduler is reliable on his phone.
            "workerSilent",
            "layout",
            "theme",
            "serviceOn",
            "protection",
            "guard",
            // Which install this is: eight random characters, derived from nothing about the
            // device or the owner. Two installs were reporting from what looked like one phone
            // on 2 Sep 2026 and their histories were nothing alike; reading them as one phone
            // got the picture wrong for two days.
            "installId",
            // Which Xiaomi Space this copy lives in (`uid / 100000`, 0 = the main space). A
            // space that is not the active one is SUSPENDED, so the copy living there logs long
            // stretches of "not blocking" that are not failures at all. Without this the two
            // spaces' stoppages get read together, which both overstates the problem and hides
            // the real one. A small integer, and the same one for every user of that space.
            "space",
            "blocksToday",
            // The two adult switches, on or off: the words, and the site list (invariant 146).
            "adultPack",
            "adultList",
            "scanEverywhere",
            // How many apps he left out of "every app" (invariant 87). A count, never which ones:
            // the list names apps he uses, and the number alone says whether word scanning is
            // narrower than scanEverywhere suggests.
            "scanSkips",
            // "blockUnsupported" was here: whether "block unsupported browsers" was on. It is always
            // on now (invariant 130), so the field would say the same word every time. Reports from
            // 1.203 on don't carry it; on an older report it still means what it said.
            "overlayPermission",
            "usageAccess",
            // How many of the fields above failed to read. Present only when non-zero, so a
            // half-empty report announces itself instead of looking like a healthy quiet one.
            "fieldErrors",
            // on/off — whether the AI Coach is switched on in this space (invariant 148).
            "coach",
            // Why the coach last failed, as a [CoachError] name — QUOTA, OFFLINE, BAD_REPLY.
            // A category, like `protection`, never a message: Gemini's error bodies quote the
            // request back, and this app's requests carry usage figures and the conversation.
            "coachError",
            // The Gemini model id that last answered the coach (invariant 114). Our own string.
            "coachModel",
            // --- Is the watcher alive, and what has it been through? ---
            // Minutes since the watcher last saw ANY accessibility event. The single most telling
            // number in a report about blocking not happening: "switched on" and "still working"
            // are different facts, and this is the one that separates them.
            "lastEventMin",
            // How many errors the watcher swallowed and kept going, and the `where` tag of the
            // most recent — a literal chosen by our own code ("webScan", "watchdog"), never text
            // from the failure itself. ServiceHealth's stored string includes the exception's
            // message and must NEVER be reported; only the tag travels.
            // Whether the watcher is bound and RUNNING, as opposed to merely switched on
            // (`serviceOn`). The two disagree exactly when the phone has killed it while
            // Android's toggle still says on — a Second Space switch, an OEM battery manager —
            // and that disagreement is the whole diagnosis of "it says it's on and blocks
            // nothing". `foundDead` counts how many times that has happened on this install.
            "serviceRunning",
            "foundDead",
            // Checks that found another space in front and judged nothing (invariant 79): the
            // proof that the guard which silences Second Space visits ever fired. Our own integer.
            "awayChecks",
            // Returns from another space in which a check found the watcher not bound yet and waited
            // for Android rather than filing a stoppage (invariant 83). Our own integer.
            "returnWaits",
            // "12/2" — heartbeat nudges that found the watcher silent for three minutes, and how
            // many of those nudges threw. The inside view of `outageDeaf`: a climbing first number
            // is a watcher that keeps going deaf while running, a flat zero alongside outages is
            // one that is being killed outright. Two of our own integers, nothing from the phone.
            "revives",
            // "3/24" — nudges after which an event actually arrived, against nudges that
            // demonstrably changed nothing. `revives` only ever counted whether the re-post
            // threw, and read 67/0 on a phone losing hours of blocking; this is the number that
            // says whether the app's only self-repair repairs anything. A quiet screen is not
            // counted either way, so read it as "how often did it demonstrably work".
            "revivesHelped",
            "reboundWake",
            // "3/2/1/0" — AppBlocker switching its own Accessibility entry off and on to revive a
            // killed watcher: attempts, then the ones after which it was bound again, switched with no
            // rebind, and refused. Our integers (invariant 82).
            "selfToggle",
            // true/false — whether that repair may run at all: the permission only a computer can
            // give. Our boolean.
            "toggleGranted",
            // "2/2/0/0" — AppBlocker writing its own Accessibility entry back on after finding it
            // off: attempts, helped, no rebind, refused. Our integers (invariant 84).
            "selfEnable",
            // true/false — Notification access, the path Android restarts AppBlocker by after a
            // force stop (invariant 76).
            "notifAccess",
            // on/off/unknown — Xiaomi Autostart (app-op 10008), the other half of what restarts a
            // force-stopped AppBlocker; `unknown` off Xiaomi or where the read is refused
            // (invariant 109).
            "autostart",
            // Invariant 110: "Prevent uninstall" (device admin) on/off/unknown, and its two-day wait
            // as guarded/waiting/open. Our own switch states, no content.
            "admin", "uninstallUnlock",
            // How many times Android called onInterrupt on the watcher. Our own integer.
            "interrupts",
            // Foreground minutes since the watcher last saw anything, or `?` when usage access
            // never answered. **The number `protection`'s verdict actually turns on**: quiet is
            // only evidence when the phone was being used, and this is what separates four
            // unprotected hours from a phone left on a table. `?` is a third answer, not a zero.
            "usedMinutes",
            // Whether that verdict came from the bind grace rather than from evidence.
            "bindPending",
            // Age of THIS PROCESS in minutes, against `uptimeMin`'s whole-phone figure — a missing
            // watcher three seconds after a cold start has not died. `?` when the report took no
            // reading, which is not the same as a process that has just started.
            "processAgeMin",
            // Times the re-check found the watcher still gone: the phone killing our process
            // faster than the grace period can wait for it.
            "bindDeferrals",
            // Is blocking stopped **at this moment**. Every other outage key describes the last
            // finished episode, so a report written during a stoppage used to be unrecognisable.
            "outageNow",
            // The latency histogram uncollapsed, fastest bucket first ("3/8/40/12/2"). The summary
            // in `blockSpeed` can hold steady while the middle of the distribution drifts right.
            "speedBuckets",
            // Total minutes unprotected, and the worst single stoppage. The two headline numbers
            // about the owner's actual complaint, shown on his screen and never sent until now.
            "outageTotalMin",
            "outageWorstMin",
            "outageTimedMin",
            "outageTimedCount",
            "outageUsedMin",
            "outageUsedCount",
            "bootHeard",
            "bootsMissed",
            // Minutes since the background scheduler last ran — the live gap, against
            // `workerSilent`'s lifetime count. `?` when it has never been seen to run at all.
            "workerSilentMin",
            // ⚠️ The reporter describing its own channel: reports written but not delivered, and
            // how many more may go today. A backlog visible on arrival is the only way a report
            // can say "the ones before me did not get through".
            "reportQueue",
            // --- the owner's configuration, as counts (never rows) ---
            // Gathered from Room, and ONLY for the report shapes that are not on the error path —
            // see BugReportSender.ruleCounts. `limits` is the one that earns its place: "it didn't
            // block X" is the commonest report and "the rule existed, the allowance had not run
            // out" is the commonest innocent answer, which no report could tell from a real fault.
            "ruleBlocked",
            "ruleAllowed",
            "limits",
            "schedules",
            // How many entries the text filter holds. Named for the count, not for what is
            // counted: `wordCount` tripped the allow-list's own tripwire for keys that sound like
            // content, and the right answer to that is a better name, never an exception.
            "filterEntries",
            "healthErrors",
            "lastErrorWhere",
            // Minutes since the last swallowed error, so a count stops meaning the same thing
            // whether it happened months ago or during the thing being reported. Our own integer.
            "lastErrorMin",
            // Minutes since the watcher was last known alive, against `lastEventMin`'s "last time
            // it heard anything". A quiet hour with a fresh heartbeat is a phone nobody is using;
            // a quiet hour with a stale one is the failure. Our own integer, or `never`.
            "aliveMin",
            // Android's persistent boot sequence number — how many times this phone has restarted,
            // not when or why. Reboots are invisible in every other field, and half the outage
            // hypotheses are about what a restart does. `-1` means unreadable (see [DeviceBoot]).
            "boots",
            // Minutes since the phone booted. Separates "the service never started after a
            // reboot" from "it died an hour ago", which look identical in every other field.
            "uptimeMin",
            // The phone's own clock, HH:mm. Half the schedule questions are really "what time was
            // it there?", and the issue's own timestamp is when the report was SENT — which for a
            // queued report can be hours later.
            "localTime",
            // The phone's own day, `Thu 2026-10-22` (invariant 93): with `localTime` it says when
            // the report was WRITTEN, which for a queued one can be days before it was sent.
            "localDate",
            // Minutes in apps on his block list during a stoppage — finished or still going on
            // (invariant 93). A count only; which app it was is never sent.
            "outageBlockedMin",
            "ongoingBlockedMin",
            // Whether the phone is exempt from battery optimisation. The app asks for this
            // explicitly because OEM battery managers are the usual cause of a dead watcher.
            "batteryFree",
            // Enforcement state at the moment of the report.
            "quickPaused",
            "allowlist",
            // What the suggestions card last showed (invariant 117): counts and our own words, e.g.
            // `2/0 fallback`; `never` when it has never been drawn on this install.
            "suggest",
            // When he pressed Send, in whole seconds. **[dedupeKey] reads this** — it is what makes
            // one send different from the next now that the text box is optional and two blank
            // reports are otherwise identical. Load-bearing, not descriptive; see `outageAt`.
            "noteAt",
            // The calendar week a summary covers, e.g. "2026-W35". **[dedupeKey] reads this** —
            // it is what makes a week's summary arrive once. Load-bearing, like `outageAt`.
            "weekOf",
            // How many weeks in a row produced no summary. A gap means the app was not opened, or
            // nothing was getting through; the number says how big the gap was without claiming
            // which of the two it was.
            "weeksSkipped",
            // Which of the three chips he tapped in the report box, or absent. One of our own
            // literals, never anything he typed — the chips exist so a report can say which of
            // sixty logged covers to look at without him having to describe it.
            "reportKind",
            // --- The outage that just ended (see [OutageLog]) ---
            // When the episode began, in whole seconds. **[dedupeKey] reads this**, which makes it
            // the one key here that is load-bearing rather than descriptive: without it every
            // outage keys as `outage:`, the queue calls the second one a duplicate of the first,
            // and the app can report exactly one stoppage for the life of the install. It was
            // missing from this list for three releases, and no outage report has ever arrived to
            // contradict that. `two stoppages are two reports` is the test.
            "outageAt",
            // `foundDead` above counts outages; these describe one. How long blocking was down,
            // and how much of that passed before the app noticed — the second is the protection
            // actually lost, and the two are different questions.
            "outageMin",
            "outageDetectMin",
            // Whether our process outlived the last event it saw. THE discriminator: false means
            // the process was killed and never rebound, true means it was running the whole time
            // and Android stopped delivering to it. Different causes, different fixes.
            "outageDeaf",
            // What had just happened — `update`, `boot` or `nothing`. One of our own three
            // literals, never a package or a version string.
            "outagePreceded",
            // How it stopped — `recovered`, `switched-off` or `paused`. Only the first means
            // blocking came back; without this the other two read as recoveries and flatter the
            // app in the one log written to judge it. Again one of our own literals.
            "outageEnded",
            // How many outages this install has finished, so one report carries the rate as well
            // as the episode.
            "outageCount",
            // --- A switch-off that just ended (`reportSwitchOff`, invariants 103 + 116) ---
            // Missing from this list until 29 Nov 2026, so every switch-off report arrived without
            // a single fact about itself. Our own minutes and literals only.
            "offMin",
            "offHow",
            "offKilledBy",
            "offEnded",
            "offBlockedMin",
            // --- A stoppage or pause still going on (see [OngoingReport], invariant 91) ---
            // `stopped` or `paused`, one of our own two literals.
            "ongoingKind",
            // When the episode began, in whole seconds. **[dedupeKey] reads this** — load-bearing
            // like `outageAt`: it is what files the mid-episode report once per episode.
            "ongoingAt",
            // How long it has lasted so far, and how many of those minutes the phone was in use.
            "ongoingMin",
            "ongoingUsedMin",
            // Lifetime totals of the after-update pause (PauseLog): count, minutes, minutes of use.
            "pauseCount",
            "pauseTotalMin",
            "pauseUsedMin",
        )

        /**
         * The device-profile keys, allowed the same way but measured with a longer ruler.
         *
         * **Why these get their own set instead of joining the one above.** Everything in
         * [ALLOWED_CONTEXT_KEYS] is a setting or a count, so 24 characters is generous and a long
         * value there is genuine evidence that something unintended got in. These are package
         * names and joined lists — `com.sec.android.app.sbrowser` is 28 characters on its own — so
         * the same cap would silently shred the exact field the report was sent for.
         *
         * The longer cap is safe **for these keys specifically**, and the argument is about where
         * the values come from rather than how they look: every one is assembled in
         * [DeviceProfile] by joining this app's *own constants* — `KNOWN_BROWSERS`, `DeviceVendor`
         * components, enum names — or by resolving an intent built from our own package name.
         * None of them reads a keyword, a URL, an app the owner chose, or anything on screen. A
         * value here cannot be long *because of something the user did*, which is the property
         * the 24-character cap was standing in for.
         */
        /** The [where] tag that marks a report as a device profile rather than a fault. */
        const val PROFILE_WHERE = "device-profile"

        /**
         * The [where] tag that marks a report as a finished outage.
         *
         * A third shape for the same reason the profile needed a second one: blocking stopping is
         * not a fault Android can see. Nothing throws, so [fromThrowable] never fires; the owner
         * has to be looking to file a note. The failure that costs the most was the one least able
         * to report itself.
         */
        const val OUTAGE_WHERE = "outage"

        /** The [where] tag for a report filed while blocking is still not working — see
         *  [OngoingReport]. A fifth shape because the other four are all written after the fact. */
        const val ONGOING_WHERE = "ongoing"

        /** The [where] tag for a report the owner typed and sent himself — see [fromNote]. */
        const val OWNER_WHERE = "owner"

        /**
         * The [where] tag for the weekly health summary.
         *
         * A fourth shape, and the only one that is filed when **nothing is wrong**. Its value is
         * not what it says on any given week — it is that its absence starts to mean something.
         * Every other report shape arrives only when there is trouble, so a quiet tracker and a
         * dead delivery route look exactly alike, which is the trap that cost five days in
         * August 2026: three releases of stoppage detection sent nothing, and nothing could say
         * whether that was good news or a broken pipe.
         */
        const val WEEKLY_WHERE = "weekly"

        val PROFILE_CONTEXT_KEYS = setOf(
            "brand",
            "uninstallHandler",
            "uninstallGuard",
            "keepAlive",
            // Which screen "Grant" actually lands on, on this phone. The setup guide's per-brand
            // menu paths were written from knowledge rather than measurement; this is how phones
            // we will never own report the truth back.
            "accessibilityScreen",
            "browsersKnown",
            "browsersClaimedReadable",
            "browsersClaimUnproven",
        )

        /** Values are short by nature (an id, a boolean, a count); anything long is a sign
         *  something unintended got in, so it is truncated as well as key-filtered. */
        private const val MAX_CONTEXT_VALUE = 24

        /** Long enough for a joined list of package names, and still a ceiling. */
        private const val MAX_PROFILE_VALUE = 240

        /**
         * The ruler for a value that is **composed** rather than counted.
         *
         * `blockSpeed` was a count until v1.161 gave it the bracketed per-path split the release
         * was built around - and the 24-character cap cut that split off mid-word (`1 slow (inst`)
         * on every report carrying one, so the half of the number a verdict may actually be read
         * from never left the phone. The cap was not wrong; the premise written above it was, from
         * the moment a key on that list stopped being a setting or a count.
         *
         * The longer ruler is safe **for these keys specifically**, by the same argument as the
         * profile set and for the same reason: every character is either a digit this app measured
         * or an enum name it declares itself ([com.appblocker.data.BlockLatency.Path]). No keyword,
         * host, app name or screen text can reach one, so a value here cannot be long *because of
         * something the owner did*, which is the property the 24-character cap stands in for.
         */
        private const val MAX_MEASURED_VALUE = 120

        /**
         * The keys measured with [MAX_MEASURED_VALUE]. Every entry must also be on
         * [ALLOWED_CONTEXT_KEYS] - this set widens a ruler, it never admits a key.
         */
        val MEASURED_CONTEXT_KEYS = setOf(
            "blockSpeed",
            // Android's exit reason + our importance literal, e.g.
            // `user-requested:force-stop@fg-service` (36): cut at 24 it lost the very word that names it.
            "offKilledBy",
            // Three counts and their labels: 22 characters by Christmas 2026, so the next hundred
            // visits would have cut the last label off.
            "recents",
            // Up to six boxes of four percentages (RecentsScreen.shapeOf).
            "recentsShape",
        )

        /**
         * The keys every report carries about the LAST OUTAGE ON RECORD. A switch-off report must
         * not carry them (invariant 116): beside its own `off*` keys they read as this episode.
         */
        val LAST_OUTAGE_EPISODE_KEYS = setOf(
            "outageMin", "outageDetectMin", "outageDeaf", "outagePreceded", "outageDetectedBy",
        )

        /**
         * Drops every key not on [ALLOWED_CONTEXT_KEYS] or [PROFILE_CONTEXT_KEYS] and truncates
         * what remains. The one function standing between "a helpful diagnostic" and "an
         * accidental leak".
         */
        fun sanitizeContext(raw: Map<String, String>): Map<String, String> = raw
            .filterKeys { it in ALLOWED_CONTEXT_KEYS || it in PROFILE_CONTEXT_KEYS }
            .mapValues { (k, v) ->
                val cap = when {
                    k in PROFILE_CONTEXT_KEYS -> MAX_PROFILE_VALUE
                    k in MEASURED_CONTEXT_KEYS -> MAX_MEASURED_VALUE
                    else -> MAX_CONTEXT_VALUE
                }
                v.replace('\n', ' ').trim().take(cap)
            }

        /**
         * Builds a report from a throwable, taking **only** the class name and our own frames.
         * [t]'s message is never read; see the class KDoc for why that is not an oversight.
         */
        fun fromThrowable(
            where: String,
            t: Throwable,
            appVersion: String,
            flavor: String,
            androidSdk: Int,
            device: String,
            context: Map<String, String> = emptyMap(),
            recentBlocks: List<String> = emptyList(),
            recentOutages: List<String> = emptyList(),
            healthFacts: List<String> = emptyList(),
        ) = BugReport(
            where = where,
            errorClass = t.javaClass.name.substringAfterLast('.'),
            frames = ourFrames(t),
            note = null,
            appVersion = appVersion,
            flavor = flavor,
            androidSdk = androidSdk,
            device = device,
            context = sanitizeContext(context),
            recentBlocks = recentBlocks,
            recentOutages = recentOutages,
            healthFacts = healthFacts,
        )

        /** Builds a report the owner typed himself. */
        fun fromNote(
            note: String,
            appVersion: String,
            flavor: String,
            androidSdk: Int,
            device: String,
            context: Map<String, String> = emptyMap(),
            recentBlocks: List<String> = emptyList(),
            recentOutages: List<String> = emptyList(),
            healthFacts: List<String> = emptyList(),
        ) = BugReport(
            where = OWNER_WHERE,
            errorClass = null,
            frames = emptyList(),
            note = note.trim().take(MAX_NOTE),
            appVersion = appVersion,
            flavor = flavor,
            androidSdk = androidSdk,
            device = device,
            context = sanitizeContext(context),
            recentBlocks = recentBlocks,
            recentOutages = recentOutages,
            healthFacts = healthFacts,
        )

        /**
         * The key a profile for this phone and build **will** have, without building one.
         *
         * ⚠️ **[dedupeKey] calls this rather than spelling the format again**, so a caller that
         * asks the queue in advance — see `BugReportQueue.alreadyHave` — cannot drift from the
         * answer the queue will actually give. It exists because a profile is filed on every app
         * resume and is expensive to construct: its health facts take the usage-stream walk, and
         * `enqueue` can only refuse something that has already been built.
         */
        fun profileKey(device: String, appVersion: String): String = "profile:$device|$appVersion"

        /**
         * A report about the phone itself, sent **whether or not anything is wrong**.
         *
         * No frames and no recent blocks by construction: there is no failure to locate, and a
         * profile is about the hardware rather than about anything the owner did. That also keeps
         * this the one report shape that carries nothing the user generated at all.
         */
        fun fromProfile(
            appVersion: String,
            flavor: String,
            androidSdk: Int,
            device: String,
            context: Map<String, String>,
            /**
             * The blocker's verdict on itself, as on every other shape.
             *
             * A profile is filed **once per phone per build, on the first open after an update**,
             * which makes it the earliest thing to arrive from a new version and often the only
             * thing to arrive at all when something is wrong. Leaving it as the one report with no
             * "what looks wrong here" made the shape we depend on most the least informative — and
             * it is where the delivery verdicts now live, which is exactly what explains a phone
             * that cannot reach its own server.
             */
            healthFacts: List<String> = emptyList(),
        ) = BugReport(
            where = PROFILE_WHERE,
            errorClass = null,
            frames = emptyList(),
            note = null,
            appVersion = appVersion,
            flavor = flavor,
            androidSdk = androidSdk,
            device = device,
            context = sanitizeContext(context),
            recentBlocks = emptyList(),
            healthFacts = healthFacts,
        )

        /**
         * A report about an outage that has **ended** — see [OutageLog].
         *
         * Keeps the recent blocks, unlike a profile: the entries either side of the gap are the
         * closest thing there is to a witness. No frames, because nothing threw — that is the
         * whole difficulty this shape exists to work around.
         */
        /**
         * The weekly health summary — see [WEEKLY_WHERE].
         *
         * Carries the health lines and the stoppage history like any other report, and no block
         * log: the week's covers are not what this is for, and sixty lines would bury the one
         * fact it exists to deliver.
         */
        fun fromWeekly(
            appVersion: String,
            flavor: String,
            androidSdk: Int,
            device: String,
            context: Map<String, String>,
            recentOutages: List<String> = emptyList(),
            healthFacts: List<String> = emptyList(),
        ) = BugReport(
            where = WEEKLY_WHERE,
            errorClass = null,
            frames = emptyList(),
            note = null,
            appVersion = appVersion,
            flavor = flavor,
            androidSdk = androidSdk,
            device = device,
            context = sanitizeContext(context),
            recentBlocks = emptyList(),
            recentOutages = recentOutages,
            healthFacts = healthFacts,
        )

        fun fromOutage(
            appVersion: String,
            flavor: String,
            androidSdk: Int,
            device: String,
            context: Map<String, String>,
            recentBlocks: List<String>,
            recentOutages: List<String> = emptyList(),
            healthFacts: List<String> = emptyList(),
        ) = BugReport(
            where = OUTAGE_WHERE,
            errorClass = null,
            frames = emptyList(),
            note = null,
            appVersion = appVersion,
            flavor = flavor,
            androidSdk = androidSdk,
            device = device,
            context = sanitizeContext(context),
            recentBlocks = recentBlocks,
            recentOutages = recentOutages,
            healthFacts = healthFacts,
        )

        /** A stoppage or pause still going on — see [OngoingReport]. */
        fun fromOngoing(
            appVersion: String,
            flavor: String,
            androidSdk: Int,
            device: String,
            context: Map<String, String>,
            recentBlocks: List<String>,
            recentOutages: List<String> = emptyList(),
            healthFacts: List<String> = emptyList(),
        ) = BugReport(
            where = ONGOING_WHERE,
            errorClass = null,
            frames = emptyList(),
            note = null,
            appVersion = appVersion,
            flavor = flavor,
            androidSdk = androidSdk,
            device = device,
            context = sanitizeContext(context),
            recentBlocks = recentBlocks,
            recentOutages = recentOutages,
            healthFacts = healthFacts,
        )

        /**
         * Our own stack frames, as `Class.method:line`.
         *
         * Walks the cause chain because the useful frame is often in the cause, but reads only
         * class/method/line — never a message, at any depth.
         */
        internal fun ourFrames(t: Throwable): List<String> {
            val out = mutableListOf<String>()
            var current: Throwable? = t
            var depth = 0
            while (current != null && depth < 5 && out.size < MAX_FRAMES) {
                current.stackTrace.forEach { f ->
                    if (out.size < MAX_FRAMES && f.className.startsWith(OUR_PACKAGE)) {
                        out += "${f.className.substringAfterLast('.')}.${f.methodName}:${f.lineNumber}"
                    }
                }
                current = current.cause?.takeIf { it !== current }
                depth++
            }
            return out
        }
    }
}
