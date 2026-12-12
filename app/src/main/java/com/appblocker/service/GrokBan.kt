package com.appblocker.service

/**
 * **Grok is blocked on this phone, completely and for good** (invariant 128).
 *
 * 12 Dec 2026, his words: "Make grok always blocked i just use it for these stuff" — Grok is not a
 * tool he needs, it is somewhere a relapse happens. Built exactly like [InstagramBan] (invariant
 * 112), because his answer then — "Never from the phone" — is the shape he asked for again:
 *  - **The app**: every package under xAI's own name (`ai.x.`), the Grok app and anything new.
 *  - **The websites**: grok.com, xAI's own site (`x.ai`, which carries grok.x.ai and the login),
 *    and Grok inside X's website (`x.com/i/grok`, `twitter.com/i/grok`) — in every browser.
 *  - **No switch**: it does not read the block list, Allowlist mode, Quick Block, a session or the
 *    update pause; only a new version of the app can change it.
 *
 * ⚠️ **Not the Grok tab inside the X app.** That is X's own screen, in X's package; nothing here
 * can tell it from the rest of X. Blocking X itself closes it, and that is his call, not this file's.
 *
 * Pure, so [decideBlock] and [WebContentFilter.checkUrl] can ask it and the tests can pin it.
 */
internal object GrokBan {

    /** xAI's reverse domain (x.ai): the Grok app (`ai.x.grok`) and anything they publish next. */
    const val PACKAGE_PREFIX = "ai.x."

    val KNOWN_PACKAGES = setOf("ai.x.grok")

    fun isBannedApp(pkg: String): Boolean = pkg in KNOWN_PACKAGES || pkg.startsWith(PACKAGE_PREFIX)

    /**
     * Matched as whole words anywhere in the address (`.` and `/` are boundaries), the same way as
     * [InstagramBan.DOMAINS]: `grok.com/imagine` and `accounts.x.ai` hit, `max.ai` and
     * `x.com/home` do not. The X paths are listed twice because `x.com/i/grok` cannot match inside
     * `twitter.com/i/grok` — the `r` before the `x` is not a boundary.
     */
    val DOMAINS = listOf(
        "grok.com",
        "x.ai",
        "x.com/i/grok",
        "twitter.com/i/grok",
    )

    /** The banned address [url] is on, or null. [url] is the address as the browser shows it. */
    fun bannedSite(url: String): String? {
        val lower = url.lowercase()
        if (lower.isBlank()) return null
        return DOMAINS.firstOrNull { WebContentFilter.containsWord(lower, it) }
    }
}
