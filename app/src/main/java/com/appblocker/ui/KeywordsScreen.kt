package com.appblocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.data.AdultOff
import com.appblocker.data.InstalledAppsRepository
import com.appblocker.data.ItemLocks
import com.appblocker.data.ListEdit
import com.appblocker.data.SettingsStore
import com.appblocker.data.StrictEdits
import com.appblocker.data.WordSkip
import com.appblocker.service.WebAddress
import androidx.compose.ui.res.stringResource
import com.appblocker.R

/**
 * A dedicated home for blocked words: add/remove words instantly (no Save). Words are matched
 * in every app by default (one toggle falls back to browsers-only).
 */
@Composable
fun KeywordsScreen(
    strictActive: Boolean,
    onBack: () -> Unit,
    webVm: WebFilterViewModel = viewModel(),
) {
    val context = LocalContext.current
    val saved by webVm.keywords.collectAsState()
    // The website words live because their app is blocked. A word one of these already covers can
    // be removed during Strict Mode — see StrictEdits and BlockedWordRow.
    val siteWords by webVm.liveSiteWords.collectAsState()
    var newWord by remember { mutableStateOf("") }
    // Words locked on their own (invariant 95), re-read whenever the list changes.
    val lockedWords = remember(saved) { ItemLocks.locked(context, ItemLocks.Kind.WORD) }
    var everywhere by remember { mutableStateOf(SettingsStore.keywordsEverywhere(context)) }
    // The apps "every app" leaves out (invariant 87) and their names for the row under the switch.
    var skipped by remember { mutableStateOf(SettingsStore.wordSkipApps(context)) }
    var showSkipPicker by remember { mutableStateOf(false) }
    // Only to name them: with nothing skipped there is nothing to name, and loading every app's
    // icon would be paid on every visit to this screen. The picker loads the list for itself.
    LaunchedEffect(skipped.isNotEmpty()) {
        if (skipped.isNotEmpty()) InstalledAppsRepository.ensureLoaded(context)
    }
    val installed by InstalledAppsRepository.apps.collectAsState()
    val skippedNames = installed
        .filter {
            (it.packageName in skipped && !WordSkip.mustBeChecked(it.packageName, it.category)) ||
                it.packageName in WordSkip.ALWAYS
        }
        .map { it.label }.sorted()
    // An app that must always be checked (invariant 129) comes off the list even if it was ticked
    // before this rule existed — Reddit, X, a feed the phone calls social media. Taking one off is a
    // strengthening, so it goes through in Strict too. Waits for the app list, which knows what
    // each app is; with nothing skipped there is nothing to clean.
    LaunchedEffect(installed, skipped) {
        if (installed.isEmpty() || skipped.isEmpty()) return@LaunchedEffect
        val category = installed.associate { it.packageName to it.category }
        val kept = skipped.filterNot { WordSkip.mustBeChecked(it, category[it]) }.toSet()
        if (kept != skipped) {
            skipped = kept
            webVm.setWordSkipApps(kept)
        }
    }
    var adultPack by remember { mutableStateOf(SettingsStore.adultWordsPack(context)) }
    // The wait in front of switching the pack off, shared with the Quick Block editor (invariant 146).
    val packOff = rememberAdultSwitch(AdultOff.Switch.WORDS)
    val learnedSites = rememberLearnedSites()
    val ed = !strictActive // words can always be added; removal is locked during Strict Mode

    Box(Modifier.fillMaxSize().background(com.appblocker.ui.theme.appBackground())) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { EditorTopBar(stringResource(R.string.blocked_words), onBack) },
        ) { padding ->
            LazyColumn(
                Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp),
            ) {
                item {
                    Text(
                        stringResource(R.string.words_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newWord, onValueChange = { newWord = it },
                            placeholder = { Text(stringResource(R.string.words_add_placeholder)) },
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(enabled = newWord.isNotBlank(), onClick = {
                            val w = WebAddress.entry(newWord)
                            if (w.isNotEmpty() && w !in saved) webVm.editKeywords(ListEdit.add(w))
                            newWord = ""
                        }) {
                            Icon(Icons.Filled.Add, contentDescription = "Add",
                                tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.padding(top = 8.dp))
                }

                if (saved.isEmpty()) {
                    item {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(16.dp),
                        ) {
                            Text(stringResource(R.string.words_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(saved, key = { it }) { word ->
                        BlockedWordRow(
                            locked = word in lockedWords,
                            word = word,
                            covering = remember(word, siteWords) {
                                StrictEdits.coveringSiteWord(word, siteWords)
                            },
                            strictActive = strictActive,
                            onRemove = { webVm.editKeywords(ListEdit.remove(word)) },
                        )
                    }
                }

                item {
                    Spacer(Modifier.padding(top = 20.dp))
                    // Turning these OFF weakens the filter, so — like word removal — they're
                    // locked during Strict Mode. Turning them back ON is always allowed.
                    AdultSwitchRow(
                        state = packOff,
                        title = stringResource(R.string.words_adult_pack),
                        desc = stringResource(R.string.words_adult_pack_desc),
                        on = adultPack,
                        strictActive = strictActive,
                        waiting = R.string.words_pack_waiting,
                        unlocked = R.string.words_pack_unlocked,
                        onChange = { on ->
                            AdultOff.set(context, AdultOff.Switch.WORDS, on, strict = strictActive)
                            // Read back, so the switch shows what was stored and not what was tapped.
                            adultPack = SettingsStore.adultWordsPack(context)
                            packOff.reload()
                        },
                    )
                    Spacer(Modifier.padding(top = 8.dp))
                    ToggleRow(
                        icon = Icons.Filled.Apps,
                        title = stringResource(R.string.words_everywhere),
                        desc = stringResource(R.string.words_everywhere_desc),
                        checked = everywhere,
                        enabled = ed || !everywhere,
                        onChange = {
                            everywhere = it
                            SettingsStore.setKeywordsEverywhere(context, it)
                        },
                    )
                    if (everywhere) {
                        Spacer(Modifier.padding(top = 8.dp))
                        WordSkipRow(skippedNames, onClick = { showSkipPicker = true })
                    }
                    if (learnedSites.isNotEmpty()) {
                        Spacer(Modifier.padding(top = 20.dp))
                        LearnedSiteList(learnedSites, strictActive)
                    }
                    Spacer(Modifier.padding(top = 24.dp))
                }
            }
        }

        if (showSkipPicker) {
            WordSkipPicker(
                skipped = skipped,
                strictActive = strictActive,
                onChange = { target ->
                    // Shown as the write will store it; the write re-checks Strict regardless.
                    skipped = WordSkip.allowed(skipped, target, strict = strictActive)
                    webVm.setWordSkipApps(target)
                },
                onDismiss = { showSkipPicker = false },
            )
        }

        AdultOffGate(packOff, detail = R.string.gate_adult_detail)
        LearnedSiteGates(learnedSites)
    }
}
