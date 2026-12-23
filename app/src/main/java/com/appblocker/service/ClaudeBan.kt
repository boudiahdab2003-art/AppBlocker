package com.appblocker.service

/**
 * **Claude is blocked on this phone, completely and for good** (invariant 137).
 *
 * 23 Dec 2026, the owner's request to close this gap. Claude was the one AI app never read for blocked
 * words (invariant 96), so nothing here watched what was written in it. Built exactly like [GrokBan]:
 *  - **The app**: every package under Anthropic's own name (`com.anthropic.`).
 *  - **The websites**: claude.ai, claude.com and the developer console, which can chat too, in
 *    every browser, incognito tabs included.
 *  - **No switch**: it does not read the block list, Allowlist mode, Quick Block, a session or the
 *    update pause; only a new version of the app can change it.
 *
 * ⚠️ **The phone only.** He builds this app with Claude on his laptop, which nothing here touches.
 * Claude's models inside somebody else's app (Poe, Perplexity) are that app's, and are read for words.
 *
 * Pure, so [decideBlock] and [WebContentFilter.checkUrl] can ask it and the tests can pin it.
 */
internal object ClaudeBan {

    /** Anthropic's reverse domain: the Claude app and anything they publish next. */
    const val PACKAGE_PREFIX = "com.anthropic."

    val KNOWN_PACKAGES = setOf("com.anthropic.claude")

    fun isBannedApp(pkg: String): Boolean = pkg in KNOWN_PACKAGES || pkg.startsWith(PACKAGE_PREFIX)

    /** Matched as whole words anywhere in the address, the same way as [GrokBan.DOMAINS]. */
    val DOMAINS = listOf("claude.ai", "claude.com", "console.anthropic.com")

    /** The banned address [url] is on, or null. [url] is the address as the browser shows it. */
    fun bannedSite(url: String): String? {
        val lower = url.lowercase()
        if (lower.isBlank()) return null
        return DOMAINS.firstOrNull { WebContentFilter.containsWord(lower, it) }
    }
}
