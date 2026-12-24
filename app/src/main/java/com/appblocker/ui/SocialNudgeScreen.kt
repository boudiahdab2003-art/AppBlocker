package com.appblocker.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appblocker.R
import com.appblocker.data.AppIcons
import com.appblocker.data.SocialNudge
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.pageWidth

/**
 * **Profile ▸ Appearance ▸ Time check-ins** (invariant 134, [SocialNudge]): on or off, after how many
 * minutes, and a picture of the card itself so it is clear what will slide in. It was a card on the
 * Blocking tab until 1.214: not important enough for the main page.
 *
 * Outside Strict Mode, like the black & white screen above it: a reminder, not a block. The preview
 * mirrors `service/SocialNudgeBanner` — the same navy, the same blue-violet ring and bar — and takes
 * its number from the chosen chip, so changing the minutes changes the picture.
 */
@Composable
internal fun SocialNudgeScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        EditorTopBar(title = stringResource(R.string.nudge_card_title), onBack = onBack)
        Column(
            Modifier.pageWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        ) { SocialNudgeSettings() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SocialNudgeSettings() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(SocialNudge.enabled(context)) }
    var minutes by remember { mutableIntStateOf(SocialNudge.minutes(context)) }
    val shape = RoundedCornerShape(20.dp)

    Column(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (on) Brush.linearGradient(listOf(AppGradients.AccentStart.copy(alpha = 0.55f), AppGradients.AccentEnd.copy(alpha = 0.55f)))
                else SolidColor(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                shape,
            )
            .padding(16.dp),
    ) {
        Row(
            Modifier.toggleable(value = on, role = Role.Switch) {
                on = it
                SocialNudge.setEnabled(context, it)
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(
                    if (on) AppGradients.accent
                    else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Timer, contentDescription = null,
                    tint = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (on) R.string.profile_status_on else R.string.profile_status_off),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (on) stringResource(R.string.nudge_card_on, minutes)
                    else stringResource(R.string.nudge_page_off),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            SwitchLook(on)
        }

        AnimatedVisibility(on) {
            Column {
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.nudge_card_after),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SocialNudge.CHOICES.forEach { m ->
                        MinuteChip(stringResource(R.string.nudge_minutes_chip, m), selected = m == minutes) {
                            minutes = m
                            SocialNudge.setMinutes(context, m)
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    stringResource(R.string.nudge_card_preview),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                NudgePreview(minutes)
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.nudge_card_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
private fun MinuteChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val textColor by animateColorAsState(
        if (selected) Color.White else MaterialTheme.colorScheme.onSurface, label = "chipText",
    )
    Box(
        Modifier.heightIn(min = 40.dp).clip(CircleShape)
            .background(
                if (selected) AppGradients.accent
                else SolidColor(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
        )
    }
}

/** A still of the card the watcher draws, in its colours, with this app's own icon in the ring. */
@Composable
private fun NudgePreview(minutes: Int) {
    val context = LocalContext.current
    val iconRes = remember { AppIcons.current(context).previewRes }
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(PreviewCard)
            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(50.dp).clip(CircleShape).background(AppGradients.accent),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painterResource(iconRes), contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(PreviewIconBg),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.nudge_kicker).uppercase(),
                    color = PreviewKicker, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                )
                Text(
                    stringResource(R.string.nudge_title_social, minutes),
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                )
                Text(stringResource(R.string.nudge_sub_1), color = PreviewSubtitle, fontSize = 13.5.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
            Box(Modifier.fillMaxWidth(0.62f).height(3.dp).clip(CircleShape).background(AppGradients.accent))
        }
    }
}

// The card's own colours (service/SocialNudgeBanner), so the picture is the thing.
private val PreviewCard = Color(0xF516192A)
private val PreviewIconBg = Color(0xFF222633)
private val PreviewKicker = Color(0xFF9DB6FF)
private val PreviewSubtitle = Color(0xFFB4BCC8)
