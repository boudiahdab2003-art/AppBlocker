package com.appblocker.ui

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.pageWidth
import com.appblocker.ui.theme.softGlow
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import com.appblocker.R

@Composable
fun InsightsScreen(
    onOpenCoach: () -> Unit = {},
    onNewGoalSchedule: () -> Unit = {},
    vm: InsightsViewModel = viewModel(),
) {
    val state by vm.state.collectAsState()
    val coach by vm.coach.collectAsState()
    val coachOn = coachOn()
    val context = LocalContext.current
    val clock = rememberPhoneClock()
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 Day, 1 Week, 2 Trend
    var showMood by remember { mutableStateOf(false) }
    // The fold (invariant 121): closed by default, remembered across tab switches and rotation.
    var moreDetails by rememberSaveable { mutableStateOf(false) }

    // Rebuild the stats every time the tab is opened, and every time he comes back to it from another
    // app: the page stayed on the numbers from before, with "today" still being yesterday next morning.
    val tick = resumeTick()
    LaunchedEffect(tick) { if (tick > 0) vm.refresh() }

    LazyColumn(Modifier.fillMaxHeight().pageWidth().padding(horizontal = 20.dp)) {
        item {
            Spacer(Modifier.padding(top = 14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { openUsageAccessSettings(context) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.insights_settings),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.insights_title), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.weight(1f))
                Spacer(Modifier.size(36.dp))
            }
            Spacer(Modifier.padding(top = 16.dp))
            SegmentedTabs(tab) { tab = it }
            Spacer(Modifier.padding(top = 8.dp))
        }

        if (!state.usageAccess) {
            item { UsageAccessCard(context); Spacer(Modifier.padding(top = 8.dp)) }
        }

        // "Your day in words" (invariant 121, his pick of three drawn directions): how the day went
        // in a sentence, instead of a percentage against an average.
        item {
            Spacer(Modifier.padding(top = 8.dp))
            StoryHero(tab, state)
            Spacer(Modifier.padding(top = 20.dp))
        }

        // What the day's blocking won, not what it cost.
        if (tab == 0) {
            item {
                TodaysWins(state)
                Spacer(Modifier.padding(top = 24.dp))
            }
        }

        // Activity: the interactive chart + category split in one designed card.
        item {
            Column(
                Modifier.fillMaxWidth()
                    .softGlow(RoundedCornerShape(20.dp), elevation = 4.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                        RoundedCornerShape(20.dp),
                    )
                    .padding(16.dp),
            ) {
                when (tab) {
                    0 -> BarChart(values = state.hourly, maxMinutes = 60,
                        bottomLabels = listOf(0, 6, 12, 18, 23).map { clock.onAxis(it) },
                        yLabels = listOf("1h", "30m", "0s"),
                        readoutLabel = { clock.ofHour(it) })
                    1 -> {
                        val cap = chartCap(state.weekly)
                        BarChart(values = state.weekly, maxMinutes = cap,
                            bottomLabels = (0..6).map { weekdayLabel(daysAgo = 6 - it, short = false, clock.locale) },
                            yLabels = listOf("${cap / 60}h", "${cap / 120}h", "0s"),
                            readoutLabel = { weekdayLabel(daysAgo = 6 - it, short = true, clock.locale) })
                    }
                    else -> {
                        val cap = chartCap(state.monthly)
                        val n = state.monthly.size
                        BarChart(values = state.monthly, maxMinutes = cap,
                            bottomLabels = listOf("30d", "20d", "10d", "today"),
                            yLabels = listOf("${cap / 60}h", "${cap / 120}h", "0s"),
                            readoutLabel = { dateLabel(n - 1 - it, clock.locale) })
                    }
                }
                if (tab != 2 && state.categories.isNotEmpty()) {
                    Spacer(Modifier.padding(top = 16.dp))
                    CategoryBreakdown(state.categories)
                }
            }
            Spacer(Modifier.padding(top = 24.dp))
        }

        // Where the time went: most used apps, straight under the chart.
        item {
            SectionCard(stringResource(R.string.insights_most_used), icon = Icons.Filled.BarChart) {
                if (state.topApps.isEmpty()) {
                    Text(
                        stringResource(
                            if (state.usageAccess) R.string.insights_no_usage
                            else R.string.insights_needs_usage_access,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    StatRows(state.topApps, vm)
                }
            }
            Spacer(Modifier.padding(top = 24.dp))
        }

        // AI Coach: Gemini's daily read of the numbers above.
        if (coachOn) {
            item {
                CoachCard(coach, state.goals.map { it.goal.label() },
                    onNewTips = { vm.newTips() }, onChat = onOpenCoach)
                Spacer(Modifier.padding(top = 24.dp))
            }
        }

        // Goals: measurable daily targets, tracked live with hit/miss history.
        item {
            GoalsCard(
                goals = state.goals,
                onAddGoal = { vm.addGoal(it) },
                onRemoveGoal = { vm.removeGoal(it) },
                onEnforce = onNewGoalSchedule,
                onOpenCoach = onOpenCoach.takeIf { coachOn },
            )
            Spacer(Modifier.padding(top = 24.dp))
        }

        // Trend podiums: apps that lost / gained the most time vs last week. They ARE the Trend
        // tab, so they stay out of the fold below.
        if (tab == 2 && state.biggestDrops.isNotEmpty()) {
            item {
                SectionCard(
                    stringResource(R.string.insights_savers),
                    stringResource(R.string.insights_savers_body),
                    icon = Icons.AutoMirrored.Filled.TrendingDown) {
                    StatRows(state.biggestDrops, vm)
                }
                Spacer(Modifier.padding(top = 24.dp))
            }
        }
        if (tab == 2 && state.biggestIncreases.isNotEmpty()) {
            item {
                SectionCard(
                    stringResource(R.string.insights_increase),
                    stringResource(R.string.insights_increase_body),
                    icon = Icons.AutoMirrored.Filled.TrendingUp) {
                    StatRows(state.biggestIncreases, vm)
                }
                Spacer(Modifier.padding(top = 24.dp))
            }
        }

        // Everything else folds away (invariant 121): the page was about sixteen sections, several
        // of them saying the same thing twice. Nothing is gone — one tap opens it.
        item {
            MoreDetailsToggle(open = moreDetails) { moreDetails = !moreDetails }
            Spacer(Modifier.padding(top = 24.dp))
        }

        if (moreDetails) {
            // Balance: screen time as a share of a 16h waking day.
            if (state.usageAccess) {
                item {
                    BalanceCard(tab, state)
                    Spacer(Modifier.padding(top = 24.dp))
                }
            }

            // Peak time (Day): the busiest hour of the day, as a labelled range.
            if (tab == 0 && state.usageAccess && (state.hourly.maxOrNull() ?: 0) > 0) {
                item {
                    PeakTimeCard(state)
                    Spacer(Modifier.padding(top = 24.dp))
                }
            }

            // Usage (Day): a Productive / Distracting / Neutral split of today's screen time.
            if (tab == 0 && state.categories.isNotEmpty()) {
                item {
                    UsageRollupCard(state)
                    Spacer(Modifier.padding(top = 24.dp))
                }
            }

            // Patterns: weekday vs weekend
            if (state.usageAccess && (state.weekdayAvg > 0 || state.weekendAvg > 0)) {
                item { PatternsCard(state); Spacer(Modifier.padding(top = 24.dp)) }
            }

            // Trending apps (week over week)
            if (state.appTrends.isNotEmpty()) {
                item {
                    SectionCard(
                        stringResource(R.string.insights_trending),
                        stringResource(R.string.insights_trending_body),
                        icon = Icons.AutoMirrored.Filled.TrendingUp) {
                        StatRows(state.appTrends, vm)
                    }
                    Spacer(Modifier.padding(top = 24.dp))
                }
            }

            // Summary statistics (derived from today + the last-7-days array)
            if (state.usageAccess && state.weekly.any { it > 0 }) {
                item {
                    SummaryStats(state)
                    Spacer(Modifier.padding(top = 24.dp))
                }
            }

            // Most opened apps (launch counts)
            if (state.topOpens.isNotEmpty()) {
                item {
                    SectionCard(stringResource(R.string.insights_most_opened),
                        "${state.totalOpens} app opens today · tap an app for details",
                        icon = Icons.Filled.TouchApp) {
                        StatRows(state.topOpens, vm)
                    }
                    Spacer(Modifier.padding(top = 24.dp))
                }
            }

            // Blocked-app attempts
            item {
                SectionCard(stringResource(R.string.insights_blocked_opens), icon = Icons.Filled.Block) {
                    if (state.attempts.isEmpty()) {
                        Text(stringResource(R.string.insights_no_blocks), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp))
                    } else {
                        // Headline: what AppBlocker caught, without reading every row.
                        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${state.attemptsTodayTotal}× today",
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary)
                            Text(" · ${state.attemptsAllTotal}× all time",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        InsetDivider()
                        StatRows(state.attempts, vm)
                    }
                }
            }

            // Focus + Distractions tiles + Mood check-in close out the page (Day).
            if (tab == 0 && state.usageAccess) {
                item {
                    Spacer(Modifier.padding(top = 24.dp))
                    Text(stringResource(R.string.insights_focus), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        StatTile(
                            stringResource(R.string.insights_longest_focus),
                            InsightsViewModel.fmt(state.longestFocusMin),
                            Icons.Filled.CenterFocusStrong, Modifier.weight(1f))
                        StatTile(
                            stringResource(R.string.insights_continuous_use),
                            InsightsViewModel.fmt(state.continuousUseMin),
                            Icons.Filled.Smartphone, Modifier.weight(1f))
                    }
                    Spacer(Modifier.padding(top = 24.dp))

                    Text(stringResource(R.string.insights_distractions), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        StatTile(
                            stringResource(R.string.insights_notifications),
                            if (state.notificationAccess) "${state.notificationsToday}×" else "—",
                            Icons.Filled.Notifications, Modifier.weight(1f),
                            onClick = if (state.notificationAccess) null else {
                                { openNotificationAccess(context) }
                            },
                        )
                        StatTile(
                            stringResource(R.string.insights_pickups),
                            "${state.unlocksToday}×",
                            Icons.Filled.PhoneAndroid, Modifier.weight(1f))
                    }
                    Spacer(Modifier.padding(top = 24.dp))

                    MoodCard(state) { showMood = true }
                }
            }
        }
        item { Spacer(Modifier.padding(top = 24.dp)) }
    }

    val detail by vm.detail.collectAsState()
    detail?.let { AppDetailSheet(it, onDismiss = vm::clearDetail) }

    if (showMood) {
        MoodSheet(
            initialRating = state.moodRating,
            initialNote = state.moodNote,
            onSave = { rating, note -> vm.saveMood(rating, note); showMood = false },
            onDismiss = { showMood = false },
        )
    }

}


/** "More details" / "Fewer details": opens and closes the sections folded under the main story
 *  (invariant 121). */
@Composable
private fun MoreDetailsToggle(open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(if (open) R.string.insights_fewer_details else R.string.insights_more_details),
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null, tint = MaterialTheme.colorScheme.primary,
        )
    }
}
