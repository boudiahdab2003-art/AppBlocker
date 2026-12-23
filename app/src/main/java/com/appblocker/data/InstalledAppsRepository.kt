package com.appblocker.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.AtomicFile
import androidx.core.graphics.drawable.toBitmap
import com.appblocker.service.UsageTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** An installed launchable app: package, display name, cached icon, and resolved category. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: Bitmap?,
    val category: AppCategory = AppCategory.OTHER,
)

/**
 * Process-wide cache of the installed launchable apps.
 *
 * Scanning every app and decoding its icon is expensive, so we do it once per app run
 * and reuse the result across every editor screen instead of re-scanning on each open.
 * It is brought up to date when an app is installed or removed
 * (see [com.appblocker.service.PackageInstallReceiver]) and checked once each time it is loaded.
 *
 * **And it is kept on the phone's storage too** (v1.205, [AppListSnapshot]). The memory copy is let
 * go of when the screens close ([release]), and until then that meant the next open asked Android
 * for every app's name and icon again — "Loading apps…" every single time. Now the next open reads
 * the saved copy, shows it at once, and checks with Android in the background for only the apps
 * that were installed, updated or removed since ([refreshFromSystem]).
 */
object InstalledAppsRepository {

    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps

    /** Foreground minutes per package today — feeds the "most used" part of the picker order. */
    private val _usage = MutableStateFlow<Map<String, Int>>(emptyMap())
    val usage: StateFlow<Map<String, Int>> = _usage

    @Volatile
    var loaded = false
        private set

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The copy [_apps] matches — what the next check compares against. Guarded by [mutex]. */
    private var saved: AppListSnapshot.Snapshot? = null

    /** Apps whose icon in memory is newer than the PNG on disk. Guarded by [mutex]. */
    private val unsavedIcons = HashSet<String>()

    /**
     * Loads the app list + usage snapshot once; returns immediately if already cached.
     *
     * From the saved copy when there is one — a file and a few small PNGs, a fraction of a second —
     * then checked against Android in the background. Only the very first open after installing
     * (or after the copy was lost) builds the list from Android while he waits.
     */
    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        val appContext = context.applicationContext
        var fromDisk = false
        mutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                readSaved(appContext)?.let { (snapshot, list) ->
                    saved = snapshot
                    _apps.value = list
                    fromDisk = true
                }
                if (!fromDisk) refreshLocked(appContext)
                _usage.value = UsageTracker.minutesByPackageToday(appContext)
            }
            loaded = true
        }
        // A fresh read is written after it is on screen, not before: the PNGs are the slow part.
        if (fromDisk) scope.launch { refreshFromSystem(appContext) } else saveInBackground(appContext)
        requestAiCategories(appContext)
    }

    /** The coach was just allowed (on its set-up page or in Profile): asks it about the apps it could not
     *  be asked about while it was off. */
    fun coachAllowed(context: Context) = requestAiCategories(context.applicationContext)

    /** Recomputes the usage snapshot in the background (keeps the order current). */
    fun refreshUsage(context: Context) {
        val appContext = context.applicationContext
        scope.launch { _usage.value = UsageTracker.minutesByPackageToday(appContext) }
    }

    /**
     * Brings the list up to date in the background (e.g. after install/uninstall) — **only
     * while something is using it.** An app installed while no screen of ours is open used to decode
     * every launcher icon on the phone into the watcher's process and keep them there; now the list
     * is simply left unloaded, and the next screen that asks loads it — and its own check catches
     * the change.
     */
    fun invalidate(context: Context) {
        val appContext = context.applicationContext
        scope.launch { refreshFromSystem(appContext) }
    }

    /**
     * **Lets go of the list and every decoded icon in it** — called when AppBlocker's own screens
     * close for good. It exists for the screens; the watcher shares the process and keeps running
     * for hours after them, and on his phone a copy still holding its screens measured 58 MB where
     * the bare watcher holds 11. The watcher's block screen falls back to PackageManager for a label
     * or icon it does not find here, so nothing it shows depends on this being loaded.
     *
     * The saved copy on storage stays: it is what makes the next open quick.
     */
    fun release() {
        scope.launch {
            mutex.withLock {
                _apps.value = emptyList()
                _usage.value = emptyMap()
                saved = null
                unsavedIcons.clear()
                loaded = false
            }
        }
    }

    /**
     * Sends any not-yet-categorized apps to Gemini (via the coach's on-device key) and, when
     * answers arrive, re-emits the list with the AI's categories applied. Fire-and-forget:
     * no key / no new apps / network failure all silently keep the current grouping.
     */
    private fun requestAiCategories(context: Context) {
        scope.launch {
            val answers = AiCategorizer.categorizeAll(context, _apps.value) ?: return@launch
            mutex.withLock {
                _apps.value = _apps.value.map { app ->
                    answers[app.packageName]?.let { app.copy(category = it) } ?: app
                }
            }
        }
    }

    /**
     * Asks Android only about what changed since the list on screen was made, and saves the result.
     * Wrapped: it runs on a bare scope, where an exception would take the whole process down — the
     * watcher's process — over a list that the next open would have fixed anyway.
     */
    private suspend fun refreshFromSystem(context: Context) {
        val changed = runCatching {
            mutex.withLock {
                if (!loaded) return@withLock false
                withContext(Dispatchers.IO) {
                    refreshLocked(context).also { if (it) saveLocked(context) }
                }
            }
        }.getOrDefault(false)
        if (changed) requestAiCategories(context)
    }

    /**
     * The one place the list is built from Android: everything when there is no copy (or the
     * language changed, or a week has passed), otherwise only new and updated apps. Publishes the
     * result and returns whether anything changed. Caller holds [mutex].
     */
    private fun refreshLocked(context: Context): Boolean {
        val pm = context.packageManager
        val current = launchablePackages(context)
        val inMemory = _apps.value.associateBy { it.packageName }
        val plan = AppListSnapshot.plan(
            cached = saved,
            withIcon = inMemory.values.filter { it.icon != null }.mapTo(HashSet()) { it.packageName },
            current = current.mapValues { it.value.lastUpdateTime },
            locale = systemLocale(),
            now = System.currentTimeMillis(),
        )
        if (!plan.changed) return false

        val ai = AiCategorizer.cached(context)
        val fresh = plan.load.mapNotNull { pkg -> current[pkg]?.let { loadOne(pm, it, ai) } }
            .associateBy { it.first.packageName }
        val savedEntries = saved?.entries?.associateBy { it.pkg }.orEmpty()
        val apps = ArrayList<InstalledApp>()
        val entries = ArrayList<AppListSnapshot.Entry>()
        current.keys.forEach { pkg ->
            val loadedNow = fresh[pkg]
            if (loadedNow != null) {
                apps += loadedNow.first
                entries += loadedNow.second
            } else if (pkg in plan.keep) {
                val app = inMemory[pkg]
                val entry = savedEntries[pkg]
                if (app != null && entry != null) {
                    apps += app
                    entries += entry
                }
            }
        }
        saved = AppListSnapshot.Snapshot(
            locale = systemLocale(),
            fullAt = if (plan.full) System.currentTimeMillis() else saved?.fullAt ?: 0L,
            entries = entries,
        )
        unsavedIcons += fresh.keys
        unsavedIcons.retainAll(current.keys)
        _apps.value = apps
        return true
    }

    /** Every launchable app but our own, with its last-update time. Empty means the read failed
     *  ([AppListSnapshot.plan] then changes nothing). */
    private fun launchablePackages(context: Context): Map<String, PackageInfo> {
        val pm = context.packageManager
        val all = runCatching { pm.getInstalledPackages(0) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, PackageInfo>()
        all.forEach { info ->
            if (info.packageName == context.packageName || info.applicationInfo == null) return@forEach
            if (pm.getLaunchIntentForPackage(info.packageName) != null) out[info.packageName] = info
        }
        return out
    }

    /** One app's name, icon and category — the slow part, which is why it is done for as few
     *  apps as possible. Gemini's verdict (cached per package) wins; baked map + system category
     *  cover the rest (and users without a coach key). */
    private fun loadOne(
        pm: PackageManager,
        info: PackageInfo,
        ai: Map<String, AppCategory>,
    ): Pair<InstalledApp, AppListSnapshot.Entry>? {
        val appInfo = info.applicationInfo ?: return null
        val pkg = info.packageName
        val label = runCatching { pm.getApplicationLabel(appInfo).toString() }.getOrDefault(pkg)
        val icon = runCatching { pm.getApplicationIcon(appInfo).toBitmap(96, 96) }.getOrNull()
        // The field arrived in Android 8; below it there is no declared category to read.
        val sysCategory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) appInfo.category
            else ApplicationInfo.CATEGORY_UNDEFINED
        return InstalledApp(
            packageName = pkg,
            label = label,
            icon = icon,
            category = ai[pkg] ?: AppCategories.resolve(pkg, sysCategory),
        ) to AppListSnapshot.Entry(pkg, label, sysCategory, info.lastUpdateTime)
    }

    /** The language the system shows app names in — a change means every saved name is stale. */
    private fun systemLocale(): String =
        runCatching { Resources.getSystem().configuration.locales.toLanguageTags() }.getOrDefault("")

    // ---- the saved copy on storage ---------------------------------------------------------------

    private fun dir(context: Context) = File(context.noBackupFilesDir, "app_list")
    private fun iconDir(context: Context) = File(dir(context), "icons")
    private fun listFile(context: Context) = AtomicFile(File(dir(context), "apps.json"))
    private fun iconFile(dir: File, pkg: String) = File(dir, "$pkg.png")

    /** The copy and the list made from it, or null when there is no usable copy. Never throws. */
    private fun readSaved(context: Context): Pair<AppListSnapshot.Snapshot, List<InstalledApp>>? =
        runCatching {
            val file = listFile(context)
            if (!file.baseFile.exists()) return null
            val snapshot = AppListSnapshot.decode(String(file.readFully(), Charsets.UTF_8))
                ?: return null
            val ai = AiCategorizer.cached(context)
            val icons = iconDir(context)
            snapshot to snapshot.entries.map { e ->
                InstalledApp(
                    packageName = e.pkg,
                    label = e.label,
                    icon = BitmapFactory.decodeFile(iconFile(icons, e.pkg).path),
                    category = ai[e.pkg] ?: AppCategories.resolve(e.pkg, e.sysCategory),
                )
            }
        }.getOrNull()

    private fun saveInBackground(context: Context) {
        scope.launch {
            runCatching { mutex.withLock { if (loaded) saveLocked(context) } }
        }
    }

    /**
     * Makes the copy on storage match memory: the PNGs of apps read since the last save, the
     * removal of icons for apps that are gone, then the list itself — last, and atomically, so a
     * crash halfway leaves the old list (which the next check corrects) rather than half a file.
     * A failed save only means the next open is slower. Caller holds [mutex].
     */
    private fun saveLocked(context: Context) {
        val snapshot = saved ?: return
        // Invariant 10's other half: an empty list is never written over a good one.
        if (snapshot.entries.isEmpty()) return
        runCatching {
            val icons = iconDir(context).apply { mkdirs() }
            _apps.value.forEach { app ->
                if (app.packageName !in unsavedIcons) return@forEach
                val bmp = app.icon ?: return@forEach
                val tmp = File(icons, "${app.packageName}.tmp")
                tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                tmp.renameTo(iconFile(icons, app.packageName))
            }
            unsavedIcons.clear()
            val keepNames = snapshot.entries.mapTo(HashSet()) { "${it.pkg}.png" }
            icons.listFiles()?.forEach { if (it.name !in keepNames) it.delete() }

            val file = listFile(context)
            val out = file.startWrite()
            try {
                out.write(AppListSnapshot.encode(snapshot).toByteArray(Charsets.UTF_8))
                file.finishWrite(out)
            } catch (t: Throwable) {
                file.failWrite(out)
                throw t
            }
        }
    }
}
