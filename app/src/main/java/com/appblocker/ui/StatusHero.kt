package com.appblocker.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appblocker.R
import com.appblocker.data.CoachActions
import com.appblocker.data.QuickActions
import com.appblocker.data.SmartSuggestions
import com.appblocker.data.StrictSessions
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.softGlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * **What the Blocking tab says first** (invariant 120). 29 Nov 2026, his ask "start improve the
 * blocking page in the app design"; shown three directions side by side, he picked "Status first":
 * one big card that answers "am I protected right now?" in words, with the moves that make blocking
 * STRONGER as its big buttons, and pausing as small text. The old Quick Block card made "Stop" its
 * biggest button and described itself with unlabelled icons.
 */
internal sealed interface HeroState {
    /** Nothing to block yet. */
    data object Setup : HeroState

    data class Protected(
        val apps: Int,
        val words: Int,
        val adult: Boolean,
        val allowlist: Boolean,
        val allowed: Int,
    ) : HeroState

    /** Quick Block paused: its list is open. [apps] is 0 for an allowlist or a words-only list. */
    data class Paused(val apps: Int) : HeroState

    /** A Strict session is running; it overrides everything else on this card. */
    data class Strict(
        val remainingMs: Long,
        /** Allowlist mode keeps its pause during Strict (invariant 97): Strict blocks the list. */
        val canPauseAllowlist: Boolean,
    ) : HeroState

    /** A Timer or Pomodoro session. */
    data class Session(val label: String, val remainingMs: Long) : HeroState
}

/** Pure: which state the hero shows. Strict first, then a session, then Quick Block's own state. */
internal fun heroStateOf(
    configured: Boolean,
    paused: Boolean,
    strictRemainingMs: Long,
    sessionActive: Boolean,
    sessionLabel: String,
    sessionRemainingMs: Long,
    apps: Int,
    words: Int,
    adult: Boolean,
    allowlist: Boolean,
    allowed: Int,
): HeroState = when {
    strictRemainingMs > 0L -> HeroState.Strict(strictRemainingMs, canPauseAllowlist = allowlist && configured && !paused)
    sessionActive -> HeroState.Session(sessionLabel, sessionRemainingMs)
    !configured -> HeroState.Setup
    paused -> HeroState.Paused(if (allowlist) 0 else apps)
    else -> HeroState.Protected(apps, words, adult, allowlist, allowed)
}

/** Pure: Strict's length on the hero's button — an hour by day, two from the evening on (the same
 *  rule the suggestions use, invariant 117). */
internal fun heroStrictMinutes(hour: Int): Int =
    if (SmartSuggestions.isEvening(hour)) SmartSuggestions.STRICT_EVENING_MINUTES else SmartSuggestions.STRICT_DAY_MINUTES

/** Outlives the screen, so a tap on Strict always starts it. */
private val heroScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

private val PausedBrush = Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFE11D48)))
private val StrictBrush = Brush.linearGradient(listOf(Color(0xFF312E81), Color(0xFF6D28D9)))

@Composable
internal fun StatusHero(
    state: HeroState,
    onEdit: () -> Unit,
    onResume: () -> Unit,
    onPause: () -> Unit,
    onStopSession: () -> Unit,
    onTimer: () -> Unit,
    onPomodoro: () -> Unit,
) {
    val context = LocalContext.current
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val strictMinutes = heroStrictMinutes(hour)
    val startStrict: (Int) -> Unit = { minutes ->
        // Not the screen's scope: leaving the tab the moment after the tap would cancel it, and
        // Strict would silently never start (the suggestions card learnt this on 26 Nov).
        heroScope.launch {
            QuickActions.strict(context.applicationContext, minutes)
            // Read back, not worked out: "add an hour" on a running session ends an hour after that
            // session would have, and this used to name an hour from now.
            val endsAt = System.currentTimeMillis() + StrictSessions.remainingMs(context.applicationContext)
            Toast.makeText(
                context,
                context.getString(R.string.hero_strict_started, soonText(context, endsAt)),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    val brush = when (state) {
        is HeroState.Paused -> PausedBrush
        is HeroState.Strict -> StrictBrush
        else -> AppGradients.accent
    }
    val icon: ImageVector = when (state) {
        is HeroState.Paused -> Icons.Filled.PauseCircle
        is HeroState.Strict -> Icons.Filled.Lock
        is HeroState.Session -> Icons.Filled.Timer
        else -> Icons.Filled.Shield
    }
    val title = when (state) {
        HeroState.Setup -> stringResource(R.string.hero_setup_title)
        is HeroState.Protected -> stringResource(R.string.hero_protected_title)
        is HeroState.Paused -> stringResource(R.string.suggest_resume_title)
        is HeroState.Strict -> stringResource(R.string.hero_strict_title, soonText(context, System.currentTimeMillis() + state.remainingMs))
        is HeroState.Session -> "${state.label} ${fmtCountdown(state.remainingMs)}"
    }
    val body = when (state) {
        HeroState.Setup -> stringResource(R.string.hero_setup_body)
        is HeroState.Protected -> protectedBody(state)
        is HeroState.Paused -> if (state.apps > 0) {
            pluralStringResource(R.plurals.suggest_reason_resume_apps, state.apps, state.apps)
        } else {
            stringResource(R.string.suggest_reason_resume)
        }
        is HeroState.Strict -> stringResource(R.string.hero_strict_body)
        is HeroState.Session -> stringResource(R.string.hero_session_body)
    }

    Box(
        Modifier.fillMaxWidth()
            .softGlow(AppShapes.card, elevation = 14.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(brush)
            .clickable { onEdit() },
    ) {
        // A soft disc in the corner, so the card reads as lit rather than flat.
        Box(
            Modifier.size(180.dp).align(Alignment.TopEnd).offset(x = 60.dp, y = (-60).dp)
                .clip(CircleShape).background(Color.White.copy(alpha = 0.10f)),
        )
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    title, color = Color.White, fontSize = 26.sp, lineHeight = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(body, color = Color.White.copy(alpha = 0.92f), fontSize = 16.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(16.dp))
            when (state) {
                HeroState.Setup -> HeroPrimary(stringResource(R.string.quick_start), onEdit)
                is HeroState.Protected -> {
                    HeroPrimary(stringResource(R.string.suggest_btn_strict, CoachActions.lengthLabel(strictMinutes))) {
                        startStrict(strictMinutes)
                    }
                    Spacer(Modifier.height(10.dp))
                    HeroTimerRow(onTimer, onPomodoro)
                    HeroLink(stringResource(R.string.hero_pause), onPause)
                }
                is HeroState.Paused -> {
                    HeroPrimary(stringResource(R.string.suggest_btn_resume), onResume)
                    Spacer(Modifier.height(10.dp))
                    HeroTimerRow(onTimer, onPomodoro)
                }
                is HeroState.Strict -> {
                    HeroPrimary(stringResource(R.string.hero_strict_add, CoachActions.lengthLabel(60))) {
                        startStrict(60)
                    }
                    if (state.canPauseAllowlist) HeroLink(stringResource(R.string.hero_pause), onPause)
                }
                is HeroState.Session -> {
                    HeroPrimary(stringResource(R.string.suggest_btn_strict, CoachActions.lengthLabel(strictMinutes))) {
                        startStrict(strictMinutes)
                    }
                    HeroLink(stringResource(R.string.hero_stop_session), onStopSession)
                }
            }
        }
    }
}

@Composable
private fun protectedBody(s: HeroState.Protected): String {
    val parts = buildList {
        if (s.allowlist) {
            add(stringResource(R.string.quick_allowing, s.allowed.toString()))
        } else {
            if (s.apps > 0) add(pluralStringResource(R.plurals.hero_apps, s.apps, s.apps))
            if (s.words > 0) add(pluralStringResource(R.plurals.hero_words, s.words, s.words))
        }
        if (s.adult) add(stringResource(R.string.hero_adult))
    }
    return stringResource(R.string.hero_qb_on) + if (parts.isEmpty()) "" else "\n" + parts.joinToString(" · ")
}

@Composable
private fun HeroPrimary(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(25.dp))
            .background(Color.White).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color(0xFF2A35C9), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun HeroTimerRow(onTimer: () -> Unit, onPomodoro: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HeroSecondary(Modifier.weight(1f), "⏱ " + stringResource(R.string.timer), onTimer)
        HeroSecondary(Modifier.weight(1f), "🍅 " + stringResource(R.string.pomodoro), onPomodoro)
    }
}

@Composable
private fun HeroSecondary(modifier: Modifier, text: String, onClick: () -> Unit) {
    Box(
        modifier.height(46.dp).clip(RoundedCornerShape(23.dp))
            .background(Color.White.copy(alpha = 0.2f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

/** Pausing and stopping are still one tap — but small, at the edge, never the biggest button. */
@Composable
private fun HeroLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clickable(onClick = onClick).padding(vertical = 6.dp),
        color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.End,
    )
}
