package com.appblocker.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.appblocker.data.ItemLocks
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.Dist
import com.appblocker.data.QuickSession
import com.appblocker.data.Schedule
import com.appblocker.data.ScheduleType
import com.appblocker.data.SettingsStore
import com.appblocker.data.UpdatePause
import com.appblocker.service.KeepAliveSwitches
import com.appblocker.service.ProtectionState
import com.appblocker.service.ProtectionWatchdog
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.pageWidth
import com.appblocker.ui.theme.softGlow
import kotlinx.coroutines.delay
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.appblocker.R

@Composable
fun BlockingScreen(
    onEditQuickBlock: () -> Unit,
    onOpenKeywords: () -> Unit,
    onOpenLocks: () -> Unit,
    onEditTemplate: (Template) -> Unit,
    onNewSchedule: (ScheduleType) -> Unit,
    onEditSchedule: (Schedule) -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenRepair: () -> Unit,
    onOpenCoach: () -> Unit = {},
    vm: HomeViewModel = viewModel(),
    scheduleVm: ScheduleViewModel = viewModel(),
    focusVm: FocusViewModel = viewModel(),
    updateVm: UpdateViewModel = viewModel(),
) {
    val updateState by updateVm.state.collectAsState()
    val context = LocalContext.current
    val appsBlocked by vm.appsBlocked.collectAsState()
    val appsAllowed by vm.appsAllowed.collectAsState()
    val keywords by vm.keywordCount.collectAsState()
    val schedules by scheduleVm.schedules.collectAsState()
    val focusActive by focusVm.isActive.collectAsState()
    val remaining by focusVm.remainingMillis.collectAsState()
    // Re-checked on every resume so granting in Settings updates the UI immediately.
    val perms = rememberPermissions()
    // A setting can change with this tab on screen: the Quick Settings tile pauses Quick Block from
    // the shade, which does not pause the activity. So the reads below follow those settings as well
    // as the resume tick (15 Sep 2026: the tile paused it and the card still said Active).
    val settingsChanged = settingsTick(
        SettingsStore.KEY_QUICK_BLOCK_PAUSED,
        SettingsStore.KEY_QUICK_BLOCK_ALLOWLIST,
        SettingsStore.KEY_UPDATE_PAUSED,
    )
    val essentialMissing = perms.count { !it.granted && it.essential }
    val adultOn = SettingsStore.blockAdult(context)
    var pending by remember { mutableStateOf<Template?>(null) }
    var showTimer by remember { mutableStateOf(false) }
    var showPomo by remember { mutableStateOf(false) }
    // 1s ticker drives the Timer/Pomodoro countdown.
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { tick = System.currentTimeMillis(); delay(1000) } }
    val session = remember(tick) { QuickSession.state(context) }

    // fillMaxHeight().pageWidth(), not fillMaxSize(): pageWidth sets the width only, so a list
    // that used fillMaxSize() would stop filling the screen vertically.
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LazyColumn(
        Modifier.fillMaxHeight().pageWidth().padding(horizontal = 20.dp),
        state = listState,
    ) {
        item {
            Spacer(Modifier.padding(top = 16.dp))
            HomeHeader(
                when {
                    focusActive -> remaining
                    session.active -> session.remainingMillis
                    else -> null
                },
            )
            Spacer(Modifier.padding(top = 16.dp))
            // Above everything else on the tab: while this is up, nothing at all is being
            // blocked, and every other banner here is about something less urgent than that.
            // Re-read on resume (perms bumps with resumeTick) so it clears itself the moment
            // the watcher is revived, rather than needing the tab to be left and re-entered.
            val stopped = remember(perms) {
                ProtectionWatchdog.state(context) == ProtectionState.STALLED
            }
            if (stopped) {
                StoppedBanner(onOpenRepair)
                Spacer(Modifier.padding(top = 16.dp))
            }
            if (essentialMissing > 0) {
                SetupBanner(essentialMissing, onOpenPermissions)
                Spacer(Modifier.padding(top = 16.dp))
            }
            // Only once setup is done (the setup banner speaks first), and only while it is off:
            // the switch that lets Android restart a force-stopped AppBlocker (invariant 105).
            // Autostart beside it since invariant 109 — read, not assumed: UNKNOWN (not Xiaomi, or
            // the read refused) never shows the card.
            val notifPerm = perms.firstOrNull { it.key == "notifications" }
            val autoPerm = perms.firstOrNull { it.key == "autostart" }
            val notifOff = notifPerm != null && !notifPerm.granted
            val autostartOff = remember(perms) {
                KeepAliveSwitches.autostart(context) == KeepAliveSwitches.State.OFF
            }
            if (essentialMissing == 0 && (notifOff || autostartOff)) {
                when {
                    notifOff && autostartOff -> NotifAccessBanner(
                        onOpenPermissions,
                        title = stringResource(R.string.banner_both_title),
                        body = stringResource(R.string.banner_both_body),
                    )
                    notifOff -> NotifAccessBanner(notifPerm!!.onFix)
                    else -> NotifAccessBanner(
                        autoPerm?.onFix ?: onOpenPermissions,
                        title = stringResource(R.string.banner_autostart_title),
                        body = stringResource(R.string.banner_autostart_body),
                    )
                }
                Spacer(Modifier.padding(top = 16.dp))
            }
            // After an app update, blocking waits here for the user's go.
            var updatePausedUi by remember { mutableStateOf(SettingsStore.updatePaused(context)) }
            LaunchedEffect(perms, settingsChanged) { updatePausedUi = SettingsStore.updatePaused(context) }
            if (updatePausedUi) {
                UpdatePausedBanner {
                    // Through UpdatePause, not straight at the flag: the pending intent has to go
                    // with it, or the next service connect re-arms the pause. See its KDoc.
                    UpdatePause.reactivate(context)
                    updatePausedUi = false
                    Toast.makeText(
                        context, R.string.blocking_back_on, Toast.LENGTH_SHORT,
                    ).show()
                }
                Spacer(Modifier.padding(top = 16.dp))
            }
            (updateState as? UpdateState.Available)?.let { avail ->
                UpdateBanner(avail.release.version) { updateVm.downloadAndInstall(avail.release) }
                Spacer(Modifier.padding(top = 16.dp))
            }
        }

        // The one-tap "I'm struggling" lock (invariant 132): first after the banners that mean
        // blocking is not running at all, ahead of everything that needs a choice. His words: "i dont
        // have the will to enter quick block and wait for the app to load".
        item {
            PanicButton()
            Spacer(Modifier.padding(top = 16.dp))
        }

        // "Status first" (invariant 120, his pick of three drawn directions): one card that says in
        // words whether he is protected, with the moves that make blocking STRONGER as its big
        // buttons. It replaces the Quick Block card, whose biggest button was Stop.
        item {
            var allowlist by remember { mutableStateOf(SettingsStore.quickBlockAllowlist(context)) }
            LaunchedEffect(perms, settingsChanged) { allowlist = SettingsStore.quickBlockAllowlist(context) }
            val configured = if (allowlist) appsAllowed > 0 else appsBlocked > 0 || keywords > 0
            var paused by remember { mutableStateOf(SettingsStore.quickBlockPaused(context)) }
            LaunchedEffect(perms, settingsChanged) { paused = SettingsStore.quickBlockPaused(context) }
            StatusHero(
                state = heroStateOf(
                    configured = configured,
                    paused = paused,
                    strictRemainingMs = if (focusActive) remaining else 0L,
                    sessionActive = session.active,
                    sessionLabel = session.label,
                    sessionRemainingMs = session.remainingMillis,
                    apps = appsBlocked,
                    words = keywords,
                    adult = adultOn,
                    allowlist = allowlist,
                    allowed = appsAllowed,
                ),
                onEdit = onEditQuickBlock,
                // Starting/strengthening is always allowed — even during Strict Mode.
                onResume = { SettingsStore.setQuickBlockPaused(context, false); paused = false },
                // Only offered where the old Stop was enabled: never during Strict, except in
                // Allowlist mode, where Strict's blocklist keeps blocking without it (invariant 97).
                onPause = { SettingsStore.setQuickBlockPaused(context, true); paused = true },
                onStopSession = { QuickSession.stop(context); tick = System.currentTimeMillis() },
                onTimer = { showTimer = true },
                onPomodoro = { showPomo = true },
            )
            Spacer(Modifier.padding(top = 24.dp))
        }

        // Coach and rule suggestions (invariants 113/115/117), under the status card since 120:
        // the card above already offers Strict and "Turn it back on", so this shows the rest.
        item {
            SuggestionsCard(
                resumeTick(), onOpenCoach = onOpenCoach,
                stateKey = listOf(focusActive, settingsChanged),
            )
        }

        // "Your blocking": apps, words, locks, schedules — a big number and a word each.
        item {
            val locks = remember(perms, resumeTick()) {
                runCatching {
                    ItemLocks.remaining(context, ItemLocks.Kind.APP).size +
                        ItemLocks.remaining(context, ItemLocks.Kind.WORD).size
                }.getOrDefault(0)
            }
            val allowlistNow = remember(perms, settingsChanged) { SettingsStore.quickBlockAllowlist(context) }
            BlockingTiles(
                apps = if (allowlistNow) appsAllowed else appsBlocked,
                allowlist = allowlistNow,
                words = keywords,
                locks = locks,
                schedules = schedules.count { it.enabled },
                onApps = onEditQuickBlock,
                onWords = onOpenKeywords,
                onLocks = onOpenLocks,
                onSchedules = { scope.launch { listState.animateScrollToItem(NEW_SCHEDULE_INDEX) } },
            )
            Spacer(Modifier.padding(top = 28.dp))
        }

        // Time check-ins (invariant 134): a reminder after a while on social media, never a block.
        item {
            SocialNudgeCard()
            Spacer(Modifier.padding(top = 28.dp))
        }

        // New schedule
        item {
            Text(
                stringResource(R.string.new_schedule),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                if (schedules.isEmpty()) stringResource(R.string.new_schedule_first)
                else stringResource(R.string.new_schedule_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.padding(top = 12.dp))
            // On wide screens (tablets) the five tiles share the full row width — a scrolling
            // row of small fixed tiles leaves a dead gap there. Phones keep the scroll row.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 640.dp
                val rowModifier =
                    if (wide) Modifier.fillMaxWidth()
                    else Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val tiles = buildList {
                        add(Triple("Time", Icons.Filled.Schedule, ScheduleType.TIME))
                        add(Triple(
                            stringResource(R.string.schedule_usage_limit),
                            Icons.Filled.HourglassEmpty, ScheduleType.USAGE_LIMIT,
                        ))
                        add(Triple(
                            stringResource(R.string.schedule_launch_count),
                            Icons.AutoMirrored.Filled.OpenInNew, ScheduleType.LAUNCH_COUNT,
                        ))
                        if (Dist.LOCATION_SCHEDULES) {
                            add(Triple(
                                stringResource(R.string.schedule_wifi),
                                Icons.Filled.Wifi, ScheduleType.WIFI,
                            ))
                            add(Triple(
                                stringResource(R.string.schedule_location),
                                Icons.Filled.LocationOn, ScheduleType.LOCATION,
                            ))
                        }
                    }
                    tiles.forEach { (label, icon, type) ->
                        // Adding new protection is always allowed — even during Strict Mode.
                        ScheduleTile(
                            modifier = if (wide) Modifier.weight(1f) else Modifier.width(116.dp),
                            label = label, icon = icon, enabled = true,
                        ) { onNewSchedule(type) }
                    }
                }
            }
            Spacer(Modifier.padding(top = 24.dp))
        }

        // Schedules list
        if (schedules.isNotEmpty()) {
            item {
                Text(
                    stringResource(R.string.your_schedules),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.padding(top = 8.dp))
            }
            items(schedules, key = { it.id }) { s ->
                ScheduleCard(
                    schedule = s,
                    strictActive = focusActive,
                    onToggle = { scheduleVm.setEnabled(s, it) },
                    onClick = { onEditSchedule(s) },
                    onDelete = { scheduleVm.delete(s) },
                )
                Spacer(Modifier.padding(top = 10.dp))
            }
        }

        // Templates — one-tap preset bundles
        item {
            Spacer(Modifier.padding(top = 8.dp))
            Text(stringResource(R.string.templates),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            Text(stringResource(R.string.templates_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.padding(top = 12.dp))
        }
        // One full-width card per row. They were a two-column grid, which left each tile ~154dp
        // wide — no room for a title bigger than 16sp, and nowhere for the emoji and the schedule
        // line to breathe. Six cards is a long section, but it is the last one on the tab, so the
        // length costs nothing above it.
        items(appTemplates, key = { it.id }) { t ->
            TemplateCard(
                Modifier, t,
                active = isTemplateActive(t, schedules, context),
                // Every template is customisable (apps and/or extra options).
                onEditApps = { onEditTemplate(t) },
            ) { pending = t }
            Spacer(Modifier.padding(top = 20.dp))
        }

        item { Spacer(Modifier.padding(top = 16.dp)) }
    }

    pending?.let { t ->
        AlertDialog(
            onDismissRequest = { pending = null },
            confirmButton = {
                TextButton(onClick = {
                    vm.applyTemplate(t)
                    Toast.makeText(
                        context,
                        context.getString(R.string.template_applied, t.title),
                        Toast.LENGTH_SHORT,
                    ).show()
                    pending = null
                }) { Text(stringResource(R.string.template_apply)) }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            title = { Text(stringResource(R.string.template_apply_title, t.title)) },
            text = { Text(templateSummary(t, context)) },
        )
    }

    if (showTimer) {
        DurationPickerDialog(
            title = stringResource(R.string.strict_set_timer),
            initialMinutes = 25,
            onSave = {
                QuickSession.startTimer(context, it); tick = System.currentTimeMillis()
                Toast.makeText(
                    context,
                    context.getString(R.string.timer_started, fmtDuration(it)),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onDismiss = { showTimer = false },
        )
    }
    if (showPomo) {
        PomodoroPickerDialog(
            onStart = { work, brk, rounds ->
                QuickSession.startPomodoro(context, work, brk, rounds)
                tick = System.currentTimeMillis()
                Toast.makeText(
                    context,
                    context.getString(
                        R.string.pomodoro_started, work.toString(), brk.toString(),
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onDismiss = { showPomo = false },
        )
    }
}

/** The "New schedule" section's place in the list: banners, "I'm struggling", status card,
 *  suggestions, tiles, time check-ins, then it. The Schedules tile scrolls here. It said 4 from
 *  v1.204, when "I'm struggling" went in above it, so the tile scrolled to the tiles themselves;
 *  `CodeShapeTest` now counts the items. */
private const val NEW_SCHEDULE_INDEX = 6
