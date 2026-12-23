package com.appblocker.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.data.AdultOff
import com.appblocker.data.DeviceBoot
import com.appblocker.data.OffSwitchGuard
import com.appblocker.data.SettingsStore
import kotlinx.coroutines.delay

/**
 * One adult switch, or one learned site, as its screen shows it: the wait it is serving, and the paragraph in
 * front of it.
 *
 * Shared by the Blocked words screen and the Quick Block editor. The wait used to be written inside the first
 * of them, which is how the second came to have none (invariant 146).
 */
@Stable
internal class AdultSwitchState(private val context: Context, private val which: AdultOff.Target) {

    private val boot = DeviceBoot.count(context)

    /** The pending turn-off, or null when nobody has asked for one. */
    var request by mutableStateOf(SettingsStore.adultOffRequest(context, which))
        private set

    /** Whether the paragraph is on screen. */
    var typing by mutableStateOf(false)
        private set

    /** What is stored, which the editor's switch can be ahead of. */
    val stored: Boolean get() = AdultOff.isOn(context, which)

    /** Goes up every half minute while a turn-off is pending; reading it is what redraws the countdown. */
    private var tick by mutableStateOf(0)

    // Worked out from the clocks on every read, never kept: a tap has to be judged by the moment it lands.
    val phase: OffSwitchGuard.Phase get() = tick.let { AdultOff.phase(request, boot) }
    val untilOpen: Long get() = tick.let { request?.remaining(boot) ?: 0L }
    val untilLapse: Long get() = tick.let { request?.remaining(boot, extraMs = AdultOff.WINDOW_MS) ?: 0L }

    /** Puts the paragraph up, and a request whose half hour went by unused away. */
    fun ask() {
        if (request != null) cancel()
        typing = true
    }

    fun stopTyping() { typing = false }

    fun startWait() {
        AdultOff.startWait(context, which)
        reload()
        typing = false
    }

    /** Always allowed: it only ever keeps the protection. */
    fun cancel() {
        SettingsStore.clearAdultOffRequest(context, which)
        reload()
    }

    fun reload() { request = SettingsStore.adultOffRequest(context, which) }

    fun lookAgain() {
        if (phase == OffSwitchGuard.Phase.GUARDED) cancel() else tick++
    }
}

@Composable
internal fun rememberAdultSwitch(which: AdultOff.Target): AdultSwitchState {
    val context = LocalContext.current
    val state = remember(which) { AdultSwitchState(context.applicationContext, which) }
    LaunchedEffect(state.request) {
        while (state.request != null) {
            state.lookAgain()
            delay(30_000)
        }
    }
    return state
}

/**
 * The switch, and while a turn-off is pending the line that says how long. Turning on is always instant.
 * Turning off opens the paragraph first, does nothing while the wait runs, and works once it is over.
 */
@Composable
internal fun AdultSwitchRow(
    state: AdultSwitchState,
    title: String,
    desc: String,
    /** What the switch shows: what is stored on the words screen, what Save will ask for in the editor. */
    on: Boolean,
    strictActive: Boolean,
    @StringRes waiting: Int,
    @StringRes unlocked: Int,
    onChange: (Boolean) -> Unit,
) {
    ToggleRow(
        icon = Icons.Filled.NoAdultContent,
        title = title,
        desc = desc,
        checked = on,
        // Strict Mode refuses the off, never the on (invariant 16).
        enabled = !strictActive || !on,
        onChange = { turnOn ->
            when {
                // On is instant, and so is taking back an "on" that was never saved.
                turnOn || !state.stored -> onChange(turnOn)
                state.phase == OffSwitchGuard.Phase.OPEN -> onChange(false)
                state.phase == OffSwitchGuard.Phase.GUARDED -> state.ask()
                // Waiting: the switch stays on, and the line below says for how long.
            }
        },
    )
    PendingOff(state, waiting, unlocked)
}

/** While a turn-off is pending: how long until it works, or how long it still does, and the way to drop it. */
@Composable
internal fun PendingOff(state: AdultSwitchState, @StringRes waiting: Int, @StringRes unlocked: Int) {
    val phase = state.phase
    if (phase == OffSwitchGuard.Phase.GUARDED) return
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (phase == OffSwitchGuard.Phase.OPEN) {
                stringResource(unlocked, fmtHoursMinutes(state.untilLapse))
            } else {
                stringResource(waiting, fmtHoursMinutes(state.untilOpen))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = state::cancel) { Text(stringResource(R.string.common_cancel)) }
    }
}

/**
 * The paragraph, over everything. Draw it last, in a Box that fills the window, and never in a Dialog:
 * dialog windows report zero insets on this phone (see DurationPickerDialog), so the keyboard would cover
 * the field. [FrictionGate]'s own note says what happens when it is given less than the window.
 */
@Composable
internal fun AdultOffGate(
    state: AdultSwitchState,
    @StringRes detail: Int,
    @StringRes title: Int = R.string.gate_adult_title,
) {
    if (!state.typing) return
    val wait = stringResource(R.string.wait_adult)
    // Takes the taps that miss the gate's own controls. They used to reach the screen underneath.
    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        FrictionGate(
            title = stringResource(title),
            blurb = stringResource(R.string.gate_adult_blurb),
            detail = stringResource(detail, wait, stringResource(R.string.wait_window)),
            confirmLabel = stringResource(R.string.gate_adult_confirm, wait),
            onDismiss = state::stopTyping,
            onConfirm = state::startWait,
        )
    }
}
