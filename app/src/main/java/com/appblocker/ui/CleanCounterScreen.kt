package com.appblocker.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.appblocker.R
import com.appblocker.data.CleanStreak
import com.appblocker.data.PhoneClock
import com.appblocker.data.Words
import com.appblocker.data.dayStampOf
import com.appblocker.data.todayStamp
import com.appblocker.ui.theme.AppCard
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.Radius
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.animationsEnabled
import com.appblocker.ui.theme.appStatusColors
import com.appblocker.ui.theme.pageWidth
import com.appblocker.ui.theme.softGlow
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Rendering-test handles. The hero and the reset control are the two things that must be
 *  reachable on a small screen at a large system font — see `CleanCounterTest`. */
const val COUNTER_HERO_TAG = "counter_hero"
const val COUNTER_RESET_TAG = "counter_reset"
const val COUNTER_UNDO_TAG = "counter_undo"
const val COUNTER_DIALOG_CONFIRM_TAG = "counter_dialog_confirm"

/**
 * Profile ▸ Your counter: how long it has been since the last relapse, ticking.
 *
 * **The number is the whole screen, and it is the only place it appears.** The owner chose that:
 * no chip in the Profile header, no card on the home tab. It is there for whoever goes and
 * looks; it does not come and find anybody on a bad day.
 *
 * **Seconds are deliberate.** A rounded "9 days" is the same string for twenty-four hours, which
 * makes it something you check once and stop checking. A second hand is proof the thing is
 * running right now, and at the start — hour one of a fresh count — it is the only unit that is
 * moving at all.
 *
 * **And at zero this screen must not be a scoreboard.** The day of a reset is exactly when
 * somebody opens it feeling worst, and "your longest run: 41 days" printed under a row of zeroes
 * is the app kicking them. Under a day, the record line is not drawn and the headline is a
 * sentence.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CleanCounterScreen(
    onBack: () -> Unit,
    /** Open the journal on a given day — the counter's "write about today". */
    onOpenJournal: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    // Bumped after every write so the reads below re-run; resumeTick covers changes made while
    // the screen sat in the background.
    var version by remember { mutableIntStateOf(0) }
    val resumeTick = resumeTick()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // One tick a second, and it stops the moment the screen leaves — the same shape as the
    // off-switch guard's countdown in ProfileScreen.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }

    val startedAt = remember(version, resumeTick) { CleanStreak.startedAt(context) }
    val best = remember(version, resumeTick) { CleanStreak.bestMs(context) }
    val undoAt = remember(version, resumeTick) { CleanStreak.undoAt(context) }
    val words = remember(context) { Words.of(context) }
    val running = startedAt > 0L
    val elapsed = CleanStreak.elapsed(startedAt, now)
    val undoable = CleanStreak.canUndo(undoAt, now)

    var confirmRelapse by remember { mutableStateOf(false) }
    /** Which moment the picker is currently choosing — null when it is closed. */
    var picking by remember { mutableStateOf<MomentPurpose?>(null) }

    CleanCounterContent(
        running = running,
        startedAt = startedAt,
        elapsed = elapsed,
        best = best,
        undoable = undoable,
        words = words,
        onBack = onBack,
        onStartNow = { CleanStreak.setStart(context, System.currentTimeMillis()); version++ },
        onPickStart = { picking = MomentPurpose.START },
        onWriteToday = { onOpenJournal(todayStamp()) },
        onUndo = { CleanStreak.undo(context); version++ },
        onRequestReset = { confirmRelapse = true },
    )

    if (confirmRelapse) {
        RelapseDialog(
            elapsed = elapsed,
            words = words,
            onNow = {
                CleanStreak.relapse(context, System.currentTimeMillis())
                version++
                confirmRelapse = false
            },
            onEarlier = {
                confirmRelapse = false
                picking = MomentPurpose.RELAPSE
            },
            onDismiss = { confirmRelapse = false },
        )
    }

    picking?.let { purpose ->
        MomentPicker(
            title = stringResource(
                if (purpose == MomentPurpose.START) R.string.counter_pick_start
                else R.string.counter_pick_relapse,
            ),
            initial = if (running) startedAt else System.currentTimeMillis(),
            onDismiss = { picking = null },
            onPicked = { chosen ->
                when (purpose) {
                    MomentPurpose.START -> CleanStreak.setStart(context, chosen)
                    MomentPurpose.RELAPSE -> CleanStreak.relapse(context, chosen)
                }
                version++
                picking = null
            },
        )
    }
}

@Composable
internal fun CleanCounterContent(
    running: Boolean,
    startedAt: Long,
    elapsed: Long,
    best: Long,
    undoable: Boolean,
    words: Words,
    onBack: () -> Unit,
    onStartNow: () -> Unit,
    onPickStart: () -> Unit,
    onWriteToday: () -> Unit,
    onUndo: () -> Unit,
    onRequestReset: () -> Unit,
) {
    val status = appStatusColors()
    Scaffold(
        containerColor = Color.Transparent,
        topBar = { EditorTopBar(stringResource(R.string.counter_title), onBack) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .pageWidth()
                .padding(horizontal = Space.lg),
        ) {
            if (running) {
                CounterHero(
                    elapsedMs = elapsed,
                    startedAt = startedAt,
                    bestMs = best,
                    words = words,
                )
            } else {
                NotStartedHero()
            }

            Spacer(Modifier.height(14.dp))

            if (!running) {
                CounterPrimaryButton(
                    text = stringResource(R.string.counter_start),
                    icon = Icons.Filled.Schedule,
                    onClick = onStartNow,
                )
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = onPickStart,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        stringResource(R.string.counter_started_earlier),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                CounterPrimaryButton(
                    text = stringResource(R.string.counter_write_today),
                    icon = Icons.Filled.Edit,
                    onClick = onWriteToday,
                )
            }

            if (undoable) {
                Spacer(Modifier.height(14.dp))
                UndoCard(onUndo = onUndo)
            }

            if (running) {
                Spacer(Modifier.height(14.dp))
                AppCard(elevation = 4.dp) {
                    ActionRow(
                        icon = Icons.Filled.EditCalendar,
                        badgeBg = MaterialTheme.colorScheme.primaryContainer,
                        badgeTint = MaterialTheme.colorScheme.primary,
                        title = stringResource(R.string.counter_change_start_title),
                        subtitle = stringResource(R.string.counter_change_start_body),
                        onClick = onPickStart,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    )
                    ActionRow(
                        icon = Icons.Filled.RestartAlt,
                        badgeBg = status.warmContainer,
                        badgeTint = status.warm,
                        badgeBorder = status.warmBorder,
                        title = stringResource(R.string.counter_relapse_title),
                        subtitle = stringResource(
                            R.string.counter_relapse_body, stringResource(R.string.undo_window),
                        ),
                        modifier = Modifier.testTag(COUNTER_RESET_TAG),
                        onClick = onRequestReset,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            PrivacyNote()
            Spacer(Modifier.height(28.dp))
        }
    }
}

private const val DAY_MS = 24 * 60 * 60_000L

/** What the date-and-time picker is currently being used for. */
private enum class MomentPurpose { START, RELAPSE }

/** Calm Horizon hero card: big days on top, 3 roomy clock pills below, and gentle metadata. */
@Composable
private fun CounterHero(
    elapsedMs: Long,
    startedAt: Long,
    bestMs: Long,
    words: Words,
) {
    val e = CleanStreak.breakdown(elapsedMs)
    val isFreshDay = elapsedMs < DAY_MS
    val animOn = animationsEnabled()
    val pulseAlpha by animateFloatAsState(
        targetValue = if (!animOn || e.seconds % 2L == 0L) 1f else 0.45f,
        animationSpec = tween(durationMillis = if (animOn) 350 else 0),
        label = "counter_sec_pulse",
    )

    val heroShape = RoundedCornerShape(Radius.hero)
    val gradient = if (isFreshDay) AppGradients.counterFresh else AppGradients.counter
    val glowColor = if (isFreshDay) AppGradients.CounterFreshMid else AppGradients.CounterMid

    Box(
        Modifier
            .fillMaxWidth()
            .testTag(COUNTER_HERO_TAG)
            .softGlow(heroShape, glow = glowColor, elevation = 12.dp)
            .clip(heroShape)
            .background(gradient),
    ) {
        // Subtle horizon highlight in the upper-right corner (zero layout height).
        Canvas(Modifier.matchParentSize()) {
            val radius = size.minDimension * 0.85f
            val center = Offset(size.width * 0.86f, size.height * 0.12f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x5293C5FD), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
        ) {
            Text(
                stringResource(
                    if (isFreshDay) R.string.counter_hero_fresh_lead else R.string.counter_hero_lead,
                ),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White.copy(alpha = 0.9f),
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    e.days.toString(),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 48.sp,
                        lineHeight = 52.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    pluralStringResource(R.plurals.counter_unit_days, e.days.toInt()),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 5.dp),
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ClockPill(
                    value = "%02d".format(Locale.ROOT, e.hours),
                    label = pluralStringResource(R.plurals.counter_unit_hours, e.hours.toInt()),
                    modifier = Modifier.weight(1f),
                )
                ClockPill(
                    value = "%02d".format(Locale.ROOT, e.minutes),
                    label = pluralStringResource(R.plurals.counter_unit_minutes, e.minutes.toInt()),
                    modifier = Modifier.weight(1f),
                )
                ClockPill(
                    value = "%02d".format(Locale.ROOT, e.seconds),
                    label = pluralStringResource(R.plurals.counter_unit_seconds, e.seconds.toInt()),
                    liveDotAlpha = pulseAlpha,
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = Color.White.copy(alpha = 0.2f),
            )

            // Always show when the run started (including Day 0 so back-dated resets can be verified).
            Text(
                stringResource(R.string.counter_since, fullMoment(rememberPhoneClock(), startedAt)),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
            )
            if (isFreshDay) {
                // Under a day, the record stays off the screen entirely. See the class note.
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.counter_fresh),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                )
            } else {
                if (bestMs > elapsedMs) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF0A122D).copy(alpha = 0.28f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            stringResource(R.string.counter_record, plainLength(bestMs, words)),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                } else if (bestMs in 1 until elapsedMs) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            stringResource(R.string.counter_record_beaten),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

/** One frosted time-unit pill inside the Horizon card (hours / min / sec). */
@Composable
private fun ClockPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    liveDotAlpha: Float? = null,
) {
    val shape = RoundedCornerShape(Radius.medium)
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum",
            ),
            color = Color.White,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (liveDotAlpha != null) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(AppGradients.CounterPulse.copy(alpha = liveDotAlpha)),
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NotStartedHero() {
    val shape = RoundedCornerShape(Radius.hero)
    Box(
        Modifier
            .fillMaxWidth()
            .testTag(COUNTER_HERO_TAG)
            .softGlow(shape, glow = AppGradients.CounterFreshMid, elevation = 10.dp)
            .clip(shape)
            .background(AppGradients.counterFresh)
            .padding(20.dp),
    ) {
        Column {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.counter_not_started_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.counter_not_started_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
            )
        }
    }
}

/** Full-width pill CTA using AppBlocker's blue→violet accent gradient, safe at large fonts. */
@Composable
private fun CounterPrimaryButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .softGlow(shape, elevation = 12.dp)
            .clip(shape)
            .background(AppGradients.accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

/**
 * The way back from a mis-tap.
 *
 * Sits above the actions rather than inside them, because the person who needs it has just done
 * something they did not mean to do and should not have to go looking.
 */
@Composable
private fun UndoCard(onUndo: () -> Unit) {
    val largeFont = LocalDensity.current.fontScale >= 1.3f
    val shape = RoundedCornerShape(Radius.card)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(COUNTER_UNDO_TAG)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), shape),
        shape = shape,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    ) {
        if (largeFont) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    BadgeIcon(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        bg = MaterialTheme.colorScheme.primaryContainer,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.counter_undo_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(
                                R.string.counter_undo_body, stringResource(R.string.undo_window),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                UndoPillButton(onUndo = onUndo, modifier = Modifier.align(Alignment.End))
            }
        } else {
            Row(
                Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BadgeIcon(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    bg = MaterialTheme.colorScheme.primaryContainer,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.counter_undo_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(
                            R.string.counter_undo_body, stringResource(R.string.undo_window),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(10.dp))
                UndoPillButton(onUndo = onUndo)
            }
        }
    }
}

@Composable
private fun UndoPillButton(onUndo: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onUndo)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.counter_undo),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Quiet, private-on-this-phone footer with a lock icon. */
@Composable
private fun PrivacyNote() {
    val shape = RoundedCornerShape(Radius.medium)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Filled.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(if (coachOn()) R.string.counter_privacy else R.string.counter_privacy_alone),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BadgeIcon(
    icon: ImageVector,
    bg: Color,
    tint: Color,
    border: Color? = null,
) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        Modifier
            .size(42.dp)
            .clip(shape)
            .background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** One tappable action inside the actions card — calm, clear, never punishment-red. */
@Composable
private fun ActionRow(
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeBorder: Color? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.medium))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        BadgeIcon(icon = icon, bg = badgeBg, tint = badgeTint, border = badgeBorder)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The confirmation in front of a reset.
 *
 * It exists to stop a mis-tap, not to make a point. There is no "you are about to lose 12 days"
 * here and there never should be: the person reading it already knows, and the app's job at that
 * moment is to be matter-of-fact and get out of the way.
 */
@Composable
internal fun RelapseDialog(
    elapsed: Long,
    words: Words,
    onNow: () -> Unit,
    onEarlier: () -> Unit,
    onDismiss: () -> Unit,
) {
    val status = appStatusColors()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = Space.xl, vertical = Space.xl)
                .pageWidth(),
            shape = RoundedCornerShape(Radius.large),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(Space.xl),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BadgeIcon(
                        icon = Icons.Filled.RestartAlt,
                        bg = status.warmContainer,
                        tint = status.warm,
                        border = status.warmBorder,
                    )
                    Spacer(Modifier.width(Space.md))
                    Text(
                        stringResource(R.string.counter_confirm_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(Space.md))
                Text(
                    if (elapsed >= DAY_MS) {
                        stringResource(
                            R.string.counter_confirm_body_after_run,
                            plainLength(elapsed, words),
                        )
                    } else {
                        stringResource(R.string.counter_confirm_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(
                        R.string.counter_confirm_undo_note, stringResource(R.string.undo_window),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(Space.lg))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag(COUNTER_DIALOG_CONFIRM_TAG)
                        .clip(RoundedCornerShape(999.dp))
                        .background(status.warmContainer)
                        .border(1.dp, status.warmBorder, RoundedCornerShape(999.dp))
                        .clickable(onClick = onNow)
                        .padding(horizontal = Space.lg, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.counter_confirm_now),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = status.warm,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(Radius.medium))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onEarlier)
                        .padding(horizontal = Space.lg, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.counter_confirm_earlier),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(Space.xs))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        stringResource(R.string.common_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Pick a date, then a time on it.
 *
 * Two dialogs rather than one screen because Material has both and neither has to hold a text
 * field — the insets trap that keeps [ReportProblemSheet] and [FrictionGate] out of dialogs does
 * not apply to a picker with nothing to type into. The time step already ships this way in
 * `ScheduleEditorScreen`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MomentPicker(
    title: String,
    initial: Long,
    onPicked: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var chosenDate by remember { mutableStateOf<Long?>(null) }

    if (chosenDate == null) {
        val state = rememberDatePickerState(initialSelectedDateMillis = toPickerDate(initial))
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = { chosenDate = state.selectedDateMillis },
                ) {
                    Text(
                        stringResource(R.string.common_next),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(
                        stringResource(R.string.common_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
            )
            DatePicker(state = state, title = null)
        }
    } else {
        val start = Calendar.getInstance().apply { timeInMillis = initial }
        val state = rememberTimePickerState(
            start.get(Calendar.HOUR_OF_DAY), start.get(Calendar.MINUTE), rememberPhoneClock().h24,
        )
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    stringResource(R.string.counter_pick_time),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(
                    onClick = { onPicked(combine(chosenDate!!, state.hour, state.minute)) },
                ) {
                    Text(
                        stringResource(R.string.common_save),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(
                        stringResource(R.string.common_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
        )
    }
}

/**
 * **A Material date picker speaks UTC; everything else in this app speaks local time.** Both
 * directions of that conversion are here, and both were wrong in the obvious way first.
 *
 * Going *in*: a real instant handed straight to `initialSelectedDateMillis` is read as a UTC date,
 * so anywhere east of Greenwich — Germany is UTC+2 in summer — a start time of half past midnight
 * lands the picker on the previous day. Going *out*: the value it returns is UTC midnight, so
 * reading it with a local calendar puts anyone west of Greenwich a day early.
 *
 * Neither is visible on an emulator set to UTC, which is exactly why this is written down.
 */
internal fun toPickerDate(millis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = millis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

/** The picker's answer as a real local instant, at [hour]:[minute] on the date that was chosen. */
internal fun combine(utcDateMillis: Long, hour: Int, minute: Int): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDateMillis }
    return Calendar.getInstance().apply {
        clear()
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), hour, minute)
    }.timeInMillis
}

/** The day-stamp of a date the Material picker returned. */
internal fun utcDateToDayStamp(utcDateMillis: Long): Int = dayStampOf(combine(utcDateMillis, 12, 0))

/** "Saturday, August 8, 2026 at 9:14 PM" — the full, unambiguous version, used once per screen. */
private fun fullMoment(clock: PhoneClock, millis: Long): String = clock.withDay(millis, PhoneClock.FULL_DATE)

/** A duration as a sentence would say it: "12 days", "1 day", "9 hours". Never a bare number. */
internal fun plainLength(ms: Long, words: Words): String {
    val e = CleanStreak.breakdown(ms)
    return when {
        e.days > 0L -> words.plural(R.plurals.length_days, e.days.toInt(), e.days.toString())
        e.hours > 0L -> words.plural(R.plurals.length_hours, e.hours.toInt(), e.hours.toString())
        e.minutes > 0L ->
            words.plural(R.plurals.length_minutes, e.minutes.toInt(), e.minutes.toString())
        else -> words.get(R.string.length_moment)
    }
}
