package com.appblocker.service

/**
 * **Taking a web address apart, in one place** (invariant 143).
 *
 * Seven places cut the site out of an address with `substringAfter("://")`, which finds the first
 * `://` anywhere. An address can carry a second one inside it, and then the first `://` belongs to
 * that: `listed.com/?from=https://google.com` was read as google.com, so the site on the screen was
 * never looked up, and a violation there was written down against the wrong site.
 *
 * Pure, for the tests. Nothing here decides whether a site is blocked.
 */
internal object WebAddress {

    /**
     * [address] without its scheme. A scheme stands at the front and holds no slash or dot; a
     * `://` further in belongs to an address carried inside this one, see [hostsIn].
     */
    fun withoutScheme(address: String): String {
        val a = address.trim()
        val at = a.indexOf("://")
        val isScheme = at >= 0 && a.take(at).all { it.isLetterOrDigit() || it in "+-:" }
        return if (isScheme) a.drop(at + 3) else a
    }

    /**
     * The site [address] is on, or null when it is not an address: a search being typed, a word
     * without a dot. Drops the scheme, a user name and the port, which an address can carry in
     * front of or behind the name.
     */
    fun hostIn(address: String): String? = rawHost(address.lowercase())?.let(::untranslated)

    private fun rawHost(lower: String): String? =
        withoutScheme(lower)
            .substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfterLast('@').substringBefore(':').trim('.')
            .takeIf { h -> '.' in h && h.none { it.isWhitespace() } }

    /**
     * Every site [address] names: the one it is on first, then any address carried inside it. An
     * archived copy (`web.archive.org/web/2020/https://site.com`) and a proxy show the site in the
     * second part, so a list of blocked sites has to look at each.
     *
     * Read as the address stands. An escaped address (`q=https%3A%2F%2Fsite.com`) is mostly a search
     * for a site, and that is not a visit to it.
     */
    fun hostsIn(address: String): List<String> {
        val inside = withoutScheme(address).split("://").drop(1)
        return (listOf(hostIn(address)) + inside.map { hostIn(it.substringBefore('&')) })
            .filterNotNull().distinct()
    }

    /**
     * The site [address] is on, when it names no other one, escaped or not. What is learned for good
     * asks this: on a redirect page (`l.site.com/?u=https%3A%2F%2Fother.com`) there is no telling
     * which of the two the violation belongs to.
     */
    fun onlyHostIn(address: String): String? =
        hostsIn(WebContentFilter.spacedUrl(address)).singleOrNull()

    /**
     * [address] as the word and site layers look through it: lower case, `+` and percent-escapes
     * read the way he typed them, and a translated page under its real name.
     */
    fun readable(address: String): String {
        val lower = address.lowercase()
        val host = rawHost(lower)?.takeIf { it.endsWith(TRANSLATED) }
        val real = if (host == null) lower else lower.replaceFirst(host, untranslated(host))
        return WebContentFilter.spacedUrl(real)
    }

    /**
     * One of his own entries, as it is compared with [readable].
     *
     * The box says "add a word **or site**", and the easy way to add a site is to paste its
     * address: `https://www.site.com/`. A browser shows `site.com`, so compared as written that
     * entry matched nothing, for good, and nothing said so. An address is therefore cut down to
     * what every spelling of it shares. A word or a phrase is only trimmed.
     *
     * Applied where the comparing is done, so an entry saved before this works too, and where an
     * entry is added, so the list shows him what is blocked.
     */
    fun entry(raw: String): String {
        val w = raw.trim().lowercase()
        if ('.' !in w || !looksLikeHost(w)) return w
        return bareSite(readable(withoutScheme(w)).trimEnd('/'))
    }

    /** One website, however a browser spells it: without `www.`, or the `m.` of its phone version. */
    fun bareSite(site: String): String {
        var s = site
        for (p in listOf("www.", "m.")) {
            if (s.startsWith(p) && '.' in s.drop(p.length).substringBefore('/')) s = s.drop(p.length)
        }
        return s
    }

    /** Where Google Translate shows a website, offered under every foreign result of a search. */
    private const val TRANSLATED = ".translate.goog"

    /**
     * `www-some--site-com.translate.goog` is `www.some-site.com`: a dot is written `-` and a hyphen
     * `--`. Read as written, no list knows the name and a blocked site opens in translation.
     */
    private fun untranslated(host: String): String =
        if (!host.endsWith(TRANSLATED)) host
        else host.removeSuffix(TRANSLATED).split("--").joinToString("-") { it.replace('-', '.') }
}
