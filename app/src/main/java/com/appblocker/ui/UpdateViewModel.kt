package com.appblocker.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.appblocker.Dist
import com.appblocker.R
import com.appblocker.data.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Updater.Release) : UpdateState
    data class Downloading(val release: Updater.Release, val percent: Int) : UpdateState

    /** The user asked for [release] and it did not come. The popup says why and offers it again. */
    data class Stopped(val release: Updater.Release, val why: UpdateStop) : UpdateState

    /** The check itself failed. Only the row in Profile says so: nobody had asked for a download yet. */
    data class Error(@StringRes val message: Int) : UpdateState
}

/** Why a download that was asked for did not happen. [message] also stands in Profile's version row. */
enum class UpdateStop(@StringRes val title: Int, @StringRes val message: Int, @StringRes val action: Int) {
    DOWNLOAD(R.string.update_failed_title, R.string.update_failed_body, R.string.update_try_again),

    /** Android's "install unknown apps" screen for this app was opened; granting it goes on by itself. */
    PERMISSION(R.string.update_allow_title, R.string.update_allow_body, R.string.update_allow_action),

    /** This phone has no such screen to open, so it has to be found by hand. */
    PERMISSION_BY_HAND(R.string.update_allow_title, R.string.update_allow_by_hand, R.string.update_try_again),
}

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    // The "Update available" popup ([UpdatePopup]). Fed ONLY by the launch check, so the user sees it
    // exactly once per app open — manual checks from Profile just update that row's text.
    private val _prompt = MutableStateFlow<Updater.Release?>(null)
    val prompt: StateFlow<Updater.Release?> = _prompt

    val currentVersion: String get() = Updater.current(getApplication())

    private var checkedOnce = false

    /** The release the user asked for while install permission was still missing. Held so that
     *  granting it and coming back continues the update, instead of the tap having done nothing. */
    private var awaitingInstallPermission: Updater.Release? = null

    private var downloadJob: Job? = null

    /** Silent check used on app launch — only surfaces a result if an update exists. */
    fun checkOnLaunch() {
        if (!Dist.SELF_UPDATE) return // Play builds update through Google Play
        if (checkedOnce) return
        checkedOnce = true
        viewModelScope.launch {
            val latest = Updater.latest() ?: return@launch
            if (Updater.isNewer(latest.version, currentVersion)) {
                _state.value = UpdateState.Available(latest)
                _prompt.value = latest
            }
        }
    }

    /** Manual check from the Profile screen — always reports a result. */
    fun check() {
        if (!Dist.SELF_UPDATE) return // Play builds update through Google Play
        _state.value = UpdateState.Checking
        viewModelScope.launch {
            val latest = Updater.latest()
            _state.value = when {
                latest == null -> UpdateState.Error(R.string.update_error_server)
                Updater.isNewer(latest.version, currentVersion) -> UpdateState.Available(latest)
                else -> UpdateState.UpToDate
            }
        }
    }

    /** "Later": the popup goes, the update stays on offer on the Blocking tab and in Profile. */
    fun later() {
        _prompt.value = null
        // Or granting the permission some other day would start a download nobody is waiting for.
        awaitingInstallPermission = null
        (_state.value as? UpdateState.Stopped)?.let { _state.value = UpdateState.Available(it.release) }
    }

    /**
     * Call whenever the app comes back to the foreground. If the user left to grant install
     * permission, this resumes the update they asked for.
     *
     * Without it the first update on any phone dead-ends: the tap opens the permission screen and
     * returns, the once-per-launch prompt has already been dismissed and will not come back, and
     * the state still reads "Available" — so from the user's side, Update simply did nothing.
     */
    fun onResumed() {
        val pending = awaitingInstallPermission ?: return
        if (!Updater.canInstall(getApplication())) return
        awaitingInstallPermission = null
        downloadAndInstall(pending)
    }

    fun downloadAndInstall(release: Updater.Release) {
        if (_state.value is UpdateState.Downloading) return // a second tap, before the page had changed
        _prompt.value = null
        val ctx = getApplication<Application>()
        if (!Updater.canInstall(ctx)) {
            val opened = Updater.requestInstallPermission(ctx)
            // No such settings screen on this phone — say so rather than looking broken.
            awaitingInstallPermission = release.takeIf { opened }
            _state.value =
                UpdateState.Stopped(release, if (opened) UpdateStop.PERMISSION else UpdateStop.PERMISSION_BY_HAND)
            return
        }
        _state.value = UpdateState.Downloading(release, 0)
        downloadJob = viewModelScope.launch {
            runCatching {
                val file = Updater.download(ctx, release.apkUrl) { pct ->
                    // Comes from the download's own thread: one last percent must not undo a Cancel.
                    _state.update { if (it is UpdateState.Downloading) it.copy(percent = pct) else it }
                }
                Updater.install(ctx, file)
                // Installer is on screen now — go quiet instead of re-raising "Update available"
                // (which used to re-pop the dialog after every install/cancel).
                _state.value = UpdateState.Idle
            }.onFailure {
                // After a Cancel the state is already set and nothing may bring the popup back. The job
                // is asked, not the exception: a stalled transfer gives up with an error of its own, up
                // to half a minute after it was cancelled.
                ensureActive()
                _state.value = UpdateState.Stopped(release, UpdateStop.DOWNLOAD)
            }
        }
    }

    /** Abandons a download in progress. The popup covers the screen, so without this a slow or
     *  stalled transfer leaves the user with nothing to tap. The update itself stays on offer. */
    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = (_state.value as? UpdateState.Downloading)
            ?.let { UpdateState.Available(it.release) } ?: UpdateState.Idle
    }
}
