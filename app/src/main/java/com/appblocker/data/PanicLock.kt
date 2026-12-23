package com.appblocker.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.appblocker.service.GrokBan
import com.appblocker.service.InstagramBan
import com.appblocker.service.LowBatteryLock
import com.appblocker.service.MiBrowserBan
import com.appblocker.service.currentImePackage
import com.appblocker.service.findEssentialPackages
import java.util.Calendar

/**
 * **One tap, and every social media app plus YouTube is locked until 6:00** (invariant 132).
 *
 * 14 Dec 2026, his words: "when i became addictive i want a 1 click protocol inside the app i dont
 * have the will to enter quick block and wait for the app to load … This 1 click protocol should
 * block all social media apps except whatsapp to a certain time include youtube until i get better".
 * His picks the same day: **until 6:00 the next morning**, and **nothing else** — not the AI apps,
 * not the browsers.
 *
 * - **It is a lock, not a rule.** Each app gets an [ItemLocks] lock, which is what makes it
 *   unbreakable: a lock is blocked through a paused Quick Block and Allowlist mode, is kept on every
 *   write of the block list, and can be lengthened, never shortened. Nothing here is a new
 *   enforcement path; the watcher already asks `itemLocked` for every decision.
 * - **No loading.** The tap reads the installed apps straight from Android, without the icons the
 *   app pickers decode (that decoding is the wait he named). It never touches the Quick Block list.
 * - **Which apps:** [SOCIAL_FEEDS][WordSkip.SOCIAL_FEEDS] by name (feeds, dating, Telegram,
 *   Discord), anything else the phone calls social media that is not a messenger, and YouTube and
 *   its alternative apps. **WhatsApp is spared by name**; so are the other messengers (texts, Signal,
 *   Messenger, Teams, Zoom), which are how people reach him, and the phone's essentials. Instagram,
 *   Grok and Mi Browser are left out because they are already blocked for good.
 *
 * Pure except [engage] and [lockedNow], so the choice of apps and the time are tested.
 */
object PanicLock {

    /** YouTube and the apps that play it without Google's (ReVanced, Vanced, NewPipe, LibreTube).
     *  Not YouTube Music, not YouTube Kids. */
    val YOUTUBE: Set<String> = setOf(
        "com.google.android.youtube", "app.revanced.android.youtube", "com.vanced.android.youtube",
        "org.schabi.newpipe", "com.github.libretube",
    )

    /** Kept open by name — his words: "except whatsapp". */
    val SPARED: Set<String> = setOf("com.whatsapp", "com.whatsapp.w4b")

    /** Never shorter than this: a tap at 5:50 must not lock for ten minutes. */
    const val MIN_LOCK_MS = 3 * 60 * 60_000L

    /** Whether [pkg], of [category] as the phone resolves it, is one the tap locks. */
    fun isTarget(pkg: String, category: AppCategory): Boolean {
        if (pkg in SPARED || pkg in WordSkip.MESSENGERS) return false
        if (InstagramBan.isBannedApp(pkg) || GrokBan.isBannedApp(pkg) || MiBrowserBan.isBannedApp(pkg)) return false
        if (pkg in WordSkip.ALWAYS || pkg in WordSkip.AI_APPS) return false // "nothing else"
        return pkg in YOUTUBE || pkg in WordSkip.SOCIAL_FEEDS || category == AppCategory.SOCIAL
    }

    /** The packages the tap locks among [installed] (package to category), never one of [essential]. */
    fun targets(installed: Map<String, AppCategory>, essential: Set<String>): Set<String> =
        installed.filter { (pkg, cat) -> pkg !in essential && isTarget(pkg, cat) }.keys

    /** How long the lock lasts when tapped at [hour]:[minute]: until 6:00, and at least [MIN_LOCK_MS]. */
    fun durationMs(hour: Int, minute: Int): Long =
        maxOf(SmartSuggestions.msUntilMorning(hour, minute), MIN_LOCK_MS)

    // ---- on the phone ---------------------------------------------------------------------

    /** What a tap did: how many apps it locked, and for how long. `count == 0` with `stored` means
     *  there was nothing to lock; `stored == false` means the write failed and nothing changed. */
    data class Result(val count: Int, val durationMs: Long, val stored: Boolean)

    /** The tap. Blocking IO — call it off the main thread. */
    fun engage(context: Context, now: Calendar = Calendar.getInstance()): Result {
        val ms = durationMs(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))
        // An unreadable app list is a failed tap, never "nothing to lock" (invariant 10): the toast
        // would tell him he is covered at the one moment he is not, and he would not tap again.
        val targets = installedTargets(context) ?: return Result(0, ms, stored = false)
        if (targets.isEmpty()) return Result(0, ms, stored = true)
        val ok = ItemLocks.lockAllFor(context, ItemLocks.Kind.APP, targets, ms)
        return Result(if (ok) targets.size else 0, ms, ok)
    }

    /**
     * What the button shows. [leftMs] is the time until the FIRST of them opens, and 0 unless every
     * one is locked.
     *
     * It used to be the longest lock among them, with one enough: a single social app locked for a
     * fortnight on the Locks page turned the whole button into "Locked until 14:35", at the very
     * moment he comes to it, with everything else open.
     */
    data class Now(val locked: Int, val leftMs: Long)

    internal fun now(targets: Set<String>, left: Map<String, Long>): Now {
        val mine = targets.mapNotNull { left[it] }.filter { it > 0L }
        return Now(mine.size, if (mine.isNotEmpty() && mine.size == targets.size) mine.min() else 0L)
    }

    /** [now] on this phone. An app list that could not be read shows the button, never the "locked". */
    fun lockedNow(context: Context): Now =
        now(installedTargets(context).orEmpty(), ItemLocks.remaining(context, ItemLocks.Kind.APP))

    /** Installed, launchable apps the tap locks. No icons, no labels: one package query and a
     *  launch check for the few that match. **Null when Android's answer could not be read** — an
     *  empty list is that too, since a phone always has apps (invariant 10). */
    private fun installedTargets(context: Context): Set<String>? {
        val pm = context.packageManager
        val ai = runCatching { AiCategorizer.cached(context) }.getOrDefault(emptyMap())
        val apps = runCatching { pm.getInstalledApplications(0) }.getOrNull()
        if (apps.isNullOrEmpty()) return null
        val installed = apps
            .associate { it.packageName to (ai[it.packageName] ?: AppCategories.resolve(it.packageName, it.category)) }
        return targets(installed, essential(context))
            .filter { pm.getLaunchIntentForPackage(it) != null }
            .toSet()
    }

    /** The same set the suggestions and the low-battery lock keep open: the phone, texts, keyboard,
     *  home screen and ourselves. A lock on one of them would block it — locks come before the
     *  essentials check in Blocklist mode. */
    private fun essential(context: Context): Set<String> {
        val home = runCatching {
            context.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
            ).map { it.activityInfo.packageName }
        }.getOrDefault(emptyList())
        return runCatching { findEssentialPackages(context) }.getOrDefault(emptySet()) + home +
            listOfNotNull(currentImePackage(context), LowBatteryLock.smsPackage(context), context.packageName)
    }
}
