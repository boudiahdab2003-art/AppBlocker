package com.appblocker.ui

import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.appblocker.Dist
import com.appblocker.R
import com.appblocker.data.DeviceVendor
import com.appblocker.data.DisplayName
import com.appblocker.data.InstalledAppsRepository
import com.appblocker.data.SettingsStore
import com.appblocker.data.SetupGuides
import com.appblocker.service.SetupStepsNotifier
import com.appblocker.ui.theme.AppCard
import com.appblocker.ui.theme.AppGradients
import com.appblocker.ui.theme.AppShapes
import com.appblocker.ui.theme.Radius
import com.appblocker.ui.theme.Space
import com.appblocker.ui.theme.animationsEnabled
import com.appblocker.ui.theme.appBackground
import com.appblocker.ui.theme.appStatusColors
import com.appblocker.ui.theme.pageWidth
import com.appblocker.ui.theme.softGlow

/** Test tags for the rendering tests — name field, stepper, hero, and primary footer action. */
const val ONBOARDING_NAME_FIELD_TAG = "onboarding_name_field"
const val ONBOARDING_NAME_CONTINUE_TAG = "onboarding_name_continue"
const val ONBOARDING_HERO_TAG = "onboarding_hero"
const val ONBOARDING_STEPPER_TAG = "onboarding_stepper"
const val ONBOARDING_PRIMARY_CTA_TAG = "onboarding_primary_cta"

const val SETUP_SUCCESS_TAG = "setup_success"
const val SETUP_STUCK_TAG = "setup_stuck"

/**
 * First-run wizard: walks the user through the essential permissions one step at a time, then the
 * recommended optional ones, with a segmented progress bar. Reuses [rememberPermissions] so each
 * step's granted-state is live (re-checked on resume after the user returns from Settings). Calls
 * [onDone] when the user reaches the end (Finish) or skips out — AppRoot owns persisting "setup seen".
 */
@Composable
fun OnboardingScreen(
    onDone: () -> Unit,
    /** Ask AppRoot for [AccessibilityDisclosureScreen] — see [gatedFix]. */
    onRequestDisclosure: (() -> Unit) -> Unit = {},
) {
    val perms = rememberPermissions()
    val essentials = perms.filter { it.essential }
    // "autostart" joins the recommended rows rather than adding a step: on Xiaomi, Samsung, Oppo
    // and the rest, the OEM's own battery manager is what switches blocking off days later, and
    // this wizard is the only time most people will read setup advice.
    val recommended = perms.filter {
        it.key == "usage" || it.key == "battery" || it.key == "autostart"
    }

    val welcomeStep = 0
    val nameStep = 1
    val coachStep = 2
    val firstEssentialStep = 3
    val lastEssentialStep = firstEssentialStep + essentials.size - 1
    val recommendedStep = lastEssentialStep + 1
    val doneStep = recommendedStep + 1
    val totalSteps = doneStep // steps shown in the progress header (Welcome excluded)

    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val animate = animationsEnabled()

    // In-wizard back walks to the previous step; at the Welcome step let the host handle back.
    BackHandler(enabled = step > 0) { step-- }

    // background BEFORE safeDrawingPadding so the app color still paints behind the system bars
    // (targetSdk 35 = forced edge-to-edge on Android 15+); padding is 0 on older devices.
    Box(Modifier.fillMaxSize().background(appBackground()).safeDrawingPadding()) {
        Column(
            Modifier
                .fillMaxSize()
                .pageWidth()
                .padding(horizontal = Space.xl, vertical = Space.lg),
        ) {
            if (step > 0) {
                ProgressHeader(
                    current = step,
                    total = totalSteps,
                    animate = animate,
                    onBack = { step-- },
                )
                Spacer(Modifier.height(Space.lg))
            } else {
                Spacer(Modifier.height(Space.md))
            }

            val stepContent: @Composable (Int) -> Unit = { currentStep ->
                // Counted from the page the button is on, not from [step]: a page still fading out can be
                // pressed too.
                val next = { step = currentStep + 1 }
                when {
                    currentStep == welcomeStep -> WelcomeStep(onNext = next)
                    currentStep == nameStep -> NameStep(onNext = next)
                    currentStep == coachStep -> CoachStep(onAnswer = { on ->
                        SettingsStore.setCoachOn(context, on)
                        if (on) InstalledAppsRepository.coachAllowed(context)
                        next()
                    })
                    currentStep <= lastEssentialStep -> EssentialStep(
                        perm = essentials[currentStep - firstEssentialStep],
                        onContinue = next,
                        onSkip = { step = doneStep },
                        onRequestDisclosure = onRequestDisclosure,
                    )
                    currentStep == recommendedStep -> RecommendedStep(
                        perms = recommended,
                        onContinue = next,
                        onRequestDisclosure = onRequestDisclosure,
                    )
                    else -> DoneStep(
                        grantedEssentials = essentials.count { it.granted },
                        totalEssentials = essentials.size,
                        onFinish = onDone,
                    )
                }
            }

            Box(Modifier.fillMaxSize().then(if (rested(step)) Modifier else Modifier.withoutTaps())) {
                if (animate) {
                    AnimatedContent(
                        targetState = step,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                        label = "onboardingStep",
                    ) { target -> stepContent(target) }
                } else {
                    stepContent(step)
                }
            }
        }
    }
}

/** Longer than the gap in a double tap, shorter than anybody needs to read a page. */
private const val PAGE_REST_MS = 500L

/**
 * False while the page of [step] has only just come up. The next button is where the last one was, so the
 * second tap of a quick double tap pressed it: that skipped the name, and answered the question about the
 * coach unread (invariant 148).
 */
@Composable
private fun rested(step: Int): Boolean {
    var rested by remember(step) { mutableStateOf(false) }
    LaunchedEffect(step) {
        // Counted in frames and not as an animation: those can be switched off on the phone.
        val start = withFrameMillis { it }
        while (withFrameMillis { it } - start < PAGE_REST_MS) Unit
        rested = true
    }
    return rested
}

/** Swallows every touch before what is inside sees it. A screen reader's press is none, and still works. */
private fun Modifier.withoutTaps(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

@Composable
private fun ProgressHeader(
    current: Int,
    total: Int,
    animate: Boolean,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().testTag(ONBOARDING_STEPPER_TAG)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Not `outline`: on the dark page the steps still to come were invisible, so the bar
            // looked finished after one step.
            val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.26f)
            val doneColor = MaterialTheme.colorScheme.primary
            for (i in 1..total) {
                val isActive = i == current
                val isDone = i < current
                val fillColor by animateColorAsState(
                    targetValue = if (isDone) doneColor else inactiveColor,
                    animationSpec = tween(if (animate) 220 else 0),
                    label = "stepSeg",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .then(
                            if (isActive) Modifier.background(AppGradients.accent)
                            else Modifier.background(fillColor)
                        ),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier
                    .clip(AppShapes.small)
                    .clickable(onClick = onBack)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.onboarding_back),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.onboarding_back),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(R.string.onboarding_step, current.toString(), total.toString()),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Shared step layout: the step's content scrolls, the action button(s) stay pinned below it —
 *  so the button is always reachable even when a large font/display size makes the content
 *  taller than the screen. */
@Composable
private fun StepScaffold(
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
        Spacer(Modifier.height(Space.md))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            footer()
        }
    }
}

@Composable
private fun HeroCrestCard(
    icon: ImageVector,
    title: String,
    body: String,
    brush: Brush = AppGradients.counter,
    badgeTint: Color? = null,
    modifier: Modifier = Modifier,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(Radius.hero)
    Column(
        modifier
            .fillMaxWidth()
            .softGlow(shape, elevation = 10.dp)
            .clip(shape)
            .background(brush)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
            .padding(horizontal = Space.xl, vertical = Space.xxl)
            .testTag(ONBOARDING_HERO_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.36f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = badgeTint ?: Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Spacer(Modifier.height(Space.lg))
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.sm))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.90f),
            textAlign = TextAlign.Center,
        )
        if (extra != null) {
            Spacer(Modifier.height(Space.lg))
            extra()
        }
    }
}

@Composable
private fun CompactStepHeader(
    icon: ImageVector,
    title: String,
    granted: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(AppShapes.medium)
                .background(AppGradients.accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (granted) Icons.Filled.Check else icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(Space.md))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun HeroPill(text: String) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    StepScaffold(
        footer = {
            GradientButton(
                text = stringResource(R.string.onboarding_get_started),
                onClick = onNext,
                modifier = Modifier.testTag(ONBOARDING_PRIMARY_CTA_TAG),
            )
        },
    ) {
        Spacer(Modifier.height(Space.lg))
        HeroCrestCard(
            icon = Icons.Filled.Shield,
            title = stringResource(R.string.onboarding_welcome_title),
            body = stringResource(R.string.onboarding_welcome_body),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                HeroPill(stringResource(R.string.onboarding_pill_switches))
                HeroPill(stringResource(R.string.onboarding_pill_private))
            }
        }
        Spacer(Modifier.height(Space.lg))
        AppCard(elevation = 3.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(AppShapes.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.onboarding_welcome_calm_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        stringResource(R.string.onboarding_welcome_calm_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * "What should we call you?" — skippable on purpose. The field sits directly under the compact
 * header, ABOVE the reassurance paragraph, so it remains visible without scrolling even when the
 * keyboard shrinks the viewport.
 */
@Composable
private fun NameStep(onNext: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(SettingsStore.userName(context)) }
    val typed = DisplayName.sanitize(text)

    fun saveAndGo() {
        SettingsStore.setUserName(context, text)
        onNext()
    }

    StepScaffold(
        footer = {
            GradientButton(
                text = if (typed.isEmpty()) stringResource(R.string.onboarding_continue)
                else stringResource(R.string.onboarding_continue_as, typed),
                onClick = { saveAndGo() },
                modifier = Modifier.testTag(ONBOARDING_NAME_CONTINUE_TAG),
            )
            TextButton(onClick = { saveAndGo() }) {
                Text(
                    stringResource(R.string.onboarding_skip),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        CompactStepHeader(
            icon = Icons.Filled.Person,
            title = stringResource(R.string.onboarding_name_title),
        )
        Spacer(Modifier.height(Space.lg))
        AppCard(elevation = 3.dp) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(DisplayName.MAX_LENGTH) },
                label = {
                    Text(
                        stringResource(R.string.onboarding_name_label),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                placeholder = {
                    Text(
                        stringResource(R.string.onboarding_name_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                textStyle = MaterialTheme.typography.bodyLarge,
                singleLine = true,
                shape = AppShapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { saveAndGo() }),
                modifier = Modifier.fillMaxWidth().testTag(ONBOARDING_NAME_FIELD_TAG),
            )
        }
        Spacer(Modifier.height(Space.lg))
        Text(
            stringResource(R.string.onboarding_name_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The app's signature feature, introduced right after Name before the permission steps — and the question
 * whether he wants it (invariant 148). What Google is told comes before what the coach can do, and nothing
 * is sent until one of the two buttons is pressed.
 */
@Composable
private fun CoachStep(onAnswer: (Boolean) -> Unit) {
    StepScaffold(
        footer = {
            GradientButton(
                text = stringResource(R.string.onboarding_coach_with),
                onClick = { onAnswer(true) },
                modifier = Modifier.testTag(ONBOARDING_PRIMARY_CTA_TAG),
            )
            TextButton(onClick = { onAnswer(false) }) {
                Text(
                    stringResource(R.string.onboarding_coach_without),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    ) {
        HeroCrestCard(
            icon = Icons.Filled.AutoAwesome,
            title = stringResource(R.string.onboarding_coach_title),
            body = stringResource(R.string.onboarding_coach_body),
        )
        Spacer(Modifier.height(Space.lg))
        CoachFeatureRow(
            icon = Icons.Filled.PrivacyTip,
            title = stringResource(R.string.onboarding_coach_told_title),
            desc = stringResource(R.string.disclosure_coach_body),
            useViolet = true,
        )
        Spacer(Modifier.height(Space.md))
        CoachFeatureRow(
            icon = Icons.Filled.QueryStats,
            title = stringResource(R.string.onboarding_coach_numbers_title),
            desc = stringResource(R.string.onboarding_coach_numbers_body),
            useViolet = false,
        )
        Spacer(Modifier.height(Space.md))
        CoachFeatureRow(
            icon = Icons.Filled.Person,
            title = stringResource(R.string.onboarding_coach_knows_title),
            desc = stringResource(R.string.onboarding_coach_knows_body),
            useViolet = true,
        )
        Spacer(Modifier.height(Space.md))
        CoachFeatureRow(
            icon = Icons.Filled.Flag,
            title = stringResource(R.string.onboarding_coach_goals_title),
            desc = stringResource(R.string.onboarding_coach_goals_body),
            useViolet = false,
        )
        Spacer(Modifier.height(Space.md))
        Text(
            stringResource(R.string.onboarding_coach_footer),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CoachFeatureRow(
    icon: ImageVector,
    title: String,
    desc: String,
    useViolet: Boolean,
) {
    val status = appStatusColors()
    val badgeBg = if (useViolet) status.violetContainer else MaterialTheme.colorScheme.primaryContainer
    val badgeTint = if (useViolet) status.violet else MaterialTheme.colorScheme.primary
    AppCard(elevation = 2.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier.size(44.dp).clip(AppShapes.medium).background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = badgeTint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Internal rather than private so the rendering test can measure the real step — whether the
 *  first picture is on screen without scrolling is the whole point of this screen's layout. */
@Composable
internal fun EssentialStep(
    perm: Perm,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    onRequestDisclosure: (() -> Unit) -> Unit,
) {
    val icon = if (perm.key == ACCESSIBILITY_PERM) Icons.Filled.Shield else Icons.Filled.Visibility
    val guide = remember(perm.key) {
        SetupGuides.forPermission(perm.key, DeviceVendor.advice().brand)
    }

    val tick = resumeTick()
    var attemptTick by remember(perm.key) { mutableIntStateOf(NO_ATTEMPT) }
    val attempt = setupAttempt(attemptTick, tick, perm.granted)
    val stuck = attempt == SetupAttempt.STUCK
    val justSucceeded = attempt == SetupAttempt.SUCCEEDED

    val context = LocalContext.current
    val grant = gatedFix(perm, onRequestDisclosure)
    val grantAndRemember = {
        attemptTick = tick
        guide?.let { SetupStepsNotifier.show(context, it, stepHeadline(context, perm)) }
        grant()
    }

    DisposableEffect(tick, perm.granted) {
        if (attempt != SetupAttempt.NONE || perm.granted) SetupStepsNotifier.clear(context)
        onDispose { SetupStepsNotifier.clear(context) }
    }

    StepScaffold(footer = {
        if (perm.granted) {
            GradientButton(
                text = stringResource(R.string.onboarding_continue),
                onClick = onContinue,
                modifier = Modifier.testTag(ONBOARDING_PRIMARY_CTA_TAG),
            )
        } else {
            GradientButton(
                text = when {
                    stuck -> stringResource(R.string.onboarding_try_again)
                    perm.key == ACCESSIBILITY_PERM ->
                        stringResource(R.string.onboarding_turn_on_blocking)
                    else -> stringResource(R.string.onboarding_open_settings)
                },
                onClick = grantAndRemember,
                modifier = Modifier.testTag(ONBOARDING_PRIMARY_CTA_TAG),
            )
            Spacer(Modifier.height(Space.xs))
            TextButton(onClick = onSkip) {
                Text(
                    stringResource(R.string.onboarding_skip_for_now),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }) {
        // Compact horizontal header keeps the first Settings picture fully visible without
        // scrolling (verified by SetupStepVisibilityTest at 560dp viewport height).
        CompactStepHeader(
            icon = icon,
            title = stepHeadline(context, perm),
            granted = perm.granted,
        )
        if (perm.granted) {
            Spacer(Modifier.height(Space.sm))
            Row(Modifier.fillMaxWidth()) {
                StatusChip(granted = true, requiredLabel = stringResource(R.string.profile_required))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            perm.desc,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        if (justSucceeded) {
            Spacer(Modifier.height(Space.md))
            AppCard(elevation = 2.dp) {
                Text(
                    stringResource(R.string.onboarding_done),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag(SETUP_SUCCESS_TAG),
                )
            }
        }
        if (stuck) {
            Spacer(Modifier.height(Space.md))
            StuckNote(perm.key)
        }
        if (!perm.granted && guide != null) {
            Spacer(Modifier.height(10.dp))
            SettingsNoticeCard(stepCount = guide.shots.size)
            Spacer(Modifier.height(10.dp))
            SetupGuideStrip(guide)
        }
        if (perm.key == ACCESSIBILITY_PERM &&
            needsRestrictedSettingsNote(
                Build.VERSION.SDK_INT,
                sideloadedBuild = Dist.SELF_UPDATE,
                accessibilityGranted = perm.granted,
            )
        ) {
            Spacer(Modifier.height(Space.lg))
            RestrictedSettingsNote()
        }
    }
}

@Composable
private fun SettingsNoticeCard(stepCount: Int) {
    val status = appStatusColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.medium)
            .background(status.warmContainer)
            .border(1.dp, status.warmBorder, AppShapes.medium)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = status.warm,
            modifier = Modifier.padding(top = 2.dp).size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.onboarding_steps_heading, stepCount.toString()),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(R.string.onboarding_leaves_app),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun stepHeadline(ctx: Context, perm: Perm): String = when (perm.key) {
    ACCESSIBILITY_PERM -> ctx.getString(R.string.onboarding_headline_accessibility)
    "overlay" -> ctx.getString(R.string.onboarding_headline_overlay)
    else -> perm.label
}

@Composable
private fun StuckNote(permKey: String) {
    val status = appStatusColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(status.warmContainer)
            .border(1.dp, status.warmBorder, AppShapes.card)
            .padding(Space.lg)
            .testTag(SETUP_STUCK_TAG),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Filled.Warning,
            contentDescription = null,
            tint = status.warm,
            modifier = Modifier.padding(top = 2.dp).size(22.dp),
        )
        Spacer(Modifier.width(Space.md))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.onboarding_stuck_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (permKey == ACCESSIBILITY_PERM) {
                    stringResource(
                        R.string.onboarding_stuck_accessibility,
                        DeviceVendor.accessibilityHint(DeviceVendor.advice()),
                    )
                } else {
                    stringResource(R.string.onboarding_stuck_other)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecommendedStep(
    perms: List<Perm>,
    onContinue: () -> Unit,
    onRequestDisclosure: (() -> Unit) -> Unit,
) {
    StepScaffold(
        footer = {
            GradientButton(
                text = stringResource(R.string.onboarding_continue),
                onClick = onContinue,
                modifier = Modifier.testTag(ONBOARDING_PRIMARY_CTA_TAG),
            )
        },
    ) {
        CompactStepHeader(
            icon = Icons.Filled.BatteryChargingFull,
            title = stringResource(R.string.onboarding_recommended_title),
        )
        Spacer(Modifier.height(Space.sm))
        Text(
            stringResource(R.string.onboarding_recommended_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Space.lg))
        perms.forEach { p ->
            RecommendedRow(p, onRequestDisclosure)
            Spacer(Modifier.height(Space.md))
        }
    }
}

@Composable
private fun RecommendedRow(p: Perm, onRequestDisclosure: (() -> Unit) -> Unit) {
    val icon = when (p.key) {
        "usage" -> Icons.Filled.QueryStats
        "autostart" -> Icons.Filled.PowerSettingsNew
        else -> Icons.Filled.BatteryChargingFull
    }
    AppCard(elevation = 2.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(AppShapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    p.desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Space.md))
                if (p.granted) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.perm_on),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    val onFix = gatedFix(p, onRequestDisclosure)
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                CircleShape,
                            )
                            .clickable(onClick = onFix)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(
                            stringResource(R.string.onboarding_perm_turn_on),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DoneStep(grantedEssentials: Int, totalEssentials: Int, onFinish: () -> Unit) {
    val allEssential = grantedEssentials == totalEssentials
    val bodyText = if (allEssential) {
        stringResource(R.string.onboarding_done_body_ready)
    } else {
        val skipped = totalEssentials - grantedEssentials
        pluralStringResource(
            R.plurals.onboarding_done_body_skipped,
            skipped,
            skipped.toString(),
            totalEssentials.toString(),
        )
    }

    StepScaffold(
        footer = {
            GradientButton(
                text = stringResource(R.string.onboarding_start_blocking),
                onClick = onFinish,
                modifier = Modifier.testTag(ONBOARDING_PRIMARY_CTA_TAG),
            )
        },
    ) {
        Spacer(Modifier.height(Space.lg))
        HeroCrestCard(
            icon = if (allEssential) Icons.Filled.Check else Icons.Filled.Warning,
            title = stringResource(
                if (allEssential) R.string.onboarding_done_title_ready
                else R.string.onboarding_done_title_not_on,
            ),
            body = bodyText,
            brush = if (allEssential) AppGradients.counter else AppGradients.counterFresh,
            // HeroCrestCard is always a dark twilight-blue card in both Light and Dark mode;
            // use luminous warm amber gold so the warning icon stays crisp in Light Mode too.
            badgeTint = if (allEssential) Color.White else Color(0xFFFCD34D),
        )
    }
}

@Composable
private fun StatusChip(granted: Boolean, requiredLabel: String) {
    val status = appStatusColors()
    Row(
        Modifier
            .clip(CircleShape)
            .background(
                if (granted) MaterialTheme.colorScheme.primaryContainer
                else status.warmContainer,
            )
            .then(
                if (granted) Modifier
                else Modifier.border(1.dp, status.warmBorder, CircleShape),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (granted) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.perm_granted),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Text(
                requiredLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = status.warm,
            )
        }
    }
}
