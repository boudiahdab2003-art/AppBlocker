package com.appblocker.data

import android.content.Context
import android.content.SharedPreferences

/** Small on/off settings (shares the prefs file with PinStore). */
object SettingsStore {
    private const val PREFS = "appblocker_prefs"
    private const val KEY_BLOCK_ADULT = "block_adult"
    private const val KEY_ADD_NEW_APPS = "add_new_apps"
    private const val KEY_BLOCK_PURCHASES = "block_purchases"
    private const val KEY_BLOCK_YT_SHORTS = "block_youtube_shorts"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun blockAdult(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BLOCK_ADULT, true)

    /** On from anywhere; off only through [AdultOff.set], which holds the paragraph and the wait. */
    fun setBlockAdult(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_BLOCK_ADULT, value).apply()

    fun addNewApps(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ADD_NEW_APPS, false)

    fun setAddNewApps(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_ADD_NEW_APPS, value).apply()

    private const val KEY_AUTO_UPDATE = "auto_update"
    private const val KEY_AUTO_INSTALLED = "auto_installed"

    /**
     * Whether the app updates itself with no tap. **Default on**: what has actually cost the owner
     * is updates NOT arriving — a guard that blocked its own update screen, and fixes sitting
     * unread on his phone for hours — not updates arriving unannounced.
     */
    fun autoUpdate(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_UPDATE, true)

    fun setAutoUpdate(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_AUTO_UPDATE, value).apply()

    /** Set by [SilentInstaller] immediately before it commits, and read once by [UpdatePause]:
     *  an update the owner did not ask for must not switch his blocking off and wait for a tap
     *  he has no reason to know is needed. */
    fun autoInstalled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_INSTALLED, false)

    /**
     * **`commit()`, not `apply()` — and that is the whole point of this flag.**
     *
     * `apply()` writes to memory now and to disk on a background thread. Every other setting in
     * this file can afford that. Setting this one to **true** cannot: it happens in the breath
     * before [SilentInstaller] hands the install to the system, and what happens next is that this
     * process is *killed* so its replacement can take its place. A kill is not an orderly exit, so
     * the queued disk write is simply lost — and a lost flag means the new version reads "nobody
     * marked this as automatic", arms the after-update pause, and switches **all blocking off**
     * silently, on a phone whose owner never asked for an update and has no idea one arrived.
     *
     * Clearing it does not have that problem (a flag that survives too long only means the *next*
     * update skips a pause, which leaves blocking on), but both directions commit anyway rather
     * than making durability depend on the value — this runs once per install, so the blocking
     * write costs nothing worth reasoning about, and a conditional rule would be one more thing
     * for the next reader to get wrong.
     */
    fun setAutoInstalled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_INSTALLED, value).commit()
    }

    private const val KEY_AUTO_UPDATE_ATTEMPT = "auto_update_attempt"

    /**
     * The release version whose silent install was already handed to the system, or null.
     *
     * The six-hourly check downloads the whole APK before it can install anything, so without this
     * a version the system declined to install silently would be downloaded again every six hours,
     * for as long as it stayed the latest release. One attempt per release; a notification is what
     * carries it from there, and [UpdatePause] clears this the moment a version change proves an
     * install actually landed.
     */
    fun autoUpdateAttempt(context: Context): String? =
        prefs(context).getString(KEY_AUTO_UPDATE_ATTEMPT, null)

    /** `commit()` for the same reason as [setAutoInstalled] — it is written just before an
     *  install that kills this process. Losing it only costs one repeated download rather than a
     *  phone that has stopped blocking, but the write is on the same doomed path. */
    fun setAutoUpdateAttempt(context: Context, value: String?) {
        prefs(context).edit().putString(KEY_AUTO_UPDATE_ATTEMPT, value).commit()
    }

    private const val KEY_KNOWN_PACKAGES = "known_launchable_packages"

    /** Launchable packages [NewAppWatcher] has already seen, or **null** when it has never
     *  looked. Null is load-bearing: it means "no baseline", which must never be read as
     *  "every app is new". */
    fun knownPackages(context: Context): Set<String>? =
        prefs(context).getStringSet(KEY_KNOWN_PACKAGES, null)

    fun setKnownPackages(context: Context, value: Set<String>) =
        // A defensive copy: SharedPreferences must not be handed a set the caller still mutates,
        // and the stored instance must not be handed back out either (documented Android trap).
        prefs(context).edit().putStringSet(KEY_KNOWN_PACKAGES, HashSet(value)).apply()

    fun blockPurchases(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BLOCK_PURCHASES, false)

    fun setBlockPurchases(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_BLOCK_PURCHASES, value).apply()

    // "Block unsupported browsers" has no setting any more: it is always on (invariant 130, his
    // words on 12 Dec 2026). The old "block_unsupported_browsers" pref may still sit in a prefs file
    // an older build wrote; nothing reads it, so it is inert. Do not bring a getter or setter back.

    private const val KEY_READABLE_BROWSERS = "readable_browsers"

    /**
     * Browsers whose address bar this phone has actually been seen to read.
     *
     * **"Supported" used to be a guess, and the guess was one string long.** `SUPPORTED_BROWSERS`
     * named Chrome and nothing else, so every other browser was permanently "can't be filtered" —
     * which, with "block unsupported browsers" on, means blocked outright, *whether or not the
     * app can in fact read it*. Brave is the case that showed it up: the address bar is readable
     * (it is Chromium underneath), and the app was blocking the whole browser anyway because a
     * constant said so.
     *
     * So the question is answered by measurement instead. A browser joins this set the first time
     * its address bar is genuinely read, and being in it means website filtering demonstrably
     * works there, so blanket-blocking it is no longer warranted.
     *
     * **The direction of safety is preserved:** unknown stays unsupported. A browser never
     * observed to be readable keeps exactly today's treatment, so nothing is relaxed on a guess —
     * only on evidence, and only evidence this phone produced itself.
     */
    fun readableBrowsers(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_READABLE_BROWSERS, emptySet()) ?: emptySet()

    /** Records that [pkg]'s address bar was read. No-op when already known, so the service's
     *  scan path costs a set lookup rather than a write. */
    fun addReadableBrowser(context: Context, pkg: String) {
        val current = readableBrowsers(context)
        if (pkg in current) return
        prefs(context).edit()
            .putStringSet(KEY_READABLE_BROWSERS, current + pkg)
            .apply()
    }

    /** Block only the YouTube Shorts feed/player (the rest of YouTube still works). */
    fun blockYoutubeShorts(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BLOCK_YT_SHORTS, false)

    fun setBlockYoutubeShorts(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_BLOCK_YT_SHORTS, value).apply()

    /**
     * The name the person using this phone chose, or **""** if they have not given one.
     *
     * This defaulted to the original owner's own name until v1.120, which meant anybody else who
     * installed the app was greeted by a stranger's name on the Profile page and by the AI Coach.
     * The default is now blank, and blank is a value the whole app has to handle — read it through
     * [DisplayName] rather than dropping it into a sentence. [DisplayName] explains why blank is
     * kept distinct from the word "You".
     */
    fun userName(context: Context): String =
        prefs(context).getString(KEY_USER_NAME, "") ?: ""

    fun setUserName(context: Context, value: String) =
        prefs(context).edit().putString(KEY_USER_NAME, DisplayName.sanitize(value)).apply()

    /** Whether they have actually told us a name — the setup wizard asks once, and can be skipped. */
    fun nameSet(context: Context): Boolean = DisplayName.isSet(userName(context))

    private const val KEY_USER_NAME = "user_name"

    const val KEY_THEME_MODE = "theme_mode"

    /** App theme: "system" (follow the phone), "light", or "dark". Default follows the phone. */
    fun themeMode(context: Context): String =
        prefs(context).getString(KEY_THEME_MODE, "system") ?: "system"

    fun setThemeMode(context: Context, value: String) =
        prefs(context).edit().putString(KEY_THEME_MODE, value).apply()

    const val KEY_UPDATE_PAUSED = "update_paused"

    /** True after an app update, until the user reactivates blocking (Blocking-tab banner). */
    fun updatePaused(context: Context): Boolean =
        prefs(context).getBoolean(KEY_UPDATE_PAUSED, false)

    fun setUpdatePaused(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_UPDATE_PAUSED, value).apply()

    /** The versionCode last seen running — a change means the app was just updated. */
    fun lastSeenVersionCode(context: Context): Long =
        prefs(context).getLong("last_seen_version", -1L)

    fun setLastSeenVersionCode(context: Context, value: Long) =
        prefs(context).edit().putLong("last_seen_version", value).apply()

    /** True between noticing a version change and deciding whether the pause actually applies (it
     *  doesn't while a Strict session is running) — the durable intent that lets [UpdatePause]
     *  retry a decision whose process was killed before it landed.
     *
     *  Retires the old "strict_clear_pending", which meant the opposite: an update used to END a
     *  running Strict session, and that flag was the intent to do so. Cleared on read so an install
     *  carrying it doesn't hold a stale instruction forever. */
    /**
     * The last calendar week a health summary was filed, e.g. `2026-W35`.
     *
     * Blank on a fresh install, which `reportWeekly` treats as "write the marker, file nothing" —
     * there is no week to summarise yet.
     */
    fun lastWeeklyReport(context: Context): String =
        prefs(context).getString(KEY_LAST_WEEKLY, "").orEmpty()

    fun setLastWeeklyReport(context: Context, week: String) =
        prefs(context).edit().putString(KEY_LAST_WEEKLY, week).apply()

    fun updatePausePending(context: Context): Boolean =
        prefs(context).getBoolean(KEY_UPDATE_PAUSE_PENDING, false)

    fun setUpdatePausePending(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_UPDATE_PAUSE_PENDING, value)
            // **When it was raised**, so a `pending` that is milliseconds old can be told from one
            // that is stuck. `UpdatePause.resolvePendingPause` clears it asynchronously — it reads
            // the Strict row out of Room first — and `MainActivity` files the profile report on the
            // very next line of the same launch. So the report always won the race and every manual
            // update filed "an update pause is half-cleared" as a fault, at the top of the list,
            // for a state that is the machine working. Worse, it made the genuinely stuck case
            // unreadable: both printed the same line.
            .putLong(KEY_UPDATE_PAUSE_PENDING_AT, if (value) System.currentTimeMillis() else 0L)
            .remove("strict_clear_pending") // retired; an update no longer ends a Strict session
            .apply()

    private const val KEY_UPDATE_PAUSED_AT = "update_paused_at"

    /**
     * When the standing update pause began, or 0 — none is standing, or it was raised by a build
     * that did not stamp it (then [PauseLog] falls back to the version change that armed it).
     */
    fun updatePausedAt(context: Context): Long =
        prefs(context).getLong(KEY_UPDATE_PAUSED_AT, 0L)

    /** When [setUpdatePausePending] last raised the flag, or 0 if it is not raised. */
    fun updatePausePendingAt(context: Context): Long =
        prefs(context).getLong(KEY_UPDATE_PAUSE_PENDING_AT, 0L)

    private const val KEY_UPDATE_PAUSE_PENDING_AT = "update_pause_pending_at"

    /** Both flags as one value, so a decision is made about the pair rather than about one of them. */
    fun updatePauseState(context: Context): UpdatePause.PauseState = UpdatePause.PauseState(
        paused = updatePaused(context),
        pending = updatePausePending(context),
    )

    /**
     * Writes **both** update-pause flags in one transaction — the only supported way to move them
     * together.
     *
     * They used to be two separate `apply()` calls with a Room database open in between
     * ([UpdatePause] reads the Strict row before deciding), running from a broadcast receiver whose
     * process Android may kill the moment `onReceive` returns. Half-applied, that stranded
     * `pending` true — and since `checkVersionChange` runs on **every** service connect, every
     * later boot, update, space switch or revive re-read that intent and switched blocking off
     * again, including immediately after the owner had tapped Reactivate.
     *
     * `commit()` rather than `apply()`, for the reason [setAutoInstalled] gives: this runs in a
     * process that is about to be killed, and it runs once per install.
     */
    fun writeUpdatePause(context: Context, state: UpdatePause.PauseState) {
        val p = prefs(context)
        val wasPaused = p.getBoolean(KEY_UPDATE_PAUSED, false)
        p.edit()
            .putBoolean(KEY_UPDATE_PAUSED, state.paused)
            // When the pause began, for PauseLog (invariant 91). Stamped on the write that raises
            // it, kept while it stands, and torn up with it — the same transaction as the flag, so
            // a stamp can never describe a pause that is not there.
            .putLong(
                KEY_UPDATE_PAUSED_AT,
                when {
                    !state.paused -> 0L
                    wasPaused -> p.getLong(KEY_UPDATE_PAUSED_AT, 0L)
                    else -> System.currentTimeMillis()
                },
            )
            .putBoolean(KEY_UPDATE_PAUSE_PENDING, state.pending)
            // Moves with the flag it describes, in the same transaction, for the same reason the
            // two flags do: a stamp left behind by a cleared `pending` would age into a fault
            // report about a pause that no longer exists.
            .putLong(
                KEY_UPDATE_PAUSE_PENDING_AT,
                if (state.pending) System.currentTimeMillis() else 0L,
            )
            .remove("strict_clear_pending") // retired; an update no longer ends a Strict session
            .commit()
    }

    private const val KEY_UPDATE_PAUSE_PENDING = "update_pause_pending"
    private const val KEY_LAST_WEEKLY = "last_weekly_report"

    /** Which launcher icon is active (Profile ▸ App icon). Ids defined in [AppIcons]. */
    fun appIcon(context: Context): String =
        prefs(context).getString("app_icon", "halo") ?: "halo"

    fun setAppIcon(context: Context, value: String) =
        prefs(context).edit().putString("app_icon", value).apply()

    const val KEY_BLOCK_THEME = "block_theme"
    const val KEY_BLOCK_LAYOUT = "block_layout"

    /**
     * Which block-screen look is active (Profile ▸ Block screen). Ids in [BlockThemes].
     *
     * Never chosen yet: settled once by [BlockLookDefaults] (invariant 119) — Tide + Focus on a new
     * install, the old Midnight + Editorial on an install that was only updated, so nobody who
     * already had the app finds a look they never picked.
     */
    fun blockTheme(context: Context): String =
        prefs(context).getString(KEY_BLOCK_THEME, null) ?: BlockLookDefaults.settle(context).theme

    fun setBlockTheme(context: Context, value: String) =
        prefs(context).edit().putString(KEY_BLOCK_THEME, value).apply()

    /** Which block-screen layout is active (Profile ▸ Block screen). Ids in [BlockLayouts].
     *  Never chosen yet: see [blockTheme]. */
    fun blockLayout(context: Context): String =
        prefs(context).getString(KEY_BLOCK_LAYOUT, null) ?: BlockLookDefaults.settle(context).layout

    fun setBlockLayout(context: Context, value: String) =
        prefs(context).edit().putString(KEY_BLOCK_LAYOUT, value).apply()

    /** True once a look or layout is stored, chosen or settled. For [BlockLookDefaults] only. */
    internal fun hasBlockTheme(context: Context): Boolean = prefs(context).contains(KEY_BLOCK_THEME)
    internal fun hasBlockLayout(context: Context): Boolean = prefs(context).contains(KEY_BLOCK_LAYOUT)

    /** The stored values as they are, without settling a default. For [BlockLookDefaults] only. */
    internal fun blockThemeStored(context: Context): String? = prefs(context).getString(KEY_BLOCK_THEME, null)
    internal fun blockLayoutStored(context: Context): String? = prefs(context).getString(KEY_BLOCK_LAYOUT, null)

    /** The block screen's element order/visibility/alignment, encoded by [BlockArrangement].
     *  Null = untouched, so each layout keeps its own arrangement. */
    fun blockArrangement(context: Context): String? =
        prefs(context).getString("block_arrangement", null)

    fun setBlockArrangement(context: Context, value: String?) =
        prefs(context).edit().apply {
            if (value == null) remove("block_arrangement") else putString("block_arrangement", value)
        }.apply()

    /** Whether the first-run setup screen has been shown once. */
    fun setupSeen(context: Context): Boolean =
        prefs(context).getBoolean("setup_seen", false)

    fun setSetupSeen(context: Context) = markSetup(context, true)

    /** Re-arm the first-run wizard ("Run setup again" on the profile page). Touches nothing else —
     *  no blocks, schedules, words or PIN are involved in having seen a walkthrough. */
    fun clearSetupSeen(context: Context) = markSetup(context, false)

    /** The coach's answer is written down as it stands, because until it is given it goes by this very
     *  flag ([coachOn]): the end of the set-up must not switch on a coach nobody was asked about, and
     *  going through it again must not switch off the one he has. */
    private fun markSetup(context: Context, seen: Boolean) =
        prefs(context).edit()
            .putBoolean(KEY_COACH_ON, coachOn(context))
            .putBoolean("setup_seen", seen)
            .apply()

    const val KEY_COACH_ON = "coach_on"

    /**
     * The AI Coach's switch (invariant 148): on Profile, and asked on the coach's own set-up page. Off,
     * the app sends nothing at all to Google ([AiCoach.allowed] reads this before every request).
     *
     * **Without an answer it goes by whether the set-up is behind him.** Everyone who set the app up before
     * the question existed had the coach, and keeps it. On a new install the names of all his apps used to
     * go out while the first page was still on the screen; now nothing does until he has answered.
     */
    fun coachOn(context: Context): Boolean =
        prefs(context).getBoolean(KEY_COACH_ON, setupSeen(context))

    fun setCoachOn(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_COACH_ON, value).apply()

    const val KEY_QUICK_BLOCK_PAUSED = "quick_block_paused"

    /** Quick Block paused = its apps aren't enforced (selection kept). Schedules unaffected. */
    fun quickBlockPaused(context: Context): Boolean =
        prefs(context).getBoolean(KEY_QUICK_BLOCK_PAUSED, false)

    fun setQuickBlockPaused(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_QUICK_BLOCK_PAUSED, value).apply()

    /**
     * Calls [onChange] on the main thread whenever one of [keys] changes, until the returned function
     * is called.
     *
     * For a screen that has to follow a setting changed while it is showing. The Quick Settings tile
     * pauses Quick Block from the pulled-down shade, and pulling the shade down does not pause the
     * activity, so a read taken on resume goes stale in front of him (see `settingsTick`). The
     * returned function is also what keeps the listener alive: SharedPreferences holds listeners
     * only weakly.
     */
    fun listen(context: Context, keys: Set<String>, onChange: () -> Unit): () -> Unit {
        val sp = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key in keys) onChange()
        }
        sp.registerOnSharedPreferenceChangeListener(listener)
        return { sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    const val KEY_QUICK_BLOCK_ALLOWLIST = "quick_block_allowlist"

    /** Quick Block mode: false = Blocklist (block the chosen apps), true = Allowlist (allow only
     *  the chosen apps, block everything else). Both selections are kept independently. */
    fun quickBlockAllowlist(context: Context): Boolean =
        prefs(context).getBoolean(KEY_QUICK_BLOCK_ALLOWLIST, false)

    fun setQuickBlockAllowlist(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_QUICK_BLOCK_ALLOWLIST, value).apply()

    const val KEY_ADULT_WORDS_PACK = "adult_words_pack"

    /** The built-in pack of pornographic words (English + Arabic), blocked like the user's own
     *  words. On by default; switched off only through [AdultOff.set]. */
    fun adultWordsPack(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ADULT_WORDS_PACK, true)

    fun setAdultWordsPack(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_ADULT_WORDS_PACK, value).apply()

    const val KEY_KEYWORDS_EVERYWHERE = "keywords_everywhere"

    /** Match blocked words in every app (default), not just browsers. When off, only browsers
     *  are scanned. (Replaced the old per-app opt-in list "keyword_scan_apps".) */
    fun keywordsEverywhere(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEYWORDS_EVERYWHERE, true)

    fun setKeywordsEverywhere(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_KEYWORDS_EVERYWHERE, value).apply()

    const val KEY_WORD_SKIP_APPS = "word_skip_apps"

    /** Apps "check every app" leaves out — his own list (invariant 87). Browsers and the danger hour
     *  ignore it: see [WordSkip.skips]. Write through `WebFilterViewModel.setWordSkipApps`, which
     *  holds the Strict rule, never from a screen directly. */
    fun wordSkipApps(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_WORD_SKIP_APPS, null)?.toSet() ?: emptySet()

    fun setWordSkipApps(context: Context, value: Set<String>) =
        prefs(context).edit().putStringSet(KEY_WORD_SKIP_APPS, value.toSet()).apply()

    /** Whether the one-time purge of template-injected app-name words has run (see
     *  BlockerAccessibilityService.purgeTemplateWordsOnce). */
    fun templateWordsPurged(context: Context): Boolean =
        prefs(context).getBoolean("template_words_purged", false)

    fun setTemplateWordsPurged(context: Context) =
        prefs(context).edit().putBoolean("template_words_purged", true).apply()

    /**
     * The pending "turn this adult switch off" request, or null when there is none. See [AdultOff],
     * which holds the wait and is the only thing that acts on it.
     *
     * Anchored via [GuardedDeadline] rather than the bare epoch-millis this used to be. The cooling-off
     * is the app's most deliberately hardened protection, and comparing a stored timestamp against
     * `System.currentTimeMillis()` meant winding the clock forward skipped it entirely. The
     * keyword lockout had the identical hole; that is why the anchoring is now one shared type.
     */
    internal fun adultOffRequest(context: Context, which: AdultOff.Target): GuardedDeadline? =
        prefs(context).getString(which.requestKey, null)
            ?.let { GuardedDeadline.decode(it)?.second }

    /** Records a request starting now, lasting [delayMs] before the switch works. */
    internal fun setAdultOffRequest(context: Context, which: AdultOff.Target, delayMs: Long, bootCount: Int) =
        prefs(context).edit().putString(
            which.requestKey,
            GuardedDeadline.starting(delayMs, bootCount).encode(ADULT_OFF_KEY),
        ).apply()

    internal fun clearAdultOffRequest(context: Context, which: AdultOff.Target) =
        prefs(context).edit().remove(which.requestKey)
            .remove("adult_pack_off_requested_at") // retire the old wall-clock-only key
            .apply()

    /** GuardedDeadline.encode needs a key; this record only ever holds one. */
    private const val ADULT_OFF_KEY = "adult"

    private const val KEY_KEYWORD_LOCKOUTS = "keyword_lockouts"

    /** Apps under a keyword lockout (a blocked word was caught in them). Persisted so a service
     *  or phone restart doesn't lift the lock; see [GuardedDeadline] for the anchoring, which is
     *  clock-change-proof rather than a bare wall-clock deadline. */
    internal fun keywordLockouts(context: Context): Map<String, GuardedDeadline> =
        prefs(context).getStringSet(KEY_KEYWORD_LOCKOUTS, emptySet()).orEmpty()
            .mapNotNull { GuardedDeadline.decode(it) }
            .toMap()

    /** [currentBootCount] so expired entries are dropped on the same clock rules that decide
     *  whether a lockout is still running — filtering on the wall clock here would undo the
     *  clock-proofing by pruning a live lockout whose deadline merely looks past. */
    internal fun setKeywordLockouts(
        context: Context,
        value: Map<String, GuardedDeadline>,
        currentBootCount: Int,
    ) = prefs(context).edit().putStringSet(
        KEY_KEYWORD_LOCKOUTS,
        value.filterValues { it.remaining(currentBootCount) > 0L }
            .map { (pkg, lockout) -> lockout.encode(pkg) }.toSet(),
    ).apply()

    private const val KEY_IMO_LOCK_LIFTED = "imo_word_lock_lifted"

    /** Ends a word lock on imo left from before it stopped being read (invariant 153). **Once per space, ever:** a
     *  lock from a later danger hour must survive a restart like any other. */
    internal fun liftOldImoLock(context: Context, currentBootCount: Int) {
        if (prefs(context).getBoolean(KEY_IMO_LOCK_LIFTED, false)) return
        setKeywordLockouts(
            context, keywordLockouts(context).filterKeys { it !in WordSkip.IMO }, currentBootCount,
        )
        prefs(context).edit().putBoolean(KEY_IMO_LOCK_LIFTED, true).apply()
    }

    private const val KEY_DANGER_STRIKES = "danger_strikes"
    private const val KEY_DANGER_ZONE = "danger_zone"

    /** The words caught recently, keyed by [DangerZone.key] — a hash, never the word itself, so
     *  nothing on disk can say what was searched for. Same storage shape as the keyword
     *  lockouts, and for the same reason: a deadline that must not be skippable by moving the
     *  clock. */
    internal fun dangerStrikes(context: Context): Map<String, GuardedDeadline> =
        prefs(context).getStringSet(KEY_DANGER_STRIKES, emptySet()).orEmpty()
            .mapNotNull { GuardedDeadline.decode(it) }
            .toMap()

    internal fun setDangerStrikes(
        context: Context,
        value: Map<String, GuardedDeadline>,
        currentBootCount: Int,
    ) = prefs(context).edit().putStringSet(
        KEY_DANGER_STRIKES,
        value.filterValues { it.remaining(currentBootCount) > 0L }
            .map { (k, d) -> d.encode(k) }.toSet(),
    ).apply()

    /** The armed hour, or null. */
    internal fun dangerZone(context: Context): GuardedDeadline? =
        prefs(context).getString(KEY_DANGER_ZONE, null)?.let { GuardedDeadline.decode(it)?.second }

    private const val KEY_DANGER_WIDE = "danger_wide_list"

    /** The 24-hour window during which `danger_words.txt` stays in force. A separate deadline
     *  from [dangerZone] because they are separate things: that one shuts browsers for an hour,
     *  this one only widens the word list, and it outlives the hour by design. */
    internal fun dangerWideList(context: Context): GuardedDeadline? =
        prefs(context).getString(KEY_DANGER_WIDE, null)?.let { GuardedDeadline.decode(it)?.second }

    internal fun setDangerWideList(context: Context, value: GuardedDeadline?) =
        prefs(context).edit().apply {
            if (value == null) remove(KEY_DANGER_WIDE) else putString(KEY_DANGER_WIDE, value.encode("w"))
        }.apply()

    internal fun setDangerZone(context: Context, value: GuardedDeadline?) =
        prefs(context).edit().apply {
            if (value == null) remove(KEY_DANGER_ZONE) else putString(KEY_DANGER_ZONE, value.encode("z"))
        }.apply()

    private const val KEY_SITE_EVIDENCE = "danger_site_evidence"
    const val KEY_LEARNED_DOMAINS = "learned_domains"
    private const val KEY_FREED_SITES = "learned_sites_freed"

    /** host -> the browser packages an adult hit has landed on it in. Stored as
     *  `host|pkg,pkg`; a host that reaches [DangerZone.BROWSERS_TO_LEARN] browsers graduates to
     *  [learnedDomains] and its evidence is dropped. */
    internal fun siteEvidence(context: Context): Map<String, Set<String>> {
        val out = mutableMapOf<String, Set<String>>()
        for (row in prefs(context).getStringSet(KEY_SITE_EVIDENCE, emptySet()).orEmpty()) {
            val host = DangerZone.siteFor(row.substringBefore('|')) ?: continue
            val pkgs = row.substringAfter('|', "").split(',').filter { it.isNotBlank() }.toSet()
            if (pkgs.isNotEmpty()) out[host] = out[host].orEmpty() + pkgs
        }
        return out
    }

    internal fun setSiteEvidence(context: Context, value: Map<String, Set<String>>) =
        prefs(context).edit().putStringSet(
            KEY_SITE_EVIDENCE,
            value.entries.take(200).map { (h, p) -> "$h|${p.joinToString(",")}" }.toSet(),
        ).apply()

    /** Hosts the phone worked out for itself. **Kept in the clear, unlike the danger-zone
     *  strikes**, and the difference is deliberate: a strike is a record of what was searched
     *  and belongs to nobody, while this is a block list, and a block list nobody can read is
     *  one nobody can correct.
     *
     *  Read through [DangerZone.siteFor], so an entry an older version should never have learned (a
     *  typed word, a search engine) is not enforced and not shown (invariant 142). */
    internal fun learnedDomains(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_LEARNED_DOMAINS, emptySet()).orEmpty()
            .mapNotNull { DangerZone.siteFor(it) }.toSet()

    /** Written by [LearnedSites] and by nothing else (invariant 149). */
    internal fun setLearnedDomains(context: Context, value: Set<String>) =
        prefs(context).edit().putStringSet(KEY_LEARNED_DOMAINS, value.take(500).toSet()).apply()

    /** Learned sites he took off again, which are not learned a second time. */
    internal fun freedSites(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_FREED_SITES, emptySet()).orEmpty()

    internal fun setFreedSites(context: Context, value: Set<String>) =
        prefs(context).edit().putStringSet(KEY_FREED_SITES, value).apply()

    private const val KEY_BLOCKED_SNAPSHOT = "blocked_snapshot"

    /** The blocked packages as of the last time Room told us, so a freshly bound service can
     *  enforce something before the database answers. See [RuleSnapshot] for why an empty rule
     *  map is not "nothing is blocked". Read synchronously on the connect path — a plain string
     *  set, deliberately cheap enough for that. */
    internal fun blockedSnapshot(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_BLOCKED_SNAPSHOT, emptySet()).orEmpty()

    /** Whether [blockedSnapshot] has ever been written: an empty one that has says nothing is blocked,
     *  an empty one that has not says nothing at all. */
    internal fun hasBlockedSnapshot(context: Context): Boolean =
        prefs(context).contains(KEY_BLOCKED_SNAPSHOT)

    internal fun setBlockedSnapshot(context: Context, value: Set<String>) =
        prefs(context).edit().putStringSet(KEY_BLOCKED_SNAPSHOT, value).apply()

    private const val KEY_STRICT_SNAPSHOT = "strict_snapshot"

    /**
     * The last Strict session the watcher was told about, kept for the window before Room answers.
     * See [StrictSnapshot] — the same fallback [blockedSnapshot] is, for the field that turned out
     * to matter more on the owner's phone.
     */
    internal fun strictSnapshot(context: Context): StrictSnapshot.Session {
        val raw = prefs(context).getString(KEY_STRICT_SNAPSHOT, null) ?: return StrictSnapshot.NONE
        val p = raw.split('|')
        if (p.size != 5) return StrictSnapshot.NONE
        return runCatching {
            StrictSnapshot.Session(
                realtimeStart = p[0].toLong(), realtimeEnd = p[1].toLong(),
                wallStart = p[2].toLong(), wallEnd = p[3].toLong(), bootCount = p[4].toInt(),
            )
        }.getOrDefault(StrictSnapshot.NONE)
    }

    internal fun setStrictSnapshot(context: Context, value: StrictSnapshot.Session) =
        prefs(context).edit().putString(
            KEY_STRICT_SNAPSHOT,
            "${value.realtimeStart}|${value.realtimeEnd}|${value.wallStart}|" +
                "${value.wallEnd}|${value.bootCount}",
        ).apply()



    private const val KEY_INSTALL_ID = "install_id"

    /**
     * A random id for THIS install, minted once and never sent anywhere but his own tracker.
     *
     * On 2 Sep 2026 two installs were reporting from what looked like one phone — same model,
     * same Android, same boot count — and nothing in a report could tell them apart. The two had
     * very different histories (10 stoppages against 14, the worst 13 hours), so reading them as
     * one phone got the picture wrong until the stoppage lists were compared by hand.
     *
     * Random, not derived from anything about the device or the owner: it needs to distinguish
     * two installs, which is all it does.
     */
    internal fun installId(context: Context): String {
        val p = prefs(context)
        p.getString(KEY_INSTALL_ID, null)?.let { return it }
        val fresh = java.util.UUID.randomUUID().toString().take(8)
        p.edit().putString(KEY_INSTALL_ID, fresh).apply()
        return fresh
    }

    /** [installId] if one was ever minted, without minting one. See [ReportConsent]. */
    internal fun installIdIfMinted(context: Context): String? =
        prefs(context).getString(KEY_INSTALL_ID, null)

    private const val KEY_REPORT_CONSENT = "report_consent"

    /** The answer to [ReportConsent]'s question as stored — "yes", "no", or null when never given. */
    internal fun reportConsent(context: Context): String? =
        prefs(context).getString(KEY_REPORT_CONSENT, null)

    internal fun setReportConsent(context: Context, yes: Boolean) =
        prefs(context).edit().putString(KEY_REPORT_CONSENT, if (yes) "yes" else "no").apply()

    private const val KEY_KEYWORD_SNAPSHOT = "keyword_snapshot"

    /** The blocked words the watcher was last told about. Same window, same reason as
     *  [blockedSnapshot] — they arrive on the same flow. */
    internal fun keywordSnapshot(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_KEYWORD_SNAPSHOT, emptySet()) ?: emptySet()

    internal fun setKeywordSnapshot(context: Context, value: Set<String>) =
        prefs(context).edit().putStringSet(KEY_KEYWORD_SNAPSHOT, value).apply()

    private const val KEY_SCHEDULE_SNAPSHOT = "schedule_snapshot"

    /** The schedules the watcher was last told about. See [ScheduleSnapshot]. */
    internal fun scheduleSnapshot(context: Context): List<Schedule> =
        ScheduleSnapshot.decode(prefs(context).getString(KEY_SCHEDULE_SNAPSHOT, null))

    internal fun setScheduleSnapshot(context: Context, value: List<Schedule>) =
        prefs(context).edit()
            .putString(KEY_SCHEDULE_SNAPSHOT, ScheduleSnapshot.encode(value)).apply()

    private const val KEY_GUARD_OFF_SWITCH = "guard_off_switch"

    /**
     * Whether the Accessibility / device-admin / app-info pages are bounced outside Strict Mode
     * too. See [OffSwitchGuard] for what this defends and how to get past it.
     *
     * **Defaults to on, including for existing installs.** Two taps on that toggle ended a whole
     * day's blocking; shipping the fix switched off by default would mean the people it was
     * written for never get it. Turning it off is a deliberate, gated act — which is the point.
     */
    fun guardOffSwitch(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GUARD_OFF_SWITCH, true)

    fun setGuardOffSwitch(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_GUARD_OFF_SWITCH, value).apply()

    private const val KEY_GUARD_UNLOCK_REQUEST = "guard_unlock_request"

    /** GuardedDeadline.encode needs a key; this record only ever holds one. */
    private const val GUARD_UNLOCK_KEY = "guard"

    /** The pending "let me reach the off-switch" request, or null when there is none. Anchored
     *  via [GuardedDeadline] so a clock change can't serve the wait early — the same hole that
     *  was found in the keyword lockout and the adult-pack delay. */
    internal fun guardUnlockRequest(context: Context): GuardedDeadline? =
        prefs(context).getString(KEY_GUARD_UNLOCK_REQUEST, null)
            ?.let { GuardedDeadline.decode(it)?.second }

    /**
     * Records a request starting now. **Does nothing if one is already pending** — re-tapping
     * must never restart the wait, and more importantly must never be a way to *shorten* it by
     * catching a moment when a fresh deadline would land sooner than the standing one.
     */
    internal fun setGuardUnlockRequest(context: Context, delayMs: Long, bootCount: Int) {
        if (guardUnlockRequest(context) != null) return
        prefs(context).edit().putString(
            KEY_GUARD_UNLOCK_REQUEST,
            GuardedDeadline.starting(delayMs, bootCount).encode(GUARD_UNLOCK_KEY),
        ).apply()
    }

    internal fun clearGuardUnlockRequest(context: Context) =
        prefs(context).edit().remove(KEY_GUARD_UNLOCK_REQUEST).apply()

    private const val KEY_UNINSTALL_UNLOCK_REQUEST = "uninstall_unlock_request"
    private const val UNINSTALL_UNLOCK_KEY = "uninstall"

    /** The pending "let me switch Prevent uninstall off" request ([UninstallUnlock]), or null.
     *  Its own record, never the guard's: the two waits are different lengths on purpose, and a
     *  shared record would let the two-hour one serve the two-day one (invariant 110). */
    internal fun uninstallUnlockRequest(context: Context): GuardedDeadline? =
        prefs(context).getString(KEY_UNINSTALL_UNLOCK_REQUEST, null)
            ?.let { GuardedDeadline.decode(it)?.second }

    /** Starts the wait now. **Does nothing if one is already pending**, for the reason
     *  [setGuardUnlockRequest] gives: re-tapping must never restart — or shorten — the wait. */
    internal fun setUninstallUnlockRequest(context: Context, delayMs: Long, bootCount: Int) {
        if (uninstallUnlockRequest(context) != null) return
        prefs(context).edit().putString(
            KEY_UNINSTALL_UNLOCK_REQUEST,
            GuardedDeadline.starting(delayMs, bootCount).encode(UNINSTALL_UNLOCK_KEY),
        ).apply()
    }

    internal fun clearUninstallUnlockRequest(context: Context) =
        prefs(context).edit().remove(KEY_UNINSTALL_UNLOCK_REQUEST).apply()

    private const val KEY_PROTECTION_LAST_NOTIFIED = "protection_last_notified_at"

    /** Epoch millis of the last "protection off" notification, for re-notify throttling. */
    fun protectionLastNotifiedAt(context: Context): Long =
        prefs(context).getLong(KEY_PROTECTION_LAST_NOTIFIED, 0L)

    fun setProtectionLastNotifiedAt(context: Context, value: Long) =
        prefs(context).edit().putLong(KEY_PROTECTION_LAST_NOTIFIED, value).apply()

    /** Reset the moment the service is confirmed back on, so the next disable notifies at once. */
    fun clearProtectionOffSince(context: Context) = setProtectionLastNotifiedAt(context, 0L)

    private const val KEY_FOUND_DEAD_PENDING = "protection_found_dead_pending"

    /**
     * Whether the current "switched on but not running" episode has already been counted.
     *
     * The watchdog runs from a 15-minute worker, every app resume and every pull of the
     * notification shade, so without this the same single death would be counted dozens of times
     * and [com.appblocker.data.ServiceHealth.foundDeadCount] would measure how often the owner
     * opens the app rather than how often blocking dies. Cleared only on a return to health.
     */
    fun foundDeadPending(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FOUND_DEAD_PENDING, false)

    fun setFoundDeadPending(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_FOUND_DEAD_PENDING, value).apply()

    private const val KEY_BIND_DEFERRALS = "protection_bind_deferrals"

    /**
     * How many checks in a row have answered "too early to tell" (see
     * `com.appblocker.service.bindPending`) instead of a verdict.
     *
     * **A safety cap on a deferral, because the deferral is a silence.** Normally this never gets
     * past one: the re-check lands 45 seconds later in the *same* process, which is by then well
     * past the bind grace, so it gives a real answer. It only climbs if every check runs in a
     * freshly started process — a phone killing us within 45 seconds, over and over. That phone is
     * exactly the one that most needs to be told blocking has stopped, and it is the one where
     * waiting politely forever would say nothing at all. Past the cap the watchdog stops deferring
     * and calls it.
     *
     * Reset on any real verdict, so the count means "in a row" rather than "ever".
     */
    fun bindDeferrals(context: Context): Int = prefs(context).getInt(KEY_BIND_DEFERRALS, 0)

    fun setBindDeferrals(context: Context, value: Int) =
        prefs(context).edit().putInt(KEY_BIND_DEFERRALS, value).apply()

}
