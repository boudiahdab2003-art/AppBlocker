package com.appblocker.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.data.AdultOff
import com.appblocker.data.OffSwitchGuard
import com.appblocker.data.SettingsStore

/**
 * The learned websites, each with its own way out ([AdultOff.Site]). For the screen to hold and not for the
 * rows: the keyboard under the paragraph can push a row off the screen, and the paragraph would go with it.
 */
@Composable
internal fun rememberLearnedSites(): Map<String, AdultSwitchState> {
    val context = LocalContext.current
    val tick = settingsTick(SettingsStore.KEY_LEARNED_DOMAINS)
    val sites = remember(tick) { SettingsStore.learnedDomains(context).sorted() }
    return sites.associateWith { site -> key(site) { rememberAdultSwitch(AdultOff.Site(site)) } }
}

/**
 * The websites this phone learned by itself, and how a wrong one comes off (invariant 149): the bin, the
 * paragraph, the week, and the bin again within half an hour. Only the rows are new here; the waiting is the
 * adult switches' own.
 *
 * Folded, so that nobody meets the names of adult sites on the way to adding a word.
 */
@Composable
internal fun LearnedSiteList(sites: Map<String, AdultSwitchState>, strictActive: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        CollapsibleHeader(
            icon = Icons.Filled.Language,
            title = stringResource(R.string.learned_title),
            count = sites.size,
            expanded = open,
            onToggle = { open = !open },
        )
        if (open) {
            Text(
                stringResource(R.string.learned_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            for ((site, off) in sites) key(site) { LearnedSiteRow(site, off, strictActive) }
        }
    }
}

@Composable
private fun LearnedSiteRow(site: String, off: AdultSwitchState, strictActive: Boolean) {
    val context = LocalContext.current
    // While the wait runs there is nothing to tap: the line below says for how long, and has Cancel.
    val works = !strictActive && off.phase != OffSwitchGuard.Phase.WAITING
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            site,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            enabled = works,
            onClick = {
                when (off.phase) {
                    OffSwitchGuard.Phase.GUARDED -> off.ask()
                    // The write looks at the wait and at Strict Mode once more; the list follows what it stored.
                    else -> AdultOff.set(context, AdultOff.Site(site), on = false, strict = strictActive)
                }
            },
        ) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.learned_remove, site),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (works) 1f else 0.38f),
            )
        }
    }
    PendingOff(off, waiting = R.string.learned_waiting, unlocked = R.string.learned_unlocked)
}

/** The paragraph of whichever site was asked for. Where to draw it: [AdultOffGate]. */
@Composable
internal fun LearnedSiteGates(sites: Map<String, AdultSwitchState>) {
    for ((site, off) in sites) key(site) {
        AdultOffGate(off, detail = R.string.gate_site_detail, title = R.string.gate_site_title)
    }
}
