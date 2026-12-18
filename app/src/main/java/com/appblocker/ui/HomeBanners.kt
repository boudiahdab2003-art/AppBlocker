package com.appblocker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.GetApp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.appStatusColors

const val BANNER_SETUP_TAG = "banner_setup"
const val BANNER_STOPPED_TAG = "banner_stopped"
const val BANNER_PAUSED_TAG = "banner_paused"

@Composable
internal fun SetupBanner(missing: Int, onClick: () -> Unit) {
    val status = appStatusColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(status.warmContainer)
            .border(1.dp, status.warmBorder, AppShapes.card)
            .clickable(onClick = onClick)
            .padding(Space.lg)
            .testTag(BANNER_SETUP_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = status.warm,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.banner_finish_setup),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                pluralStringResource(R.plurals.banner_steps_left, missing, missing.toString()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = status.warm,
        )
    }
}

/**
 * **"Nothing will start AppBlocker again if the phone shuts it down."** Shown on the Blocking tab
 * while blocking is set up but Notification access is off (invariant 105).
 *
 * Not folded into [SetupBanner]: that one counts steps without which nothing blocks at all, and
 * this is a different promise — blocking works today, and the first force stop (an empty battery,
 * a battery mode, a cleaner) ends it until the app is opened by hand. Every long gap in his
 * reports had this switch off. A card of its own with the action on it, in the app's own colours
 * rather than the amber of an error: nothing is unprotected right now, and one tap fixes it.
 */
@Composable
internal fun NotifAccessBanner(
    onClick: () -> Unit,
    // Invariant 109: the same card names Autostart too, or both, whichever is off.
    title: String = stringResource(R.string.banner_notif_title),
    body: String = stringResource(R.string.banner_notif_body),
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(Brush.linearGradient(listOf(Color(0xFF1B2547), Color(0xFF2A1F4D))))
            .border(1.dp, Color.White.copy(alpha = 0.08f), AppShapes.card)
            .clickable(onClick = onClick)
            .padding(Space.lg),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(AppGradients.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.84f),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        GradientButton(text = stringResource(R.string.banner_notif_action), onClick = onClick)
    }
}

/**
 * **"It's switched on and it isn't running."** Shown on the Blocking tab whenever the watchdog
 * reports [com.appblocker.service.ProtectionState.STALLED].
 *
 * Distinct from [SetupBanner], which is about a permission that was never granted. This one is
 * about a permission that *is* granted over a watcher the phone has killed — the Second Space
 * failure — and the two need opposite advice, so they must never share a banner. Uses the
 * theme-aware [AppStatusColors.alert] palette so it stays distinct from amber and crisp in both
 * light and dark mode.
 */
@Composable
internal fun StoppedBanner(onClick: () -> Unit) {
    val status = appStatusColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(status.alertContainer)
            .border(1.dp, status.alertBorder, AppShapes.card)
            .clickable(onClick = onClick)
            .padding(Space.lg)
            .testTag(BANNER_STOPPED_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = status.alert,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.banner_stopped_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(R.string.banner_stopped_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = status.alert,
        )
    }
}

@Composable
internal fun UpdateBanner(version: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(AppGradients.accent)
            .clickable(onClick = onClick)
            .padding(Space.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.GetApp,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.banner_update_title, version),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                stringResource(R.string.banner_update_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f),
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White,
        )
    }
}

/** After an app update, all blocking waits for this tap. Calm warm amber = needs attention. */
@Composable
internal fun UpdatePausedBanner(onReactivate: () -> Unit) {
    val status = appStatusColors()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(status.warmContainer)
            .border(1.dp, status.warmBorder, AppShapes.card)
            .padding(Space.lg)
            .testTag(BANNER_PAUSED_TAG),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = status.warm,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.banner_paused_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(R.string.banner_paused_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(Space.md))
        GradientButton(text = stringResource(R.string.banner_reactivate), onClick = onReactivate)
    }
}

/**
 * The Blocking tab's header: the mark, the name, and the running countdown when there is one
 * ([remainingMillis] null when nothing is running).
 *
 * **It lives here, as one composable, so the rendering test can drive the real thing.** The row is
 * where the countdown bug actually showed itself — the pill's own formatter was only half of it.
 *
 * The arrangement is the fix and it is worth stating: a `Row` measures its **unweighted** children
 * first, so the title used to take its full intrinsic width and the pill was measured with
 * whatever was left. On a long session that squeeze wrapped the countdown onto two lines and
 * pushed it out of its own rounded shape. Now the title carries the weight and the pill does not,
 * which inverts who gives way — the volatile element keeps its intrinsic width, and the fixed
 * label truncates instead, which at ordinary font sizes it never has to.
 */
@Composable
internal fun HomeHeader(remainingMillis: Long?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        ShieldMark()
        Spacer(Modifier.width(10.dp))
        Text(
            "AppBlocker",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (remainingMillis != null) {
            Spacer(Modifier.width(8.dp))
            TimerPill(remainingMillis)
        }
    }
}

@Composable
internal fun ShieldMark() {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(AppGradients.accent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Shield,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun TimerPill(remainingMillis: Long) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Spacer(Modifier.width(8.dp))
        // Through the shared formatter, like every other countdown in the app. This one had its
        // own `"%02d:%02d"` and so never learnt about days: a 24-day session put 35507 minutes in
        // a pill the width of a word. maxLines is the belt to that braces — a countdown that
        // wraps does not just look wrong, it grows the pill and shoves the header out of shape.
        Text(
            fmtCountdown(remainingMillis, padMinutes = true),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
        )
    }
}
