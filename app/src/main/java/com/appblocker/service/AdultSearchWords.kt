package com.appblocker.service

/**
 * **Words that only mean something in a search** (invariant 136).
 *
 * German has everyday words for brothels and sex work that the other lists cannot hold. On a page
 * they are news, an insult or a joke, and the word pack reads pages; in the path of an address they
 * are a newspaper headline, and `adult_keywords.txt` matches the whole address. Typed into a search
 * they are a person looking for it. So this list is matched against the **search** alone: the text
 * behind `q=` and its relatives, on any site.
 *
 * Some are ordinary words even there ("escort" is also a car, "puff" is also pastry). Those are
 * marked `+` in `adult_search_words.txt` and count only when the search is that word and nothing
 * else, or also names a place or "near me" (`@` lines), and never beside a word that settles the
 * other meaning (`-` lines). Where a place says nothing either, because the word is also a name, a number
 * or a swear word, it is marked `=` and counts only as the whole search (invariant 152).
 *
 * ⚠️ **Half-typed text is not a search.** The address bar hands over every letter as it is typed, so
 * "escort" would fire on the way to "escort vehicle", and a hit locks the browser for hours. Text
 * that is not an address counts only once it can no longer be the start of something else: a
 * phrase of two words or more, or a word together with a place.
 */
internal class AdultSearchWords(lines: List<String>) {

    private val places = lines.filter { it.startsWith("@") }.map { fold(it.drop(1)) }
    private val otherMeanings = lines.filter { it.startsWith("-") }.map { fold(it.drop(1)) }
    private val needPlace = lines.filter { it.endsWith("+") }.map { fold(it.dropLast(1)) }
    private val alone = lines.filter { it.endsWith("=") }.map { fold(it.dropLast(1)) }
    private val always = lines
        .filterNot { it.startsWith("@") || it.startsWith("-") || it.endsWith("+") || it.endsWith("=") }
        .map(::fold)

    /** The listed word [address] is a search for, or null. */
    fun match(address: String): String? {
        val submitted = searchIn(address)
        if (submitted != null) {
            val s = fold(submitted)
            return always.firstOrNull { has(s, it) }
                ?: needPlace.firstOrNull { s == it || (has(s, it) && placed(s)) }
                ?: alone.firstOrNull { s == it }
        }
        if (WebAddress.hostIn(address) != null) return null
        val typed = fold(address)
        return always.firstOrNull { has(typed, it) && (' ' in it || placed(typed)) }
            ?: needPlace.firstOrNull { has(typed, it) && placed(typed) }
    }

    private fun placed(s: String) =
        places.any { has(s, it) } && otherMeanings.none { has(s, it) }

    private fun has(s: String, word: String) = WebContentFilter.containsWord(s, word)

    companion object {
        val EMPTY = AdultSearchWords(emptyList())

        /** The names search boxes give the typed text in an address. */
        private val PARAMS = setOf(
            "q", "query", "p", "text", "search_query", "search", "searchterm", "keyword",
            "keywords", "k", "s", "term", "suche", "suchbegriff", "wd",
        )

        /** One spelling for a hyphen and a space ("escort-service"), and for the Arabic variants. */
        private fun fold(s: String): String =
            WebContentFilter.normalizeArabic(s.lowercase().replace('-', ' ')).trim()
                .replace(SPACES, " ")

        private val SPACES = Regex("\\s+")

        /** What was searched for in [address], or null when it holds no search. */
        fun searchIn(address: String): String? {
            val query = address.substringAfter('?', "")
            if (query.isEmpty() || WebAddress.hostIn(address) == null) return null
            return query.substringBefore('#').split('&')
                .firstOrNull { it.substringBefore('=').lowercase() in PARAMS && '=' in it }
                ?.let { WebContentFilter.spacedUrl(it.substringAfter('=')) }
                ?.takeIf { it.isNotBlank() }
        }
    }
}
