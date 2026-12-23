package com.appblocker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.R
import com.appblocker.data.CleanStreak
import com.appblocker.data.JournalEntry
import com.appblocker.data.dayStartMillis
import com.appblocker.data.prevDayStamp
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Rendering-test handles: the writing area and the control that leaves it. Both have to survive
 *  an open keyboard at a large system font — see `JournalEntryTest`. */
const val JOURNAL_FIELD_TAG = "journal_field"
const val JOURNAL_DONE_TAG = "journal_done"
const val JOURNAL_TODAY_CARD_TAG = "journal_today_card"
const val JOURNAL_ENTRY_CARD_TAG = "journal_entry_card"

/** The smallest the writing area is ever allowed to become — roughly eight lines. Squeeze the
 *  page below that and it scrolls; the field does not shrink to a slot. */
val JOURNAL_FIELD_FLOOR = 200.dp

/**
 * Profile ▸ Journal: one entry per calendar day, kept forever.
 *
 * **The date is the identity, not a label.** Every entry belongs to a day and reopening that day
 * always finds it, which is what makes this a diary rather than a notes field — and it is why any
 * past day can be written about too, not only today.
 *
 * Index → entry lives inside this one overlay, using the same `AnimatedContent` + local
 * `BackHandler` shape as [InstructionsScreen], so back walks entry → index → Profile.
 *
 * **The writing is never uploaded.** Not in a bug report, not in the profile report, not in an AI
 * Coach prompt. If a PIN is set it is already behind it — [PinScreen] gates the whole app, and a
 * second lock here would only be a second thing to forget.
 */
@Composable
fun JournalScreen(
    onBack: () -> Unit,
    /** Open straight onto a day — the counter's "Write about today" arrives this way. */
    startDay: Int? = null,
    vm: JournalViewModel = viewModel(),
) {
    var openDay by rememberSaveable { mutableStateOf(startDay) }
    val entries by vm.entries.collectAsState()
    val animOn = animationsEnabled()

    BackHandler(enabled = openDay != null) { openDay = null }

    AnimatedContent(
        targetState = openDay,
        transitionSpec = {
            if (!animOn) {
                EnterTransition.None togetherWith ExitTransition.None
            } else if (targetState != null) {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut()
            } else {
                fadeIn() togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
            }
        },
        label = "journal",
    ) { day ->
        if (day == null) {
            JournalIndex(
                entries = entries,
                onBack = onBack,
                onOpen = { openDay = it },
            )
        } else {
            JournalEntryPage(
                day = day,
                vm = vm,
                onBack = { openDay = null },
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────── the index

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JournalIndex(
    entries: List<JournalEntry>,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    val context = LocalContext.current
    val today = todayStamp()
    // Days a relapse was recorded on, so the list can mark them. Read once — the set is small and
    // the screen is rebuilt whenever it is reopened.
    val resetDays = remember { CleanStreak.resetDays(context) }
    var pickingDay by remember { mutableStateOf(false) }

    JournalIndexContent(
        today = today,
        entries = entries,
        resetDays = resetDays,
        onBack = onBack,
        onOpen = onOpen,
        onPickDay = { pickingDay = true },
    )

    if (pickingDay) {
        // Local midnight is not what the picker wants — see toPickerDate.
        val state = rememberDatePickerState(
            initialSelectedDateMillis = toPickerDate(dayStartMillis(today)),
        )
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.let { onOpen(utcDateToDayStamp(it)) }
                        pickingDay = false
                    },
                ) {
                    Text(
                        stringResource(R.string.common_open),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingDay = false }) {
                    Text(
                        stringResource(R.string.common_cancel),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

/** Stateless journal list so rendering tests can verify index cards without Room. */
@Composable
internal fun JournalIndexContent(
    today: Int,
    entries: List<JournalEntry>,
    resetDays: Set<Int>,
    onBack: () -> Unit,
    onOpen: (Int) -> Unit,
    onPickDay: () -> Unit,
) {
    val todayEntry = entries.firstOrNull { it.day == today }
    val past = entries.filter { it.day != today }

    // No Scaffold here, so pad the system bars ourselves (edge-to-edge is forced on Android 15+).
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        EditorTopBar(
            title = stringResource(R.string.journal_title),
            onBack = onBack,
            actions = {
                Box(
                    Modifier
                        .padding(end = Space.sm)
                        .size(40.dp)
                        .clip(RoundedCornerShape(Radius.small))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable(onClick = onPickDay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.CalendarMonth,
                        contentDescription = stringResource(R.string.journal_another_day),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().pageWidth(),
            contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.xs),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            item {
                TodayCard(
                    today = today,
                    entry = todayEntry,
                    onClick = { onOpen(today) },
                )
            }
            if (past.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(Space.xs))
                    Text(
                        stringResource(R.string.journal_earlier),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = Space.xs),
                    )
                }
                items(past, key = { it.day }) { entry ->
                    EntryRow(
                        entry = entry,
                        wasReset = entry.day in resetDays,
                        onClick = { onOpen(entry.day) },
                    )
                }
            }
            item {
                Spacer(Modifier.height(Space.xs))
                AnotherDayButton(onClick = onPickDay)
                Spacer(Modifier.height(Space.md))
                JournalPrivacyNote(stringResource(R.string.journal_index_body))
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

/** Calm blue-indigo Today hero card with date pill, preview, and crisp white CTA pill. */
@Composable
private fun TodayCard(today: Int, entry: JournalEntry?, onClick: () -> Unit) {
    val hasEntry = entry?.text?.isNotBlank() == true
    val heroShape = RoundedCornerShape(Radius.hero)
    Box(
        Modifier
            .fillMaxWidth()
            .testTag(JOURNAL_TODAY_CARD_TAG)
            .softGlow(heroShape, glow = AppGradients.CounterMid, elevation = 12.dp)
            .clip(heroShape)
            .background(AppGradients.counter)
            .clickable(onClick = onClick),
    ) {
        // Subtle horizon highlight in the upper-right corner (zero layout height).
        Canvas(Modifier.matchParentSize()) {
            val radius = size.minDimension * 0.85f
            val center = Offset(size.width * 0.86f, size.height * 0.14f)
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

        Column(Modifier.fillMaxWidth().padding(horizontal = Space.xl, vertical = 20.dp)) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.18f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Today,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    stringResource(R.string.journal_today, dayTitle(today, rememberTextLocale())),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                if (hasEntry) entry!!.text else stringResource(R.string.journal_empty_today),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = if (hasEntry) 1f else 0.94f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(16.dp))

            Row(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = null,
                    tint = AppGradients.CounterStart,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    stringResource(
                        if (hasEntry) R.string.journal_keep_writing else R.string.journal_write_today,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = AppGradients.CounterStart,
                )
            }
        }
    }
}

/** One past day card with a calendar date tile and a quiet warm amber marker on reset days. */
@Composable
private fun EntryRow(entry: JournalEntry, wasReset: Boolean, onClick: () -> Unit) {
    val status = appStatusColors()
    val largeFont = LocalDensity.current.fontScale >= 1.35f
    val locale = rememberTextLocale()
    val (dayNum, monthShort) = remember(entry.day, locale) { calendarParts(entry.day, locale) }

    val tileBg = if (wasReset) status.warmContainer else MaterialTheme.colorScheme.primaryContainer
    val tileBorder = if (wasReset) status.warmBorder else MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val tileFg = if (wasReset) status.warm else MaterialTheme.colorScheme.primary

    AppCard(
        modifier = Modifier
            .testTag(JOURNAL_ENTRY_CARD_TAG),
        elevation = 3.dp,
        contentPadding = PaddingValues(0.dp),
    ) {
        // Clickable inside the card, which clips: outside it, the press flashed a square behind the
        // rounded corners.
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp)) {
            if (largeFont) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(Radius.small))
                            .background(tileBg)
                            .border(1.dp, tileBorder, RoundedCornerShape(Radius.small))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            dayNum + " " + monthShort,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = tileFg,
                        )
                    }
                    if (wasReset) {
                        // A quiet warm dot, not red and not a word. Never a wall of failures.
                        Box(Modifier.size(9.dp).clip(CircleShape).background(status.warm))
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(Space.sm))
                Text(
                    dayLabel(entry.day),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Space.xs))
                Text(
                    entry.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier
                            .widthIn(min = 58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tileBg)
                            .border(1.dp, tileBorder, RoundedCornerShape(14.dp))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            dayNum,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = tileFg,
                            maxLines = 1,
                        )
                        Text(
                            monthShort,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = tileFg.copy(alpha = 0.88f),
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                dayLabel(entry.day),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (wasReset) {
                                Spacer(Modifier.width(8.dp))
                                // A quiet warm dot, not red and not a word. Never a wall of failures.
                                Box(Modifier.size(9.dp).clip(CircleShape).background(status.warm))
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            entry.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(Space.xs))
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AnotherDayButton(onClick: () -> Unit) {
    val shape = RoundedCornerShape(Radius.card)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.lg, vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.CalendarMonth,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            stringResource(R.string.journal_another_day),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun JournalPrivacyNote(text: String) {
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
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ─────────────────────────────────────────────────────────────────────── one day

/**
 * Writing on one day.
 *
 * **A page, never a `Dialog`.** Dialog windows report zero insets on the owner's phone while
 * drawing edge-to-edge, which is how a text field ends up underneath the keyboard — the bug this
 * repo has now fixed in three separate places. `safeDrawingPadding` on the root includes the IME,
 * so the field shrinks instead of being covered.
 */
@Composable
private fun JournalEntryPage(day: Int, vm: JournalViewModel, onBack: () -> Unit) {
    // null while the row is still being read. **Starting at "" would be a data-loss bug:** the
    // autosave below would fire against an empty draft and delete an entry that was simply not
    // loaded yet.
    var draft by remember(day) { mutableStateOf<String?>(null) }
    LaunchedEffect(day) { draft = vm.load(day) }

    // Save on the way out, whichever way that is — back, the system gesture, or the overlay being
    // closed from AppRoot. rememberUpdatedState so onDispose sees the latest text rather than the
    // text as it stood when the effect was created.
    val latest by rememberUpdatedState(draft)
    DisposableEffect(day) {
        onDispose { latest?.let { vm.save(day, it) } }
    }
    // …and a debounce, so a phone killed mid-sentence loses a second and a half, not the evening.
    LaunchedEffect(draft) {
        val text = draft ?: return@LaunchedEffect
        delay(1500)
        vm.save(day, text)
    }

    JournalEntryBody(
        day = day,
        draft = draft ?: "",
        onDraft = { draft = it },
        onBack = onBack,
        onDelete = {
            // Clear the draft first, or the save-on-dispose above writes it straight back.
            draft = ""
            vm.delete(day)
            onBack()
        },
    )
}

/**
 * The page itself, with no storage attached.
 *
 * Split out so its layout can be measured on a device without a database, a ViewModel or a real
 * entry — the same reason `EssentialStep` is reachable from `SetupStepVisibilityTest`. What is
 * being tested here is a shape, and a shape should not need a row in a table to exist.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JournalEntryBody(
    day: Int,
    draft: String,
    onDraft: (String) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember(day) { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        EditorTopBar(
            title = dayLabel(day),
            onBack = onBack,
            actions = {
                if (draft.isNotBlank()) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.journal_delete_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // **Done lives in the app bar, above the scroll.** That is what makes it
                // impossible for the keyboard to cover the way out — the failure this repo has
                // now fixed in three separate places.
                Box(
                    Modifier
                        .padding(end = Space.md)
                        .testTag(JOURNAL_DONE_TAG)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onBack)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.common_done),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            },
        )
        // **The writing area is not the flexible one.** `weight(1f)` here would hand the field
        // whatever is left after the chips — and with the keyboard up at a large system font,
        // what is left is nothing. That is the exact shape of the bug that cost FrictionGate five
        // releases. A stated floor plus a scrolling page means a squeeze costs scrolling instead.
        Column(
            Modifier
                .fillMaxSize()
                .pageWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.lg),
        ) {
            Spacer(Modifier.height(Space.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                PROMPTS.forEach { id ->
                    val heading = stringResource(id)
                    PromptPill(
                        heading = heading,
                        onClick = { onDraft(withPrompt(draft, heading)) },
                    )
                }
            }
            Spacer(Modifier.height(Space.md))
            OutlinedTextField(
                value = draft,
                onValueChange = onDraft,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                placeholder = {
                    Text(
                        stringResource(R.string.journal_placeholder),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                shape = RoundedCornerShape(Radius.card),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = JOURNAL_FIELD_FLOOR)
                    .testTag(JOURNAL_FIELD_TAG),
            )
            Spacer(Modifier.height(Space.md))
            Row(
                Modifier.padding(horizontal = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    stringResource(R.string.journal_saved_private),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        JournalDeleteDialog(
            dayText = dayLabel(day),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Soft blue-tinted helper prompt capsule (≥16sp) that appends a heading to the entry. */
@Composable
private fun PromptPill(heading: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        Modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.26f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp),
        )
        Text(
            heading,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun JournalDeleteDialog(
    dayText: String,
    onConfirm: () -> Unit,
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
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(status.warmContainer)
                            .border(1.dp, status.warmBorder, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = status.warm,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(Space.md))
                    Text(
                        stringResource(R.string.journal_delete_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(Space.md))
                Text(
                    stringResource(R.string.journal_delete_body, dayText),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(Space.lg))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(status.warmContainer)
                        .border(1.dp, status.warmBorder, RoundedCornerShape(999.dp))
                        .clickable(onClick = onConfirm)
                        .padding(horizontal = Space.lg, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.common_delete),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = status.warm,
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
 * The optional headings.
 *
 * Not fields. A form would make the page a questionnaire and this has to stay a place to write
 * whatever is actually there — but "write a full report" is much easier when something has already
 * suggested where to start.
 */
private val PROMPTS = listOf(
    R.string.journal_prompt_what_happened,
    R.string.journal_prompt_set_off,
    R.string.journal_prompt_helped,
    R.string.journal_prompt_tomorrow,
)

/** Append a heading, leaving a blank line before it unless the page is still empty. */
internal fun withPrompt(text: String, heading: String): String {
    val base = text.trimEnd()
    return if (base.isEmpty()) "$heading\n" else "$base\n\n$heading\n"
}

// ─────────────────────────────────────────────────────────────────────── dates

/**
 * "Today" / "Yesterday" / "Friday, 8 August" — what the person would call the day themselves.
 *
 * Composable because the first two are words and the third is a date: only the caller's context
 * knows which language to say them in.
 */
@Composable
internal fun dayLabel(day: Int): String {
    val today = todayStamp()
    return when (day) {
        today -> stringResource(R.string.day_today)
        prevDayStamp(today) -> stringResource(R.string.day_yesterday)
        else -> dayTitle(day, rememberTextLocale())
    }
}

/** The written-out date. The year appears only when it isn't this one. */
internal fun dayTitle(day: Int, locale: Locale): String {
    val pattern = if (day / 1000 == todayStamp() / 1000) "EEEE, d MMMM" else "EEEE, d MMMM yyyy"
    return SimpleDateFormat(pattern, locale).format(Date(dayStartMillis(day)))
}

/** Day-of-month ("17") and locale-native short month ("Dec" / "ديسمبر") for a calendar date tile. */
internal fun calendarParts(day: Int, locale: Locale): Pair<String, String> {
    val cal = Calendar.getInstance().apply { timeInMillis = dayStartMillis(day) }
    val num = cal.get(Calendar.DAY_OF_MONTH).toString()
    val month = cal.getDisplayName(Calendar.MONTH, Calendar.SHORT, locale).orEmpty()
    return num to month
}
