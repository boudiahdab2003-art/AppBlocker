package com.appblocker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.data.AiCoach
import com.appblocker.data.SettingsStore

/** Whether the coach is switched on (invariant 148), followed while the screen is showing. */
@Composable
internal fun coachOn(): Boolean {
    val context = LocalContext.current
    val tick = settingsTick(SettingsStore.KEY_COACH_ON)
    return remember(tick) { AiCoach.allowed(context) }
}

/**
 * Both ways of the coach's switch, each saying what it means before it happens. Off: what stops, and that
 * no block changes. On: what Google is told, in the same words as everywhere else in the app.
 *
 * Deleting is offered here because the chat's own "Forget everything" disappears together with the chat.
 */
@Composable
internal fun CoachSwitchDialog(on: Boolean, onSwitch: (forget: Boolean) -> Unit, onDismiss: () -> Unit) {
    var forget by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (on) R.string.coach_off_title else R.string.coach_on_title)) },
        text = {
            // Scrolls: at a large font this is taller than the dialog, and the buttons must stay on it.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (on) R.string.coach_off_body else R.string.disclosure_coach_body))
                if (on) {
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(value = forget, role = Role.Checkbox, onValueChange = { forget = it })
                            .padding(vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = forget, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.coach_off_forget))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSwitch(forget) }) {
                Text(stringResource(if (on) R.string.coach_off_confirm else R.string.coach_on_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
