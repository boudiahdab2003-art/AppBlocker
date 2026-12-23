package com.appblocker.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.appblocker.R
import com.appblocker.data.AiSuggestions
import com.appblocker.data.BlockerDatabase
import com.appblocker.data.CoachActions
import com.appblocker.data.InstalledAppsRepository
import com.appblocker.data.ItemLocks
import com.appblocker.data.LaunchCounter
import com.appblocker.data.PhoneClock
import com.appblocker.data.ScheduleType
import com.appblocker.data.SettingsStore
import com.appblocker.data.SmartSuggestions
import com.appblocker.data.SmartSuggestions.Action
import com.appblocker.data.StrictSessions
import com.appblocker.service.GrokBan
import com.appblocker.service.MiBrowserBan
import com.appblocker.service.InstagramBan
import com.appblocker.service.LowBatteryLock
import com.appblocker.service.UsageTracker
import com.appblocker.service.currentImePackage
import com.appblocker.service.findEssentialPackages
import com.appblocker.service.findRealBrowserPackages
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.softGlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * **"Suggestions for you"** — up to three one-tap buttons at the top of the Blocking tab, each with
 * the app's own logo and an emoji for what it does.
 *
 * **v2 (invariant 115). The verdict on v1 was "very very dumb"** — it suggested apps that are
 * needed, always "1 h", missed the real problem and didn't target social media. Now:
 *  - **the AI coach picks them** ([AiSuggestions]) from the week, the streak, the risky hours and
 *    what the coach has been told, with a real reason on each, refreshed every couple of hours;
 *  - **only distracting apps** are ever candidates ([SmartSuggestions.distracting]): social media,
 *    video, games and browsers — never a messenger, maps, banking, school or work;
 *  - while there is no fresh coach answer (offline, first open, quota) the rules stand in, now
 *    sized to the use instead of a flat hour.
 *
 * Still the v1 rules: **no undo** — a tap applies at once and nothing here removes anything — and
 * every action only ever makes blocking stronger ([CoachActions] / QuickActions).
 *
 * **v3 (invariant 117). "i didnt get any suggestions i havnt even seen them"** (29 Nov 2026): the
 * card drew NOTHING when it found nothing to suggest, and on his phone every distracting app was on
 * his list already, so it never once appeared. His pick, "Stronger moves": the card always shows.
 * With no app left it offers what still strengthens blocking ([SmartSuggestions.fallback]): turning
 * a paused Quick Block back on, Strict, a browser locked for the night — the coach picks among them
 * too — and when even those are spent it says he is protected, in words.
 */
@Composable
fun SuggestionsCard(
    resumeTick: Int,
    onOpenCoach: () -> Unit = {},
    /** Changes when Strict starts or ends or Quick Block is paused or resumed — taps on the status
     *  card above — so these rows follow at once instead of at the next five-minute look. */
    stateKey: Any? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Off (invariant 148), only the rules pick: nothing is asked, and nothing the coach picked before is shown.
    val coachOn = coachOn()
    val apps by InstalledAppsRepository.apps.collectAsState()
    var rows by remember { mutableStateOf<List<SuggestRow>>(emptyList()) }
    // Until the first read is in, nothing is known.
    var loaded by remember { mutableStateOf(false) }
    // What was tapped this visit, so the button says what it did instead of vanishing.
    val done = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(resumeTick, apps.size, stateKey, coachOn) {
        // Again every few minutes while the tab stays open: the night starts at 22:00 and today's
        // minutes keep growing, neither of which brings a resume. Only while the app is on screen —
        // a stopped activity keeps its composition, and this must not poll from behind.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val g = withContext(Dispatchers.IO) { gather(context) }
                val now = System.currentTimeMillis()
                val cached = AiSuggestions.cached(context)
                val fresh = cached != null && AiSuggestions.isFresh(cached.first, now)
                val fromCoach =
                    if (coachOn && cached != null && fresh) coachRows(cached.second, cached.first, g) else emptyList()
                rows = fromCoach.ifEmpty { g.ownRows }
                loaded = true
                AiSuggestions.noteShown(context, summary(rows, g))
                // Ask the coach when its answer is stale — not more than every half hour, so an
                // offline evening does not mean a request every five minutes. With no app left it is
                // still asked: it picks among the moves that need none (invariant 117).
                if (coachOn && !fresh && (g.candidates.isNotEmpty() || g.moves.offerable) &&
                    now - lastAiAttemptAt > AI_RETRY_MS
                ) {
                    lastAiAttemptAt = now
                    val raw = withContext(Dispatchers.IO) { AiSuggestions.refresh(context, g.candidates, g.moves) }
                    if (raw != null) {
                        val picked = coachRows(raw, System.currentTimeMillis(), g)
                        if (picked.isNotEmpty()) {
                            rows = picked
                            AiSuggestions.noteShown(context, summary(rows, g))
                        }
                    }
                }
                delay(REFRESH_MS)
            }
        }
    }
    if (!loaded) return
    val byPkg = apps.associateBy { it.packageName }
    val visible = rows.filter { r -> r.action.pkg == null || byPkg[r.action.pkg] != null }

    // A section of its own under the status card since invariant 120: a title, then one card per
    // suggestion — side by side, to swipe through, when there are several.
    // The "picked by your coach" line sits UNDER the title: beside it, the title broke over two lines.
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 10.dp)) {
        Text(
            stringResource(R.string.suggest_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
        )
        if (visible.any { it.fromCoach }) {
            Text(
                stringResource(R.string.suggest_by_coach),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    val rowFor: @Composable (SuggestRow) -> Unit = { r ->
        val app = r.action.pkg?.let { byPkg[it] }
        SuggestionRow(
            icon = app?.icon,
            glyph = glyphFor(r.action.type),
            title = r.title,
            reason = r.reason,
            button = done[r.key] ?: buttonFor(context, r.action),
            applied = r.key in done,
            onTap = {
                if (r.key in done) return@SuggestionRow
                done[r.key] = doneFor(context, r)
                // Not the screen's scope: leaving the tab the moment after the tap disposes
                // this card and cancels that scope, and the button would have said ✅ for a
                // lock that was never saved. If saving fails, the ✅ is taken back.
                val label = app?.label ?: r.action.appLabel.orEmpty()
                applyScope.launch {
                    val ok = runCatching {
                        CoachActions.apply(
                            context.applicationContext, r.action,
                            context.getString(R.string.suggest_limit_schedule_name, label), r.key,
                        )
                    }.isSuccess
                    if (!ok) withContext(Dispatchers.Main) { done.remove(r.key) }
                }
            },
        )
    }
    when {
        // Never no section (invariant 117). The status card above already holds Strict and "Turn
        // it back on"; when nothing else is worth a button, the coach is one tap away instead, or the
        // card says in words that there is nothing.
        visible.isEmpty() -> SuggestionShell(Modifier.fillMaxWidth()) {
            SuggestionRow(
                icon = null, glyph = if (coachOn) "💬" else "🌿",
                title = stringResource(if (coachOn) R.string.suggest_ask_coach_title else R.string.suggest_none_title),
                reason = stringResource(if (coachOn) R.string.suggest_ask_coach_body else R.string.suggest_none_body),
                button = if (coachOn) stringResource(R.string.block_talk_to_coach) else null,
                applied = false,
                onTap = onOpenCoach,
            )
        }
        visible.size == 1 -> SuggestionShell(Modifier.fillMaxWidth()) { rowFor(visible.first()) }
        else -> Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (r in visible) SuggestionShell(Modifier.width(SUGGESTION_CARD_WIDTH).fillMaxHeight()) { rowFor(r) }
        }
    }
    Spacer(Modifier.padding(top = 24.dp))
}

/** One suggestion's card. */
@Composable
private fun SuggestionShell(modifier: Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.softGlow(AppShapes.card, elevation = 4.dp),
        shape = AppShapes.card,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
    ) {
        Box(Modifier.padding(16.dp)) { content() }
    }
}

/** Wide enough for a reason of two or three lines; narrow enough that the next card peeks in. */
private val SUGGESTION_CARD_WIDTH = 284.dp

/** One row: from the coach (v2) or from the rules while there is no fresh coach answer. */
private data class SuggestRow(
    val key: String,
    val title: String,
    val reason: String,
    val action: CoachActions.Action,
    /** Today's minutes in the app, for the "done for today" wording of a limit. */
    val minutesToday: Int,
    val fromCoach: Boolean,
)

@Composable
private fun SuggestionRow(
    icon: android.graphics.Bitmap?,
    /** Drawn when there is no app logo: Strict's shield, Quick Block's play sign. */
    glyph: String,
    title: String,
    reason: String,
    /** Null when there is nothing to tap. */
    button: String?,
    applied: Boolean,
    onTap: () -> Unit,
) {
    // The button sits UNDER the words, not beside them: beside them it squeezed the coach's
    // reason into a narrow column and cut it off after three lines.
    Column {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) {
                Image(icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(40.dp))
            } else {
                // No app (Strict, Quick Block): its own sign.
                Text(glyph, style = MaterialTheme.typography.titleLarge)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (reason.isNotBlank()) {
                Text(
                    reason, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4,
                )
            }
        }
    }
    if (button != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(
                    if (applied) MaterialTheme.colorScheme.surfaceVariant
                    else MaterialTheme.colorScheme.primaryContainer,
                )
                .clickable(enabled = !applied, onClick = onTap)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                button, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = if (applied) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
    }
}

/** How often the card re-reads usage while it stays on screen. */
private const val REFRESH_MS = 5 * 60_000L

/** The least time between two coach requests from this card, whatever happened to the last. */
private const val AI_RETRY_MS = 30 * 60_000L

@Volatile private var lastAiAttemptAt = 0L

/** Outlives the screen, so a tap is always saved; see the tap above. */
private val applyScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun minutesText(m: Int): String = fmtHoursMinutes(m * 60_000L)

private fun buttonFor(c: Context, a: CoachActions.Action): String = when (a.type) {
    CoachActions.Type.LOCK_APP -> c.getString(R.string.suggest_btn_lock, CoachActions.lengthLabel(a.minutes))
    CoachActions.Type.LOCK_TONIGHT -> c.getString(R.string.suggest_btn_tonight, PhoneClock.of(c).morning())
    CoachActions.Type.DAILY_LIMIT -> c.getString(R.string.suggest_btn_limit, a.minutes)
    CoachActions.Type.STRICT -> c.getString(R.string.suggest_btn_strict, CoachActions.lengthLabel(a.minutes))
    CoachActions.Type.RESUME_QUICK_BLOCK -> c.getString(R.string.suggest_btn_resume)
}

private fun glyphFor(t: CoachActions.Type): String = when (t) {
    CoachActions.Type.RESUME_QUICK_BLOCK -> "▶️"
    else -> "🛡"
}

private fun doneFor(c: Context, r: SuggestRow): String = when (r.action.type) {
    CoachActions.Type.RESUME_QUICK_BLOCK -> c.getString(R.string.suggest_done_resume)
    CoachActions.Type.LOCK_TONIGHT -> c.getString(R.string.suggest_done_locked, PhoneClock.of(c).morning())
    CoachActions.Type.LOCK_APP, CoachActions.Type.STRICT -> c.getString(
        R.string.suggest_done_locked,
        soonText(c, System.currentTimeMillis() + r.action.minutes * 60_000L),
    )
    // Already past the new limit today: it blocks from now until tomorrow, so say that.
    CoachActions.Type.DAILY_LIMIT -> if (r.minutesToday >= r.action.minutes) {
        c.getString(R.string.suggest_done_limit_now)
    } else {
        c.getString(R.string.suggest_done_limit, r.action.minutes)
    }
}

/**
 * What the card knows about the phone right now: the candidates, the rules' own picks, and the
 * moves that need no app (invariant 117). A failed read is marked [failed] — it used to look exactly
 * like a phone with nothing to suggest, which is how the card could be blank for a reason nobody saw.
 */
private class Gathered(
    val candidates: List<AiSuggestions.Candidate> = emptyList(),
    val ruleRows: List<SuggestRow> = emptyList(),
    val fallbackRows: List<SuggestRow> = emptyList(),
    val apps: List<CoachActions.App> = emptyList(),
    val today: Map<String, Int> = emptyMap(),
    /** Nothing offerable on a failed read, so it never asks the coach about a phone it could not read. */
    val moves: AiSuggestions.Moves = AiSuggestions.Moves(hasBlockedApps = false),
    val failed: Boolean = false,
) {
    /** The card's own rows: the app picks first, topped up with the moves that need no app. */
    val ownRows: List<SuggestRow>
        get() = (ruleRows + fallbackRows).distinctBy { it.action.id }.take(SmartSuggestions.MAX)
}

/** For the reports: `<rows>/<candidates> <source>` — see [AiSuggestions.noteShown]. */
private fun summary(rows: List<SuggestRow>, g: Gathered): String {
    val source = when {
        g.failed -> "error"
        rows.isEmpty() -> "none"
        rows.any { it.fromCoach } -> "coach"
        rows.any { it.key.startsWith("rule|") } -> "rules"
        else -> "fallback"
    }
    return "${rows.size}/${g.candidates.size} $source"
}

/** The coach's picks in [raw], re-checked against [g] — an app locked or blocked since is dropped. */
private fun coachRows(raw: String, fetchedAt: Long, g: Gathered): List<SuggestRow> {
    val allowed = g.candidates.map { it.pkg }.toSet()
    val browsers = g.candidates.filter { it.isBrowser }.map { it.pkg }.toSet()
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val byPkg = g.candidates.associateBy { it.pkg }
    return AiSuggestions.parse(raw, g.apps) { it in allowed }
        .filter { AiSuggestions.suitableNow(it.action, hour, browsers) }
        .filter { AiSuggestions.worthIt(it.action, it.action.pkg?.let { p -> byPkg[p] }) }
        // "Turn Quick Block back on" only while it is paused; Strict only with something to lock.
        .filter { AiSuggestions.availableNow(it.action, g.moves) }
        // The status card above is where "Turn it back on" lives (invariant 120): not twice.
        .filter { it.action.type !in HERO_TYPES }
        .map { pick ->
        SuggestRow(
            key = "ai|" + fetchedAt + "|" + pick.action.id,
            title = "${pick.emoji} ${pick.title}",
            reason = pick.reason,
            action = pick.action,
            minutesToday = pick.action.pkg?.let { g.today[it] } ?: 0,
            fromCoach = true,
        )
    }
}

/** Everything the card needs, read off the phone. */
private suspend fun gather(context: Context): Gathered = runCatching {
    InstalledAppsRepository.ensureLoaded(context)
    val installed = InstalledAppsRepository.apps.value
    val db = BlockerDatabase.get(context)
    val rules = db.appRuleDao().getAll().first()
    val schedules = db.scheduleDao().getAll().first()
    val blocked = rules.filter { it.isBlocked }.map { it.packageName }.toSet()
    // The strictest daily limit each app already has (schedules; AppRule limits are blocked rules
    // and excluded below with the rest of the block list).
    val limits = HashMap<String, Int>()
    for (sch in schedules) {
        if (!sch.enabled || sch.type != ScheduleType.USAGE_LIMIT) continue
        for (p in sch.packages) limits[p] = minOf(limits[p] ?: Int.MAX_VALUE, sch.limitMinutes)
    }
    val locked = ItemLocks.locked(context, ItemLocks.Kind.APP)
    // The phone, messages, keyboard and home screen are never suggested — the same set the low-
    // battery lock keeps open, so nothing here can lock anyone out of a call or a text.
    val essential = findEssentialPackages(context) +
        listOfNotNull(currentImePackage(context), LowBatteryLock.smsPackage(context)) +
        launcherPackages(context) + context.packageName
    val browsers = runCatching { findRealBrowserPackages(context) }.getOrDefault(emptySet())
    val today = UsageTracker.minutesByPackageToday(context)
    val week = UsageTracker.pastWeekAppMinutes(context)
    val weekBefore = UsageTracker.lastWeekAppMinutes(context)
    val opens = runCatching { LaunchCounter.opensTodayByApp(context) }.getOrDefault(emptyMap())
    // v2: only distracting apps, and only those not already handled.
    val usable = installed.filter { a ->
        val p = a.packageName
        p !in essential && p !in blocked && p !in locked && !InstagramBan.isBannedApp(p) &&
            !GrokBan.isBannedApp(p) && !MiBrowserBan.isBannedApp(p) &&
            SmartSuggestions.distracting(p, a.category, p in browsers) &&
            (limits[p]?.let { (today[p] ?: 0) < it } ?: true)
    }
    val candidates = usable
        .map { a ->
            val p = a.packageName
            val wk = week[p] ?: 0
            val before = weekBefore[p] ?: 0
            AiSuggestions.Candidate(
                pkg = p, label = a.label,
                todayMinutes = today[p] ?: 0,
                weekAvgMinutes = wk / 7,
                trendPct = if (before > 0) ((wk - before) * 100) / before else null,
                opensToday = opens[p] ?: 0,
                isBrowser = p in browsers,
            )
        }
        .filter { it.todayMinutes > 0 || it.weekAvgMinutes >= 5 }
        .sortedByDescending { it.todayMinutes * 2 + it.weekAvgMinutes }
        .take(12)
    val usableSet = usable.map { it.packageName }.toSet()
    val labels = installed.associate { it.packageName to it.label }
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val ruleRows = SmartSuggestions.suggest(
        today = today, weekTotal = week, hour = hour,
        eligible = { it in usableSet }, limits = limits, browsers = browsers,
    ).map { s -> ruleRow(context, s, labels[s.pkg] ?: s.pkg) }

    // --- invariant 117: the moves that need no app ---
    // Quick Block as its own tile reads it (QuickBlockTileService.readState): paused, and set up.
    val quickPaused = SettingsStore.quickBlockPaused(context)
    val allowlist = SettingsStore.quickBlockAllowlist(context)
    val quickConfigured = if (allowlist) {
        rules.any { it.isAllowed }
    } else {
        blocked.isNotEmpty() || db.blockedKeywordDao().getAll().first().isNotEmpty()
    }
    val strictLeftMs = StrictSessions.remainingMs(context)
    val strictRunning = strictLeftMs > 0L
    val moves = AiSuggestions.Moves(
        quickPausedApps = if (quickPaused && quickConfigured) (if (allowlist) 0 else blocked.size) else null,
        strictRunning = strictRunning,
        strictLeftMinutes = ((strictLeftMs + 59_999L) / 60_000L).toInt(),
        hasBlockedApps = blocked.isNotEmpty(),
    )
    // Browsers that could still take tonight's lock: used this week, not essential, not locked, and
    // not on a block list that is being enforced right now. Most used first.
    val quickEnforcing = strictRunning || !quickPaused
    val lockableBrowsers = installed.map { it.packageName }
        .filter { p ->
            p in browsers && p !in essential && p !in locked && !(quickEnforcing && p in blocked) &&
                ((today[p] ?: 0) > 0 || (week[p] ?: 0) > 0)
        }
        .sortedWith(compareByDescending<String> { (today[it] ?: 0) * 2 + (week[it] ?: 0) / 7 }.thenBy { it })
    val fallbackRows = SmartSuggestions.fallback(
        hour = hour,
        quickPaused = quickPaused,
        quickConfigured = quickConfigured,
        hasBlockedApps = blocked.isNotEmpty(),
        strictRunning = strictRunning,
        browsers = lockableBrowsers,
    )
        // Not twice on one page (invariant 120): the status card above always holds "Turn it back
        // on" while Quick Block is paused, and Strict whenever it is not.
        .filter { m -> !heroOffers(m.move, quickPaused) }
        .map { generalRow(context, it, labels, today, moves) }
    Gathered(
        candidates = candidates,
        ruleRows = ruleRows,
        fallbackRows = fallbackRows,
        apps = installed.map { CoachActions.App(it.packageName, it.label) },
        today = today,
        moves = moves,
    )
}.getOrElse { Gathered(failed = true) }

/**
 * Whether the status card above already offers [move] (invariant 120), so the suggestions do not
 * repeat it: "Turn it back on" always lives there, and Strict does whenever Quick Block is not
 * paused (paused, the card's big button is "Turn it back on" and Strict stays a suggestion). Pure.
 */
internal fun heroOffers(move: SmartSuggestions.Move, quickPaused: Boolean): Boolean = when (move) {
    SmartSuggestions.Move.RESUME_QUICK_BLOCK -> true
    SmartSuggestions.Move.STRICT -> !quickPaused
    SmartSuggestions.Move.BROWSER_TONIGHT -> false
}

/** The coach's picks the status card already offers in the same words (invariant 120). Its Strict
 *  picks stay: they come with their own length and reason. */
private val HERO_TYPES = setOf(CoachActions.Type.RESUME_QUICK_BLOCK)

/** A move that needs no app, as a row (invariant 117). */
private fun generalRow(
    c: Context,
    m: SmartSuggestions.General,
    labels: Map<String, String>,
    today: Map<String, Int>,
    moves: AiSuggestions.Moves,
): SuggestRow {
    val label = m.pkg?.let { labels[it] ?: it }.orEmpty()
    val action = when (m.move) {
        SmartSuggestions.Move.RESUME_QUICK_BLOCK -> CoachActions.Action(CoachActions.Type.RESUME_QUICK_BLOCK)
        SmartSuggestions.Move.STRICT -> CoachActions.Action(CoachActions.Type.STRICT, minutes = m.minutes)
        SmartSuggestions.Move.BROWSER_TONIGHT -> CoachActions.Action(CoachActions.Type.LOCK_TONIGHT, m.pkg, label)
    }
    val minutesToday = m.pkg?.let { today[it] } ?: 0
    val title = when (m.move) {
        SmartSuggestions.Move.RESUME_QUICK_BLOCK -> c.getString(R.string.suggest_resume_title)
        SmartSuggestions.Move.STRICT -> c.getString(R.string.suggest_strict_title)
        SmartSuggestions.Move.BROWSER_TONIGHT -> label
    }
    val reason = when (m.move) {
        SmartSuggestions.Move.RESUME_QUICK_BLOCK -> moves.quickPausedApps?.takeIf { it > 0 }
            ?.let { c.resources.getQuantityString(R.plurals.suggest_reason_resume_apps, it, it) }
            ?: c.getString(R.string.suggest_reason_resume)
        SmartSuggestions.Move.STRICT -> c.getString(
            R.string.suggest_reason_strict, soonText(c, System.currentTimeMillis() + m.minutes * 60_000L),
        )
        SmartSuggestions.Move.BROWSER_TONIGHT -> if (minutesToday > 0) {
            c.getString(R.string.suggest_reason_night, minutesText(minutesToday))
        } else {
            c.getString(R.string.suggest_reason_late)
        }
    }
    return SuggestRow("fallback|${action.id}", title, reason, action, minutesToday, fromCoach = false)
}

/** A rule pick as a row — the rules stand in while there is no fresh coach answer. */
private fun ruleRow(c: Context, s: SmartSuggestions.Suggestion, label: String): SuggestRow {
    val action = when (s.action) {
        Action.LOCK_HOUR -> CoachActions.Action(CoachActions.Type.LOCK_APP, s.pkg, label, s.lockMinutes)
        Action.LOCK_TONIGHT -> CoachActions.Action(CoachActions.Type.LOCK_TONIGHT, s.pkg, label)
        Action.DAILY_LIMIT -> CoachActions.Action(CoachActions.Type.DAILY_LIMIT, s.pkg, label, s.limitMinutes)
    }
    val reason = when (s.action) {
        Action.LOCK_TONIGHT -> c.getString(R.string.suggest_reason_night, minutesText(s.minutesToday))
        Action.DAILY_LIMIT -> c.getString(R.string.suggest_reason_week, minutesText(s.weekAvgMinutes))
        Action.LOCK_HOUR -> c.getString(R.string.suggest_reason_today, minutesText(s.minutesToday))
    }
    return SuggestRow("rule|${action.id}", label, reason, action, s.minutesToday, fromCoach = false)
}

private fun launcherPackages(context: Context): Set<String> = runCatching {
    context.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY,
    ).map { it.activityInfo.packageName }.toSet()
}.getOrDefault(emptySet())
