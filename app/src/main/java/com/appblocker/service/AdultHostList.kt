package com.appblocker.service

import java.security.MessageDigest

/**
 * **The big list of adult and paid-sex sites, stored so that nobody can read it** (invariant 136).
 *
 * 21 Dec 2026, his words: *"i want sex websites and prostitutions websites blocked im in germany"*.
 * `adult_domains.txt` holds about a hundred names, every one of them international: it had no German
 * site and no escort, brothel or sex-ad site at all, in any language. A list that covers those has
 * well over a hundred thousand names, which is too many to match as substrings on every address, and
 * writing the names down would put a directory of exactly these sites in a public repository and
 * inside the app on his phone. So the asset holds five bytes per site: the start of the SHA-256 of
 * its name, sorted. A name can be looked up in it and none can be read out of it.
 *
 * Matching is on the **host**, whole: the name in the address bar and each of its parents
 * (`de.m.example.com`, `m.example.com`, `example.com`), never a bare ending such as `com`. So a
 * page that mentions a listed site, a search for it, or a longer name that merely ends the same way
 * is not a match. ⚠️ It therefore cannot fall back to page text when no address was read; the
 * readable lists still do.
 *
 * Built by `tools/build_adult_hosts.py`, which also says what the list is made of and how a wrong
 * entry is taken out. Five bytes over about 140,000 names makes a chance match one in some millions
 * of different sites visited.
 */
internal class AdultHostList private constructor(private val hashes: ByteArray) {

    /** How many sites are listed. */
    val size: Int get() = hashes.size / WIDTH

    /** The listed name [host] falls under (itself or a parent), or null. */
    fun match(host: String?): String? {
        if (hashes.isEmpty()) return null
        var name = host?.trim('.')?.takeIf { '.' in it } ?: return null
        while (true) {
            if (contains(hash(name))) return name
            name = name.substringAfter('.')
            if ('.' !in name) return null
        }
    }

    private fun contains(key: Long): Boolean {
        var lo = 0
        var hi = size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val at = read(hashes, mid * WIDTH)
            when {
                at < key -> lo = mid + 1
                at > key -> hi = mid - 1
                else -> return true
            }
        }
        return false
    }

    companion object {
        /** Bytes kept of each name's SHA-256. The build script uses the same number. */
        const val WIDTH = 5

        val EMPTY = AdultHostList(ByteArray(0))

        /** Null when [bytes] cannot be this list: cut short, or empty. A broken read must say so
         *  rather than answer "not listed" for every site (invariant 4). */
        fun of(bytes: ByteArray): AdultHostList? =
            if (bytes.isEmpty() || bytes.size % WIDTH != 0) null else AdultHostList(bytes)

        private fun read(b: ByteArray, at: Int): Long {
            var v = 0L
            for (i in 0 until WIDTH) v = (v shl 8) or (b[at + i].toLong() and 0xff)
            return v
        }

        private fun hash(name: String): Long =
            read(MessageDigest.getInstance("SHA-256").digest(name.toByteArray(Charsets.UTF_8)), 0)

        /**
         * The host in an address-bar text, or null when it is not an address: a search being typed,
         * a word without a dot. Drops the scheme, a user name and the port, which an address can
         * carry in front of or behind the name.
         */
        fun hostIn(address: String): String? =
            address.trim().lowercase().substringAfter("://")
                .substringBefore('/').substringBefore('?').substringBefore('#')
                .substringAfterLast('@').substringBefore(':').trim('.')
                .takeIf { h -> '.' in h && h.none { it.isWhitespace() } }
    }
}
