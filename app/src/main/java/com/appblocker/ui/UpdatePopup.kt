package com.appblocker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.data.AppIcons
import com.appblocker.data.Updater
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.animationsEnabled
import com.appblocker.ui.theme.softGlow

const val UPDATE_POPUP_TAG = "update-popup"

/** One line of the release notes: a point with a dot in front, or a plain paragraph. */
internal data class UpdateNote(val text: String, val point: Boolean)

private val POINT = Regex("""^[-*•+]\s+""")

/** The release notes without the marks they carry for GitHub: list signs, headings, rules, empty
 *  lines. `**bold**` stays, [parseBold] reads it. */
internal fun updateNotes(raw: String): List<UpdateNote> = raw.lines()
    .map { it.trim() }
    .filter { line -> line.any(Char::isLetterOrDigit) }
    .map { UpdateNote(it.trimStart('#', ' ').replace(POINT, ""), point = POINT.containsMatchIn(it)) }

/**
 * **The update popup: one card for the offer, the download and a download that did not come.**
 *
 * Drawn last in [AppRoot], as a layer over the window and not as a Dialog, whose window reports zero
 * insets on some phones. So it does by itself what a dialog would: it takes every tap, puts the
 * keyboard away and answers Back. `AppRoot` hides the page under it from TalkBack.
 *
 * Only the two buttons are pinned. Everything above them scrolls, so long notes, a large font or a
 * phone on its side can never push "Update now" off the screen.
 */
@Composable
fun UpdatePopup(
    /** [UpdateState.Available], [UpdateState.Downloading] or [UpdateState.Stopped]; null closes it. */
    state: UpdateState?,
    current: String,
    onUpdate: (Updater.Release) -> Unit,
    onLater: () -> Unit,
    onCancel: () -> Unit,
) {
    // What it showed last goes on being drawn while it fades away.
    val last = remember { arrayOfNulls<UpdateState>(1) }
    if (state != null) last[0] = state
    val shown by animateFloatAsState(
        if (state != null) 1f else 0f, tween(if (animationsEnabled()) 220 else 0), label = "updatePopup",
    )
    val page = state ?: last[0].takeIf { shown > 0f } ?: return
    val open = state != null
    // An accidental tap beside the card must not abandon a download: that takes Cancel.
    val closable = open && page !is UpdateState.Downloading
    val later by rememberUpdatedState(onLater)

    BackHandler(enabled = open) { if (closable) later() }
    val focus = LocalFocusManager.current
    LaunchedEffect(open) { if (open) focus.clearFocus() }

    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
        Box(
            Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.62f))
                .pointerInput(closable) { detectTapGestures { if (closable) later() } },
        )
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding().padding(Space.xl),
            contentAlignment = Alignment.Center,
        ) {
            UpdateCard(
                page = page,
                current = current,
                short = maxHeight < 420.dp,
                onUpdate = { if (open) onUpdate(it) },
                onLater = { if (open) onLater() },
                onCancel = { if (open) onCancel() },
                modifier = Modifier.graphicsLayer {
                    scaleX = 0.94f + 0.06f * shown
                    scaleY = scaleX
                },
            )
        }
    }
}

@Composable
private fun UpdateCard(
    page: UpdateState,
    current: String,
    /** A phone on its side: the icon goes beside the title and the buttons beside each other. */
    short: Boolean,
    onUpdate: (Updater.Release) -> Unit,
    onLater: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
) {
    val release = when (page) {
        is UpdateState.Available -> page.release
        is UpdateState.Downloading -> page.release
        is UpdateState.Stopped -> page.release
        else -> return
    }
    val title = stringResource(
        when (page) {
            is UpdateState.Downloading -> R.string.update_downloading
            is UpdateState.Stopped -> page.why.title
            else -> R.string.update_available
        },
    )
    val surface = MaterialTheme.colorScheme.surface
    // A Surface and not a Box: it keeps a tap on the card from reaching the shade behind it.
    Surface(
        modifier = modifier.widthIn(max = if (short) 520.dp else 400.dp).fillMaxWidth()
            .softGlow(AppShapes.large, elevation = 24.dp)
            .semantics { paneTitle = title }
            .testTag(UPDATE_POPUP_TAG),
        shape = AppShapes.large,
        color = surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
    ) {
        Column(if (animationsEnabled()) Modifier.animateContentSize() else Modifier) {
            val scroll = rememberScrollState()
            Box(Modifier.weight(1f, fill = false)) {
                Column(
                    Modifier.verticalScroll(scroll),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    UpdateBand(page, title, from = current, to = release.version, short = short)
                    when (page) {
                        is UpdateState.Downloading -> UpdatePercent(page.percent)
                        is UpdateState.Stopped -> Text(
                            stringResource(page.why.message),
                            Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                        else -> UpdateNotes(release.notes)
                    }
                }
                // There is more to read: the text runs out under a soft edge, not a cut one.
                if (scroll.canScrollForward) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(32.dp).background(
                            Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface)),
                        ),
                    )
                }
            }
            val go = stringResource((page as? UpdateState.Stopped)?.why?.action ?: R.string.update_now)
            val buttons = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp)
            when {
                page is UpdateState.Downloading ->
                    QuietButton(stringResource(R.string.common_cancel), buttons, onCancel)
                // Side by side a large font would cut the words off.
                short && LocalDensity.current.fontScale <= 1.3f ->
                    Row(buttons, verticalAlignment = Alignment.CenterVertically) {
                        QuietButton(stringResource(R.string.update_later), Modifier.weight(1f), onLater)
                        GradientButton(go, { onUpdate(release) }, Modifier.weight(1f))
                    }
                else -> Column(buttons, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GradientButton(go, { onUpdate(release) })
                    QuietButton(stringResource(R.string.update_later), onClick = onLater)
                }
            }
        }
    }
}

/** The coloured top: the app's own icon in a ring, what is going on, and from which version to which. */
@Composable
private fun UpdateBand(page: UpdateState, title: String, from: String, to: String, short: Boolean) {
    val filled = when (page) {
        is UpdateState.Downloading -> page.percent / 100f
        is UpdateState.Stopped -> 0f
        else -> 1f
    }
    val band = Modifier.fillMaxWidth().background(AppGradients.counter).clipToBounds()
    if (short) {
        Row(
            band.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RingedIcon(filled, Modifier.size(60.dp))
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BandTitle(title, TextAlign.Start)
                Versions(from, to)
            }
        }
    } else {
        Column(
            band.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RingedIcon(filled, Modifier.size(84.dp))
            Spacer(Modifier.height(16.dp))
            BandTitle(title, TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Versions(from, to)
        }
    }
}

@Composable
private fun BandTitle(title: String, align: TextAlign) {
    Text(
        title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        textAlign = align,
    )
}

/** "1.213 → 1.214". Three pieces and not one text, so that Arabic turns the arrow round with them. */
@Composable
private fun Versions(from: String, to: String) {
    val spoken = stringResource(R.string.update_versions, to, from)
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.24f))
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(from, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
        Icon(
            Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null,
            tint = Color.White, modifier = Modifier.size(16.dp),
        )
        Text(
            to, style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold, color = Color.White,
        )
    }
}

/** The app icon with a ring round it that fills while the update comes down. */
@Composable
private fun RingedIcon(filled: Float, modifier: Modifier) {
    val context = LocalContext.current
    val iconRes = remember { AppIcons.current(context).previewRes }
    val sweep by animateFloatAsState(filled, tween(if (animationsEnabled()) 300 else 0), label = "updateRing")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            // The breathing rings of the block screen, standing still. They reach out over the band.
            for (radius in listOf(64, 96, 132)) drawCircle(Color.White.copy(alpha = 0.05f), radius.dp.toPx())
            val stroke = 4.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = 0.28f), 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            drawArc(
                Color.White, -90f, 360f * sweep, false, topLeft, arc,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Image(
            painterResource(iconRes), contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(8.dp).clip(CircleShape),
        )
    }
}

@Composable
private fun UpdatePercent(percent: Int) {
    Text(
        stringResource(R.string.update_percent, percent),
        Modifier.padding(top = 20.dp).semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(percent / 100f, 0f..1f)
        },
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.Bold,
    )
}

/** What the new version brings. Release notes are written in English, whatever the app's language. */
@Composable
private fun UpdateNotes(raw: String) {
    val notes = remember(raw) { updateNotes(raw) }
    if (notes.isEmpty()) return
    EnglishOnly {
        Column(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            notes.forEach { note ->
                Row {
                    if (note.point) {
                        Box(
                            Modifier.padding(top = 8.dp).size(8.dp).clip(CircleShape)
                                .background(AppGradients.accent),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(parseBold(note.text), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun QuietButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TextButton(onClick, modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
