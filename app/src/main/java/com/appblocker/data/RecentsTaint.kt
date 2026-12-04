package com.appblocker.data

import android.content.Context

/**
 * **Apps whose picture in Recents shows something a cover was hiding** (invariant 126).
 *
 * Android takes the picture of a task for Recents when the task leaves the screen, from the app's
 * own window, and every cover in this app is a window drawn *over* that one. So an app that leaves
 * the front, or is on screen when it goes off, while a cover is over it leaves behind a picture of
 * exactly what the cover was hiding: the blocked page, the image he had tapped. That picture stays
 * in Recents after the app itself is unblocked, a browser most of all, which is only ever covered
 * page by page. This list is how [com.appblocker.service.RecentsScreen] knows which cards to hide
 * on top of the apps that are blocked right now.
 *
 * An app comes off the list the next time it leaves the front with no cover over it: Android has
 * just taken a new picture, of something the blocker let him see.
 *
 * ⚠️ **Package names, kept on this phone.** It is read only by the watcher, and it is in no report:
 * which apps were covered is the kind of fact [BlockLog] counts but never names.
 *
 * The wall clock is used only to forget, after [KEEP_MS] without being seen. A clock set back keeps
 * an entry longer; a clock set forward forgets early, which shows a picture, as before this existed.
 */
object RecentsTaint {

    private const val PREFS = "recents_taint"
    private const val KEY = "apps"

    /** An entry nobody has seen for this long is forgotten — storage bound, not a rule. */
    const val KEEP_MS = 14L * 24 * 60 * 60_000L

    /** At most this many apps are kept; the oldest go first. */
    const val MAX_APPS = 30

    /** The list as last read or written, so the watcher's hot path reads no disk. Main thread. */
    @Volatile private var cache: Map<String, Long>? = null

    /** The apps whose Recents picture should stay hidden, at [now]. */
    fun packages(context: Context, now: Long = System.currentTimeMillis()): Set<String> =
        load(context).filterValues { now - it < KEEP_MS }.keys

    /**
     * [pkg] has just left the front (or the screen went off over it), with a cover over it if
     * [covered]. Writes only when that changes the list, because this runs on every app switch.
     */
    fun note(context: Context, pkg: String, covered: Boolean, now: Long = System.currentTimeMillis()) {
        runCatching {
            val current = load(context)
            val next = update(current, pkg, covered, now)
            if (next == current) return
            cache = next
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, encode(next)).apply()
        }
    }

    /** Pure: the list once [pkg] has left the front at [now], [covered] or not. */
    internal fun update(current: Map<String, Long>, pkg: String, covered: Boolean, now: Long): Map<String, Long> {
        val kept = current.filter { (p, at) -> p != pkg && now - at < KEEP_MS }
        if (!covered) return kept
        val added = kept + (pkg to now)
        if (added.size <= MAX_APPS) return added
        return added.entries.sortedByDescending { it.value }.take(MAX_APPS)
            .associate { it.key to it.value }
    }

    internal fun encode(list: Map<String, Long>): String =
        list.entries.joinToString(";") { "${it.key}@${it.value}" }

    internal fun decode(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(';').mapNotNull { entry ->
            val pkg = entry.substringBefore('@', "").trim()
            val at = entry.substringAfter('@', "").toLongOrNull()
            if (pkg.isEmpty() || at == null) null else pkg to at
        }.toMap()
    }

    private fun load(context: Context): Map<String, Long> = cache ?: runCatching {
        decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
    }.getOrDefault(emptyMap()).also { cache = it }
}
