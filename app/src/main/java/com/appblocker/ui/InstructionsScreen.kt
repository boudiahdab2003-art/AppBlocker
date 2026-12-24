package com.appblocker.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Timelapse
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appblocker.data.OffSwitchGuard
import com.appblocker.data.UninstallUnlock
import com.appblocker.ui.theme.AppGradients

/** One help topic: a title + one-line summary, opening as a full page of intro prose
 *  followed by titled point cards. */
private data class Topic(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val paragraphs: List<String>,
    val points: List<Pair<String, String>> = emptyList(),
)

/** Profile ▸ Instructions: an index of topics; each opens as its own full page. */
@Composable
fun InstructionsScreen(onBack: () -> Unit) {
    var openTopic by rememberSaveable { mutableStateOf<Int?>(null) }
    // System back walks topic → index → Profile. Composed inside the overlay, this handler
    // registers after AppRoot's close-overlay one, so it wins while a topic is open.
    BackHandler(enabled = openTopic != null) { openTopic = null }

    AnimatedContent(
        targetState = openTopic,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut()
            } else {
                fadeIn() togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
            }
        },
        label = "topic",
    ) { open ->
        if (open == null) {
            TopicIndex(onBack = onBack, onOpen = { openTopic = it })
        } else {
            TopicPage(TOPICS[open], onBack = { openTopic = null })
        }
    }
}

@Composable
private fun TopicIndex(onBack: () -> Unit, onOpen: (Int) -> Unit) {
    // No Scaffold here, so pad the system bars ourselves (edge-to-edge is forced on Android 15+).
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        EditorTopBar(title = "Instructions", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                Text(
                    "How AppBlocker works",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
            items(TOPICS.size) { i ->
                TopicRow(TOPICS[i]) { onOpen(i) }
                Spacer(Modifier.padding(top = 12.dp))
            }
        }
    }
}

@Composable
private fun TopicRow(topic: Topic, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(AppGradients.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(topic.icon, contentDescription = null, tint = Color.White,
                modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(topic.title, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(topic.summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TopicPage(topic: Topic, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        EditorTopBar(title = topic.title, onBack = onBack)
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            item {
                // Hero: big badge + the summary as a lead-in line.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(16.dp))
                            .background(AppGradients.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(topic.icon, contentDescription = null, tint = Color.White,
                            modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(topic.summary, style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(topic.paragraphs.size) { i ->
                Text(
                    topic.paragraphs[i],
                    style = MaterialTheme.typography.bodyLarge,
                    lineHeight = 26.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 18.dp),
                )
            }
            items(topic.points.size) { i ->
                PointCard(
                    title = topic.points[i].first,
                    body = topic.points[i].second,
                    modifier = Modifier.padding(top = if (i == 0) 18.dp else 10.dp),
                )
            }
            item { Spacer(Modifier.padding(top = 28.dp)) }
        }
    }
}

/** One titled point on a topic page, in the app's card language. */
@Composable
private fun PointCard(title: String, body: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(AppGradients.accent)
            )
            Spacer(Modifier.width(9.dp))
            Text(title, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 21.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/**
 * Short on purpose: what a feature does and what it costs to undo it, in a sentence or two. The rest
 * is seen by using it. [com.appblocker.GuidanceLengthTest] keeps it that way.
 */
private val TOPICS = listOf(
    Topic(
        icon = Icons.Filled.Shield,
        title = "Getting started & protection",
        summary = "How blocking works and protects itself.",
        paragraphs = listOf("AppBlocker sees which app or page is open and covers it when it is on your list."),
        points = listOf(
            "Accessibility" to
                "The engine. It reads the screen for blocked words. What it reads never leaves your phone.",
            "Prevent uninstall" to
                "AppBlocker can't be uninstalled in a weak moment. Turning this off takes a typed " +
                "paragraph and ${UninstallUnlock.DELAY_LABEL}.",
            "Guard the off-switch" to
                "Closes the settings pages that could switch blocking off. Turning it off takes the " +
                "paragraph and ${OffSwitchGuard.DELAY_LABEL}; then you have ${OffSwitchGuard.WINDOW_LABEL} to do it.",
            "If blocking stops" to
                "Some phones shut AppBlocker down. With the computer permission it comes back by itself, " +
                "usually within two minutes. Otherwise a notification tells you.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Block,
        title = "Quick Block",
        summary = "Your main block list.",
        paragraphs = listOf("The apps on this list are blocked while Quick Block is on."),
        points = listOf(
            "Timer & Pomodoro" to "Block for a set time, or in focus rounds with breaks.",
            "Pause" to
                "Possible while no Strict Mode runs. What you locked on the Locks page stays blocked.",
            "Extra options" to "Block adult sites, in-app purchases and every new app you install.",
            "Websites come along" to "Blocking a social app also blocks its website and short links.",
            "Always blocked" to "Instagram, Grok and Mi Browser. There is no switch for them.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Password,
        title = "Locks & \"I'm struggling\"",
        summary = "Lock one thing for days, or everything in one tap.",
        paragraphs = listOf("A lock is Strict Mode for a single app or word."),
        points = listOf(
            "Locking something" to
                "Blocking tab ▸ Locks: pick an app or word and the number of days. A lock can be made " +
                "longer, never shorter.",
            "\"I'm struggling. Lock it all now\"" to
                "One tap locks your social media apps and YouTube until 6:00 in the morning, for at " +
                "least three hours. It can't be undone.",
            "What stays open" to "WhatsApp and other messengers, calls, browsers and AI apps.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Widgets,
        title = "Templates",
        summary = "Ready-made schedules.",
        paragraphs = listOf(
            "Social Detox, Study, Sleep and more, each with its own apps. Nothing changes until you tap Save.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Schedule,
        title = "Schedules",
        summary = "Blocking at certain times or places.",
        paragraphs = listOf("A schedule blocks its apps only while its condition is met."),
        points = listOf(
            "Time" to "In a daily time window, on the weekdays you pick.",
            "Daily limit" to "After so many minutes a day, blocked until midnight.",
            "Open limit" to "After so many opens a day, blocked until midnight.",
            "Wi-Fi" to "While you're on a chosen network, or on any Wi-Fi.",
            "Location" to "Near a place you pick, like school or the office.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Lock,
        title = "Strict Mode",
        summary = "A timer you can't stop.",
        paragraphs = listOf("Everything on your block list stays blocked until the timer ends."),
        points = listOf(
            "While it runs" to
                "You can add blocks, not remove them. Allowlist and daily-limit schedules can still be " +
                "changed, but your block list stays blocked in both.",
            "No way round" to
                "The settings pages that could switch blocking off are closed, and AppBlocker can't be uninstalled.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Language,
        title = "Blocked words & websites",
        summary = "Filter words and sites, in browsers and apps.",
        paragraphs = listOf(
            "In a browser, a word blocks the sites and searches that match it. In other apps it blocks as " +
                "soon as it shows up on screen.",
        ),
        points = listOf(
            "Six hours" to
                "The app a blocked word appeared in stays locked for six hours, your browser included. " +
                "A website you added yourself counts as a word. The website of an app you blocked is only covered.",
            "Apps that are never read" to
                "The phone app and Settings. You can add others under \"Skip these apps\", but not " +
                "browsers, social media, dating or AI apps.",
            "Adult filter" to
                "A site list and a word pack in English and Arabic. Turning either one off takes a typed " +
                "paragraph and seven days. During Strict Mode it is impossible.",
            "The danger hour" to
                "Three different adult words within half an hour close every browser for an hour.",
            "Sites it learns" to
                "A site where adult words came up in two browsers is blocked from then on. The list is at " +
                "the bottom of Blocked words. Removing one takes the paragraph and seven days, then a tap " +
                "on the bin within half an hour.",
            "Unsupported browsers" to "A browser AppBlocker can't read is always blocked.",
            "Family filter" to
                "A filter in the network itself (Profile ▸ Family filter). It works even while this app does not.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Block,
        title = "The block screen",
        summary = "What you see when something is blocked.",
        paragraphs = listOf("It covers the app or page and tells you why."),
        points = listOf(
            "Minutes reclaimed" to "Each blocked attempt counts as about three minutes you didn't scroll.",
            "\"Got it\"" to
                "An app: back to your home screen. A page: one page back, and a second tap goes to the home screen.",
            "\"Talk to coach\"" to
                "Opens the AI Coach. It is told the app's name or the kind of thing, never the word or the address.",
        ),
    ),
    Topic(
        icon = Icons.Filled.PlayCircle,
        title = "YouTube Shorts",
        summary = "Blocks Shorts, keeps the rest of YouTube.",
        paragraphs = listOf(
            "With this option and Quick Block on, Shorts are covered in the app and in your browser. " +
                "Normal videos keep working.",
        ),
    ),
    Topic(
        icon = Icons.Filled.BarChart,
        title = "Insights: your numbers",
        summary = "What the Insights tab shows.",
        paragraphs = listOf("It needs Usage Access and has three views: Day, Week and Trend (30 days)."),
        points = listOf(
            "The chart" to "Tap or drag across the bars to look at an hour or a day.",
            "Most used" to "Your top apps. Tap one for its details.",
            "More details" to
                "Your busiest hour, productive and distracting time, blocked attempts, notifications, " +
                "pickups and the mood check-in.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Flag,
        title = "Goals, mood & AI Coach",
        summary = "Targets, streaks and a coach who knows your numbers.",
        paragraphs = listOf("All of it is on the Insights tab."),
        points = listOf(
            "Goals" to
                "For total screen time, one app, or unlocks per day. You reach one by finishing the day under it.",
            "Enforce with a schedule" to "Turns a time goal into a daily limit that really blocks.",
            "Mood check-in" to "Once a day, with a note if you like. The coach sees your last week.",
            "AI Coach" to
                "Daily tips and a chat, answered by Google's Gemini. It is told your screen time, goals, " +
                "moods and your counter, never your journal.",
            "Switching the coach off" to
                "Profile ▸ Protection. Nothing is sent to Google then, and what you blocked stays blocked. " +
                "You can also delete the chat and what it remembers about you.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Timelapse,
        title = "Your counter & journal",
        summary = "How long it has been, and a page for every day.",
        paragraphs = listOf(
            "Both are at the top of Profile. The journal never leaves this phone. The AI Coach is told the " +
                "counter's numbers. Neither is ever in a report.",
        ),
        points = listOf(
            "Starting it" to "“Start the count” begins now. “I started earlier than now” lets you say when.",
            "When it happens" to
                "“It happened — start again” records the day and starts from zero. “It happened earlier — " +
                "pick when” dates it to when it really was.",
            "Undo" to "For 24 hours after a reset, everything can be put back exactly.",
            "The journal" to "One page per day, saved as you type. The calendar opens any day.",
        ),
    ),
    Topic(
        icon = Icons.Filled.SystemUpdate,
        title = "Updates",
        summary = "How new versions reach you.",
        paragraphs = listOf(
            "You get a message when there is a new version. With Profile ▸ Update automatically on, it " +
                "installs by itself on Wi-Fi. Blocking carries on.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Palette,
        title = "Make it yours",
        summary = "Icon, theme, a grey screen and gentle reminders.",
        paragraphs = listOf("All of it is in Profile ▸ Appearance."),
        points = listOf(
            "Icon, theme and block screen" to "Pick the app's icon, light or dark, and how the block screen looks.",
            "Black & white screen" to "Turns the whole phone grey, so apps are less tempting.",
            "Time check-ins" to
                "A small card after 15 minutes of social media or YouTube, then every 10 minutes. It only " +
                "reminds you; it never blocks.",
        ),
    ),
)
