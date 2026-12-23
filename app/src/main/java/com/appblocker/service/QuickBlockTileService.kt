package com.appblocker.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.appblocker.MainActivity
import com.appblocker.data.BlockerDatabase
import com.appblocker.data.DeviceBoot
import com.appblocker.data.OutageLog
import com.appblocker.data.QuickSession
import com.appblocker.data.SessionClock
import com.appblocker.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.appblocker.data.Words
import com.appblocker.R

/**
 * Quick Settings tile to turn Quick Block on/off from the pull-down shade without opening the
 * app. Mirrors the in-app Start/Stop toggle: resuming is always allowed, pausing is refused
 * while a Strict session is running (Strict forces blocking on regardless of the pause flag).
 */
class QuickBlockTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private data class State(
        val active: Boolean,
        val strict: Boolean,
        val configured: Boolean,
        val paused: Boolean,
        /** A Timer or Pomodoro is running, which decides by itself whether Quick Block enforces. */
        val session: Boolean,
    )

    override fun onStartListening() {
        // Free health check, at the best possible moment: this fires every time the shade comes
        // down, so a watcher the phone killed is usually caught within seconds of the owner next
        // touching the phone, rather than waiting for the 15-minute worker. Unforced, so the
        // notification throttle still applies and this can't become a source of nagging.
        ProtectionWatchdog.checkAndNotify(applicationContext, calledBy = OutageLog.EndedBy.GLANCED)
        refresh()
    }

    override fun onTileAdded() = refresh()

    override fun onClick() {
        scope.launch {
            val s = readState()
            when {
                s.strict -> {} // locked on — can't pause while Strict Mode is running
                !s.configured -> { openApp(); return@launch } // nothing to block yet: open the app
                // The app does not offer pausing during a session either. A tap here changed nothing
                // until the session ended, and then left Quick Block off without a word.
                s.session && !s.paused -> { openApp(); return@launch }
                else -> SettingsStore.setQuickBlockPaused(applicationContext, !s.paused)
            }
            render(readState())
        }
    }

    private fun refresh() {
        scope.launch { render(readState()) }
    }

    /** One-shot read of the current Quick Block state (DB reads are suspend). */
    private suspend fun readState(): State {
        val db = BlockerDatabase.get(applicationContext)
        val paused = SettingsStore.quickBlockPaused(applicationContext)
        val focus = db.focusDao().get().first()
        val strict = focus != null && SessionClock.remaining(
            focus.realtimeStartMillis, focus.realtimeEndMillis,
            focus.startTimeMillis, focus.endTimeMillis,
            focus.bootCount, DeviceBoot.count(applicationContext),
        ) > 0L
        val allowlist = SettingsStore.quickBlockAllowlist(applicationContext)
        val configured = if (allowlist) {
            db.appRuleDao().getAll().first().any { it.isAllowed }
        } else {
            db.appRuleDao().getAll().first().any { it.isBlocked } ||
                db.blockedKeywordDao().getAll().first().isNotEmpty()
        }
        val session = QuickSession.state(applicationContext)
        return State(active(strict, configured, session, paused), strict, configured, paused, session.active)
    }

    private val words get() = Words.of(this)

    private suspend fun render(s: State) = withContext(Dispatchers.Main) {
        val tile = qsTile ?: return@withContext
        // Resolved outside the lambda: `this` inside withContext is the coroutine scope, not the
        // service, and the tile has to speak the app's language rather than the phone's.
        val w = words
        tile.state = if (s.active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = w.get(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                s.strict -> w.get(R.string.tile_strict)
                !s.configured -> w.get(R.string.tile_setup)
                s.session -> w.get(R.string.tile_session)
                s.paused -> w.get(R.string.tile_paused)
                else -> w.get(R.string.tile_on)
            }
        }
        tile.updateTile()
    }

    /** Open the app so the user can pick apps/words when nothing is configured yet. */
    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this, 0, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        /** Whether the tile lights up. The watcher's own rule, not a second version of it: a running
         *  Timer blocks whatever the pause says, and the tile used to call that "Paused". */
        internal fun active(
            strict: Boolean, configured: Boolean, session: QuickSession.State, paused: Boolean,
        ): Boolean = strict || configured && QuickSession.enforcing(
            strictRemainingMs = 0L, updatePaused = false, session = session, quickBlockPaused = paused,
        )
    }
}
