package com.appblocker.ui

import android.content.Context
import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.R
import com.appblocker.data.ItemLocks
import com.appblocker.ui.theme.AppCard
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.Radius
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.animationsEnabled
import com.appblocker.ui.theme.appBackground
import com.appblocker.ui.theme.appStatusColors
import com.appblocker.ui.theme.pageWidth
import com.appblocker.ui.theme.softGlow
import kotlinx.coroutines.delay

/** Test tags for the rendering tests — hero, locked cards, ready rows, and the day picker. */
const val LOCKS_LIST_TAG = "locks_list"
const val LOCKS_HERO_TAG = "locks_hero"
const val LOCKS_ACTIVE_CARD_TAG = "locks_active_card"
const val LOCKS_LOCK_BTN_TAG = "locks_lock_btn"
const val LOCKS_PICKER_CONFIRM_TAG = "locks_picker_confirm"
const val LOCKS_DAY_CHIP_TAG = "locks_day_chip"

private const val PROGRESS_ANIM_MS = 220

/** A longer list continues in another card: one card is drawn whole, however much is off screen. */
private const val ROWS_PER_CARD = 12

/** One lockable item for the screen — pure UI model so tests can render without ViewModels. */
internal data class LockDisplayItem(
    val kind: String,
    val key: String,
    val label: String,
    val icon: Bitmap? = null,
    val accentColor: Long? = null,
)

/** One actively locked item with its remaining time and optional elapsed fraction (0f..1f). */
internal data class ActiveLockEntry(
    val item: LockDisplayItem,
    val remainingMs: Long,
    val progress: Float?,
)

/**
 * **Locks — Strict Mode for one thing at a time** (invariant 95, redesigned as "Calm Vault Cards").
 * Lists what is locked and until when, and every blocked app and blocked word that could be.
 * Locking is the only action: a lock can be lengthened here, never shortened or lifted, and nothing
 * on this screen makes blocking weaker, so nothing on it is disabled during Strict.
 */
@Composable
fun LocksScreen(
    onBack: () -> Unit,
    appsVm: AppListViewModel = viewModel(),
    webVm: WebFilterViewModel = viewModel(),
) {
    val context = LocalContext.current
    val apps by appsVm.apps.collectAsState()
    val words by webVm.keywords.collectAsState()
    // Re-read the locks after every change and once a minute, so an ending lock leaves on its own.
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        delay(60_000)
        tick++
    }
    val lockedApps = remember(tick) { ItemLocks.statuses(context, ItemLocks.Kind.APP) }
    val lockedWords = remember(tick) { ItemLocks.statuses(context, ItemLocks.Kind.WORD) }
    val blockedApps = apps.filter { it.isBlocked }.sortedBy { it.label.lowercase() }
    val appByPkg = apps.associateBy { it.packageName }

    val locked: List<ActiveLockEntry> = (
        lockedApps.map { (pkg, status) ->
            val info = appByPkg[pkg]
            ActiveLockEntry(
                item = LockDisplayItem(
                    kind = ItemLocks.Kind.APP,
                    key = pkg,
                    label = info?.label ?: pkg,
                    icon = info?.icon,
                    accentColor = info?.accentColor,
                ),
                remainingMs = status.remainingMs,
                progress = status.progress,
            )
        } + lockedWords.map { (w, status) ->
            ActiveLockEntry(
                item = LockDisplayItem(kind = ItemLocks.Kind.WORD, key = w, label = w),
                remainingMs = status.remainingMs,
                progress = status.progress,
            )
        }
    ).sortedBy { it.remainingMs }

    val freeApps = blockedApps
        .filter { it.packageName !in lockedApps }
        .map { LockDisplayItem(ItemLocks.Kind.APP, it.packageName, it.label, it.icon, it.accentColor) }
    val freeWords = words
        .filter { it !in lockedWords }
        .map { LockDisplayItem(ItemLocks.Kind.WORD, it, it) }

    LocksContent(
        locked = locked,
        freeApps = freeApps,
        freeWords = freeWords,
        onBack = onBack,
        onLock = { item, days ->
            ItemLocks.lock(context, item.kind, item.key, days)
            tick++
        },
    )
}

/** Pure, stateless Locks screen ("Calm Vault Cards" — Direction A) for testing and rendering. */
@Composable
internal fun LocksContent(
    locked: List<ActiveLockEntry>,
    freeApps: List<LockDisplayItem>,
    freeWords: List<LockDisplayItem>,
    onBack: () -> Unit,
    onLock: (LockDisplayItem, Int) -> Unit,
) {
    var choosing by remember { mutableStateOf<LockDisplayItem?>(null) }
    val animate = animationsEnabled()
    val lockedAppCount = locked.count { it.item.kind == ItemLocks.Kind.APP }
    val lockedWordCount = locked.count { it.item.kind == ItemLocks.Kind.WORD }

    Box(Modifier.fillMaxSize().background(appBackground())) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { EditorTopBar(stringResource(R.string.locks_title), onBack) },
        ) { padding ->
            LazyColumn(
                Modifier
                    .padding(padding)
                    .fillMaxHeight()
                    .pageWidth()
                    .testTag(LOCKS_LIST_TAG)
                    .padding(horizontal = Space.xl),
                contentPadding = PaddingValues(top = Space.sm, bottom = Space.xxl),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                item(key = "hero") {
                    LocksHeroCard(
                        totalLocked = locked.size,
                        lockedApps = lockedAppCount,
                        lockedWords = lockedWordCount,
                    )
                }

                if (locked.isNotEmpty()) {
                    item(key = "hdr_locked") {
                        Spacer(Modifier.height(Space.xs))
                        LocksSectionTitle(stringResource(R.string.locks_now))
                    }
                    items(
                        locked,
                        key = { "locked:" + it.item.kind + ":" + it.item.key },
                    ) { entry ->
                        ActiveLockCard(
                            entry = entry,
                            animate = animate,
                            onExtend = { choosing = entry.item },
                        )
                    }
                }

                item(key = "hdr_apps") {
                    Spacer(Modifier.height(Space.xs))
                    LocksSectionTitle(stringResource(R.string.locks_apps))
                }
                if (freeApps.isEmpty()) {
                    item(key = "none_apps") { LocksEmptyCard(stringResource(R.string.locks_apps_none)) }
                }
                items(freeApps.chunked(ROWS_PER_CARD), key = { "apps:" + it.first().key }) { group ->
                    UnlockableGroupCard(
                        items = group,
                        subtitle = stringResource(R.string.locks_kind_app),
                        onPick = { choosing = it },
                    )
                }

                item(key = "hdr_words") {
                    Spacer(Modifier.height(Space.xs))
                    LocksSectionTitle(stringResource(R.string.locks_words))
                }
                if (freeWords.isEmpty()) {
                    item(key = "none_words") { LocksEmptyCard(stringResource(R.string.locks_words_none)) }
                }
                items(freeWords.chunked(ROWS_PER_CARD), key = { "words:" + it.first().key }) { group ->
                    UnlockableGroupCard(
                        items = group,
                        subtitle = stringResource(R.string.locks_kind_word),
                        onPick = { choosing = it },
                    )
                }
            }
        }
    }

    choosing?.let { item ->
        LockDaysDialog(
            item = item,
            remainingMs = locked.firstOrNull { it.item.kind == item.kind && it.item.key == item.key }
                ?.remainingMs ?: 0L,
            onConfirm = { days ->
                choosing = null
                onLock(item, days)
            },
            onDismiss = { choosing = null },
        )
    }
}

@Composable
private fun LocksHeroCard(
    totalLocked: Int,
    lockedApps: Int,
    lockedWords: Int,
) {
    val shape = RoundedCornerShape(Radius.hero)
    val hasLocks = totalLocked > 0
    val breakdown = buildList {
        if (lockedApps > 0) add(pluralStringResource(R.plurals.hero_apps, lockedApps, lockedApps))
        if (lockedWords > 0) add(pluralStringResource(R.plurals.hero_words, lockedWords, lockedWords))
    }.joinToString(" · ")

    Box(
        Modifier
            .fillMaxWidth()
            .testTag(LOCKS_HERO_TAG)
            .softGlow(
                shape,
                glow = if (hasLocks) AppGradients.StrictEnd else AppGradients.AccentStart,
                elevation = 14.dp,
            )
            .clip(shape)
            .background(if (hasLocks) AppGradients.strict else AppGradients.accent),
    ) {
        Box(
            Modifier
                .size(164.dp)
                .align(Alignment.TopEnd)
                .offset(x = 52.dp, y = (-52).dp)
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
                        if (hasLocks) Icons.Filled.Lock else Icons.Filled.Shield,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (hasLocks) {
                            pluralStringResource(R.plurals.locks_hero_count, totalLocked, totalLocked)
                        } else {
                            stringResource(R.string.locks_hero_none)
                        },
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (hasLocks) breakdown else stringResource(R.string.locks_hero_none_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.90f),
                    )
                }
            }
            Spacer(Modifier.height(Space.md))
            HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
            Spacer(Modifier.height(Space.md))
            Text(
                stringResource(R.string.locks_hero_foot),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f),
            )
        }
    }
}

@Composable
private fun ActiveLockCard(
    entry: ActiveLockEntry,
    animate: Boolean,
    onExtend: () -> Unit,
) {
    val context = LocalContext.current
    val status = appStatusColors()
    val animatedProgress by animateFloatAsState(
        targetValue = (entry.progress ?: 0f).coerceIn(0.05f, 1f),
        animationSpec = if (animate) tween(PROGRESS_ANIM_MS) else snap(),
        label = "lock_progress",
    )

    AppCard(
        modifier = Modifier.testTag(LOCKS_ACTIVE_CARD_TAG),
        contentPadding = PaddingValues(Space.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LockItemBadge(entry.item, locked = true)
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(
                    entry.item.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.locks_until, untilText(context, entry.remainingMs)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (entry.progress != null) {
            Spacer(Modifier.height(Space.md))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(animatedProgress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(AppGradients.accent),
                )
            }
        }

        Spacer(Modifier.height(Space.md))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(status.violetContainer)
                    .padding(horizontal = Space.md, vertical = 6.dp),
            ) {
                Text(
                    remainingShort(entry.remainingMs),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = status.violet,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(Space.sm))
            val btnShape = RoundedCornerShape(Radius.small)
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(btnShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        btnShape,
                    )
                    .clickable(onClick = onExtend)
                    .padding(horizontal = Space.md, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.locks_extend),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun UnlockableGroupCard(
    items: List<LockDisplayItem>,
    subtitle: String,
    onPick: (LockDisplayItem) -> Unit,
) {
    AppCard(contentPadding = PaddingValues(horizontal = Space.lg, vertical = Space.sm)) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(item) }
                    .padding(vertical = Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockItemBadge(item, locked = false)
                Spacer(Modifier.width(Space.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(Space.sm))
                val btnShape = RoundedCornerShape(Radius.small)
                Box(
                    Modifier
                        .testTag(LOCKS_LOCK_BTN_TAG)
                        .heightIn(min = 44.dp)
                        .clip(btnShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f), btnShape)
                        .clickable { onPick(item) }
                        .padding(horizontal = Space.lg, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.locks_lock),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun LockItemBadge(item: LockDisplayItem, locked: Boolean) {
    val status = appStatusColors()
    val tileShape = RoundedCornerShape(Radius.small)
    Box(Modifier.size(46.dp)) {
        when {
            item.icon != null -> Image(
                item.icon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(44.dp).clip(tileShape),
            )
            item.kind == ItemLocks.Kind.WORD -> Box(
                Modifier.size(44.dp).clip(tileShape).background(status.positiveContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Language,
                    contentDescription = null,
                    tint = status.positive,
                    modifier = Modifier.size(24.dp),
                )
            }
            item.accentColor != null -> {
                val brand = Color(item.accentColor)
                val onBrand = if (brand.luminance() > 0.5f) Color.Black else Color.White
                Box(
                    Modifier.size(44.dp).clip(tileShape).background(brand),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        item.label.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = onBrand,
                    )
                }
            }
            else -> Box(
                Modifier.size(44.dp).clip(tileShape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Apps,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        if (locked) {
            Box(
                Modifier
                    .size(20.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(AppGradients.StrictEnd)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun LocksSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = Space.xs),
    )
}

@Composable
private fun LocksEmptyCard(text: String) {
    AppCard(elevation = 0.dp, contentPadding = PaddingValues(Space.lg)) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * How long. Fixed day choices on purpose: no text field, so no keyboard, so none of the
 * dialog-inset trouble this phone has (see `DurationPickerDialog`). Adapts from 4 columns to 2
 * columns when the phone's system font is set to large so day pills never squeeze or clip.
 */
@Composable
private fun LockDaysDialog(
    item: LockDisplayItem,
    /** Left on the lock it already has, 0 when it has none. */
    remainingMs: Long,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val longer = remember(item) { ItemLocks.longerChoices(remainingMs) }
    var days by remember(item) { mutableIntStateOf(ItemLocks.startingChoice(remainingMs)) }
    val columns = if (LocalDensity.current.fontScale >= 1.25f) 2 else 4
    val rows = remember(columns) { ItemLocks.DAY_CHOICES.chunked(columns) }
    val previewUntil = remember(days) {
        untilText(context, days.toLong() * 24 * 60 * 60_000L)
    }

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
                    LockItemBadge(item, locked = false)
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.locks_dialog_title, item.label),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            stringResource(R.string.locks_until, previewUntil),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                Spacer(Modifier.height(Space.md))
                Text(
                    stringResource(R.string.locks_dialog_warning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(Space.lg))
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    rows.forEach { chunk ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        ) {
                            chunk.forEach { d ->
                                val selected = days == d
                                // A length that ends before the lock it already has would do nothing.
                                val offered = d in longer
                                val chipShape = RoundedCornerShape(Radius.medium)
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .testTag(LOCKS_DAY_CHIP_TAG)
                                        .alpha(if (offered) 1f else 0.38f)
                                        .heightIn(min = 48.dp)
                                        .clip(chipShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            else MaterialTheme.colorScheme.surfaceVariant,
                                        )
                                        .border(
                                            1.5.dp,
                                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            chipShape,
                                        )
                                        .clickable(enabled = offered) { days = d }
                                        .padding(horizontal = Space.xs, vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (columns == 2) {
                                            pluralStringResource(R.plurals.locks_days, d, d.toString())
                                        } else {
                                            stringResource(R.string.locks_day_short, d)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Space.xl))
                GradientButton(
                    text = pluralStringResource(R.plurals.locks_confirm, days, days.toString()),
                    onClick = { onConfirm(days) },
                    modifier = Modifier.testTag(LOCKS_PICKER_CONFIRM_TAG),
                )
                Spacer(Modifier.height(Space.xs))
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(
                        stringResource(R.string.common_cancel),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Concise localized remaining time badge: "30d left", "8h left", or "45m left". */
@Composable
private fun remainingShort(remainingMs: Long): String {
    val totalMin = ((remainingMs.coerceAtLeast(1L) + 59_999L) / 60_000L).toInt()
    val hours = totalMin / 60
    val days = hours / 24
    return when {
        days >= 1 -> stringResource(R.string.locks_left_days, days)
        hours >= 1 -> stringResource(R.string.locks_left_hours, hours)
        else -> stringResource(R.string.locks_left_minutes, totalMin.coerceAtLeast(1))
    }
}

/** The moment a lock with [remainingMs] left ends, formatted in the phone's locale and 12h/24h setting. */
private fun untilText(context: Context, remainingMs: Long): String =
    DateUtils.formatDateTime(
        context,
        System.currentTimeMillis() + remainingMs,
        DateUtils.FORMAT_SHOW_DATE or
            DateUtils.FORMAT_ABBREV_MONTH or
            DateUtils.FORMAT_SHOW_TIME,
    )
