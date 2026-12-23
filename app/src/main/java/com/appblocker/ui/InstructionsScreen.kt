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
                )
                Text(
                    "Every feature, explained in detail. Tap a topic to read it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 16.dp),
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

private val TOPICS = listOf(
    Topic(
        icon = Icons.Filled.Shield,
        title = "Getting started & protection",
        summary = "What powers the blocking, and how it protects itself.",
        paragraphs = listOf(
            "AppBlocker watches which app or page is on screen and covers it with a block " +
                "screen the moment something you've blocked appears. That needs two special " +
                "permissions, both requested in the setup wizard.",
        ),
        points = listOf(
            "Accessibility service" to
                "The engine. It's how the app sees which app is in front and reads the screen " +
                "for blocked words. What it reads never leaves your phone.",
            "Prevent uninstall (device admin)" to
                "Optional but recommended: it stops the app from being uninstalled in a weak " +
                "moment. Strict Mode asks for it when you start a session. Turning it off means " +
                "typing out a paragraph and then waiting ${UninstallUnlock.DELAY_LABEL}.",
            "Guard the off-switch" to
                "Shuts the settings pages that could switch blocking off, even with no Strict " +
                "session running. Lowering it takes the same paragraph and " +
                "${OffSwitchGuard.DELAY_LABEL}; after that you have " +
                "${OffSwitchGuard.WINDOW_LABEL} to do it. Profile ▸ Protection.",
            "If protection turns off" to
                "Some phones shut the engine down by themselves. If you gave the app the " +
                "computer permission it switches itself back on, usually within about two " +
                "minutes. Otherwise a banner appears in the app and a notification is posted, " +
                "so you can turn it back on. Profile ▸ Setup & permissions re-checks everything.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Block,
        title = "Quick Block",
        summary = "Your main on/off block list.",
        paragraphs = listOf(
            "Quick Block is one list of apps that are blocked whenever it's on. Edit the list " +
                "from the Blocking tab; opening any app on it shows the block screen instead.",
        ),
        points = listOf(
            "Sessions" to
                "Start a Timer (block for a set duration) or a Pomodoro (blocked focus rounds " +
                "with unblocked breaks) from the Quick Block card.",
            "Pause" to
                "Quick Block can be paused when no Strict session is running. Pausing also lifts " +
                "the websites that were auto-blocked with your apps. Anything you locked on the " +
                "Locks page stays blocked through the pause.",
            "Extra options" to
                "Block adult sites and in-app purchase popups, and auto-add newly installed apps " +
                "to the block list so a fresh install can't sidestep you.",
            "Websites come along" to
                "Blocking a popular social app also blocks its website and short links in " +
                "your browser automatically — YouTube → youtube.com and youtu.be, X → x.com " +
                "and t.co…",
            "Always blocked" to
                "Instagram, Grok and Mi Browser are blocked for good. There is no switch for " +
                "them, whatever Quick Block is doing.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Password,
        title = "Locks & \"I'm struggling\"",
        summary = "Shut one thing for days, or everything in one tap.",
        paragraphs = listOf(
            "A lock is Strict Mode for a single app or word. Everything else stays free to " +
                "change; the locked one can't be taken off your list until its time is up.",
        ),
        points = listOf(
            "Locking something" to
                "Blocking tab ▸ Locks. Pick a blocked app or word and a number of days. A lock " +
                "can be made longer, never shorter, and it holds while Quick Block is paused.",
            "\"I'm struggling. Lock it all now\"" to
                "The red button at the top of the Blocking tab. One tap locks your social media " +
                "apps and YouTube until 6:00 in the morning, for at least three hours. It asks " +
                "nothing and it can't be undone.",
            "What stays open" to
                "WhatsApp and your other messengers, calls, browsers and the AI apps.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Widgets,
        title = "Templates",
        summary = "One-tap presets for common situations.",
        paragraphs = listOf(
            "A template is a ready-made time schedule with its own set of apps — Social Detox, " +
                "Study, Sleep and friends. Tapping one adds it to your schedules and can switch " +
                "on matching extras, like blocking adult sites or in-app purchases.",
            "You can choose which apps a template covers before you use it; nothing changes " +
                "until you tap Save. Tapping it again later never takes away apps you have added " +
                "to that schedule while a Strict session runs.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Schedule,
        title = "Schedules",
        summary = "Five kinds of automatic, conditional blocking.",
        paragraphs = listOf(
            "A schedule blocks its chosen apps only while its condition is met — so the same " +
                "app can be free at lunch and blocked all evening. The five types:",
        ),
        points = listOf(
            "Time" to "Blocked during a daily time window, on the weekdays you pick.",
            "Daily limit" to
                "A minutes-per-day allowance; once it's used up, blocked till midnight.",
            "Open limit" to "A number of opens per day; past it, blocked till midnight.",
            "Wi-Fi" to "Blocked while you're on a chosen network (or any Wi-Fi).",
            "Location" to "Blocked within a radius of a place you pick (school, office…).",
        ),
    ),
    Topic(
        icon = Icons.Filled.Lock,
        title = "Strict Mode",
        summary = "The no-way-out commitment timer.",
        paragraphs = listOf(
            "Strict Mode is for when you don't trust future-you. Set a timer and every app on " +
                "your block list is blocked outright until it runs out — no stopping early, " +
                "that's the point.",
        ),
        points = listOf(
            "While it's active" to
                "You can add blocks but not remove them, and turning off the built-in adult " +
                "filter is locked. The Allowlist and daily-limit schedules can still be changed, " +
                "but everything on your block list stays blocked in both.",
            "Escape hatches sealed" to
                "The dangerous settings pages (accessibility, device admin, the app's own " +
                "App info) bounce you straight back out, and uninstalling is prevented.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Language,
        title = "Blocked words & websites",
        summary = "Word and site filtering, in your browser and beyond.",
        paragraphs = listOf(
            "Add words you never want to see under Blocking ▸ Blocked words. In your browser, a " +
                "word blocks the sites and searches that match it — it reads the address bar, " +
                "so a page that merely mentions the word doesn't trigger it. In every other " +
                "app (when \"block in every app\" is on), the word appearing on screen blocks " +
                "immediately.",
        ),
        points = listOf(
            "Six hours" to
                "The app a blocked word appeared in stays locked for six hours, your browser " +
                "included. A website you added yourself counts as a word. Only the website of an " +
                "app you blocked is gentler: just that page is covered.",
            "Apps that are never read" to
                "The phone app and Settings are always left alone. You can add others under " +
                "\"Skip these apps\", except browsers, social media, dating and AI apps.",
            "Adult filter" to
                "A built-in adult site list plus a word pack (English + Arabic) that works " +
                "everywhere, on by default. Turning either one off means typing out a paragraph " +
                "and then waiting seven days, and it is impossible during Strict Mode. The sites " +
                "are \"Porn sites blocking\" in the Quick Block editor, the words \"Adult content " +
                "pack\" under Blocked words.",
            "The danger hour" to
                "Three different adult words within half an hour close every browser for an " +
                "hour. Nothing else on the phone is touched.",
            "Sites it learns" to
                "A site where adult words came up in two different browsers is blocked from then " +
                "on. Search engines and AI assistants are never learned. The list is at the bottom " +
                "of Blocked words. A wrong one comes off there: type out the paragraph, wait seven " +
                "days, then tap the bin again within half an hour. Not during Strict Mode. Its " +
                "pages are still read for blocked words, and it isn't learned a second time.",
            "Unsupported browsers" to
                "Blocking a site needs the address bar, which AppBlocker can read in most " +
                "browsers but can't promise in all of them. So a browser it can't read is " +
                "always blocked outright — there's no switch — and can't be used as a loophole.",
            "Auto site blocking" to
                "Blocking a social app adds its domains and short links (fb.watch, redd.it, " +
                "pin.it, t.co…) without you typing anything.",
            "Family filter" to
                "Profile ▸ Family filter sets up a filter in the network itself, which keeps " +
                "working even while this app is not.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Block,
        title = "The block screen",
        summary = "What you see when something is blocked — and why.",
        paragraphs = listOf(
            "When a blocked app or page opens, a full-screen cover appears instantly. It " +
                "always tells you exactly why: which schedule (by name), which limit you hit, " +
                "Quick Block, Strict Mode, or the matched word.",
        ),
        points = listOf(
            "Minutes reclaimed" to
                "The big number counts every blocked attempt as roughly three minutes of " +
                "scrolling you didn't do.",
            "Honest counting" to
                "Each attempt is counted once — sitting on the block screen doesn't inflate " +
                "your stats.",
            "\"Got it\"" to
                "On a blocked app it takes you to your home screen. On a blocked page it goes one " +
                "page back; if the page is still there, a second tap goes to the home screen. If a " +
                "blocked word or an adult site was the reason, the browser itself is locked then.",
            "\"Talk to coach\"" to
                "Closes the block screen and opens the AI Coach, which knows what had just been " +
                "blocked: the app's name or the kind of thing, never the word or the address. " +
                "The button is only there while the coach is switched on.",
        ),
    ),
    Topic(
        icon = Icons.Filled.PlayCircle,
        title = "YouTube Shorts",
        summary = "Kill the Shorts feed, keep the rest of YouTube.",
        paragraphs = listOf(
            "With the Shorts option on (and Quick Block active), the Shorts player is " +
                "covered the moment it appears — in the YouTube app and at youtube.com/shorts " +
                "in your browser — while search, subscriptions and normal videos keep working. " +
                "Scroll out of Shorts and the cover lifts by itself.",
        ),
    ),
    Topic(
        icon = Icons.Filled.BarChart,
        title = "Insights: your numbers",
        summary = "Everything the Insights tab shows, view by view.",
        paragraphs = listOf(
            "The Insights tab needs Usage Access (a one-time system permission — the tab " +
                "prompts you, and the gear icon reopens that settings page). It has three " +
                "views: Day, Week and Trend (the last 30 days).",
        ),
        points = listOf(
            "Your day in words" to
                "The top card says how it is going in a sentence: your screen time for the view " +
                "and how that compares with your usual.",
            "Today's wins" to
                "On the Day view: how often something was blocked today, roughly how much time " +
                "that gave back, and how long Strict Mode ran.",
            "The activity chart" to
                "Tap or drag across the bars to inspect any hour (Day) or day (Week/Trend); " +
                "the busiest bar gets a \"peak\" badge, and Day/Week add a category breakdown " +
                "(Social media, Entertainment, Games…).",
            "Most used" to
                "Your top apps, straight under the chart. Tap one for its details. The AI Coach " +
                "and your goals come next, and Trend adds your biggest time-savers and biggest " +
                "increases.",
            "More details" to
                "Everything else is folded behind this button: how much of a 16-hour waking day " +
                "went to the phone, your busiest hour, a productive/distracting/neutral split, " +
                "weekdays against weekends, apps going up or down, a summary with a usage rating, " +
                "the most opened apps and every blocked attempt.",
            "Focus & distractions" to
                "Also under More details, on the Day view: your longest focus stretch and longest " +
                "continuous use, notifications (needs Notification access — tap the tile to grant " +
                "it), pickups and the mood check-in.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Flag,
        title = "Goals, mood & AI Coach",
        summary = "Set targets, track streaks, and get coached on your data.",
        paragraphs = listOf(
            "The AI Coach and your goals sit on the Insights tab, under your most used apps. " +
                "The mood check-in is at the end of the Day view, under More details.",
        ),
        points = listOf(
            "Three kinds of goal" to
                "Total screen time under X per day, one app under X per day, or fewer than " +
                "N unlocks per day. Each shows a live progress bar, a streak flame, and dots " +
                "for the last 7 days (hit or missed). You hit a goal by finishing the day " +
                "under its target.",
            "Enforce with a schedule" to
                "Turns a time goal into a real daily-limit schedule — the app then blocks " +
                "when the time is up instead of just reporting it.",
            "No editing" to
                "Remove a goal (this clears its history) and add it again.",
            "Mood check-in" to
                "Once a day, slide from \"Very distracted\" to \"In control\" and optionally " +
                "add a note. Your last week of moods feeds the coach's context.",
            "AI Coach" to
                "Writes short daily tips from your stats, goals and moods, and you can chat " +
                "with it. It is also told your clean counter (days, longest run and when you " +
                "relapsed), never your journal. It runs on Google's Gemini and works right out " +
                "of the box — nothing " +
                "to set up. \"New tips\" fetches a fresh take; when you're offline the coach " +
                "pauses and everything else in the app works normally.",
            "Switching the coach off" to
                "Profile ▸ Protection has a switch for it. Off, the coach sends nothing to Google and " +
                "its tips, chat, suggestions and block screen button are gone. Everything you " +
                "blocked stays blocked, so Strict Mode doesn't lock this switch. You can also have " +
                "the chat, and everything the coach remembers about you, deleted.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Timelapse,
        title = "Your counter & journal",
        summary = "How long it has been, and a page for every day.",
        paragraphs = listOf(
            "Both live in Profile under Recovery. The counter is the only number in the app " +
                "that is about you rather than about your phone, and the journal is the only " +
                "place in it you write in your own words.",
            "The journal never leaves this phone. The counter is kept here too, and the AI " +
                "Coach is told its numbers so it can help: days clean, your longest run and when " +
                "you relapsed. Neither is ever in a bug report or in the report your phone sends " +
                "about itself.",
        ),
        points = listOf(
            "Your counter" to
                "How long since your last relapse, in days, hours, minutes and seconds, " +
                "counting live while the screen is open. The number appears here and nowhere " +
                "else — no badge, no home-screen card.",
            "Starting it" to
                "“Start the count” begins from this moment. If you had already been " +
                "going a while, “I started earlier than now” lets you say when. You can " +
                "correct the start at any time from “Change the start time”; it records " +
                "nothing, it just fixes the date being counted from.",
            "When it happens" to
                "“It happened — start again” asks first, then records the day and " +
                "restarts from zero. “It happened earlier — pick when” dates it to " +
                "when it really was, which is usually the night before you admit it.",
            "Undo" to
                "For 24 hours after a reset there is an Undo button that puts everything back " +
                "exactly — the old start, the old record, and the date removed from the " +
                "history. It is there so one mis-tap can never cost you a long run.",
            "Your longest run" to
                "Shown quietly under the count once you are past a day, and only while it is " +
                "longer than the run you are on. On the day of a reset it is not shown at all.",
            "The journal" to
                "One page per calendar day. Today is the card at the top; every day you have " +
                "written on is listed underneath, newest first, with a small red dot on the " +
                "days a reset was recorded. The calendar button opens any date, so a day you " +
                "missed can still be written about later.",
            "The four headings" to
                "What happened · What set it off · What helped · Tomorrow. Tapping " +
                "one drops that heading into the page without touching what you have already " +
                "written. They are optional — the page is yours to use however you like.",
            "Saving and deleting" to
                "It saves as you type and again when you leave the page, so nothing is lost if " +
                "the phone dies mid-sentence. Empty a day completely and the day is removed " +
                "instead of sitting in the list as a date with nothing on it. Entries are kept " +
                "forever — unlike the mood check-in, nothing here is ever pruned.",
        ),
    ),
    Topic(
        icon = Icons.Filled.SystemUpdate,
        title = "Updates",
        summary = "How new versions reach you.",
        paragraphs = listOf(
            "The app updates itself: it checks its GitHub releases, and when a new version " +
                "exists you get a prompt (or tap the version row in Profile to check " +
                "manually). Blocking simply carries on afterwards; there is nothing to switch " +
                "back on.",
            "With Profile ▸ Update automatically on, new versions install by themselves on " +
                "Wi-Fi.",
        ),
    ),
    Topic(
        icon = Icons.Filled.Palette,
        title = "Make it yours",
        summary = "Icon, theme, a grey screen and gentle reminders.",
        paragraphs = listOf(
            "Profile ▸ Appearance lets you pick the app's launcher icon (six styles — the " +
                "block screen shows the same icon you picked) and choose light, dark or " +
                "system theme. You can also set your name so the app greets you properly.",
        ),
        points = listOf(
            "Black & white screen" to
                "Profile ▸ Appearance turns the whole phone grey, so apps lose some of their pull. " +
                "Switch it on and off whenever you like.",
            "Time check-ins" to
                "After 15 minutes of social media or YouTube in one go a small card slides in at " +
                "the top, and again every 10 minutes. It only reminds you; it never blocks. The " +
                "card for it is on the Blocking tab.",
        ),
    ),
)
