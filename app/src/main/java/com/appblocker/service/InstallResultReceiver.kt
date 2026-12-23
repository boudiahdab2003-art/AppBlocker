package com.appblocker.service

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.appblocker.R
import com.appblocker.data.InstallPrompt
import com.appblocker.data.SettingsStore
import com.appblocker.data.SilentInstaller
import com.appblocker.data.Words

/**
 * Hears what happened to a silent self-update, and asks for a tap when the system insists on one.
 *
 * **Why this file has to exist.** `PackageInstaller.commit` does not answer on the spot — it answers
 * here, later. Without a receiver the most important answer of all would be thrown away:
 * `STATUS_PENDING_USER_ACTION`, which means "I'll do it, but a human has to agree first". That is
 * the expected reply the first time the app installs itself, and it may be the reply every time on a
 * phone whose maker doesn't allow the no-tap path. With nothing listening, the update would simply
 * not happen and nothing on the phone would say so — the exact failure mode auto-update was added
 * to end.
 *
 * So the refusal becomes a notification carrying the system's own confirmation screen. One tap, and
 * from then on AppBlocker is the installer of record for itself, which is what the silent path
 * needs.
 *
 * The success case never reaches this code: the process is killed the moment its replacement lands.
 * That is why [com.appblocker.data.SilentInstaller] writes its marker *before* committing.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RESULT -> onResult(context, intent)
            ACTION_CONFIRM -> onConfirm(context, intent)
        }
    }

    private fun onResult(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Int.MIN_VALUE)
        // A result from the old repair reinstall (v1.167, removed at his request — invariant 82). It
        // never set the auto-install marker, so it must not clear one either: an update of his own
        // could be in flight with it. Nothing starts such an install any more; this only keeps a
        // late answer to an old one from being read as an update's.
        if (intent.getStringExtra(EXTRA_PURPOSE) == LEGACY_PURPOSE_REPAIR) return

        // **Success must not touch the marker, and this early return is load-bearing.**
        //
        // A successful self-install kills this process and the replacement starts; the marker is
        // what tells that new version "nobody asked for this, leave blocking alone". Both this
        // broadcast and ACTION_MY_PACKAGE_REPLACED land around the same moment with no ordering
        // between them, so clearing here can easily happen *before* UpdatePause has read it —
        // and then the new version arms the pause and switches all blocking off silently, after
        // an update the owner never requested. UpdatePause consumes the marker itself, which is
        // the only place that knows the read actually happened.
        if (status == PackageInstaller.STATUS_SUCCESS) return

        // Every other outcome means no automatic install took place. Clear it, so a later update
        // the owner taps through himself pauses exactly as it always has — he is standing there.
        SettingsStore.setAutoInstalled(context, false)

        if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) return

        @Suppress("DEPRECATION")
        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        notifyReady(context, confirm)
    }

    /**
     * The owner tapped the notification. Marks the prompt as ours before opening it — the guard
     * bounces the installer otherwise, and blocking the screen that installs the update is how this
     * whole area went wrong in the first place (see [InstallPrompt]).
     *
     * A broadcast sent from a notification tap may start an activity for a few seconds afterwards,
     * which is why the notification points here rather than straight at the confirmation screen:
     * those seconds are what buys the line above.
     */
    private fun onConfirm(context: Context, intent: Intent) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID)
        @Suppress("DEPRECATION")
        val confirm = intent.getParcelableExtra<Intent>(EXTRA_CONFIRM) ?: return
        InstallPrompt.requested(context)
        runCatching {
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    companion object {
        const val ACTION_RESULT = "com.appblocker.INSTALL_RESULT"

        /** Which kind of install a result is about — [SilentInstaller.PURPOSE_UPDATE], the only
         *  kind there is now. Absent on results from before it existed: an update. */
        const val EXTRA_PURPOSE = "purpose"

        /** The purpose the removed repair reinstall stamped on its results. Read, never written. */
        private const val LEGACY_PURPOSE_REPAIR = "repair"
        private const val ACTION_CONFIRM = "com.appblocker.INSTALL_CONFIRM"
        private const val EXTRA_CONFIRM = "confirm_intent"
        private const val CHANNEL_ID = "app_updates"

        /** Its own number (1001..1005 and 1007 are `ProtectionNotifier`'s): it shared one with
         *  "AppBlocker was off for…", so either removed the other. */
        private const val NOTIF_ID = 1006

        /**
         * "An update is downloaded and waiting for one tap." [confirm] is the screen that tap
         * opens: the system's own confirmation when a silent commit came back needing a human, or
         * the ordinary installer intent when the silent path could not even start.
         *
         * Posting this is the difference between auto-update failing loudly enough to fix in one
         * tap and failing invisibly, which is what it was built to stop.
         */
        @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled() below.
        fun notifyReady(context: Context, confirm: Intent) {
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return
            createChannel(context)

            val tap = PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, InstallResultReceiver::class.java)
                    .setAction(ACTION_CONFIRM)
                    .putExtra(EXTRA_CONFIRM, confirm),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val w = Words.of(context)
            val title = w.get(R.string.notif_update_title)
            val text = w.get(R.string.notif_update_collapsed)
            val long = w.get(R.string.notif_update_expanded)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setSubText(w.get(R.string.notif_status_update))
                .setColor(ProtectionNotifier.COLOR_INFO)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(long))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(tap)
                .addAction(0, w.get(R.string.notif_update_action), tap)
                .build()
            manager.notify(NOTIF_ID, notification)
        }

        private fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val w = Words.of(context)
            // Deliberately quieter than the protection channel, and separate from it: a waiting
            // update is news, not an alarm, and silencing one must never silence the other.
            val channel = NotificationChannel(
                CHANNEL_ID,
                w.get(R.string.channel_updates_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = w.get(R.string.channel_updates_desc)
            }
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}
