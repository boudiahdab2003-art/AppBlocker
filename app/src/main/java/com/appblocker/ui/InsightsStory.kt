package com.appblocker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appblocker.R
import com.appblocker.data.Reclaimed
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.softGlow
import kotlin.math.abs

/**
 * **Insights, "Your day in words"** (invariant 121). 29 Nov 2026, his ask "design the profile page
 * and insights also"; three directions drawn side by side, he picked A. The old hero led with
 * "632% vs your 7-day average" — a percentage that reads like a telling-off and says nothing a
 * person can act on. This one says how the day went in a sentence, then what was WON.
 */
internal enum class Versus { MORE, LESS, SAME }

/** Pure: his usual day — the average of the days before today that have any use at all (a zero is
 *  more often a day before the app was installed than a day without the phone). Null with none. */
internal fun usualDayMinutes(weekly: IntArray): Int? {
    val before = weekly.dropLast(1).filter { it > 0 }
    return if (before.isEmpty()) null else before.sum() / before.size
}

/** Pure: how [now] compares with [usual], with [sameWithin] minutes either side counting as "about the same". */
internal fun versus(now: Int, usual: Int, sameWithin: Int): Versus = when {
    abs(now - usual) < sameWithin -> Versus.SAME
    now > usual -> Versus.MORE
    else -> Versus.LESS
}

/** A day within ten minutes of the usual one is "about the same"; a week, within half an hour. */
internal const val SAME_DAY_MIN = 10
internal const val SAME_WEEK_MIN = 30

@Composable
internal fun StoryHero(tab: Int, state: InsightsState) {
    val clock = rememberPhoneClock()
    val kicker = stringResource(
        when (tab) {
            0 -> R.string.insights_kicker_today
            1 -> R.string.insights_kicker_week
            else -> R.string.insights_kicker_trend
        },
    )
    val minutes = when (tab) {
        0 -> state.screenMinutes
        1 -> state.weekMinutes
        else -> state.monthAvg
    }
    val lines = buildList {
        when (tab) {
            0 -> {
                usualDayMinutes(state.weekly)?.let { usual ->
                    val diff = InsightsViewModel.fmt(abs(state.screenMinutes - usual))
                    add(
                        when (versus(state.screenMinutes, usual, SAME_DAY_MIN)) {
                            Versus.MORE -> stringResource(R.string.insights_more_than_usual, diff)
                            Versus.LESS -> stringResource(R.string.insights_less_than_usual, diff)
                            Versus.SAME -> stringResource(R.string.insights_same_as_usual)
                        },
                    )
                }
                val peak = state.hourly.indices.maxByOrNull { state.hourly[it] }
                if (peak != null && state.hourly[peak] > 0) {
                    add(stringResource(R.string.insights_busiest_hour, hourSpan(clock, peak)))
                }
            }
            1 -> if (state.lastWeekMin > 0) {
                val diff = InsightsViewModel.fmt(abs(state.thisWeekMin - state.lastWeekMin))
                add(
                    when (versus(state.thisWeekMin, state.lastWeekMin, SAME_WEEK_MIN)) {
                        Versus.MORE -> stringResource(R.string.insights_more_than_last_week, diff)
                        Versus.LESS -> stringResource(R.string.insights_less_than_last_week, diff)
                        Versus.SAME -> stringResource(R.string.insights_same_as_last_week)
                    },
                )
            }
            else -> add(stringResource(R.string.insights_daily_average_30))
        }
    }
    Box(
        Modifier.fillMaxWidth()
            .softGlow(RoundedCornerShape(26.dp), elevation = 12.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(AppGradients.accent),
    ) {
        Box(
            Modifier.size(170.dp).align(Alignment.TopEnd).offset(x = 56.dp, y = (-56).dp)
                .clip(CircleShape).background(Color.White.copy(alpha = 0.10f)),
        )
        Column(Modifier.padding(20.dp)) {
            Text(
                kicker.uppercase(), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp,
            )
            Text(
                InsightsViewModel.fmt(minutes), color = Color.White, fontSize = 46.sp, lineHeight = 52.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            if (lines.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    lines.joinToString("\n"), color = Color.White.copy(alpha = 0.95f),
                    fontSize = 17.sp, lineHeight = 24.sp,
                )
            }
        }
    }
}

/** "Today's wins": what the day's blocking saved, not what it cost. */
@Composable
internal fun TodaysWins(state: InsightsState) {
    Text(
        stringResource(R.string.insights_wins),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Win(Modifier.weight(1f), "🛡", state.attemptsTodayTotal.toString(), stringResource(R.string.insights_win_blocked))
        Win(
            Modifier.weight(1f), "⏳", InsightsViewModel.fmt(Reclaimed.minutes(state.attemptsTodayTotal)),
            stringResource(R.string.insights_win_back),
        )
        Win(Modifier.weight(1f), "🔒", InsightsViewModel.fmt(state.strictMinutes), stringResource(R.string.insights_win_strict))
    }
}

@Composable
private fun Win(modifier: Modifier, glyph: String, value: String, label: String) {
    Card(
        modifier,
        shape = AppShapes.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
            Text(glyph, fontSize = 20.sp)
            Spacer(Modifier.height(4.dp))
            Text(
                value, fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
            )
            Text(
                label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
            )
        }
    }
}
