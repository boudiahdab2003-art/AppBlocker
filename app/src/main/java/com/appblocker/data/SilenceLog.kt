package com.appblocker.data

import android.content.Context
import com.appblocker.service.CoverGate

/**
 * What the blocker **declined to do**, which until now nothing in this app measured.
 *
 * **Every other instrument here records a success.** Blocked opens, minutes reclaimed, the attempt
 * counter, `BlockLog` — all of them are lists of covers that went up. The moments the watcher
 * decided *not* to cover something left no trace at all: two of the three declines wrote a line
 * only under `BlockerAccessibilityService.DEBUG`, which is false in every build the owner has ever
 * run, and the third was a bare `return`.
 *
 * That is why the eight-second dismiss-grace hole (invariant 20) survived from v1.135 to 26 Aug
 * 2026 and was found by the owner relapsing through it. `docs/BLOCKING_INVARIANTS.md` says at the
 * top that **under-blocking is invisible to him** — he notices a cover that should not be there,
 * never one that never came — and then gave him no dial that could have shown it. A count of
 * "the blocker went quiet while you were still in the app" would have been screaming for months.
 *
 * It follows the reasoning already used for the device profile reports: **the healthy ones are
 * filed too, because that is what makes silence mean something.** A zero here is information.
 *
 * **Counts only — never what was on screen.** No package, no host, no word. Same rule as
 * [BlockLog], and for the same reason: this travels in a bug report.
 */
object SilenceLog {

    private const val PREFS = "silence_log"

    /**
     * Whether a decline this long after a dismissal is the *suspicious* kind.
     *
     * [CoverGate.DISMISS_GRACE_MS] is unconditional and short, and absorbing the departing
     * screen's stragglers is exactly what it is for — declines inside it are the mechanism
     * working. Past it, the only thing still suppressing is the long "the app is stuck on screen"
     * extension, and a decline there means the watcher stayed quiet while the user was sitting in
     * the app it had just covered. That is the half worth counting.
     */
    fun isLate(sinceDismissMs: Long): Boolean = sinceDismissMs >= CoverGate.DISMISS_GRACE_MS

    /** One counter's today/total pair. */
    data class Count(val today: Int, val total: Int)

    /** Dismissals after which the watcher went quiet past the short grace — the shape of a
     *  cover that should have been raised and was not. */
    const val DEAF_DISMISSALS = "deaf_dismissals"

    /** Individual declines past the short grace. Context for [DEAF_DISMISSALS]: one deaf
     *  dismissal that declined forty times is a page the user was actively reading. */
    const val LATE_DECLINES = "late_declines"

    /** Binds during which a blocking decision had to be made before the rules had loaded.
     *  Non-zero means the window invariant 11's update is about is real on this phone.
     *
     *  ⚠️ **On its own this is a number, not a fault.** Four snapshots answer inside that window,
     *  so entering it is ordinary on a phone whose watcher is restarted often. [UNREADY_BLIND] is
     *  the half that is actually wrong. Reported as a failure until 5 Sep 2026, where it sat at
     *  the top of "what looks wrong here" on a phone with nothing wrong with it. */
    const val UNREADY_DECISIONS = "unready_decisions"

    /**
     * **Decisions taken in that window with no fallback to take them from.**
     *
     * [UNREADY_DECISIONS] counts entering the window; this counts entering it blind — `rules` had
     * not arrived *and* [RuleSnapshot]'s copy had never been stored, so "this app is not blocked"
     * was not an answer, it was a shrug. That is the only version of this window that loses
     * blocking, and it is the one worth a red mark.
     *
     * Zero is the expected reading. A non-zero one means the snapshot is not surviving to the
     * moment it is needed — check [Snapshots] first, since before 5 Sep 2026 the snapshot was
     * written only while the watcher was alive.
     *
     * ⚠️ Stored under a new name since 1.212. The old count took a stored copy that *was* empty for
     * one that was missing, so a space with nothing blocked in it yet led every report of its own
     * with nine losses that never happened, for good. Those nine cannot be told apart from real
     * ones, so they are left behind rather than carried over.
     */
    const val UNREADY_BLIND = "unready_unsaved"

    /**
     * **Times the blocker decided what to cover without being told anything.**
     *
     * The count of the second pair of eyes doing its job: a silence spell was running, the screen
     * was lit and unlocked, and the app asked Android what was in front instead of waiting for an
     * event that was not coming. Every one of these is a moment that used to be unprotected on a
     * phone reporting itself healthy.
     *
     * Read against `deafSpells`. A climbing deaf count with a flat zero here means the fallback
     * never runs and is decoration — the lesson `revives` taught, reporting 67 successes out of 67
     * for weeks while the fault it treated carried on.
     */
    const val BLIND_LOOKS = "blind_looks"

    /**
     * **Covers actually raised by that look** — the half that says whether it protects anything.
     *
     * ⚠️ [BLIND_LOOKS] counts the fallback *running*, which it does once a minute for as long as a
     * silence spell lasts, whether or not there was anything to block. Read alone it climbs on a
     * phone the net has never once helped, and it was written down as the acceptance test for the
     * whole fix before anybody noticed that.
     *
     * Which is `revives` again, in the counter built to judge the replacement for `revives`: 67
     * successes out of 67 while the fault it treated carried on for weeks. **A remedy may not
     * count its own attempts as its results.** So this counts the outcome — a cover that was not
     * up before the blind decision and was after it — and the pair is read together or not at all.
     */
    const val BLIND_COVERS = "blind_covers"



    /**
     * **Covers restored by the re-check booked when the grace turned one away.**
     *
     * The counter that says whether closing the deaf spell actually did anything. [DEAF_DISMISSALS]
     * counts the silences; this counts the returns from them, and the pair is only readable
     * together — a climbing deaf count beside a flat zero here means the booking never fires and
     * the fix is decoration. The lesson is `revives`, which reported 67 successes out of 67 for
     * weeks while the fault it treated carried on.
     */
    const val GRACE_RECOVERS = "grace_recovers"

    /**
     * Shorts dismissals where the reel was **confirmed shut** before leaving YouTube.
     *
     * Paired with [SHORTS_EXIT_BLIND], this is the only evidence anyone will ever have that BACK
     * actually closes the player on his phone. It cannot be tested here: whether YouTube's reel
     * pops on BACK, and whether a floating window results, are facts about a real build of a real
     * app on a real device. So the app measures instead of assuming — the same reasoning as
     * [com.appblocker.data.BlockLatency], and the same reason this file exists at all.
     */
    const val SHORTS_EXIT_CLOSED = "shorts_exit_closed"

    /** Shorts dismissals where the close could not be confirmed, so the walk pressed nothing and
     *  handed the player back to its scan. A high count here against a low [SHORTS_EXIT_CLOSED]
     *  means the reel markers or the BACK behaviour have moved and the exit needs re-reading. */
    const val SHORTS_EXIT_BLIND = "shorts_exit_blind"

    /**
     * **Covers raised by the look right after an unlock** (invariant 125) — a blocked app that was
     * still open under its cover when the screen went off, and would have stayed uncovered after
     * the unlock until it sent an event of its own. The outcome, not the attempt: a look that found
     * nothing to cover counts nothing. Zero for weeks means that gap was never real on this phone.
     */
    const val UNLOCK_COVERS = "unlock_covers"

    /**
     * **Visits to Recents the app recognised** (invariant 126), HyperOS only. ⚠️ Zero on his phone
     * after a few days of use means the marker [com.appblocker.service.RecentsScreen] looks for is
     * not there, and the Recents cover has never once run — read this before the other two.
     */
    const val RECENTS_SEEN = "recents_seen"

    /** Visits in which at least one card's picture was hidden. */
    const val RECENTS_HID = "recents_hid"

    /** Visits in which a blocked app's name was found with no card shape around it: the launcher's
     *  layout is not what [com.appblocker.service.RecentsScreen.judge] expects, and that card was
     *  shown. Anything but zero is a fault to look at, and [recentsShape] says what it looked like.
     *
     *  ⚠️ Until 1.212 this also counted every card the edge of the screen had cut off, which on his
     *  phone was 26 visits by 21 Dec 2026: read what it has grown by, not the total. */
    const val RECENTS_ODD = "recents_odd"

    val KINDS = listOf(
        DEAF_DISMISSALS, LATE_DECLINES, UNREADY_DECISIONS, UNREADY_BLIND, BLIND_LOOKS,
        BLIND_COVERS,
        SHORTS_EXIT_CLOSED, SHORTS_EXIT_BLIND, GRACE_RECOVERS,
        UNLOCK_COVERS, RECENTS_SEEN, RECENTS_HID, RECENTS_ODD,
    )

    fun get(context: Context, kind: String): Count {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = todayStamp()
        val todayCount =
            if (prefs.getInt("day_$kind", -1) == today) prefs.getInt("today_$kind", 0) else 0
        return Count(todayCount, prefs.getInt("total_$kind", 0))
    }

    /** Wrapped by every caller: this runs on the watcher's hot path, and a counter is never
     *  worth failing a block for. */
    fun record(context: Context, kind: String) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val today = todayStamp()
            val storedDay = prefs.getInt("day_$kind", -1)
            prefs.edit()
                .putInt("total_$kind", prefs.getInt("total_$kind", 0) + 1)
                .putInt("today_$kind", if (storedDay == today) prefs.getInt("today_$kind", 0) + 1 else 1)
                .putInt("day_$kind", today)
                .apply()
        }
    }

    /** Where the boxes were the last time [RECENTS_ODD] was counted
     *  ([com.appblocker.service.RecentsScreen.shapeOf]): percentages of the screen, nothing else. */
    fun noteRecentsShape(context: Context, shape: String) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_RECENTS_SHAPE, shape).apply()
        }
    }

    fun recentsShape(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RECENTS_SHAPE, null)

    private const val KEY_RECENTS_SHAPE = "recents_shape"

    /** One line per counter for the diagnostics screen and the bug report body. */
    fun summary(context: Context): List<Pair<String, Count>> = KINDS.map { it to get(context, it) }
}
