package com.appblocker.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.appblocker.MainActivity
import com.appblocker.R
import com.appblocker.data.OffNotice
import com.appblocker.data.PhoneClock
import com.appblocker.data.SettingsStore
import com.appblocker.data.Words
import java.util.concurrent.TimeUnit

/** Alerts the user if AppBlocker's Accessibility service gets silently turned off — or stops
 *  responding while still switched on. */
object ProtectionNotifier {
    private const val CHANNEL_ID = "protection_off"

    /**
     * The stalled alert's own channel, and it has to be its own for two separate reasons.
     *
     * **Android will not let a channel be made louder once it exists.** `createNotificationChannel`
     * silently ignores an importance *raise* on a channel that is already there, so if
     * [CHANNEL_ID] was ever turned down — by the owner, or by an OEM's notification manager — the
     * app could never restore it and this alert would be permanently quiet with nothing on screen
     * to say so. A new id is the only way to guarantee HIGH, and the only way to repair it later
     * is another new id.
     *
     * **And they are not the same kind of message.** "Paused after an update" is routine and
     * self-inflicted; "blocking has stopped" means the phone is claiming to protect him and is
     * doing nothing. Sharing a channel meant he could not quieten the first without silencing the
     * second. Reported as *"can you make the notifications much more persisting and floating so i
     * see them"*.
     */
    private const val CHANNEL_ID_STALLED = "protection_stalled"

    /**
     * The keep-alive warning's own channel (invariant 109): Notification access or Autostart is off,
     * so the next time the phone shuts AppBlocker down nothing will start it again. Its own id for
     * the reason [CHANNEL_ID_STALLED] has one — a new id is the only way to be sure it is HIGH — and
     * so he can never quieten it by quietening the routine ones.
     */
    private const val CHANNEL_ID_KEEPALIVE = "keepalive_off"

    /** How long before the standing alert floats again while blocking is still dead. Short on
     *  purpose: this is the one state where being annoying is the correct behaviour. */
    internal val REFLOAT_MS = TimeUnit.MINUTES.toMillis(5)
    private const val NOTIF_ID = 1001
    // Its own id so the "stalled" alert can't silently replace (or be replaced by) the "off" one.
    private const val NOTIF_ID_STALLED = 1002
    private const val NOTIF_ID_PAUSED = 1003
    private const val NOTIF_ID_WAS_OFF = 1004
    private const val NOTIF_ID_KEEPALIVE = 1005

    /** Not [NOTIF_ID]: that one is taken down as soon as protection is seen to be fine, which is
     *  exactly when somebody tries the test button. 1006 is `InstallResultReceiver`'s. */
    private const val NOTIF_ID_TEST = 1007

    /** How long before the keep-alive warning floats again while a switch is still off. His pick on
     *  10 Nov 2026: "stays + floats every hour". Not the stalled alert's five minutes: blocking IS
     *  running while this is up, and the cost is a risk, not a loss. */
    internal val KEEPALIVE_REFLOAT_MS = TimeUnit.HOURS.toMillis(1)

    /** When the keep-alive warning last floated, monotonically, and for which switches. A different
     *  set (Autostart now off too) floats at once. In memory for the reason [lastStalledFloatRt] is. */
    @Volatile private var lastKeepAliveFloatRt = 0L
    @Volatile private var keepAliveShown: String? = null

    // Once shown, don't nag again until this much time has passed while still disabled.
    private val MIN_RENOTIFY_MS = TimeUnit.HOURS.toMillis(4)

    /** On the wall clock, because it has to survive a restart. A [last] in the future is a clock that
     *  was set back, not a recent alert: taken as one, it kept this silent until the clock caught up. */
    internal fun recentlyNotified(last: Long, now: Long): Boolean = now - last in 0 until MIN_RENOTIFY_MS

    /**
     * When the standing "blocking has stopped" alert last *floated*, monotonically.
     *
     * Used to be a boolean ("have I posted this?"), which combined with `setOnlyAlertOnce(true)`
     * let the alert peek only once per process and then sit silently in the shade while nothing was
     * blocked. Deliberately in memory (so a restarted process re-floats immediately) and measured
     * with `elapsedRealtime`, never the wall clock (invariant 9).
     */
    @Volatile private var lastStalledFloatRt = 0L

    /**
     * Meaningful, restrained notification accent colours (Editorial Minimal):
     * - [COLOR_INFO]: calm slate-blue for routine status, setup help, updates, and test alerts.
     * - [COLOR_WARN]: muted warm amber when protection is paused, off, or a keep-alive switch is off.
     * - [COLOR_URGENT]: refined crimson reserved solely for "Blocking has stopped" (nothing blocked).
     */
    internal const val COLOR_INFO = 0xFF2563EB.toInt()
    internal const val COLOR_WARN = 0xFFD97706.toInt()
    internal const val COLOR_URGENT = 0xFFBE123C.toInt()

    fun createChannel(context: Context) {
        val w = Words.of(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            w.get(R.string.channel_protection_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = w.get(R.string.channel_protection_desc)
            enableLights(true)
            lightColor = COLOR_WARN
            enableVibration(true)
        }
        val stalled = NotificationChannel(
            CHANNEL_ID_STALLED,
            w.get(R.string.channel_stalled_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = w.get(R.string.channel_stalled_desc)
            enableLights(true)
            lightColor = COLOR_URGENT
            enableVibration(true)
        }
        val keepAlive = NotificationChannel(
            CHANNEL_ID_KEEPALIVE,
            w.get(R.string.channel_keepalive_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = w.get(R.string.channel_keepalive_desc)
            enableLights(true)
            lightColor = COLOR_WARN
            enableVibration(true)
        }
        context.getSystemService(NotificationManager::class.java).apply {
            createNotificationChannel(channel)
            createNotificationChannel(stalled)
            createNotificationChannel(keepAlive)
        }
    }

    /**
     * Posts the "protection turned off" alert.
     *
     * @param force when true (the user actively opened the app), always post regardless of the
     *   4-hour throttle — showing the true current state on a deliberate open is never spammy.
     *   The background worker calls with force=false so it stays rate-limited.
     */
    @SuppressLint("MissingPermission") // guarded by the areNotificationsEnabled() check below.
    fun notifyDisabled(context: Context, force: Boolean = false) {
        val w = Words.of(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val now = System.currentTimeMillis()
        if (!force) {
            val last = SettingsStore.protectionLastNotifiedAt(context)
            if (recentlyNotified(last, now)) return
        }

        val notification = build(
            context,
            title = w.get(R.string.notif_off_title),
            collapsed = w.get(R.string.notif_off_collapsed),
            expanded = w.get(R.string.notif_off_expanded),
            statusTag = w.get(R.string.notif_status_paused),
            accentColor = COLOR_WARN,
            action = w.get(R.string.notif_off_action),
            requestCode = NOTIF_ID,
        )
        manager.notify(NOTIF_ID, notification)
        SettingsStore.setProtectionLastNotifiedAt(context, now)
    }

    /**
     * **"AppBlocker was off for 27 h"** — posted once, when blocking is back after a long gap
     * (invariant 103, see [com.appblocker.data.OffNotice]). Dismissible, not ongoing: it reports
     * something that is over, so there is nothing to fix and nothing to keep up.
     */
    @SuppressLint("MissingPermission") // guarded by the areNotificationsEnabled() check below.
    fun notifyWasOff(context: Context, startedAt: Long, lengthMs: Long, usedMin: Int) {
        runCatching {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return
            createChannel(context)
            val w = Words.of(context)
            val title = w.get(R.string.notif_was_off_title, OffNotice.length(lengthMs))
            val since = PhoneClock.of(context).withDay(startedAt, PhoneClock.WEEKDAY_AND_DATE)
            val text = w.get(R.string.notif_was_off_text, since) +
                if (usedMin > 0) " " + w.get(R.string.notif_was_off_used, OffNotice.length(usedMin * 60_000L)) else ""
            val open = PendingIntent.getActivity(
                context, NOTIF_ID_WAS_OFF,
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setSubText(w.get(R.string.notif_status_summary))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setColor(COLOR_INFO)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build()
            manager.notify(NOTIF_ID_WAS_OFF, notification)
        }
    }

    /**
     * Posts the "blocking has stopped" alert: the service is still switched on in Settings, but is
     * not running — the phone killed it. Ongoing and exempt from the 4-hour throttle.
     */
    @SuppressLint("MissingPermission") // guarded by the areNotificationsEnabled() check below.
    fun notifyStalled(context: Context, force: Boolean = false) {
        val w = Words.of(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        if (!shouldRefloat(lastStalledFloatRt, SystemClock.elapsedRealtime(), force)) return
        lastStalledFloatRt = SystemClock.elapsedRealtime()

        val notification = build(
            context,
            title = w.get(R.string.notif_stalled_title),
            collapsed = w.get(R.string.notif_stalled_collapsed),
            expanded = w.get(R.string.notif_stalled_expanded),
            statusTag = w.get(R.string.notif_status_action_needed),
            accentColor = COLOR_URGENT,
            action = w.get(R.string.notif_stalled_action),
            requestCode = NOTIF_ID_STALLED,
            openRepair = true,
            ongoing = true,
            channelId = CHANNEL_ID_STALLED,
            alertEveryTime = true,
        )
        // **Cancel, then post.** Re-posting under an id that is already showing updates it silently;
        // Android only floats a new arrival. The gap is a few milliseconds.
        manager.cancel(NOTIF_ID_STALLED)
        manager.notify(NOTIF_ID_STALLED, notification)
        // Deliberately does NOT stamp the shared cooldown: that would silence a separate
        // "protection off" alert for the next four hours.
    }

    internal fun shouldRefloat(
        lastAtRt: Long,
        nowRt: Long,
        force: Boolean,
        everyMs: Long = REFLOAT_MS,
    ): Boolean {
        if (force || lastAtRt <= 0L) return true
        val since = nowRt - lastAtRt
        return since < 0L || since >= everyMs
    }

    /**
     * **"Notification access / Autostart is off"** — ongoing, on its own HIGH channel, floating
     * again every [KEEPALIVE_REFLOAT_MS] — or at once when the set of switches that are off
     * changes — until [cancelKeepAliveOff].
     */
    @SuppressLint("MissingPermission") // guarded by the areNotificationsEnabled() check below.
    fun notifyKeepAliveOff(
        context: Context,
        notifOff: Boolean,
        autostartOff: Boolean,
        adminOff: Boolean = false,
    ) {
        if (!notifOff && !autostartOff && !adminOff) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val which = keepAliveKey(notifOff, autostartOff, adminOff)
        val now = SystemClock.elapsedRealtime()
        if (which == keepAliveShown &&
            !shouldRefloat(lastKeepAliveFloatRt, now, force = false, everyMs = KEEPALIVE_REFLOAT_MS)
        ) return
        lastKeepAliveFloatRt = now
        keepAliveShown = which
        // Otherwise made only when the app's screen opens; a warning posted to a channel that does
        // not exist yet is dropped without a word.
        createChannel(context)

        val w = Words.of(context)
        val restartOff = notifOff || autostartOff
        val title = when {
            adminOff && restartOff -> w.get(R.string.notif_keepalive_title_several)
            adminOff -> w.get(R.string.notif_keepalive_title_admin)
            notifOff && autostartOff -> w.get(R.string.notif_keepalive_title_both)
            notifOff -> w.get(R.string.notif_keepalive_title_notif)
            else -> w.get(R.string.notif_keepalive_title_autostart)
        }
        val body = w.get(
            if (adminOff && !restartOff) R.string.notif_keepalive_collapsed_admin
            else R.string.notif_keepalive_collapsed,
        )
        val notification = build(
            context,
            title = title,
            collapsed = body,
            expanded = body,
            statusTag = w.get(R.string.notif_status_needs_attention),
            accentColor = COLOR_WARN,
            action = w.get(R.string.banner_notif_action),
            requestCode = NOTIF_ID_KEEPALIVE,
            openPermissions = true,
            fixSwitch = when {
                listOf(notifOff, autostartOff, adminOff).count { it } > 1 -> null
                adminOff -> MainActivity.FIX_ADMIN
                notifOff -> MainActivity.FIX_NOTIF_ACCESS
                else -> MainActivity.FIX_AUTOSTART
            },
            ongoing = true,
            channelId = CHANNEL_ID_KEEPALIVE,
            alertEveryTime = true,
        )
        // Cancel, then post: the same reason as notifyStalled.
        manager.cancel(NOTIF_ID_KEEPALIVE)
        manager.notify(NOTIF_ID_KEEPALIVE, notification)
    }

    internal fun keepAliveKey(
        notifOff: Boolean,
        autostartOff: Boolean,
        adminOff: Boolean = false,
    ): String = "notif=$notifOff,autostart=$autostartOff,admin=$adminOff"

    /** Both switches on again: take the warning down, and let the next one float at once. */
    fun cancelKeepAliveOff(context: Context) {
        if (keepAliveShown == null && lastKeepAliveFloatRt == 0L) {
            runCatching { NotificationManagerCompat.from(context).cancel(NOTIF_ID_KEEPALIVE) }
            return
        }
        lastKeepAliveFloatRt = 0L
        keepAliveShown = null
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIF_ID_KEEPALIVE) }
    }

    /** Posts the "paused after an update, blocking is off" alert. */
    @SuppressLint("MissingPermission") // guarded by the areNotificationsEnabled() check below.
    fun notifyPaused(context: Context, force: Boolean = false) {
        val w = Words.of(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return

        val now = System.currentTimeMillis()
        if (!force) {
            val last = SettingsStore.protectionLastNotifiedAt(context)
            if (recentlyNotified(last, now)) return
        }

        val notification = build(
            context,
            title = w.get(R.string.notif_paused_title),
            collapsed = w.get(R.string.notif_paused_collapsed),
            expanded = w.get(R.string.notif_paused_expanded),
            statusTag = w.get(R.string.notif_status_paused),
            accentColor = COLOR_WARN,
            action = w.get(R.string.notif_paused_action),
            requestCode = NOTIF_ID_PAUSED,
            openPermissions = false,
        )
        manager.notify(NOTIF_ID_PAUSED, notification)
        SettingsStore.setProtectionLastNotifiedAt(context, now)
    }

    /** Fires a test notification immediately so the user can confirm alerts reach them. */
    @SuppressLint("MissingPermission") // guarded by the areNotificationsEnabled() check below.
    fun notifyTest(context: Context) {
        val w = Words.of(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val notification = build(
            context,
            title = w.get(R.string.notif_test_title),
            collapsed = w.get(R.string.notif_test_collapsed),
            expanded = w.get(R.string.notif_test_expanded),
            statusTag = w.get(R.string.notif_status_all_set),
            accentColor = COLOR_INFO,
            action = w.get(R.string.notif_test_action),
            requestCode = NOTIF_ID_TEST,
            openPermissions = false,
            category = NotificationCompat.CATEGORY_STATUS,
        )
        manager.notify(NOTIF_ID_TEST, notification)
    }

    private fun build(
        context: Context,
        title: String,
        collapsed: String,
        expanded: String,
        statusTag: String,
        accentColor: Int,
        action: String,
        /** Its own per notification: PendingIntent matching IGNORES extras, so a shared code would
         *  let whichever was built last rewrite where the others' taps go. */
        requestCode: Int,
        openPermissions: Boolean = true,
        openRepair: Boolean = false,
        fixSwitch: String? = null,
        ongoing: Boolean = false,
        channelId: String = CHANNEL_ID,
        alertEveryTime: Boolean = false,
        category: String = NotificationCompat.CATEGORY_ERROR,
    ): android.app.Notification {
        val fixIntent = Intent(context, MainActivity::class.java).apply {
            if (openRepair) putExtra(MainActivity.EXTRA_OPEN_REPAIR, true)
            else if (openPermissions) putExtra(MainActivity.EXTRA_OPEN_PERMISSIONS, true)
            if (fixSwitch != null) putExtra(MainActivity.EXTRA_FIX_SWITCH, fixSwitch)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context, requestCode, fixIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // Editorial Minimal (Option A): single crisp shield small icon tinted by meaning,
        // native subText status label, clean expandable BigTextStyle (no clashing large icon,
        // no loud ALL-CAPS BigPictureStyle bitmap). Renders natively on HyperOS, Light/Dark,
        // Arabic RTL, and large font sizes.
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setSubText(statusTag)
            .setContentTitle(title)
            .setContentText(collapsed)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setColor(accentColor)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(category)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            // Ongoing alerts re-post on health checks; suppress repeat buzz except when
            // [alertEveryTime] is set for the stalled alert (whose rate limit lives in shouldRefloat).
            .setOnlyAlertOnce(ongoing && !alertEveryTime)
            .setContentIntent(pendingIntent)
            .addAction(0, action, pendingIntent)
            .build()
    }

    /** Clears every alert — blocking being healthy means none of them still applies. Missing an id
     *  here would leave a stale "blocking is off" notification up after it was fixed. */
    fun cancel(context: Context) {
        lastStalledFloatRt = 0L
        NotificationManagerCompat.from(context).apply {
            cancel(NOTIF_ID)
            cancel(NOTIF_ID_STALLED)
            cancel(NOTIF_ID_PAUSED)
        }
    }

    /**
     * Clears the stalled alert alone for exits from STALLED that are not a recovery (accessibility
     * switched off or update pause), so an undismissable warning isn't left behind. Resets the
     * re-float stopwatch so the next real stall peeks immediately.
     */
    fun cancelStalled(context: Context) {
        lastStalledFloatRt = 0L
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_STALLED)
    }
}
