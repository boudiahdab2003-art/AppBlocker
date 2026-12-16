package com.appblocker.data

import android.content.Context

/**
 * **Time check-ins: a small card that says how long he has been on social media** (invariant 134).
 *
 * 16 Dec 2026, his words: "I was thinking about something that warns me when i use social media too
 * much". His picks the same day, of drawn options: **a small banner that slides in and goes again**
 * (not a pause screen, not black & white, not a notification), **after 15 minutes in one go, then
 * every 10 minutes** while he stays, and **the same apps as "I'm struggling"** — every social app
 * plus YouTube, never WhatsApp or the other messengers ([PanicLock.isTarget]). And: "I want a great
 * design".
 *
 * It warns, it never blocks: the card cannot be touched, so every tap goes through to the app under
 * it, and it leaves by itself after [SHOW_MS]. That is why it sits **outside Strict Mode** — the
 * same reading as the black & white screen: a nudge, not a protection, so switching it off weakens
 * nothing that blocks.
 *
 * Settings only here; the clock is [SocialSitting], the card is `service/SocialNudgeBanner`.
 */
object SocialNudge {

    private const val PREFS = "social_nudge"
    private const val KEY_ON = "on"
    private const val KEY_MINUTES = "minutes"

    /** His pick: 15 minutes in one go. */
    const val DEFAULT_MINUTES = 15

    /** What the settings card offers. */
    val CHOICES: List<Int> = listOf(10, 15, 20, 30, 45, 60)

    /** Then again every 10 minutes while he stays — his pick. */
    const val REPEAT_MS = 10 * 60_000L

    /** How long the card stays on screen before it slides away by itself. */
    const val SHOW_MS = 5_000L

    /** When the moment is wrong (a block screen up, our own screens, the shade pulled down, a tree
     *  that cannot be read), when to look again. Also what a throw waits before the next look. */
    const val RETRY_MS = 60_000L

    /** Never book the next look sooner than this: a time already passed must not become a loop. */
    const val MIN_DELAY_MS = 1_000L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** On unless he turned it off: he asked for it. */
    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ON, true)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ON, on).apply()
    }

    /** Minutes in one go before the first card; a stored value the card no longer offers reads as
     *  the default rather than as whatever it was. */
    fun minutes(context: Context): Int =
        prefs(context).getInt(KEY_MINUTES, DEFAULT_MINUTES).takeIf { it in CHOICES } ?: DEFAULT_MINUTES

    fun setMinutes(context: Context, minutes: Int) {
        if (minutes in CHOICES) prefs(context).edit().putInt(KEY_MINUTES, minutes).apply()
    }

    fun firstMs(context: Context): Long = minutes(context) * 60_000L

    /** Whether time in [pkg] counts: the "I'm struggling" set, by his choice. */
    fun counts(pkg: String, category: AppCategory): Boolean = PanicLock.isTarget(pkg, category)
}

/**
 * **One sitting on social media, timed for the check-in card** (invariant 134). Pure: every time is
 * passed in, on the monotonic clock (`SystemClock.elapsedRealtime` in the watcher — never the wall
 * clock, invariant 9). Main thread only, like the watcher that owns it.
 *
 * - A sitting starts in the first app that [counts][SocialNudge.counts] and runs across every
 *   counting app after it: TikTok, then Reddit, is one sitting.
 * - **A break of [BREAK_MS] ends it** — any other app, the home screen, the screen off. A shorter
 *   trip out (a reply on WhatsApp) pauses it, and that time is taken out of the total, so the
 *   minutes on the card are minutes on social media.
 * - The first card is due [firstMs] into the sitting, then every [repeatMs]. A card that comes late
 *   (the moment was wrong, see [SocialNudge.RETRY_MS]) books the next one in the future, never in
 *   the past: one card per moment, not a burst to catch up.
 */
class SocialSitting {

    private var startedAt = NONE
    private var awaySince = NONE
    private var awayTotal = 0L
    private var warned = 0

    /** The app the sitting started in. */
    var firstPkg: String? = null
        private set

    /** True once a second counting app has been part of this sitting. */
    var mixed: Boolean = false
        private set

    /** How many cards this sitting has had, counting skipped steps — the first is 1 once shown. */
    val cardsShown: Int get() = warned

    /** In a counting app right now, inside a sitting. */
    val inApp: Boolean get() = startedAt != NONE && awaySince == NONE

    /** The app in front is now [pkg]; [counts] says whether its time counts. */
    fun onApp(pkg: String, counts: Boolean, now: Long) {
        if (!counts) return leave(now)
        if (startedAt == NONE || (awaySince != NONE && now - awaySince >= BREAK_MS)) {
            startedAt = now
            awaySince = NONE
            awayTotal = 0L
            warned = 0
            firstPkg = pkg
            mixed = false
            return
        }
        if (awaySince != NONE) {
            awayTotal += now - awaySince
            awaySince = NONE
        }
        if (pkg != firstPkg) mixed = true
    }

    /** Away from every counting app (another app, home, the screen off) from [now]. */
    fun leave(now: Long) {
        if (startedAt != NONE && awaySince == NONE) awaySince = now
    }

    /** Forget the sitting (switched off). */
    fun reset() {
        startedAt = NONE
        awaySince = NONE
        awayTotal = 0L
        warned = 0
        firstPkg = null
        mixed = false
    }

    /** Time on social media in this sitting, short breaks taken out. */
    fun usedMs(now: Long): Long {
        if (startedAt == NONE) return 0L
        val end = if (awaySince != NONE) awaySince else now
        return (end - startedAt - awayTotal).coerceAtLeast(0L)
    }

    /** When the next card is due, or [NONE] when none is (no sitting, or away from it). */
    fun dueAt(firstMs: Long, repeatMs: Long): Long =
        if (!inApp) NONE else startedAt + awayTotal + firstMs + warned * repeatMs

    /** A card was shown at [now]: the next is due on the next step still ahead. */
    fun onWarned(now: Long, firstMs: Long, repeatMs: Long) {
        val stepsPassed = ((usedMs(now) - firstMs).coerceAtLeast(0L) / repeatMs).toInt() + 1
        warned = maxOf(warned + 1, stepsPassed)
    }

    companion object {
        const val NONE = -1L

        /** A trip away this long ends the sitting. */
        const val BREAK_MS = 2 * 60_000L
    }
}
