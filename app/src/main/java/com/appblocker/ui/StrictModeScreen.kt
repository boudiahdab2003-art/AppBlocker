package com.appblocker.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.R
import com.appblocker.data.SettingsStore
import com.appblocker.ui.theme.AppCard
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.Radius
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.animationsEnabled
import com.appblocker.ui.theme.appStatusColors
import com.appblocker.ui.theme.pageWidth
import com.appblocker.ui.theme.softGlow

/** Test tags for the rendering tests — hero, setup controls, quick-add row, and relapse card. */
const val STRICT_HERO_TAG = "strict_hero"
const val STRICT_ACTIVATE_TAG = "strict_activate"
const val STRICT_RELAPSE_TAG = "strict_relapse"
const val STRICT_PRESET_TAG = "strict_preset"
const val ADD_TIME_CHIP_TAG = "add_time_chip"
const val ADD_TIME_CHOOSE_TAG = "add_time_choose"

private const val TRANSITION_MS = 220

@Composable
fun StrictModeScreen(
    vm: FocusViewModel = viewModel(),
    homeVm: HomeViewModel = viewModel(),
    scheduleVm: ScheduleViewModel = viewModel(),
) {
    val active by vm.isActive.collectAsState()
    val remaining by vm.remainingMillis.collectAsState()
    val progress by vm.sessionProgress.collectAsState()
    val context = LocalContext.current

    // What Strict Mode would lock — used to stop a pointless no-op activation.
    val appsBlocked by homeVm.appsBlocked.collectAsState()
    val keywords by homeVm.keywordCount.collectAsState()
    val schedules by scheduleVm.schedules.collectAsState()
    val enabledSchedules = schedules.count { it.enabled }
    val adultOn = SettingsStore.blockAdult(context)
    val hasSomethingToLock = appsBlocked > 0 || keywords > 0 || adultOn || enabledSchedules > 0

    StrictModeContent(
        active = active,
        remaining = remaining,
        progress = progress,
        canActivate = hasSomethingToLock,
        summary = lockSummary(appsBlocked, enabledSchedules, keywords, adultOn),
        onActivate = { minutes ->
            ensureDeviceAdmin(context)
            vm.start(minutes)
        },
        onExtend = { minutes -> vm.extend(minutes) },
        onRelapse = {
            // Only a fresh session needs the uninstall guard asked for; a running one already did.
            if (!active) ensureDeviceAdmin(context)
            vm.relapse()
        },
    )
}

/**
 * Pure, stateless Strict Mode screen ("Calm Shield Card" — Direction A).
 *
 * Split from [StrictModeScreen] so rendering tests can measure both Locked and Ready states across
 * light/dark, large system fonts, and tablet widths without standing up Room or ViewModels.
 */
@Composable
internal fun StrictModeContent(
    active: Boolean,
    remaining: Long,
    progress: Float?,
    canActivate: Boolean,
    summary: String,
    onActivate: (Int) -> Unit,
    onExtend: (Int) -> Unit,
    onRelapse: () -> Unit,
) {
    val animate = animationsEnabled()
    Column(
        // pageWidth, not fillMaxWidth: caps and centres the page at 640dp on tablets.
        Modifier
            .fillMaxHeight()
            .pageWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.xl, vertical = Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Text(
            stringResource(R.string.strict_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = Space.xs),
        )

        AnimatedContent(
            targetState = active,
            transitionSpec = {
                if (animate) {
                    fadeIn(tween(TRANSITION_MS)) togetherWith fadeOut(tween(TRANSITION_MS))
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
            },
            label = "strict_state",
        ) { isLocked ->
            Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                if (isLocked) {
                    LockedHeroCard(
                        remaining = remaining,
                        progress = progress,
                        animate = animate,
                    )
                    AppCard(contentPadding = PaddingValues(Space.lg)) {
                        AddTimeRow(remaining = remaining, onAdd = onExtend)
                    }
                    ProtectionsCard(locked = true)
                } else {
                    ReadyHeroCard(
                        canActivate = canActivate,
                        summary = summary,
                    )
                    DurationSetupCard(
                        canActivate = canActivate,
                        onActivate = onActivate,
                    )
                    ProtectionsCard(locked = false)
                }
            }
        }

        RelapseSupportCard(onConfirm = onRelapse)
        Spacer(Modifier.height(Space.sm))
    }
}

/** Deep indigo-violet shield card shown while Strict Mode is actively running. */
@Composable
private fun LockedHeroCard(
    remaining: Long,
    progress: Float?,
    animate: Boolean,
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(Radius.hero)
    val deadline = System.currentTimeMillis() + remaining
    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0.04f, 1f),
        animationSpec = if (animate) tween(TRANSITION_MS) else snap(),
        label = "strict_progress",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .testTag(STRICT_HERO_TAG)
            .softGlow(shape, glow = AppGradients.StrictEnd, elevation = 14.dp)
            .clip(shape)
            .background(AppGradients.strict),
    ) {
        // Soft light disc in the top-end corner so the shield reads as lit rather than flat.
        Box(
            Modifier
                .size(176.dp)
                .align(Alignment.TopEnd)
                .offset(x = 56.dp, y = (-56).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
        )
        Column(Modifier.padding(Space.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.strict_hero_protected),
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.strict_hero_ends, endsAt(context, 0, deadline)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.90f),
                    )
                }
            }

            Spacer(Modifier.height(Space.lg))
            Text(
                fmtCountdown(remaining, padMinutes = true),
                fontSize = 44.sp,
                lineHeight = 48.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
            )

            if (progress != null) {
                Spacer(Modifier.height(Space.md))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.22f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(animatedProgress)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(listOf(Color(0xFF93C5FD), Color.White)),
                            ),
                    )
                }
            }

            Spacer(Modifier.height(Space.md))
            Text(
                stringResource(R.string.strict_hero_no_stopping),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
            )
        }
    }
}

/** Calm blue-violet hero card shown before starting a Strict Mode session. */
@Composable
private fun ReadyHeroCard(
    canActivate: Boolean,
    summary: String,
) {
    val shape = RoundedCornerShape(Radius.hero)
    Box(
        Modifier
            .fillMaxWidth()
            .testTag(STRICT_HERO_TAG)
            .softGlow(shape, glow = AppGradients.AccentStart, elevation = 14.dp)
            .clip(shape)
            .background(AppGradients.accent),
    ) {
        Box(
            Modifier
                .size(176.dp)
                .align(Alignment.TopEnd)
                .offset(x = 56.dp, y = (-56).dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
        )
        Column(Modifier.padding(Space.xl)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.strict_hero_ready),
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.strict_hero_ready_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.90f),
                    )
                }
            }
            Spacer(Modifier.height(Space.lg))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.medium))
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(horizontal = Space.md, vertical = 12.dp),
            ) {
                Text(
                    if (canActivate) summary else stringResource(R.string.strict_nothing_to_lock),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}

/** Duration picker card: 3 one-tap presets, a custom wheel row, and the Activate button. */
@Composable
private fun DurationSetupCard(
    canActivate: Boolean,
    onActivate: (Int) -> Unit,
) {
    val context = LocalContext.current
    var minutes by rememberSaveable { mutableIntStateOf(60) }
    var showPicker by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    AppCard(contentPadding = PaddingValues(Space.lg)) {
        Text(
            stringResource(R.string.strict_how_long),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Space.md))

        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            PresetChip(
                label = stringResource(R.string.strict_preset_30m),
                selected = minutes == 30,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = { minutes = 30 },
            )
            PresetChip(
                label = stringResource(R.string.strict_preset_1h),
                selected = minutes == 60,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = { minutes = 60 },
            )
            PresetChip(
                label = stringResource(R.string.strict_preset_2h),
                selected = minutes == 120,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = { minutes = 120 },
            )
        }

        Spacer(Modifier.height(Space.md))

        // Tapping opens the full "Set the timer" wheel (up to 30 days).
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(Radius.medium))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { showPicker = true }
                .padding(horizontal = Space.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(Space.sm))
            Text(
                stringResource(R.string.strict_custom_timer),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Space.sm))
            Text(
                humanDuration(minutes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(Space.lg))
        GradientButton(
            text = stringResource(R.string.strict_activate),
            enabled = canActivate,
            onClick = { confirm = true },
            modifier = Modifier.testTag(STRICT_ACTIVATE_TAG),
        )
    }

    if (showPicker) {
        DurationPickerDialog(
            title = stringResource(R.string.strict_set_timer),
            initialMinutes = minutes,
            onSave = { minutes = it },
            onDismiss = { showPicker = false },
        )
    }

    if (confirm) {
        val durationText = humanDuration(minutes)
        val endText = endsAt(context, minutes)
        AlertDialog(
            onDismissRequest = { confirm = false },
            confirmButton = {
                TextButton(onClick = { confirm = false; onActivate(minutes) }) {
                    Text(stringResource(R.string.strict_start_lock))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            title = { Text(stringResource(R.string.strict_confirm_title)) },
            text = {
                Text(
                    stringResource(R.string.strict_confirm_body, durationText, endText),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(Radius.medium)
    val bg = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    else MaterialTheme.colorScheme.surfaceVariant
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface

    Box(
        modifier
            .testTag(STRICT_PRESET_TAG)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(bg)
            .border(1.5.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.sm, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The three promises Strict Mode keeps — framed as protections backing you up. */
@Composable
private fun ProtectionsCard(locked: Boolean) {
    val status = appStatusColors()
    val icon: ImageVector = if (locked) Icons.Filled.Check else Icons.Filled.Shield
    val badgeBg = if (locked) status.positiveContainer
    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    val badgeTint = if (locked) status.positive else MaterialTheme.colorScheme.primary

    AppCard(contentPadding = PaddingValues(Space.lg)) {
        Text(
            stringResource(
                if (locked) R.string.strict_holding_strong else R.string.strict_what_stays_locked,
            ),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Space.md))
        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            ProtectionRow(stringResource(R.string.strict_guard_blocks), icon, badgeBg, badgeTint)
            ProtectionRow(stringResource(R.string.strict_guard_service), icon, badgeBg, badgeTint)
            ProtectionRow(stringResource(R.string.strict_guard_uninstall), icon, badgeBg, badgeTint)
        }
    }
}

@Composable
private fun ProtectionRow(
    text: String,
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(Radius.small))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(Space.md))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * **"I relapsed"** — one tap, one more day of Strict Mode (on top of a running session, or a new
 * one). Styled calmly in warm amber rather than harsh error red: no shame, just one more day.
 * Behind a confirm because, like every Strict extension, it cannot be undone.
 */
@Composable
private fun RelapseSupportCard(onConfirm: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    val status = appStatusColors()
    val shape = RoundedCornerShape(Radius.card)

    Row(
        Modifier
            .fillMaxWidth()
            .testTag(STRICT_RELAPSE_TAG)
            .clip(shape)
            .background(status.warmContainer)
            .border(1.dp, status.warmBorder, shape)
            .clickable { confirm = true }
            .padding(Space.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(Radius.small))
                .background(status.warm.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.WbTwilight,
                contentDescription = null,
                tint = status.warm,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.strict_relapse_card_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = status.warm,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.strict_relapse_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            confirmButton = {
                TextButton(onClick = { confirm = false; onConfirm() }) {
                    Text(stringResource(R.string.strict_relapse_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            title = { Text(stringResource(R.string.strict_relapse_title)) },
            text = {
                Text(
                    stringResource(R.string.strict_relapse_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }
}

/**
 * "Add more time" — the only control a running Strict session offers, and the only change it
 * accepts.
 *
 * Extending is the safe direction, so quick chips act immediately without a friction gate, while
 * the custom wheel (up to 30 days) confirms before applying.
 *
 * Kept stateless and compact so `AddTimeRowTest` can measure it standalone inside a 200dp viewport
 * and at 1.5× system font scale.
 */
@Composable
internal fun AddTimeRow(remaining: Long, onAdd: (Int) -> Unit) {
    val context = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    var pendingMinutes by remember { mutableIntStateOf(0) }
    // The session's current deadline — what an extension is measured from, not "now".
    val deadline = System.currentTimeMillis() + remaining

    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.strict_add_more_time),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            stringResource(R.string.strict_add_time_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Space.md))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            AddChip(stringResource(R.string.strict_add_15m), Modifier.weight(1f)) { onAdd(15) }
            AddChip(stringResource(R.string.strict_add_30m), Modifier.weight(1f)) { onAdd(30) }
            AddChip(stringResource(R.string.strict_add_1h), Modifier.weight(1f)) { onAdd(60) }
        }
        // "Choose another amount" gets its own full-width row so it never clips at large font size.
        Spacer(Modifier.height(Space.sm))
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .testTag(ADD_TIME_CHOOSE_TAG)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    RoundedCornerShape(14.dp),
                )
                .clickable { showPicker = true }
                .padding(horizontal = Space.md, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.strict_choose_another),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(Space.sm))
        Text(
            stringResource(R.string.strict_ends_at, endsAt(context, 0, deadline)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showPicker) {
        DurationPickerDialog(
            title = stringResource(R.string.strict_add_more_time),
            initialMinutes = 30,
            // Measured from the session's deadline so the live preview tells the truth about an extension.
            baseMillis = deadline,
            onSave = { pendingMinutes = it },
            onDismiss = { showPicker = false },
        )
    }
    if (pendingMinutes > 0) {
        val addedText = humanDuration(pendingMinutes)
        val newEnd = endsAt(context, pendingMinutes, deadline)
        AlertDialog(
            onDismissRequest = { pendingMinutes = 0 },
            confirmButton = {
                TextButton(onClick = { val m = pendingMinutes; pendingMinutes = 0; onAdd(m) }) {
                    Text(stringResource(R.string.strict_add_the_time))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMinutes = 0 }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
            title = {
                Text(stringResource(R.string.strict_add_confirm_title, addedText))
            },
            text = {
                Text(
                    stringResource(R.string.strict_add_confirm_body, newEnd) +
                        "\n\n" + stringResource(R.string.strict_add_confirm_note),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
        )
    }
}

@Composable
private fun AddChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .testTag(ADD_TIME_CHIP_TAG)
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.xs, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

/** Localized human duration using the app's plural tables (handles English & all 6 Arabic forms). */
@Composable
private fun humanDuration(minutes: Int): String {
    val d = minutes / 1440
    val h = (minutes % 1440) / 60
    val m = minutes % 60
    val parts = buildList {
        if (d > 0) add(pluralStringResource(R.plurals.length_days, d, d.toString()))
        if (h > 0) add(pluralStringResource(R.plurals.length_hours, h, h.toString()))
        if (m > 0 || isEmpty()) add(pluralStringResource(R.plurals.length_minutes, m, m.toString()))
    }
    return parts.joinToString(" ")
}

/**
 * When a lock of [minutes] measured from [baseMillis] would end, formatted in the phone's own
 * locale and 12h/24h setting (no hardcoded English "at").
 */
private fun endsAt(
    context: Context,
    minutes: Int,
    baseMillis: Long = System.currentTimeMillis(),
): String {
    val target = baseMillis + minutes * 60_000L
    return DateUtils.formatDateTime(
        context,
        target,
        DateUtils.FORMAT_SHOW_DATE or
            DateUtils.FORMAT_ABBREV_MONTH or
            DateUtils.FORMAT_SHOW_WEEKDAY or
            DateUtils.FORMAT_ABBREV_WEEKDAY or
            DateUtils.FORMAT_SHOW_TIME,
    )
}

/** Localized one-line summary of what Strict Mode will lock. */
@Composable
private fun lockSummary(apps: Int, schedules: Int, keywords: Int, adultOn: Boolean): String {
    val parts = buildList {
        if (apps > 0) add(pluralStringResource(R.plurals.hero_apps, apps, apps))
        if (schedules > 0) add(pluralStringResource(R.plurals.strict_schedules, schedules, schedules))
        if (keywords > 0) add(pluralStringResource(R.plurals.hero_words, keywords, keywords))
        if (adultOn) add(stringResource(R.string.strict_adult_filter))
    }
    return if (parts.isEmpty()) "" else stringResource(R.string.strict_locks_summary, parts.joinToString(" · "))
}

/**
 * Delegates rather than building the intent itself — tells [com.appblocker.data.AdminPrompt] that
 * *we* opened the activation screen so the guard never bounces it.
 */
private fun ensureDeviceAdmin(context: Context) = enableDeviceAdmin(
    context,
    explanation = context.getString(R.string.strict_needs_admin),
)
