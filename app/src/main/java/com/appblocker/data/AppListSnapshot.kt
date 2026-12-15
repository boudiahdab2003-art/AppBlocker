package com.appblocker.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * **The saved copy of the app list**, so opening AppBlocker shows his apps at once instead of
 * "Loading apps…" every time (v1.205, his ask on 15 Dec 2026: "very dumb and inefficient").
 *
 * The list has to be let go of from memory when the screens close: the watcher shares the process
 * and a copy still holding them measured 58 MB against its own 11 (see
 * [InstalledAppsRepository.release]). What made every open slow was that letting go also meant
 * asking Android for every app's name and icon again, one app at a time. The names, Android's
 * category and each app's last-update time now live in a small file, the icons as PNGs beside it,
 * and only what changed since is asked for again — in the background, after the list is showing.
 *
 * Pure logic, so it is unit-tested: how the copy is written and read back, and which apps
 * [plan] says to keep, load again or drop. Nothing in it ever leaves the phone.
 */
object AppListSnapshot {

    /** Bump when the format changes: an older copy then reads as none, and the list is built anew. */
    const val VERSION = 1

    /**
     * After this long the whole list is read again, in the background, even if no app changed.
     * HyperOS can change an app's icon (a theme) or name (an OS update) without changing its
     * last-update time, and nothing else would ever notice.
     */
    const val FULL_REFRESH_MS = 7 * 24 * 60 * 60_000L

    /** One app as saved: [sysCategory] is Android's raw `ApplicationInfo.category`, resolved on
     *  every read so a Gemini answer or a newer baked-in map still applies. */
    data class Entry(
        val pkg: String,
        val label: String,
        val sysCategory: Int,
        val updatedAt: Long,
    )

    /**
     * [locale] is the system language the names were read in. [fullAt] is when every app was last
     * read — **not** when the file was last written: apps update daily, and an incremental write
     * that moved this forward would mean the weekly full read never comes.
     */
    data class Snapshot(
        val locale: String,
        val fullAt: Long,
        val entries: List<Entry>,
    )

    /** What to do with each app now installed: reuse it, read it again, or forget it. [full] means
     *  every app is being read again, so the new copy's [Snapshot.fullAt] is now. */
    data class Plan(
        val keep: Set<String>,
        val load: Set<String>,
        val drop: Set<String>,
        val full: Boolean,
    ) {
        val changed: Boolean get() = load.isNotEmpty() || drop.isNotEmpty()
    }

    fun encode(snapshot: Snapshot): String {
        val apps = JSONArray()
        snapshot.entries.forEach { e ->
            apps.put(
                JSONObject()
                    .put("p", e.pkg)
                    .put("l", e.label)
                    .put("c", e.sysCategory)
                    .put("u", e.updatedAt),
            )
        }
        return JSONObject()
            .put("v", VERSION)
            .put("locale", snapshot.locale)
            .put("fullAt", snapshot.fullAt)
            .put("apps", apps)
            .toString()
    }

    /**
     * The copy, or **null for anything that is not a whole, current-format copy** — a missing
     * file, a half-written one, an older format, an empty list. Null is never an error to the
     * caller: it simply builds the list from Android the way it always did.
     */
    fun decode(text: String?): Snapshot? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(text)
            if (root.optInt("v", -1) != VERSION) return null
            val arr = root.getJSONArray("apps")
            val entries = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Entry(
                    pkg = o.getString("p"),
                    label = o.getString("l"),
                    sysCategory = o.getInt("c"),
                    updatedAt = o.getLong("u"),
                )
            }
            // An empty list was never written on purpose (see plan): treat it as no copy.
            if (entries.isEmpty()) return null
            Snapshot(
                locale = root.getString("locale"),
                fullAt = root.getLong("fullAt"),
                entries = entries,
            )
        }.getOrNull()
    }

    /**
     * Compares the saved copy against what Android says is installed now.
     *
     * @param cached the copy the list on screen came from, or null if there is none.
     * @param withIcon apps whose icon is actually in memory — one whose PNG was missing or
     *   unreadable is read again rather than shown blank for good.
     * @param current every launchable app now installed, with its last-update time.
     *
     * **An empty [current] is a failed read, never "no apps installed"** (invariant 10): the plan
     * keeps everything and changes nothing, so a PackageManager hiccup cannot wipe the copy and
     * leave him with an empty picker.
     */
    fun plan(
        cached: Snapshot?,
        withIcon: Set<String>,
        current: Map<String, Long>,
        locale: String,
        now: Long,
    ): Plan {
        val saved = cached?.entries?.associateBy { it.pkg }.orEmpty()
        if (current.isEmpty()) {
            return Plan(keep = saved.keys, load = emptySet(), drop = emptySet(), full = false)
        }
        val age = cached?.let { now - it.fullAt }
        // A negative age is a clock set back: read everything once rather than trust it.
        val full = cached == null || cached.locale != locale ||
            age == null || age < 0 || age >= FULL_REFRESH_MS
        val drop = saved.keys - current.keys
        if (full) return Plan(keep = emptySet(), load = current.keys, drop = drop, full = true)

        val keep = HashSet<String>()
        val load = HashSet<String>()
        current.forEach { (pkg, updatedAt) ->
            val e = saved[pkg]
            if (e != null && e.updatedAt == updatedAt && pkg in withIcon) keep += pkg else load += pkg
        }
        return Plan(keep = keep, load = load, drop = drop, full = false)
    }
}
