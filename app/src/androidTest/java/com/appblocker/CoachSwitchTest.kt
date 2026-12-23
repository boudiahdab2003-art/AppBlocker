package com.appblocker

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.data.AiCategorizer
import com.appblocker.data.AiCoach
import com.appblocker.data.AiSuggestions
import com.appblocker.data.ChatMsg
import com.appblocker.data.CoachError
import com.appblocker.data.CoachOffException
import com.appblocker.data.CoachOutcome
import com.appblocker.data.CoachProfile
import com.appblocker.data.InstalledApp
import com.appblocker.data.Quotes
import com.appblocker.data.SettingsStore
import com.appblocker.ui.CoachSwitchDialog
import com.appblocker.ui.GoalsCard
import com.appblocker.ui.ONBOARDING_NAME_CONTINUE_TAG
import com.appblocker.ui.ONBOARDING_PRIMARY_CTA_TAG
import com.appblocker.ui.OnboardingScreen
import com.appblocker.ui.ProfileScreen
import com.appblocker.ui.theme.AppBlockerTheme
import com.appblocker.ui.theme.LocalThemeController
import com.appblocker.ui.theme.ThemeController
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The coach's switch on a phone (invariant 148): switched off it asks Google nothing, however it is asked,
 * and the set-up is where a new phone answers. No test here switches it on and lets it ask: that would be
 * a real request. What they write is put back.
 */
@RunWith(AndroidJUnit4::class)
class CoachSwitchTest {

    @get:Rule
    val compose = createComposeRule()

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings: SharedPreferences get() = ctx.getSharedPreferences("appblocker_prefs", Context.MODE_PRIVATE)
    private val coach: SharedPreferences get() = ctx.getSharedPreferences("ai_coach", Context.MODE_PRIVATE)
    private val flags = listOf("coach_on", "setup_seen")
    private var before = emptyMap<String, Boolean>()
    private var coachBefore = emptyMap<String, Any?>()

    @Before
    fun rememberHisOwn() {
        before = flags.filter(settings::contains).associateWith { settings.getBoolean(it, false) }
        coachBefore = coach.all.toMap()
    }

    @After
    fun putBack() {
        write(*flags.map { it to before[it] }.toTypedArray())
        val edit = coach.edit().clear()
        for ((key, value) in coachBefore) when (value) {
            is String -> edit.putString(key, value)
            is Long -> edit.putLong(key, value)
            is Int -> edit.putInt(key, value)
            is Boolean -> edit.putBoolean(key, value)
            is Set<*> -> edit.putStringSet(key, value.map { it.toString() }.toSet())
        }
        edit.commit()
    }

    private fun write(vararg values: Pair<String, Boolean?>) {
        val edit = settings.edit()
        for ((key, value) in values) if (value == null) edit.remove(key) else edit.putBoolean(key, value)
        edit.commit()
    }

    /** Set up before there was a question: the coach stays. A new phone: nothing until it is answered. */
    @Test
    fun withoutAnAnswerItGoesByTheSetUp() {
        write("coach_on" to null, "setup_seen" to true)
        assertTrue("an app that is already set up keeps its coach", AiCoach.allowed(ctx))
        SettingsStore.clearSetupSeen(ctx)
        assertTrue("running the set-up again does not switch it off", AiCoach.allowed(ctx))

        write("coach_on" to null, "setup_seen" to false)
        assertFalse("a new phone sends nothing yet", AiCoach.allowed(ctx))
        SettingsStore.setSetupSeen(ctx)
        assertFalse("a set-up that never asked does not switch it on", AiCoach.allowed(ctx))
        assertTrue(SettingsStore.setupSeen(ctx))
    }

    @Test
    fun switchedOffNothingIsAsked() {
        SettingsStore.setCoachOn(ctx, false)
        coach.edit().clear().commit()
        val app = InstalledApp("com.example.notsortedyet", "Not sorted yet", icon = null)
        runBlocking {
            assertEquals(CoachOutcome.Failed(CoachError.OFF), AiCoach.chat(ctx, listOf(ChatMsg("user", "hi")), "hello"))
            assertNull(AiCoach.dailyTips(ctx, "summary", force = true))
            assertNull(AiSuggestions.refresh(ctx, emptyList(), AiSuggestions.Moves(hasBlockedApps = true)))
            assertNull(AiCategorizer.categorizeAll(ctx, listOf(app)))
        }
        // The pipe under all four, should a fifth caller forget to ask.
        assertThrows(CoachOffException::class.java) { AiCoach.callGemini(ctx, "", JSONObject()) }
        assertNull("his own choice is not a fault", AiCoach.lastError(ctx))
    }

    @Test
    fun forgettingLeavesOnlyAnOldKey() {
        coach.edit().putString("key", "typed long ago").putString("tips", "x").commit()
        AiCoach.saveChat(ctx, listOf(ChatMsg("user", "hello")))
        AiCoach.recordUrge(ctx, 1L)
        CoachProfile.merge(ctx, JSONObject().put("wins", "one"))
        assertTrue(coach.all.size >= 5)
        AiCoach.forget(ctx)
        assertEquals(setOf("key"), coach.all.keys)
        assertTrue(CoachProfile.all(ctx).isEmpty())
    }

    /** The way he goes: Profile, the row, the box ticked, Switch off. Opening the page asks Google nothing. */
    @Test
    fun switchedOffInProfileWithTheBoxTickedItIsAllGone() {
        SettingsStore.setCoachOn(ctx, true)
        coach.edit().clear().commit()
        AiCoach.saveChat(ctx, listOf(ChatMsg("user", "hello")))
        AiCoach.recordUrge(ctx, 1L)
        compose.setContent {
            CompositionLocalProvider(LocalThemeController provides ThemeController("dark") {}) {
                AppBlockerTheme(darkTheme = true) { ProfileScreen() }
            }
        }
        compose.onNodeWithText(ctx.getString(R.string.account_coach)).performScrollTo().performClick()
        compose.onNodeWithText(ctx.getString(R.string.coach_off_forget)).performScrollTo().performClick()
        compose.onNodeWithText(ctx.getString(R.string.coach_off_confirm)).performClick()
        compose.waitForIdle()
        assertFalse(AiCoach.allowed(ctx))
        assertEquals(emptyMap<String, Any?>(), coach.all)
        compose.onNodeWithText(ctx.getString(R.string.coach_switch_off)).assertIsDisplayed()
    }

    /** The app signs its own lines while there is no coach to sign them. */
    @Test
    fun theQuotesAreNotSignedByACoachWhoIsOff() {
        val name = ctx.getString(R.string.quote_by_coach)
        SettingsStore.setCoachOn(ctx, true)
        val signed = Quotes.all(ctx).count { it.author == name }
        assertTrue(signed > 0)
        SettingsStore.setCoachOn(ctx, false)
        assertEquals(0, Quotes.all(ctx).count { it.author == name })
        assertEquals(signed, Quotes.all(ctx).count { it.author == ctx.getString(R.string.app_name) })
    }

    /** At a large font: what it is told can be read, and the way past the coach is on the screen. */
    @Test
    fun theSetUpCanGoOnWithoutTheCoach() {
        write("coach_on" to null, "setup_seen" to false)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, 1.5f)) {
                AppBlockerTheme(darkTheme = true) { OnboardingScreen(onDone = {}) }
            }
        }
        compose.onNodeWithTag(ONBOARDING_PRIMARY_CTA_TAG).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(ONBOARDING_NAME_CONTINUE_TAG).performClick()
        compose.waitForIdle()

        compose.onNodeWithText(ctx.getString(R.string.onboarding_coach_told_title)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(ctx.getString(R.string.onboarding_coach_with)).assertIsDisplayed()
        assertFalse("nothing is decided by reading the page", settings.contains("coach_on"))
        compose.onNodeWithText(ctx.getString(R.string.onboarding_coach_without)).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue(settings.contains("coach_on"))
        assertFalse(AiCoach.allowed(ctx))
        compose.onNodeWithText(ctx.getString(R.string.onboarding_coach_without)).assertDoesNotExist()
    }

    /** The next button is where the last one was, so a quick second tap answered the coach's question unread. */
    @Test
    fun aDoubleTapInTheSetUpGoesOnePageOn() {
        write("coach_on" to null, "setup_seen" to false)
        compose.mainClock.autoAdvance = false
        compose.setContent { AppBlockerTheme(darkTheme = true) { OnboardingScreen(onDone = {}) } }
        fun frames(n: Int) { repeat(n) { compose.mainClock.advanceTimeByFrame() }; compose.waitForIdle() }
        fun tapTwice(tag: String, framesBetween: Int) {
            val place = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center
            repeat(2) { compose.onRoot().performTouchInput { click(place) }; frames(framesBetween) }
            frames(60)
        }
        frames(60)
        tapTwice(ONBOARDING_PRIMARY_CTA_TAG, framesBetween = 3)
        compose.onNodeWithTag(ONBOARDING_NAME_CONTINUE_TAG).assertIsDisplayed()
        tapTwice(ONBOARDING_NAME_CONTINUE_TAG, framesBetween = 15)
        compose.onNodeWithText(ctx.getString(R.string.onboarding_coach_without)).assertIsDisplayed()
        assertFalse(settings.contains("coach_on"))
    }

    /** Off: deleting is offered and not ticked. On: what Google is told, and nothing to delete. */
    @Test
    fun bothWaysSayWhatTheyMean() {
        val answers = mutableListOf<Boolean>()
        var on by mutableStateOf(true)
        compose.setContent {
            AppBlockerTheme(darkTheme = true) { CoachSwitchDialog(on, onSwitch = { answers += it }, onDismiss = {}) }
        }
        compose.onNodeWithText(ctx.getString(R.string.coach_off_body)).assertIsDisplayed()
        compose.onNode(isToggleable()).performScrollTo().assertIsOff()
        compose.onNodeWithText(ctx.getString(R.string.coach_off_confirm)).assertIsDisplayed().performClick()
        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText(ctx.getString(R.string.coach_off_confirm)).performClick()
        assertEquals(listOf(false, true), answers)

        compose.runOnUiThread { on = false }
        compose.waitForIdle()
        compose.onNodeWithText(ctx.getString(R.string.disclosure_coach_body)).assertIsDisplayed()
        compose.onNode(isToggleable()).assertDoesNotExist()
        compose.onNodeWithText(ctx.getString(R.string.coach_on_confirm)).assertIsDisplayed()
    }

    @Test
    fun theGoalsCardStandsAlone() {
        compose.setContent {
            AppBlockerTheme(darkTheme = true) {
                Column { GoalsCard(emptyList(), onAddGoal = {}, onRemoveGoal = {}, onEnforce = {}, onOpenCoach = null) }
            }
        }
        compose.onNodeWithText(ctx.getString(R.string.goals_empty_alone)).assertIsDisplayed()
        compose.onNodeWithText(ctx.getString(R.string.goals_set_one)).assertIsDisplayed()
        compose.onNodeWithText(ctx.getString(R.string.goals_ask_coach)).assertDoesNotExist()
    }
}
