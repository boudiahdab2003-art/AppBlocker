package com.appblocker.service

/**
 * **A look at the screen right after an unlock** (invariant 125).
 *
 * 4 Dec 2026, his words: *"when instagram is blocked i can get through some seconds"*. One of the
 * ways in: screen-off takes every cover down and forgets which app was in front, on purpose, so an
 * unlock can never flash a stale cover over Home. But a blocked app left open under its cover is
 * still open when he unlocks, and nothing raised the cover again until that app sent an event. An
 * app showing one still picture — the image he had tapped — sends none, so it stayed on screen,
 * uncovered, until he touched it.
 *
 * Now the unlock itself is the event: Android's "user present" broadcast starts a few looks at what
 * is really in front, and the first one that can read a real app decides it exactly as that app's
 * own window event would have.
 *
 * Pure, so the rule is tested rather than trusted; the service owns the timing and the reading.
 */
internal object UnlockLook {

    /** The first look: the keyguard is usually still leaving at the broadcast itself. */
    const val FIRST_LOOK_MS = 150L

    /** Between looks while the screen is still the keyguard, a shade or unreadable. */
    const val LOOK_EVERY_MS = 400L

    /** Looks before giving up — about 1.4 s in all. After that the app's own events decide. */
    const val MAX_LOOKS = 4

    enum class Step {
        /** A real app is in front and nothing has decided it since the unlock: decide it now. */
        DECIDE,
        /** Nothing readable yet — the keyguard leaving, a shade, an empty tree: look again. */
        AGAIN,
        /** Nothing for this look to do: our own screen, an app already decided, or out of looks. */
        STOP,
    }

    /**
     * Whether the screen coming on should start the looks by itself (12 Dec 2026 bug hunt).
     *
     * Android sends "user present" when the keyguard is **dismissed**. When the screen comes back on
     * before the phone's lock delay has run out (Samsung's "Lock automatically after…", Pixel's "Lock
     * after screen timeout", a lock set to None on some builds), there is no keyguard to dismiss, so no
     * "user present" ever follows — while screen-off had still taken every cover down and forgotten the
     * app. That is invariant 125's gap through a second door. So the screen coming on starts the looks
     * unless a keyguard is known to be up, in which case its dismissal will.
     *
     * Unknown (null) looks too: a look that finds the keyguard or a shade only looks past it, so
     * looking for nothing costs four reads, and not looking costs an uncovered app.
     */
    fun lookOnScreenOn(keyguardLocked: Boolean?): Boolean = keyguardLocked != true

    /**
     * @param active the package of the window really in front, or null when it cannot be read.
     * @param own our own package — our screens are never blocked, and our cover is a window too.
     * @param lastForeground the watcher's `lastForegroundPkg`. Screen-off clears it, so anything
     *   here was put back by an event after the unlock, and that event already decided the app.
     * @param activeIsTransient whether [active] is a shade, the keyguard's System UI or the keyboard:
     *   those sit over an app and say nothing about which one it is.
     * @param look this look's number, from 1.
     */
    fun next(
        active: String?,
        own: String,
        lastForeground: String?,
        activeIsTransient: Boolean,
        look: Int,
    ): Step = when {
        active == own -> Step.STOP
        active != null && !activeIsTransient ->
            if (active == lastForeground) Step.STOP else Step.DECIDE
        look < MAX_LOOKS -> Step.AGAIN
        else -> Step.STOP
    }
}
