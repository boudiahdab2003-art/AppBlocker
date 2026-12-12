package com.appblocker.service

/**
 * **The home screen's own "Uninstall AppBlocker?" popup** — the screen he left through on
 * 26 Nov 2026 (invariant 110).
 *
 * The guard only ever read Settings and Android's package installers ([GuardPackages]). On a Pixel
 * that is enough: Launcher3 hands an uninstall to the package installer, whose confirmation
 * `uninstallConfirmation` already bounces. HyperOS's launcher (`com.miui.home`) shows its own
 * popup instead, and a package the guard never read cannot be guarded. With "Prevent uninstall"
 * off, long-press ▸ Uninstall ▸ confirm took the app and every block with it.
 *
 * Pure, so it can be tested; the watcher hands it what it read. Three conditions, all needed:
 *  - **a popup**, not the home grid. The grid names AppBlocker (its icon label) and, while any
 *    icon is being dragged, shows an "Uninstall" drop target — so the grid alone must never match.
 *    A popup is a window whose event class says dialog/popup, or one clearly shorter than the
 *    screen (see [isPopup]).
 *  - **naming AppBlocker** — another app's uninstall is none of our business. Named by the POPUP,
 *    not by an icon behind it: see [matches] (invariant 127).
 *  - **an uninstall word**, in the languages his phones run.
 *
 * Blank text answers null ("can't tell") and must not bounce, exactly as `aboutUs` does: the
 * popup has only just opened, nothing can have been tapped, and its content events follow.
 */
internal object LauncherUninstall {

    /** Words for removing an app. Lowercase, and run through the same Arabic fold as the screen
     *  text (`WebContentFilter.normalizeArabic`), so the alef-less spelling is the one stored. */
    val UNINSTALL_WORDS = listOf(
        "uninstall", "deinstall", "delete", "remove", "löschen", "entfernen",
        "الغاء التثبيت", "حذف",
    )

    /** A window shorter than this share of the screen is a popup rather than the home screen. */
    const val POPUP_MAX_HEIGHT_FRACTION = 0.85f

    /** How long a dialog/popup class name seen on a launcher event keeps vouching for the window
     *  in front — its own content events carry view classes, which say nothing. */
    const val POPUP_HINT_MS = 5_000L

    /** Whether an event class name says "this window is a dialog or popup". */
    fun classSaysPopup(className: String?): Boolean {
        val c = className?.lowercase() ?: return false
        return "dialog" in c || "popup" in c
    }

    /**
     * @param popupHinted a dialog/popup class name was seen on a launcher event moments ago.
     * @param heightFraction the active window's height over the screen's, or null if unreadable.
     */
    fun isPopup(popupHinted: Boolean, heightFraction: Float?): Boolean =
        popupHinted || (heightFraction != null && heightFraction > 0f &&
            heightFraction < POPUP_MAX_HEIGHT_FRACTION)

    /**
     * The cheap first look, on the window's text as one string: could this be about us at all?
     * Only a `true` here is worth the second walk [matches] needs. Never the whole answer on its
     * own — see [matches] for the 11 Dec 2026 covers it raised over other apps' uninstalls.
     *
     * @param text the active window's text, lowercased and Arabic-folded.
     */
    fun mightMatch(text: String, popup: Boolean): Boolean? {
        if (text.isBlank()) return null
        if (!popup) return false
        if (US !in text) return false
        return hasUninstallWord(text)
    }

    /**
     * One node's text, and whether it sits on an **app's icon or a list row** — something
     * long-pressable, or an item of a list or grid. The home screen, the app drawer and Settings'
     * app list all name every app, us included, and that name is never what an uninstall popup is
     * asking about.
     */
    data class Piece(val text: String, val inItem: Boolean)

    /**
     * **Whether the popup itself names us** — not merely the window it is drawn in (invariant 127).
     *
     * 11 Dec 2026, his words: "when i press to uninstall any app it tries to block me thinking im
     * trying to uninstall it" — seven `guard-launcher` covers in one day in report #342. The first
     * rule read the whole window as one string, and on HyperOS the long-press menu (with its
     * "Uninstall") is drawn in the same window as the home screen, whose icon row says
     * "AppBlocker". Any app's menu, on a page that showed our icon, read as "Uninstall AppBlocker".
     *
     * So the name has to come from the popup, in one of two shapes:
     *  - one line that names us AND says uninstall — `Uninstall "AppBlocker"?`;
     *  - a line naming us that is **not** an icon or a list row (a dialog's title), with an
     *    uninstall word anywhere in the window — title `AppBlocker`, button `Uninstall`.
     *
     * Blank answers null ("can't tell"), as before. Device admin (Prevent uninstall) stays the
     * first line: with it on, Android refuses to remove us whatever this answers.
     *
     * @param pieces every node's text, lowercased and Arabic-folded, in any order.
     */
    fun matches(pieces: List<Piece>, popup: Boolean): Boolean? {
        if (pieces.all { it.text.isBlank() }) return null
        if (!popup) return false
        if (pieces.any { US in it.text && hasUninstallWord(it.text) }) return true
        val namedOutsideIcons = pieces.any { !it.inItem && US in it.text }
        return namedOutsideIcons && pieces.any { hasUninstallWord(it.text) }
    }

    private const val US = "appblocker"

    private fun hasUninstallWord(text: String): Boolean = UNINSTALL_WORDS.any { it in text }
}
