package com.appblocker.data

import android.content.Context

/**
 * The two adult switches, and the one way either of them goes off (invariant 146).
 *
 * "Adult content pack" (the words) has needed a typed paragraph and seven days since invariant 111.
 * "Porn sites blocking" (the sites) went off with one tap and Save. It has carried about 140,000 sites since
 * invariant 136, and the notes of 1.210 said it had the same long wait. The wait was written inside one
 * screen, so the other screen never had it. It lives here now, [set] is the only place that switches either
 * of them off, and `GuardWaitsTest` fails on any other.
 */
internal object AdultOff {

    /** Which of the two; [requestKey] is where its pending turn-off is kept. */
    enum class Switch(val requestKey: String) {
        /** The built-in words, read in every app. The key is older than this file, so a wait that was
         *  already running when the app updated keeps running. */
        WORDS("adult_pack_off_request"),

        /** The built-in sites, and the words that count only in a search. */
        SITES("adult_sites_off_request"),
    }

    /**
     * 26 Nov 2026, "Very strong": seven days (was 24 h), and the switch then works for half an hour (it used
     * to stay switchable for a whole further day). Miss that and the request lapses, paragraph and all.
     */
    const val WAIT_MS = 7 * 24 * 60 * 60_000L
    const val WINDOW_MS = 30 * 60_000L

    fun isOn(context: Context, which: Switch): Boolean = when (which) {
        Switch.WORDS -> SettingsStore.adultWordsPack(context)
        Switch.SITES -> SettingsStore.blockAdult(context)
    }

    /** Where a turn-off stands. The off-switch guard's own machine, called rather than copied: a second
     *  one once forgot to ask whether the half hour had closed. */
    fun phase(request: GuardedDeadline?, bootCount: Int): OffSwitchGuard.Phase = OffSwitchGuard.phase(
        hasRequest = request != null,
        untilUnlock = request?.remaining(bootCount) ?: 0L,
        untilExpiry = request?.remaining(bootCount, extraMs = WINDOW_MS) ?: 0L,
    )

    /**
     * What is stored once [wanted] has been asked for. On always wins. Off only counts in the half hour after
     * the wait, and never during Strict Mode.
     */
    fun after(stored: Boolean, wanted: Boolean, phase: OffSwitchGuard.Phase, strict: Boolean): Boolean =
        wanted || (stored && (strict || phase != OffSwitchGuard.Phase.OPEN))

    /** Typing the paragraph starts the wait. It never switches anything off by itself. */
    fun startWait(context: Context, which: Switch) =
        SettingsStore.setAdultOffRequest(context, which, WAIT_MS, DeviceBoot.count(context))

    /**
     * Asks for [on]. The rule is held here, at the write, and not on the switch: the Quick Block editor saves
     * long after the tap, when the half hour may be over. A switch that really changed drops its pending
     * turn-off; saving something else leaves the wait running.
     */
    fun set(context: Context, which: Switch, on: Boolean, strict: Boolean) {
        val stored = isOn(context, which)
        val phase = phase(SettingsStore.adultOffRequest(context, which), DeviceBoot.count(context))
        val next = after(stored, on, phase, strict)
        if (next == stored) return
        when (which) {
            Switch.WORDS -> SettingsStore.setAdultWordsPack(context, next)
            Switch.SITES -> SettingsStore.setBlockAdult(context, next)
        }
        SettingsStore.clearAdultOffRequest(context, which)
    }
}
