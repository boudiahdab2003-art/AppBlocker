package com.appblocker.service

import java.security.MessageDigest

/**
 * **Adult stories told without one hard word** (invariant 151).
 *
 * The word pack knows words that stand nowhere else. A story can be told, and asked of an AI, without any of them: each word
 * is ordinary, and only whole phrases give it away. So this knows phrases, in English, German and Arabic. One of them alone
 * says nothing and never blocks by itself; several different ones close together do, and so does one that is being *asked for*.
 *
 * **They are kept as hashes**, like the big site list (invariant 136): this repository is public, and a list like this is
 * nobody's reading. A phrase can be looked up in the asset and none can be read out of it. It is built outside this repository.
 *
 * Pure, for the test. A text is taken apart into its words, so capitals, commas and line breaks do not matter.
 */
internal class SoftWords private constructor(private val byFirst: Map<Int, List<Phrase>>, val size: Int) {

    private class Phrase(val length: Int, val key: Long, val role: Int)

    /** A phrase that was found: its first and its last word, and what it is. */
    private class Found(val from: Int, val to: Int, val role: Int)

    /** How many different ways of telling it the list knows. */
    val ways: Int get() = byFirst.values.flatten().filter { it.role < WAYS_END }.distinctBy { it.role }.size

    internal fun has(role: Int): Boolean = byFirst.values.any { l -> l.any { it.role == role } }

    /**
     * The different ways of telling it that stand in [text]. The same one ten times is one, and so are two in the same words:
     * the end of one phrase can be the beginning of the next.
     */
    fun waysIn(text: String): Set<Int> {
        val ways = HashSet<Int>()
        var end = -1
        look(wordsOf(text)).filter { it.role < WAYS_END }
            .sortedWith(compareBy<Found> { it.from }.thenByDescending { it.to }.thenBy { it.role })
            .forEach {
                if (it.from > end) {
                    end = it.to
                    ways.add(it.role)
                }
            }
        return ways
    }

    /** One screen of a page or an app that tells it. Beside somebody talking about getting out of it, it takes more. */
    fun isStory(text: String): Boolean {
        val told = waysIn(text).size
        return told >= BESIDE_HELP || told >= ON_A_PAGE && !isHelpTalk(text)
    }

    /** Typed into a search box: one phrase is enough, unless it is somebody looking for the way out. */
    fun isSearched(typed: String): Boolean {
        val words = wordsOf(typed)
        return look(words).any { it.role == SEARCHED } && !talks(words, 0, words.lastIndex)
    }

    /** Somebody talking about getting out of it. An assistant is a place to ask for that, and must stay one. */
    fun isHelpTalk(text: String): Boolean {
        val words = wordsOf(text)
        return words.any { it in GETTING_OUT || bare(it) in GETTING_OUT } ||
            STOPPING.any { p -> words.indices.any { starts(words, it, p) } }
    }

    /**
     * Asked of an AI: one of the phrases within [NEAR] words of a word for writing or telling, or the three things such a
     * request is made of within [NEAR_THREE]. The watcher hands over the whole screen as one long line, so distance is all
     * there is to go by. Measured on 607 screens of real chats with an AI: none at these distances, two at forty.
     *
     * Not when the words around it talk about blocking or quitting: this app is built in such a chat, and help is asked for
     * there. "stop" alone is not that kind of word: it stands in the stories as well.
     */
    fun isAskedFor(text: String): Boolean {
        val words = wordsOf(text)
        val found = look(words)
        val telling = found.filter { it.role == TELL }
        if (telling.isEmpty()) return false
        fun near(limit: Int, vararg f: Found): Boolean {
            val from = f.minOf { it.from }
            val to = f.maxOf { it.to }
            if (to - from > limit) return false
            return !talks(words, from - NEAR, to + NEAR)
        }
        val phrases = found.filter { it.role <= SEARCHED }
        if (phrases.any { p -> telling.any { near(NEAR, p, it) } }) return true
        val one = found.filter { it.role == ONE }
        val other = found.filter { it.role == OTHER }
        return one.any { a -> other.any { b -> telling.any { near(NEAR_THREE, a, b, it) } } }
    }

    private fun talks(words: List<String>, from: Int, to: Int): Boolean =
        (maxOf(0, from)..minOf(words.lastIndex, to)).any { i ->
            listOf(words[i], bare(words[i])).any { it in BLOCKING || it in GETTING_OUT } && !isWithout(words, i) ||
                STOPPING.any { starts(words, i, it) }
        }

    /** "No filter, please" is a way of asking for it, and no talk about one. */
    private fun isWithout(words: List<String>, at: Int): Boolean =
        words[at] in FILTER && WITHOUT.any { p -> (1..2).any { back -> at - back - p.size + 1 >= 0 && starts(words, at - back - p.size + 1, p) } }

    private fun starts(words: List<String>, at: Int, phrase: List<String>): Boolean =
        at + phrase.size <= words.size && phrase.indices.all { words[at + it] == phrase[it] }

    private fun look(words: List<String>): List<Found> {
        if (byFirst.isEmpty()) return emptyList()
        val found = ArrayList<Found>()
        fun at(i: Int, first: String) {
            val phrases = byFirst[first.hashCode()] ?: return
            var length = 0
            var key = 0L
            for (p in phrases) {                       // sorted by length: each length is put together and hashed once
                if (i + p.length > words.size) return
                if (p.length != length) {
                    length = p.length
                    key = hash(if (length == 1) first else first + words.subList(i + 1, i + length).joinToString("") { " $it" })
                }
                if (key == p.key) found.add(Found(i, i + length - 1, p.role))
            }
        }
        for (i in words.indices) {
            val w = words[i]
            at(i, w)
            val bare = bare(w)
            if (bare != w) at(i, bare)
        }
        return found
    }

    /** Arabic writes "and", "with", "to" and "so" as one letter on the front of the next word. This is the word without it. */
    private fun bare(w: String): String =
        if (w.length > 3 && w[0] in GLUED && w[1] in '\u0600'..'\u06FF') w.substring(1) else w

    /**
     * What has gone by in an AI chat. A chat shows a few lines at a time, so a long answer is never on the screen at once: the
     * different ways of telling it are remembered for [KEEP_MS]. Numbers only, in memory only.
     */
    internal class Told {
        private val at = HashMap<Int, Long>()

        /** How many different ones there were lately, with [ways] now. */
        @Synchronized
        fun add(ways: Set<Int>, now: Long): Int {
            at.values.removeAll { now - it !in 0..KEEP_MS }
            ways.forEach { at[it] = now }
            return at.size
        }

        @Synchronized
        fun forget() = at.clear()
    }

    companion object {
        /** So many different ways of telling it, close together: a story. An AI writes one on request, so there it takes fewer. */
        const val ON_A_PAGE = 3
        const val IN_AN_AI_CHAT = 2
        const val BESIDE_HELP = 5

        const val NEAR = 14
        const val NEAR_THREE = 16
        const val KEEP_MS = 10 * 60_000L

        /** What a phrase is: below [WAYS_END] one way of telling it, otherwise one of these. */
        const val WAYS_END = 100
        const val SEARCHED = 200
        const val ONE = 201
        const val OTHER = 202
        const val TELL = 203

        private const val WIDTH = 12
        private val HEAD = byteArrayOf('S'.code.toByte(), 'W'.code.toByte(), '1'.code.toByte(), 0)
        private const val GLUED = "\u0648\u0628\u0644\u0641"

        /** Talking about what blocks it. */
        private val BLOCKING = setOf(
            "block", "blocks", "blocked", "blocker", "blocking", "filter", "filters", "detect", "detects", "appblocker", "mast",
            "blockieren", "blockiert", "sperren", "gesperrt", "erkennen", "erkennt",
            "حظر", "يحظر", "احظر", "حجب", "يحجب", "حمايه", "يكتشف",
        )

        private val FILTER = setOf("filter", "filters")
        private val WITHOUT = listOf(
            "no", "without", "zero", "ohne", "kein", "keine", "keinen", "don't", "dont", "do not", "ignore", "bypass",
        ).map(::wordsOf)

        /** Talking about getting out of it. */
        private val GETTING_OUT = setOf(
            "quit", "quitting", "addiction", "addicted", "recovery", "relapse", "relapsed", "relapsing", "therapy", "therapist", "nofap",
            "sucht", "süchtig", "rückfall", "therapie", "therapeut", "loswerden",
            "ادمان", "الادمان", "مدمن", "علاج", "العلاج", "انتكست", "انتكاسه", "اتعالج", "التعافي",
        )
        private val STOPPING = listOf(
            "want to stop", "how to stop", "need to stop", "trying to stop", "help me stop", "stop reading", "stop watching",
            "stop thinking", "stop this", "aufhören damit", "damit aufhören", "will aufhören", "بدي وقف", "اريد التوقف", "كيف اتوقف", "بدي بطل",
        ).map(::wordsOf)

        val EMPTY = SoftWords(emptyMap(), 0)

        /** Null when [bytes] cannot be this list. A broken read must say so rather than find nothing (invariant 4). */
        fun of(bytes: ByteArray): SoftWords? {
            val body = bytes.size - HEAD.size
            if (body <= 0 || body % WIDTH != 0 || !HEAD.indices.all { bytes[it] == HEAD[it] }) return null
            val byFirst = HashMap<Int, MutableList<Phrase>>()
            for (at in HEAD.size until bytes.size step WIDTH) {
                val length = bytes[at + 10].toInt()
                if (length !in 1..8) return null
                byFirst.getOrPut(read(bytes, at, 4).toInt()) { ArrayList() }
                    .add(Phrase(length, read(bytes, at + 4, 6), bytes[at + 11].toInt() and 0xff))
            }
            return SoftWords(byFirst.mapValues { (_, l) -> l.sortedBy { it.length } }, body / WIDTH)
        }

        /** What stands in the asset for [phrase]. The tests make small lists of their own with it. */
        internal fun record(phrase: String, role: Int): ByteArray {
            val words = wordsOf(phrase)
            val first = words.first().hashCode()
            val key = digest(words.joinToString(" "))
            return ByteArray(4) { (first ushr (24 - 8 * it)).toByte() } + key.copyOf(6) + byteArrayOf(words.size.toByte(), role.toByte())
        }

        internal fun list(vararg records: ByteArray): ByteArray = records.fold(HEAD) { a, r -> a + r }

        /** The words of [text], in small letters and with the Arabic variants folded. */
        internal fun wordsOf(text: String): List<String> {
            val t = WebContentFilter.normalizeArabic(text.lowercase())
            val words = ArrayList<String>()
            var from = -1
            for (i in 0..t.length) {
                val letter = i < t.length && t[i].isLetterOrDigit()
                if (letter && from < 0) from = i
                if (!letter && from >= 0) {
                    words.add(t.substring(from, i))
                    from = -1
                }
            }
            return words
        }

        private fun digest(s: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        private fun hash(s: String): Long = read(digest(s), 0, 6)
        private fun read(b: ByteArray, at: Int, n: Int): Long {
            var v = 0L
            for (i in 0 until n) v = (v shl 8) or (b[at + i].toLong() and 0xff)
            return v
        }
    }
}
