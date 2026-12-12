package com.appblocker.service

/**
 * **Mi Browser is blocked on this phone, completely and for good** (invariant 131).
 *
 * 12 Dec 2026, his words, the same evening 1.203 went out: "Mi browser should always be blocked".
 * Built like [InstagramBan] and [GrokBan]: asked before every other rule in [decideBlock], so it does
 * not read the block list, Allowlist mode, Quick Block, a session, a lock or the unsupported-browser
 * rule — and it does not depend on Mi Browser being *recognised as a browser* either, which is the
 * question every other web layer starts with. Only a new version of the app can change it.
 *
 * The app only. Websites are not touched: blocked sites stay filtered in every browser he keeps.
 *
 * The packages are every name Xiaomi's browser has shipped under:
 *  - `com.mi.globalbrowser` — Mi Browser on global MIUI/HyperOS, which is what his phones run;
 *  - `com.mi.globalbrowser.mini` — Mi Browser Mini, the lite build;
 *  - `com.miui.browser` — MIUI's own browser (the one whose address bar invariant 20's Mi Browser
 *    report was about);
 *  - `com.android.browser` — the China-ROM name of the same app. ⚠️ On another brand this name is the
 *    old AOSP "Browser"; blocking that too is accepted: this list is his personal ban, like
 *    Instagram's, and the play version will have to revisit every one of them anyway.
 *
 * Pure, so [decideBlock] can ask it and the tests can pin it.
 */
internal object MiBrowserBan {

    val PACKAGES = setOf(
        "com.mi.globalbrowser",
        "com.mi.globalbrowser.mini",
        "com.miui.browser",
        "com.android.browser",
    )

    fun isBannedApp(pkg: String): Boolean = pkg in PACKAGES
}
