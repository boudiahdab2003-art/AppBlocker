package com.appblocker.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import android.content.Context
import android.app.Activity
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.Dist
import com.appblocker.R
import com.appblocker.data.AppIcons
import com.appblocker.data.AppLocale
import com.appblocker.data.BlockLayouts
import com.appblocker.data.BlockThemes
import com.appblocker.data.DeviceBoot
import com.appblocker.data.DisplayName
import com.appblocker.data.InstalledAppsRepository
import com.appblocker.data.OffSwitchGuard
import com.appblocker.data.PinStore
import com.appblocker.data.ReportConsent
import com.appblocker.data.ServiceHealth
import com.appblocker.data.NetworkFilter
import com.appblocker.data.SettingsStore
import com.appblocker.data.SocialNudge
import com.appblocker.data.UninstallUnlock
import com.appblocker.service.AccessibilityUtil
import com.appblocker.service.BugReportSender
import com.appblocker.service.Grayscale
import com.appblocker.service.ProtectionState
import com.appblocker.service.ProtectionWatchdog
import com.appblocker.ui.theme.AppCard
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.LocalThemeController
import com.appblocker.ui.theme.Radius
import com.appblocker.ui.theme.appStatusColors
import com.appblocker.ui.theme.pageWidth
import kotlinx.coroutines.delay

/**
 * The wording of the gate in front of turning the off-switch guard off.
 *
 * A function rather than a constant only because the copy names the guard's own waits, in the app's
 * language. Confirming it starts the wait; it does not lower the guard.
 */
private fun guardOffGate(ctx: Context) = GateCopy(
    title = ctx.getString(R.string.gate_guard_title),
    blurb = ctx.getString(R.string.gate_guard_blurb),
    detail = ctx.getString(
        R.string.gate_guard_detail, ctx.getString(R.string.wait_guard), ctx.getString(R.string.wait_window),
    ),
    confirmLabel = ctx.getString(R.string.gate_guard_confirm, ctx.getString(R.string.wait_guard)),
)

/**
 * Where "Support AppBlocker" goes. Named here in the house style of [PRIVACY_POLICY_URL] rather
 * than inline, so the one thing in this app that touches money is a single greppable line.
 *
 * Only ever reached from the row guarded by `Dist.DONATIONS`; the `play` flavour never opens it.
 */
const val SPONSOR_URL = "https://github.com/sponsors/boudiahdab2003-art"

@Composable
fun ProfileScreen(
    strictActive: Boolean = false,
    onOpenPermissions: () -> Unit = {},
    onOpenAccount: () -> Unit = {},
    onOpenChangelog: () -> Unit = {},
    onOpenInstructions: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenNetworkFilter: () -> Unit = {},
    onOpenRepair: () -> Unit = {},
    onOpenScenarios: () -> Unit = {},
    onOpenIconPicker: () -> Unit = {},
    onOpenBlockThemePicker: () -> Unit = {},
    onOpenCheckIns: () -> Unit = {},
    onOpenCounter: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    /** Ask AppRoot for the typed gate. This screen must not draw it itself: it is a tab inside the
     *  scaffold, and [FrictionGate] sizes itself from the space it is handed. */
    onRequestGate: (GateCopy, () -> Unit) -> Unit = { _, _ -> },
    updateVm: UpdateViewModel = viewModel(),
) {
    val context = LocalContext.current
    val updateState by updateVm.state.collectAsState()
    // Re-read on each resume so PIN / device-admin / permission changes elsewhere are reflected.
    val resumeTick = resumeTick()
    var pinSet by remember(resumeTick) { mutableStateOf(PinStore.isSet(context)) }
    // Re-read on resume: the first-open question (AppRoot) can answer it while this tab is composed.
    var autoReports by remember(resumeTick) { mutableStateOf(ReportConsent.automaticAllowed(context)) }
    val protectionStatus = remember(resumeTick) { protectionStatus(context) }
    // Read once per resume, like the status above: NetworkFilter.read is three binder calls into
    // ConnectivityManager, and a row subtitle must not pay that on every recomposition.
    val netFiltering = remember(resumeTick) {
        NetworkFilter.protecting(NetworkFilter.read(context).state)
    }
    // **Deliberately not `remember(resumeTick)` like its neighbours — see [onRequestGate].**
    // The typed gate is composed by AppRoot, so the confirm action handed to it is a lambda that
    // OUTLIVES this composition, and `remember(key)` builds a *new* MutableState every time the
    // key changes. Leave the app and come back while the paragraph is being typed — three minutes
    // is long enough — and that lambda is holding the state object from before the resume:
    // `disableDeviceAdmin` still runs, but the write lands nowhere and the row goes on saying
    // "On. AppBlocker can't be uninstalled" about a protection that is now off. One state for the
    // life of the screen, its VALUE refreshed on resume, is the same freshness with a stable
    // target. (The neighbours below are only ever written from lambdas built during composition,
    // so they cannot be stranded this way.)
    var adminOn by remember { mutableStateOf(isDeviceAdminActive(context)) }
    LaunchedEffect(resumeTick) { adminOn = isDeviceAdminActive(context) }
    // Swallowed-error report, re-read on resume like the rest of this screen's live state.
    var healthErrors by remember(resumeTick) { mutableStateOf(ServiceHealth.errorCount(context)) }
    val healthError = remember(resumeTick) { ServiceHealth.lastError(context) }
    // Plain read, not a MutableState: the name is now edited on its own full-screen page, and
    // opening an overlay unmounts this scaffold (see the gate note in AppRoot), so coming back
    // re-runs this `remember` and picks the new name up. resumeTick covers the rest.
    val userName = remember(resumeTick) { SettingsStore.userName(context) }
    var showTheme by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    val languageTag = remember(resumeTick) { AppLocale.tag(context) }
    var currentIcon by remember { mutableStateOf(AppIcons.current(context)) }
    // resumeTick so the row updates after returning from the picker.
    val currentBlockTheme = remember(resumeTick) { BlockThemes.current(context) }
    val currentBlockLayout = remember(resumeTick) { BlockLayouts.current(context) }
    val themeController = LocalThemeController.current
    // Re-read on resume: it can be switched in Android's own Settings too.
    var grayOn by remember(resumeTick) { mutableStateOf(Grayscale.isOn(context)) }
    val locked = strictActive

    // The off-switch guard, and the slow way out of it. Same shape as the adult pack's
    // cooling-off in KeywordsScreen: the switch below only *requests* the off, and the request is
    // served by a clock-proof deadline. Re-read on resume because the wait can be served while
    // the app sits in the background.
    val boot = remember { DeviceBoot.count(context) }
    var guardOn by remember(resumeTick) { mutableStateOf(SettingsStore.guardOffSwitch(context)) }
    // Same reason as [adminOn] above: the guard's gate confirms from AppRoot, so its lambda holds
    // this state after a resume has been through. Stranded, the two-hour wait it just started
    // would not appear on the row until the next resume — a countdown that silently didn't start.
    var guardRequest by remember { mutableStateOf(SettingsStore.guardUnlockRequest(context)) }
    LaunchedEffect(resumeTick) { guardRequest = SettingsStore.guardUnlockRequest(context) }
    var autoUpdate by remember(resumeTick) { mutableStateOf(SettingsStore.autoUpdate(context)) }
    val coachOn = coachOn()
    var showCoachSwitch by rememberSaveable { mutableStateOf(false) }
    var showReport by remember { mutableStateOf(false) }
    // `tick` only drives redraws of the countdown; the deadline itself is what decides.
    var guardTick by remember { mutableStateOf(0) }
    val guardUntilUnlock = guardRequest?.remaining(boot) ?: 0L
    val guardUntilExpiry = guardRequest?.remaining(boot, extraMs = OffSwitchGuard.UNLOCK_WINDOW_MS)
        ?: 0L
    val guardPhase = OffSwitchGuard.phase(
        hasRequest = guardRequest != null,
        untilUnlock = guardUntilUnlock,
        untilExpiry = guardUntilExpiry,
    )
    // What the row's tap means right now, including Strict's refusal of the weakening ones. Read
    // once and used by the subtitle, the enabled flag and the click handler, so the three cannot
    // disagree about which state the row is in — two copies of one state machine is the first bug
    // shape in docs/BLOCKING_INVARIANTS.md.
    val guardTap = OffSwitchGuard.tap(guardOn, guardPhase, strictActive)
    // "Prevent uninstall", and its two-day way out (invariant 110). The same state machine as the
    // guard above — OffSwitchGuard.phase / .tap — on its own clock-proof record. Passing the typed
    // gate starts the wait; only the served window lets the row call disableDeviceAdmin.
    var uninstallRequest by remember { mutableStateOf(SettingsStore.uninstallUnlockRequest(context)) }
    LaunchedEffect(resumeTick) { uninstallRequest = SettingsStore.uninstallUnlockRequest(context) }
    val uninstallUntilUnlock = uninstallRequest?.remaining(boot) ?: 0L
    val uninstallUntilExpiry =
        uninstallRequest?.remaining(boot, extraMs = UninstallUnlock.UNLOCK_WINDOW_MS) ?: 0L
    val uninstallPhase = OffSwitchGuard.phase(
        hasRequest = uninstallRequest != null,
        untilUnlock = uninstallUntilUnlock,
        untilExpiry = uninstallUntilExpiry,
    )
    val uninstallTap = OffSwitchGuard.tap(adminOn, uninstallPhase, strictActive)
    LaunchedEffect(uninstallRequest, guardTick) {
        if (uninstallRequest == null) return@LaunchedEffect
        if (uninstallUntilExpiry <= 0L) {
            uninstallRequest = null
            SettingsStore.clearUninstallUnlockRequest(context)
            return@LaunchedEffect
        }
        // The guard's effect below drives the 1-second tick; this one only clears a lapsed request,
        // and needs a tick of its own while the guard has no request to drive it.
        if (guardRequest == null) {
            delay(1000)
            guardTick++
        }
    }
    LaunchedEffect(guardRequest, guardTick) {
        if (guardRequest == null) return@LaunchedEffect
        if (guardUntilExpiry <= 0L) {
            // The whole request lapsed — the gate starts over.
            guardRequest = null
            SettingsStore.clearGuardUnlockRequest(context)
            return@LaunchedEffect
        }
        // Fast enough that a 15-minute wait and a 5-minute window both read as live.
        delay(1000)
        guardTick++
    }

    // Cap the content width on wide screens (tablets) so cards don't stretch edge-to-edge.
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // Where "Help & guides" starts, in scroll pixels, for the Guides shortcut.
    var guidesY by remember { mutableStateOf(0) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
        Modifier.pageWidth()
            .verticalScroll(scroll).padding(16.dp)
    ) {
        ProfileHeader(
            name = userName,
            protectionOk = protectionStatus.ok,
            statusText = protectionStatus.text,
            fixable = protectionStatus.fixable,
            onEditName = onOpenAccount,
            onFix = {
                when {
                    protectionStatus.repair -> onOpenRepair()
                    protectionStatus.fixable -> onOpenPermissions()
                }
            },
        )

        if (locked) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().clip(AppShapes.medium).background(AppGradients.strict)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(R.string.profile_strict_banner),
                    style = MaterialTheme.typography.bodySmall, color = Color.White,
                )
            }
        }

        // "Grouped and short" (invariant 122): the places people go, as shortcuts. The counter keeps
        // its rule — a way in, never its number.
        Spacer(Modifier.height(12.dp))
        ProfileShortcuts(
            onCounter = onOpenCounter,
            onJournal = onOpenJournal,
            onGuides = { scope.launch { scroll.animateScrollTo(guidesY) } },
            onWhatsNew = onOpenChangelog,
        )

        SectionTitle(stringResource(R.string.profile_section_protection))
        // Only appears when the blocker has actually swallowed something. These errors were being
        // recorded and never read by anything, which is how a broken blocker could look perfectly
        // healthy — blocking carries on by design when one goes wrong, so without a row like this
        // there is nothing to notice.
        if (healthErrors > 0) {
            SettingCard {
                ProfileRow(
                    icon = Icons.Filled.Warning,
                    tint = Tile.amber,
                    title = pluralStringResource(
                        R.plurals.profile_health_errors_title,
                        healthErrors, healthErrors.toString(),
                    ),
                    subtitle = (healthError ?: "Unknown") + "\n" + (
                        if (BugReportSender.automatic(context)) {
                            stringResource(R.string.profile_health_reported)
                        } else {
                            stringResource(R.string.profile_health_unreported)
                        }
                        ),
                    chevron = true,
                    enabled = !locked,
                    onClick = { ServiceHealth.clearErrors(context); healthErrors = 0 },
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        SettingCard {
            ProfileRow(
                icon = Icons.Filled.Shield,
                tint = Tile.blue,
                title = stringResource(R.string.profile_uninstall_title),
                // Says so out loud when it's off. The guard makes the *page* hard to reach, but
                // the actual "you cannot uninstall this" comes from device admin — and the two
                // being separate switches means the app can look protected while it isn't.
                warn = !adminOn,
                subtitle = when {
                    !adminOn -> stringResource(R.string.profile_uninstall_off)
                    uninstallTap == OffSwitchGuard.Tap.REFUSED_STRICT &&
                        uninstallPhase == OffSwitchGuard.Phase.WAITING ->
                        stringResource(
                            R.string.profile_uninstall_waiting_strict,
                            fmtCountdown(uninstallUntilUnlock),
                        )
                    uninstallTap == OffSwitchGuard.Tap.REFUSED_STRICT ->
                        stringResource(R.string.profile_uninstall_strict)
                    uninstallPhase == OffSwitchGuard.Phase.WAITING ->
                        stringResource(
                            R.string.profile_uninstall_waiting, fmtCountdown(uninstallUntilUnlock),
                        )
                    uninstallPhase == OffSwitchGuard.Phase.OPEN ->
                        stringResource(
                            R.string.profile_uninstall_open, fmtCountdown(uninstallUntilExpiry),
                        )
                    else -> stringResource(R.string.profile_uninstall_on, stringResource(R.string.wait_uninstall))
                },
                badge = adminOn,
                // Strict refuses the weakening taps only; switching protection ON stays one tap.
                enabled = uninstallTap != OffSwitchGuard.Tap.REFUSED_STRICT,
                // On is one tap. Off is a typed gate AND a two-day wait (invariant 110): on
                // 26 Nov 2026 the gate alone was the whole price, it was paid, and the app was
                // uninstalled. This switch is the only thing that actually refuses an uninstall.
                onClick = {
                    when (uninstallTap) {
                        OffSwitchGuard.Tap.TURN_ON -> {
                            enableDeviceAdmin(context)
                            adminOn = isDeviceAdminActive(context) // corrected on resume anyway
                            uninstallRequest = null
                            SettingsStore.clearUninstallUnlockRequest(context)
                        }
                        // The two days are served and the window is open. THE ONLY DOOR to
                        // disableDeviceAdmin in the app — CodeShapeTest pins it to this branch.
                        OffSwitchGuard.Tap.LOWER -> {
                            // removeActiveAdmin completes asynchronously, so flip the badge
                            // ourselves rather than re-reading a state that hasn't changed yet.
                            disableDeviceAdmin(context)
                            adminOn = false
                        }
                        // Passing the gate does NOT switch protection off — it starts the wait.
                        OffSwitchGuard.Tap.START_WAIT ->
                            onRequestGate(preventUninstallGate(context)) {
                                SettingsStore.setUninstallUnlockRequest(
                                    context, UninstallUnlock.UNLOCK_DELAY_MS, boot,
                                )
                                uninstallRequest = SettingsStore.uninstallUnlockRequest(context)
                            }
                        OffSwitchGuard.Tap.NOTHING, OffSwitchGuard.Tap.REFUSED_STRICT -> Unit
                    }
                },
            )
            if (adminOn && uninstallPhase == OffSwitchGuard.Phase.WAITING) {
                Divider()
                ProfileRow(
                    icon = Icons.Filled.Close,
                    tint = Tile.slate,
                    title = stringResource(R.string.profile_uninstall_cancel_title),
                    subtitle = stringResource(R.string.profile_uninstall_cancel_subtitle),
                    chevron = true,
                    // Backing out of a weakening is always instant.
                    enabled = true,
                    onClick = {
                        uninstallRequest = null
                        SettingsStore.clearUninstallUnlockRequest(context)
                    },
                )
            }
            Divider()
            ProfileRow(
                icon = Icons.Filled.Key,
                tint = Tile.violet,
                title = stringResource(R.string.profile_guard_title),
                warn = !guardOn,
                subtitle = when {
                    !guardOn -> stringResource(R.string.profile_guard_off)
                    // A wait started before the session keeps running, so it keeps its countdown —
                    // hiding it behind the Strict line would look like the request was dropped.
                    guardTap == OffSwitchGuard.Tap.REFUSED_STRICT &&
                        guardPhase == OffSwitchGuard.Phase.WAITING ->
                        stringResource(
                            R.string.profile_guard_waiting_strict,
                            fmtCountdown(guardUntilUnlock),
                        )
                    guardTap == OffSwitchGuard.Tap.REFUSED_STRICT ->
                        stringResource(R.string.profile_guard_strict)
                    guardPhase == OffSwitchGuard.Phase.WAITING ->
                        stringResource(R.string.profile_guard_waiting, fmtCountdown(guardUntilUnlock))
                    guardPhase == OffSwitchGuard.Phase.OPEN ->
                        stringResource(R.string.profile_guard_open, fmtCountdown(guardUntilExpiry))
                    else ->
                        stringResource(R.string.profile_guard_on, stringResource(R.string.wait_guard))
                },
                badge = guardOn,
                // Strict refuses the two weakening taps and nothing else — arming the guard stays
                // instant even mid-session, which is why this isn't simply `!locked`. See
                // OffSwitchGuard.tap for why the old "deliberately usable during Strict" was wrong.
                enabled = guardTap != OffSwitchGuard.Tap.REFUSED_STRICT,
                onClick = {
                    when (guardTap) {
                        // Turning protection on is always instant, and drops any pending request.
                        OffSwitchGuard.Tap.TURN_ON -> {
                            guardOn = true
                            SettingsStore.setGuardOffSwitch(context, true)
                            guardRequest = null
                            SettingsStore.clearGuardUnlockRequest(context)
                        }
                        // The wait is served — the off finally happens. THE ONLY DOOR to lowering
                        // this guard; a second one added anywhere else would bypass Strict.
                        OffSwitchGuard.Tap.LOWER -> {
                            guardOn = false
                            SettingsStore.setGuardOffSwitch(context, false)
                            guardRequest = null
                            SettingsStore.clearGuardUnlockRequest(context)
                        }
                        // Nothing pending: turning it off starts at the type-and-wait gate.
                        OffSwitchGuard.Tap.START_WAIT ->
                            onRequestGate(guardOffGate(context)) {
                                // Passing the gate does NOT lower the guard — it starts the wait.
                                // The guard keeps standing until that is served and the owner acts
                                // inside the window.
                                SettingsStore.setGuardUnlockRequest(
                                    context, OffSwitchGuard.UNLOCK_DELAY_MS, boot,
                                )
                                guardRequest = SettingsStore.guardUnlockRequest(context)
                            }
                        // Waiting — the subtitle shows the countdown. Strict — the row is disabled
                        // above, so this is unreachable; both do nothing by design.
                        OffSwitchGuard.Tap.NOTHING, OffSwitchGuard.Tap.REFUSED_STRICT -> Unit
                    }
                },
            )
            if (guardPhase == OffSwitchGuard.Phase.WAITING) {
                Divider()
                ProfileRow(
                    icon = Icons.Filled.Close,
                    tint = Tile.slate,
                    title = stringResource(R.string.profile_guard_cancel_title),
                    subtitle = stringResource(R.string.profile_guard_cancel_subtitle),
                    chevron = true,
                    // Backing out of lowering your guard is always instant, exactly like the
                    // adult pack's cancel. Nothing protective is lost by allowing it.
                    enabled = true,
                    onClick = {
                        guardRequest = null
                        SettingsStore.clearGuardUnlockRequest(context)
                    },
                )
            }
            // The family filter is protection, not "about" (invariant 122).
            Divider()
            ProfileRow(
                icon = Icons.Filled.Public,
                tint = Tile.green,
                title = stringResource(R.string.profile_netdns_title),
                subtitle = stringResource(R.string.profile_netdns_subtitle),
                value = stringResource(
                    if (netFiltering) R.string.profile_status_on else R.string.profile_status_off,
                ),
                chevron = true,
                enabled = true,
                onClick = onOpenNetworkFilter,
            )
            // Never locked by Strict (invariant 148): with the coach off, everything that is blocked
            // stays blocked.
            Divider()
            ProfileRow(
                icon = Icons.Filled.AutoAwesome,
                tint = Tile.pink,
                title = stringResource(R.string.account_coach),
                subtitle = stringResource(if (coachOn) R.string.coach_switch_on else R.string.coach_switch_off),
                badge = coachOn,
                enabled = true,
                onClick = { showCoachSwitch = true },
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.Tune,
                tint = Tile.slate,
                title = stringResource(R.string.profile_permissions_title),
                chevron = true,
                enabled = !locked,
                onClick = onOpenPermissions,
            )
            // The PIN is gone from Profile (invariant 123, the owner's choice): no way to set or
            // change one. A PIN set before keeps its Remove row, so nobody is left behind a lock
            // with no way out of it.
            if (pinSet) {
                Divider()
                ProfileRow(
                    icon = Icons.Filled.Delete,
                    tint = MaterialTheme.colorScheme.error,
                    title = stringResource(R.string.profile_pin_remove),
                    subtitle = stringResource(R.string.profile_pin_remove_subtitle),
                    chevron = true,
                    destructive = true,
                    enabled = !locked,
                    onClick = { PinStore.clear(context); pinSet = false },
                )
            }
        }

        SectionTitle(stringResource(R.string.profile_section_appearance))
        SettingCard {
            ProfileRow(
                icon = Icons.Filled.Language,
                tint = Tile.sky,
                title = stringResource(R.string.language),
                // The one it is speaking now, also while it follows the phone.
                value = AppLocale.label(stringResource(R.string.text_language)),
                chevron = true,
                // Never locked by Strict Mode. Reading the app in a language you understand is
                // not a protection you can weaken.
                enabled = true,
                onClick = { showLanguage = true },
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.DarkMode,
                tint = Tile.indigo,
                title = stringResource(R.string.profile_appearance_title),
                value = stringResource(themeModeLabel(themeController.mode)),
                chevron = true,
                enabled = true, // cosmetic — allowed even during Strict
                onClick = { showTheme = true },
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.Contrast,
                tint = Tile.slate,
                title = stringResource(R.string.profile_grayscale_title),
                subtitle = stringResource(R.string.profile_grayscale_subtitle),
                badge = grayOn,
                // Outside Strict Mode in both directions, at the owner's request: it is a comfort
                // setting, not a protection, so switching it off is not a weakening Strict guards.
                enabled = true,
                onClick = {
                    val want = !grayOn
                    if (Grayscale.set(context, want)) {
                        grayOn = Grayscale.isOn(context)
                    } else {
                        Toast.makeText(
                            context, R.string.profile_grayscale_manual, Toast.LENGTH_LONG,
                        ).show()
                    }
                },
            )
            Divider()
            // A reminder and not a block (invariant 134), so outside Strict like the row above.
            ProfileRow(
                icon = Icons.Filled.Timer,
                tint = Tile.amber,
                title = stringResource(R.string.nudge_card_title),
                subtitle = stringResource(R.string.nudge_row_subtitle),
                value = if (SocialNudge.enabled(context)) {
                    stringResource(R.string.nudge_minutes_chip, SocialNudge.minutes(context))
                } else {
                    stringResource(R.string.profile_status_off)
                },
                chevron = true,
                enabled = true,
                onClick = onOpenCheckIns,
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.Palette,
                tint = Tile.pink,
                title = stringResource(R.string.profile_icon_title),
                value = currentIcon.label,
                chevron = true,
                enabled = true, // cosmetic — allowed even during Strict
                onClick = onOpenIconPicker,
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.Wallpaper,
                tint = Tile.orange,
                title = stringResource(R.string.profile_blockscreen_title),
                subtitle = stringResource(
                    R.string.profile_blockscreen_subtitle,
                    currentBlockLayout.label, currentBlockTheme.label,
                ),
                chevron = true,
                // No longer purely cosmetic: hiding the pieces that make the screen
                // persuasive belongs with everything else Strict Mode freezes.
                enabled = !locked,
                onClick = onOpenBlockThemePicker,
            )
        }

        // Help & guides (invariant 122): out of About, where they sat between the version and the
        // privacy policy. The Guides shortcut at the top scrolls here.
        Box(Modifier.onGloballyPositioned { guidesY = it.positionInParent().y.toInt() }) {
            SectionTitle(stringResource(R.string.profile_section_guides))
        }
        SettingCard {
            ProfileRow(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                tint = Tile.blue,
                title = stringResource(R.string.profile_instructions_title),
                subtitle = stringResource(R.string.profile_instructions_subtitle),
                chevron = true,
                enabled = true,
                onClick = onOpenInstructions,
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.Bolt,
                tint = Tile.orange,
                title = stringResource(R.string.profile_scenarios_title),
                subtitle = stringResource(R.string.profile_scenarios_subtitle),
                chevron = true,
                enabled = true,
                onClick = onOpenScenarios,
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.Visibility,
                tint = Tile.green,
                title = stringResource(R.string.profile_diagnostics_title),
                subtitle = stringResource(R.string.profile_diagnostics_subtitle),
                chevron = true,
                enabled = true,
                onClick = onOpenDiagnostics,
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.BugReport,
                tint = Tile.red,
                title = stringResource(R.string.profile_report_title),
                subtitle = stringResource(R.string.profile_report_disabled).takeUnless { BugReportSender.enabled() },
                chevron = true,
                // Deliberately allowed during Strict: reporting a bug changes no protection, and
                // Strict Mode is exactly when a bug is most worth hearing about.
                enabled = BugReportSender.enabled(),
                onClick = { showReport = true },
            )
            // The answer to the first-open question, changeable here (ReportConsent). Allowed
            // during Strict for the same reason as the row above: it changes no protection.
            if (BugReportSender.enabled()) {
                Divider()
                ProfileRow(
                    icon = Icons.AutoMirrored.Filled.Send,
                    tint = Tile.slate,
                    title = stringResource(R.string.profile_autoreport_title),
                    subtitle = stringResource(
                        if (autoReports) R.string.profile_autoreport_on else R.string.profile_autoreport_off,
                    ),
                    badge = autoReports,
                    enabled = true,
                    onClick = {
                        autoReports = !autoReports
                        ReportConsent.answer(context, yes = autoReports)
                        if (autoReports) {
                            BugReportSender.reportDeviceProfile(context.applicationContext)
                            BugReportSender.flush(context.applicationContext)
                        }
                    },
                )
            }
        }

        SectionTitle(stringResource(R.string.profile_section_about))
        SettingCard {
            val sub = when {
                !Dist.SELF_UPDATE -> stringResource(R.string.profile_update_play)
                else -> when (val s = updateState) {
                    is UpdateState.Checking -> stringResource(R.string.profile_update_checking)
                    is UpdateState.UpToDate -> stringResource(R.string.profile_update_current)
                    is UpdateState.Available ->
                        stringResource(R.string.profile_update_available, s.release.version)
                    is UpdateState.Downloading ->
                        stringResource(R.string.profile_update_downloading, s.percent.toString())
                    is UpdateState.Stopped ->
                        stringResource(R.string.profile_update_retry, stringResource(s.why.message))
                    is UpdateState.Error ->
                        stringResource(R.string.profile_update_retry, stringResource(s.message))
                    else -> stringResource(R.string.profile_update_check)
                }
            }
            ProfileRow(
                icon = Icons.Filled.Info,
                tint = Tile.blue,
                title = stringResource(R.string.profile_version_title, appVersion(context)),
                subtitle = sub,
                enabled = Dist.SELF_UPDATE && updateState !is UpdateState.Downloading,
                onClick = {
                    when (val s = updateState) {
                        is UpdateState.Available -> updateVm.downloadAndInstall(s.release)
                        is UpdateState.Stopped -> updateVm.downloadAndInstall(s.release)
                        else -> updateVm.check()
                    }
                },
            )
            if (Dist.SELF_UPDATE) {
                Divider()
                ProfileRow(
                    icon = Icons.Filled.SystemUpdate,
                    tint = Tile.green,
                    title = stringResource(R.string.profile_autoupdate_title),
                    subtitle = stringResource(
                        if (autoUpdate) R.string.profile_autoupdate_on
                        else R.string.profile_autoupdate_off,
                    ),
                    badge = autoUpdate,
                    // Not locked during Strict: this only decides how a NEW version arrives, and
                    // every version enforces Strict identically. Locking it would be theatre.
                    enabled = true,
                    onClick = {
                        autoUpdate = !autoUpdate
                        SettingsStore.setAutoUpdate(context, autoUpdate)
                    },
                )
            }
            Divider()
            // Play expects the policy reachable from inside the app, not only from a store
            // listing — and it is the document that backs up what the accessibility disclosure
            // promises, so it belongs somewhere a suspicious person can find it.
            ProfileRow(
                icon = Icons.Filled.PrivacyTip,
                tint = Tile.slate,
                title = stringResource(R.string.profile_privacy_title),
                subtitle = stringResource(R.string.profile_privacy_subtitle),
                chevron = true,
                enabled = true,
                onClick = { openUrl(context, PRIVACY_POLICY_URL) },
            )
            Divider()
            ProfileRow(
                icon = Icons.Filled.Share,
                tint = Tile.sky,
                title = stringResource(R.string.profile_share_title),
                subtitle = stringResource(R.string.profile_share_subtitle),
                chevron = true,
                enabled = true,
                onClick = { shareApp(context) },
            )
            // **The only place in the app that ever asks for money, and it stays that way.**
            //
            // Last row of the last section, no badge, no accent, nothing that pulls the eye —
            // deliberately the quietest thing on the screen. The obvious "improvement" here is to
            // surface it: a dialog after N days, a banner on the home tab, a line on the block
            // screen. **Don't.** This app is opened by people mid-compulsion, sometimes at their
            // worst, and a payment prompt aimed at that moment would be the app trading on it.
            // The subtitle says everything works the same either way because that has to be true
            // and has to be visible; a donate row that hints at a paywall is a different product.
            //
            // Sideloaded builds only — see Dist.DONATIONS in the play flavour for why.
            if (Dist.DONATIONS) {
                Divider()
                ProfileRow(
                    icon = Icons.Filled.Favorite,
                    tint = Tile.slate,
                    title = stringResource(R.string.profile_sponsor_title),
                    subtitle = stringResource(R.string.profile_sponsor_subtitle),
                    chevron = true,
                    enabled = true,
                    onClick = { openUrl(context, SPONSOR_URL) },
                )
            }
        }

        Spacer(Modifier.height(20.dp))
    }
    }

    if (showCoachSwitch) {
        // The chat page's own state: it keeps the conversation in memory and would write it back.
        val chat: CoachChatViewModel = viewModel()
        CoachSwitchDialog(
            on = coachOn,
            onSwitch = { forget ->
                SettingsStore.setCoachOn(context, !coachOn)
                if (coachOn && forget) chat.forgetEverything()
                if (!coachOn) InstalledAppsRepository.coachAllowed(context)
                showCoachSwitch = false
            },
            onDismiss = { showCoachSwitch = false },
        )
    }
    if (showReport) {
        ReportProblemSheet(
            onDismiss = { showReport = false },
            onSend = { note, kind ->
                BugReportSender.reportNote(context, note, kind)
                showReport = false
                Toast.makeText(
                    context, R.string.profile_report_thanks, Toast.LENGTH_SHORT,
                ).show()
            },
        )
    }
    if (showLanguage) {
        LanguageDialog(
            current = languageTag,
            onSelect = { tag ->
                AppLocale.set(context, tag)
                showLanguage = false
                // The whole window has to be laid out again: every string on screen was resolved
                // at composition, and on an Arabic phone the layout direction flips too.
                (context as? Activity)?.recreate()
            },
            onDismiss = { showLanguage = false },
        )
    }
    if (showTheme) {
        ThemeDialog(
            current = themeController.mode,
            onSelect = { mode -> themeController.onChange(mode); showTheme = false },
            onDismiss = { showTheme = false },
        )
    }
}

/** The resource, not the text: the caller is composable and resolves it in the app's language. */
private fun themeModeLabel(mode: String): Int = when (mode) {
    "light" -> R.string.theme_light
    "dark" -> R.string.theme_dark
    else -> R.string.theme_system
}

/**
 * The language picker.
 *
 * **Each language names itself.** "Arabic" written in English is no help to the person most likely
 * to be looking for this row — they are looking for it precisely because they cannot read the
 * screen it is on. Only the "follow your phone" row is translated, because it is the only one whose
 * meaning is about the phone rather than about a language.
 */
@Composable
private fun LanguageDialog(current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
        title = { Text(stringResource(R.string.language)) },
        text = {
            Column {
                AppLocale.CHOICES.forEach { tag ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(tag) }
                            .padding(vertical = 14.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (tag.isEmpty()) stringResource(R.string.language_system)
                            else AppLocale.label(tag),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (tag == current) {
                            Icon(
                                Icons.Filled.Check, contentDescription = stringResource(R.string.profile_selected),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
    )
}

/** Three-way theme picker: follow the phone, or force Light / Dark. */
@Composable
private fun ThemeDialog(current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
        title = { Text(stringResource(R.string.profile_appearance_title)) },
        text = {
            Column {
                listOf(
                    "system" to R.string.theme_system,
                    "light" to R.string.theme_light,
                    "dark" to R.string.theme_dark,
                ).forEach { (mode, labelRes) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(mode) }.padding(vertical = 14.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(labelRes), Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (mode == current) {
                            Icon(
                                Icons.Filled.Check, contentDescription = stringResource(R.string.profile_selected),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
    )
}

/** The top of the page: whose app this is, and whether blocking is working right now.
 *  [name] is the raw stored name and may be empty — [DisplayName] decides what that looks like. */
@Composable
private fun ProfileHeader(
    name: String,
    protectionOk: Boolean,
    statusText: String,
    fixable: Boolean,
    onEditName: () -> Unit,
    onFix: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.hero)).background(AppGradients.counter)
            .clickable(onClick = onEditName)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            // The still rings of the update popup and the block screen, reaching out over the card.
            Canvas(Modifier.matchParentSize()) {
                for (radius in listOf(52, 80, 112)) {
                    drawCircle(Color.White.copy(alpha = 0.05f), radius.dp.toPx())
                }
            }
            Box(
                Modifier.matchParentSize().clip(CircleShape).background(Color.Black.copy(alpha = 0.22f))
                    .border(3.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (DisplayName.isSet(name)) {
                    Text(DisplayName.initials(name), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = Color.White)
                } else {
                    Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (DisplayName.isSet(name)) DisplayName.display(name)
                else stringResource(R.string.profile_tap_add_name),
                // Beside the circle and the pencil a narrow phone with large letters would break the name up.
                style = if (LocalDensity.current.fontScale > 1.3f) MaterialTheme.typography.titleMedium
                else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clip(AppShapes.medium)
                    .background(Color.Black.copy(alpha = 0.24f))
                    .then(if (fixable) Modifier.clickable(onClick = onFix) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape)
                    .background(if (protectionOk) Color(0xFF4ADE80) else Color(0xFFFFB020)))
                Spacer(Modifier.width(8.dp))
                Text(statusText, style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Filled.Edit,
            contentDescription = stringResource(R.string.profile_your_profile),
            tint = Color.White, modifier = Modifier.size(22.dp),
        )
    }
}

/** What the hero's status pill should say, and whether tapping it can help. */
private data class ProtectionStatus(
    val ok: Boolean,
    val text: String,
    val fixable: Boolean,
    /** Send the tap to the repair screen instead of the permissions list. True only for a
     *  watcher that is switched on and not running: every permission it needs is already
     *  granted, so the permissions screen would show nothing wrong and read as "it's fine". */
    val repair: Boolean = false,
)

/**
 * Whether blocking is genuinely working: the core permissions (accessibility + overlay) are
 * granted, the watcher is still alive, AND blocking isn't paused. A service the phone killed hours
 * ago still reports as "enabled", so the health check is what makes this row honest — see
 * ProtectionWatchdog.state.
 *
 * The pause after an update mattered most and was missing: blocking was entirely off, and this row
 * said "Protection active" until the user happened to open the Blocking tab.
 */
private fun protectionStatus(context: Context): ProtectionStatus {
    if (!AccessibilityUtil.isEnabled(context) || !Settings.canDrawOverlays(context)) {
        return ProtectionStatus(
            false, context.getString(R.string.status_action_needed), fixable = true,
        )
    }
    return when (ProtectionWatchdog.state(context)) {
        ProtectionState.OK ->
            ProtectionStatus(true, context.getString(R.string.status_active), fixable = false)
        ProtectionState.OFF ->
            ProtectionStatus(
                false, context.getString(R.string.status_action_needed), fixable = true,
            )
        ProtectionState.STALLED ->
            ProtectionStatus(
                false, context.getString(R.string.status_stopped),
                fixable = true, repair = true,
            )
        // Reactivating lives on the Blocking tab, which this screen can't navigate to, so the
        // text carries the instruction instead of pretending a tap here would help.
        ProtectionState.PAUSED ->
            ProtectionStatus(
                false, context.getString(R.string.status_paused), fixable = false,
            )
    }
}

/** Opens [url] in a browser. Silent if the phone has none — this is never the only way to a fact. */
private fun openUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun shareApp(context: Context) {
    val text = context.getString(
        R.string.profile_share_text,
        "https://github.com/boudiahdab2003-art/AppBlocker/releases/latest",
    )
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "AppBlocker")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(
            Intent.createChooser(send, context.getString(R.string.profile_share_title))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun appVersion(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
}.getOrDefault("1.0")

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 10.dp),
    )
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    // The shared card (theme/Dimens.kt) IS this card language — soft glow, faint outline, 20dp.
    // Six screens had grown their own copy of it, which is how their corner radii drifted apart.
    // No padding: these cards hold full-bleed rows that draw their own.
    AppCard(elevation = 4.dp, contentPadding = PaddingValues(0.dp)) { content() }
}

/** The colours of the rows' icons, so that a row is found by its colour before it is read. White
 *  has to stay clear on every one of them, in the light theme as well. */
internal object Tile {
    val blue = Color(0xFF2563EB)
    val violet = Color(0xFF7C3AED)
    val green = Color(0xFF12904A)
    val pink = Color(0xFFDB2777)
    val slate = Color(0xFF5B6B82)
    val sky = Color(0xFF0284C7)
    val indigo = Color(0xFF4F46E5)
    val amber = Color(0xFFC77700)
    val orange = Color(0xFFE2560B)
    val red = Color(0xFFE11D48)
}

/** An icon in white on its own colour, lit a little from above. */
@Composable
internal fun IconTile(icon: ImageVector, tint: Color, size: Dp = 38.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f))
            .background(Brush.verticalGradient(listOf(lerp(tint, Color.White, 0.14f), tint))),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.56f)) }
}

/**
 * One line of settings: what it is, what it is set to, and at the end a switch or an arrow.
 *
 * Short on purpose. The state is the switch or [value], so [subtitle] never repeats it, and what a
 * setting does in detail stands on its own page or in the Instructions.
 */
@Composable
private fun ProfileRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
    /** What it is set to, in a word or two. */
    value: String? = null,
    badge: Boolean? = null,
    chevron: Boolean = false,
    destructive: Boolean = false,
    /** The subtitle says that something is open which should not be. */
    warn: Boolean = false,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Beside a title in large letters there is no room for a value: it goes under it.
    val valueBelow = LocalDensity.current.fontScale > 1.2f
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = if (warn) appStatusColors().warm else muted,
                    modifier = Modifier.padding(top = 2.dp))
            }
            if (value != null && valueBelow) {
                Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (value != null && !valueBelow) {
            Spacer(Modifier.width(10.dp))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
        }
        if (badge != null) {
            Spacer(Modifier.width(12.dp))
            SwitchLook(badge)
        }
        if (chevron) {
            Spacer(Modifier.width(4.dp))
            // A row that Strict Mode or this build refuses shows a lock where its arrow was.
            Icon(if (enabled) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Filled.Lock, null,
                tint = muted, modifier = Modifier.size(if (enabled) 22.dp else 18.dp))
        }
    }
}

/**
 * The On/Off state drawn as a switch (invariant 122). Only the drawing changed: a tap still goes to
 * the row's own handler — which, for Prevent uninstall and the guard, still means the typed gate
 * and the wait before anything is lowered.
 */
@Composable
internal fun SwitchLook(on: Boolean) {
    val label = stringResource(if (on) R.string.profile_status_on else R.string.profile_status_off)
    Box(
        Modifier.size(width = 46.dp, height = 28.dp).clip(RoundedCornerShape(50))
            .background(
                // Off has to be seen as a switch too, on white as on black.
                if (on) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            )
            .semantics { stateDescription = label }
            .padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        modifier = Modifier.padding(start = 68.dp),
    )
}

/**
 * "Report a problem": a box to describe what went wrong, sent with the app version, Android
 * version and device model attached.
 *
 * The promise under the field is load-bearing and literally true — see [com.appblocker.data.BugReport],
 * which builds every report from a named allow-list and never reads an exception's message,
 * because that is where a blocked word would be quoted back. Saying so here is what makes the
 * feature usable by someone whose blocked list is the most private thing on his phone.
 *
 * A full screen rather than a Dialog, like [FrictionGate] and for the same device reason: dialog
 * windows report zero insets on the owner's phone, so the keyboard would sit on top of the field.
 */
/**
 * The three shapes a report from the owner actually takes, offered as one optional tap.
 *
 * Not a required field and never a dropdown of twelve. The value is narrowing: "it did NOT block"
 * points at the block log's *absence* of an entry, "it blocked wrongly" points at the newest entry
 * in it, and "it stopped working" points at the outage log — three different first places to look,
 * which `CLAUDE.md` currently says to work out by reading the log backwards and guessing which
 * cover he means.
 *
 * [tag] is what travels in the report. Our own literal, never anything he typed.
 */
private enum class ReportKind(val tag: String, val label: Int) {
    BLOCKED_WRONGLY("blocked-wrongly", R.string.profile_report_kind_wrong),
    DID_NOT_BLOCK("did-not-block", R.string.profile_report_kind_missed),
    STOPPED("stopped-working", R.string.profile_report_kind_stopped),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportProblemSheet(onDismiss: () -> Unit, onSend: (String, String?) -> Unit) {
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<ReportKind?>(null) }
    BackHandler { onDismiss() }
    Column(
        Modifier.fillMaxSize().background(com.appblocker.ui.theme.appBackground())
            .safeDrawingPadding(),
    ) {
        EditorTopBar(stringResource(R.string.profile_report_title), onBack = onDismiss)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        ) {
            Text(
                stringResource(R.string.profile_report_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            // Optional, and they must stay optional. One tap tells the report which of sixty
            // logged blocks to look at, which is the thing that used to be guessed by reading the
            // log backwards. Tapping a selected chip again clears it — a wrong answer left behind
            // is worse than none, because it aims the reading at the wrong entry.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportKind.entries.forEach { option ->
                    FilterChip(
                        selected = kind == option,
                        onClick = { kind = if (kind == option) null else option },
                        label = { Text(stringResource(option.label)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.profile_report_placeholder)) },
                singleLine = false,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.profile_report_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        GradientButton(
            text = stringResource(R.string.profile_report_send),
            // **Never disabled.** The report is built to stand on its own — it carries the
            // blocker's own verdict on itself, the stoppage history and the block log — so
            // requiring him to write a sentence first asked him to supply what the app already
            // knows, at the moment he is annoyed enough to be reporting something.
            onClick = { onSend(text, kind?.tag) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .padding(top = 4.dp, bottom = 12.dp),
        ) { Text("Cancel") }
    }
}
