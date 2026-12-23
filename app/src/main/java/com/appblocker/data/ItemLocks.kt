package com.appblocker.data

import android.content.Context
import android.os.SystemClock

/**
 * **Strict Mode for one thing at a time** (invariant 95). His ask on 25 Oct 2026: "I want this
 * website — just this website — blocked 50 days strict mode, but I am able to make other changes
 * more flexible." Strict locks every weakening at once, so a long lock on one site meant a month of
 * nothing else being editable.
 *
 * A lock names one blocked app (by package) or one blocked word (a website is a word, see
 * `WebContentFilter`) and a deadline. Until the deadline:
 *  - **it cannot be removed.** The rule lives on the writes, like every Strict rule
 *    (`WebFilterViewModel.editKeywords`, `AppListViewModel.commitQuickBlock`), not on the buttons —
 *    the editors stage their lists, and a stale staging would otherwise delete it silently;
 *  - **a locked app is blocked whatever else is going on** — Quick Block paused, between Pomodoro
 *    rounds, or in Allowlist mode. A lock that a pause could lift would be a pause with extra steps;
 *  - **it can be extended, never shortened.** [lock] keeps whichever deadline is later.
 *
 * The deadline is kept the way Strict keeps its own ([SessionClock]): monotonic within a boot,
 * wall clock after a restart, an impossible clock rejected. So it is exactly as hard to get round
 * as a Strict session — no harder, and the same known gap after a restart.
 *
 * Stored in prefs, one line per lock, so the watcher can read it synchronously on every decision
 * without touching Room (and no migration). The parsed list is cached in this process, which the
 * UI and the watcher share, and refreshed on every write.
 */
object ItemLocks {

    /** What a lock is on. Our own literals; they go into the stored line as-is. */
    object Kind {
        const val APP = "app"
        const val WORD = "word"
        val ALL = setOf(APP, WORD)
    }

    /** The choices the lock dialog offers, in days. No keyboard, so no dialog-inset trap. */
    val DAY_CHOICES = listOf(1, 7, 14, 30, 50, 90, 180, 365)

    /** The choices that end later than a lock with [remainingMs] left (0 = not locked yet). A
     *  shorter one would change nothing ([withLock]), so it must not be offered as if it did. */
    fun longerChoices(remainingMs: Long): List<Int> = DAY_CHOICES.filter { it * DAY_MS > remainingMs }

    /** What the dialog starts on: 30 days, or the next longer choice for a lock already past that. */
    fun startingChoice(remainingMs: Long): Int =
        longerChoices(remainingMs).let { if (30 in it) 30 else it.firstOrNull() ?: DAY_CHOICES.last() }

    private const val DAY_MS = 24 * 60 * 60_000L
    private const val PREFS = "item_locks"
    private const val KEY = "locks"

    /** One lock. Times as [SessionClock] wants them. */
    data class Lock(
        val kind: String,
        val key: String,
        val rtStart: Long,
        val rtEnd: Long,
        val wallStart: Long,
        val wallEnd: Long,
        val bootCount: Int,
    )

    // ---- pure -----------------------------------------------------------------------------

    /** Time left on [lock], at the given instants. 0 means it has ended. */
    internal fun remainingAt(lock: Lock, bootNow: Int, nowRt: Long, nowWall: Long): Long =
        SessionClock.remainingAt(
            lock.rtStart, lock.rtEnd, lock.wallStart, lock.wallEnd, lock.bootCount, bootNow, nowRt, nowWall,
        )

    /**
     * What a write may actually store: everything asked for, plus every locked item that is there
     * now. Taking a locked item off is refused; adding anything always goes through.
     */
    fun keepLocked(current: Set<String>, target: Set<String>, locked: Set<String>): Set<String> =
        target + (current intersect locked)

    /**
     * The lock list after locking [key] for [durationMs] from now: a new lock, or the old one if
     * it already runs longer — **a lock can be lengthened, never shortened**. Ended locks are
     * dropped on the way, but only ended ones: a lock the clock can't read right now
     * ([SessionClock.isOverAt]) stays, beside a new one on the same thing, and the readers below take
     * the longer of the two.
     */
    internal fun withLock(
        locks: List<Lock>,
        kind: String,
        key: String,
        durationMs: Long,
        bootNow: Int,
        nowRt: Long,
        nowWall: Long,
    ): List<Lock> {
        val kept = locks.filterNot { l ->
            SessionClock.isOverAt(
                l.rtStart, l.rtEnd, l.wallStart, l.wallEnd, l.bootCount, bootNow, nowRt, nowWall,
            )
        }
        fun left(l: Lock) = if (l.kind == kind && l.key == key) remainingAt(l, bootNow, nowRt, nowWall) else 0L
        if (kept.any { left(it) >= durationMs }) return kept
        val fresh = Lock(kind, key, nowRt, nowRt + durationMs, nowWall, nowWall + durationMs, bootNow)
        return kept.filterNot { left(it) > 0L } + fresh
    }

    /** What is left on each locked thing of [kind]; the longest, should it be locked twice. */
    internal fun remainingIn(
        locks: List<Lock>, kind: String, bootNow: Int, nowRt: Long, nowWall: Long,
    ): Map<String, LockStatus> = locks.filter { it.kind == kind }
        .map { it to remainingAt(it, bootNow, nowRt, nowWall) }
        .filter { (_, left) -> left > 0L }
        .sortedBy { (_, left) -> left } // the last of two with one key is the one that stays
        .associate { (l, left) -> l.key to LockStatus(left, progressAt(l, bootNow, nowRt, nowWall)) }

    internal fun encode(locks: List<Lock>): String = locks.joinToString("\n") { l ->
        listOf(
            l.kind, java.net.URLEncoder.encode(l.key, "UTF-8"),
            l.rtStart, l.rtEnd, l.wallStart, l.wallEnd, l.bootCount,
        ).joinToString("|")
    }

    internal fun decode(raw: String): List<Lock> = raw.lines().mapNotNull { line ->
        val p = line.split('|')
        if (p.size != 7 || p[0] !in Kind.ALL) return@mapNotNull null
        Lock(
            kind = p[0],
            key = runCatching { java.net.URLDecoder.decode(p[1], "UTF-8") }.getOrNull() ?: return@mapNotNull null,
            rtStart = p[2].toLongOrNull() ?: return@mapNotNull null,
            rtEnd = p[3].toLongOrNull() ?: return@mapNotNull null,
            wallStart = p[4].toLongOrNull() ?: return@mapNotNull null,
            wallEnd = p[5].toLongOrNull() ?: return@mapNotNull null,
            bootCount = p[6].toIntOrNull() ?: return@mapNotNull null,
        )
    }

    // ---- on the phone ---------------------------------------------------------------------

    @Volatile private var cache: List<Lock>? = null

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun all(context: Context): List<Lock> = cache ?: runCatching {
        decode(prefs(context).getString(KEY, "").orEmpty())
    }.getOrDefault(emptyList()).also { cache = it }

    /** Locks [key] for [days] days, or lengthens the lock it already has. */
    fun lock(context: Context, kind: String, key: String, days: Int) {
        if (days <= 0) return
        lockFor(context, kind, key, days * DAY_MS)
    }

    /** Locks [key] for [durationMs], or lengthens the lock it already has — the smart
     *  suggestions' "1 hour" and "until tomorrow morning" (invariant 113). Same rules as [lock]:
     *  it can be lengthened, never shortened, and never removed before it ends. */
    fun lockFor(context: Context, kind: String, key: String, durationMs: Long) {
        if (kind !in Kind.ALL || key.isBlank() || durationMs <= 0L) return
        synchronized(this) {
            val next = withLock(
                all(context), kind, key, durationMs,
                DeviceBoot.count(context), SystemClock.elapsedRealtime(), System.currentTimeMillis(),
            )
            // commit(): a lock that did not land would be a promise the app did not keep.
            prefs(context).edit().putString(KEY, encode(next)).commit()
            cache = next
        }
    }

    /**
     * Locks every one of [keys] for [durationMs], or lengthens the locks they already have — the
     * one-tap "I'm struggling" lock ([PanicLock], invariant 132). One write for all of them, so
     * the tap can never land half: either every app is locked or, if the write fails, none is
     * and the caller hears so. Same rules as [lockFor]: lengthened, never shortened.
     *
     * @return whether the locks were stored.
     */
    fun lockAllFor(context: Context, kind: String, keys: Collection<String>, durationMs: Long): Boolean {
        val ks = keys.filter { it.isNotBlank() }.distinct()
        if (kind !in Kind.ALL || ks.isEmpty() || durationMs <= 0L) return false
        synchronized(this) {
            val boot = DeviceBoot.count(context)
            val rt = SystemClock.elapsedRealtime()
            val wall = System.currentTimeMillis()
            var next = all(context)
            for (k in ks) next = withLock(next, kind, k, durationMs, boot, rt, wall)
            val ok = prefs(context).edit().putString(KEY, encode(next)).commit()
            if (ok) cache = next
            return ok
        }
    }

    /** Remaining time and elapsed share (0f..1f) of one live lock, for display only. */
    data class LockStatus(val remainingMs: Long, val progress: Float?)

    /** Elapsed fraction (0f..1f) of [lock] at the given instants, or null when inactive. */
    internal fun progressAt(lock: Lock, bootNow: Int, nowRt: Long, nowWall: Long): Float? {
        val rem = remainingAt(lock, bootNow, nowRt, nowWall)
        if (rem <= 0L) return null
        val elapsed = SessionClock.elapsedAt(
            lock.rtStart, lock.wallStart, lock.bootCount, bootNow, nowRt, nowWall,
        ).coerceAtLeast(0L)
        val total = elapsed + rem
        if (total <= 0L) return null
        return (elapsed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    /** Every live lock of [kind], key to millis left. */
    fun remaining(context: Context, kind: String): Map<String, Long> =
        statuses(context, kind).mapValues { it.value.remainingMs }

    /** Every live lock of [kind], key to remaining millis + elapsed fraction (display-only). */
    fun statuses(context: Context, kind: String): Map<String, LockStatus> = runCatching {
        remainingIn(
            all(context), kind,
            DeviceBoot.count(context), SystemClock.elapsedRealtime(), System.currentTimeMillis(),
        )
    }.getOrDefault(emptyMap())

    /** The keys of [kind] locked right now. */
    fun locked(context: Context, kind: String): Set<String> = remaining(context, kind).keys
}
