package com.appblocker

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.data.SettingsStore
import com.appblocker.data.SocialNudge
import com.appblocker.service.BugReportSender
import com.appblocker.ui.ProfileScreen
import com.appblocker.ui.SocialNudgeScreen
import com.appblocker.ui.theme.AppBlockerTheme
import com.appblocker.ui.theme.LocalThemeController
import com.appblocker.ui.theme.ThemeController
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Profile page as it is drawn (invariant 122): every setting is on it, nothing is cut off with large
 * letters on a narrow phone, and Time check-ins open from here, no longer from the Blocking tab. What the
 * tests write is put back.
 */
@RunWith(AndroidJUnit4::class)
class ProfilePageTest {

    @get:Rule
    val compose = createComposeRule()

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val checkIns: SharedPreferences get() = ctx.getSharedPreferences("social_nudge", Context.MODE_PRIVATE)
    private var nameBefore = ""
    private var onBefore = true
    private var minutesBefore = SocialNudge.DEFAULT_MINUTES

    @Before
    fun rememberHisOwn() {
        nameBefore = SettingsStore.userName(ctx)
        onBefore = SocialNudge.enabled(ctx)
        minutesBefore = SocialNudge.minutes(ctx)
    }

    @After
    fun putBack() {
        SettingsStore.setUserName(ctx, nameBefore)
        checkIns.edit().putBoolean("on", onBefore).putInt("minutes", minutesBefore).commit()
    }

    private fun show(strict: Boolean = false, large: Boolean = false, onOpenCheckIns: () -> Unit = {}) {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalThemeController provides ThemeController("dark") {},
                LocalDensity provides Density(density, if (large) 1.5f else 1f),
            ) {
                AppBlockerTheme(darkTheme = true) {
                    Box(if (large) Modifier.width(320.dp).fillMaxHeight() else Modifier) {
                        ProfileScreen(strictActive = strict, onOpenCheckIns = onOpenCheckIns)
                    }
                }
            }
        }
    }

    @Test
    fun everySettingIsOnThePage() {
        show()
        val rows = listOfNotNull(
            R.string.profile_counter_title, R.string.profile_journal_title,
            R.string.profile_shortcut_guides, R.string.profile_changelog_title,
            R.string.profile_uninstall_title, R.string.profile_guard_title, R.string.profile_netdns_title,
            R.string.account_coach, R.string.profile_permissions_title,
            R.string.language, R.string.profile_appearance_title, R.string.profile_grayscale_title,
            R.string.nudge_card_title, R.string.profile_icon_title, R.string.profile_blockscreen_title,
            R.string.profile_instructions_title, R.string.profile_scenarios_title,
            R.string.profile_diagnostics_title, R.string.profile_report_title,
            R.string.profile_autoreport_title.takeIf { BugReportSender.enabled() },
            R.string.profile_autoupdate_title.takeIf { Dist.SELF_UPDATE },
            R.string.profile_privacy_title, R.string.profile_share_title,
            R.string.profile_sponsor_title.takeIf { Dist.DONATIONS },
        )
        for (id in rows) {
            compose.onAllNodesWithText(ctx.getString(id)).onFirst().performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun largeLettersCutNothingOff() {
        SettingsStore.setUserName(ctx, "")
        show(large = true)
        assertEquals(emptyList<String>(), compose.cutOffTexts())
    }

    @Test
    fun largeLettersCutNothingOffInStrictMode() {
        SettingsStore.setUserName(ctx, "Maximilian Beispiel")
        show(strict = true, large = true)
        compose.onNodeWithText("Maximilian Beispiel").assertIsDisplayed()
        assertEquals(emptyList<String>(), compose.cutOffTexts())
    }

    @Test
    fun theCheckInsRowOpensTheirPage() {
        var opened = 0
        show(onOpenCheckIns = { opened++ })
        compose.onNodeWithText(ctx.getString(R.string.nudge_card_title)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    /** The page behind that row: on and off, and the minutes only while it is on. */
    @Test
    fun theCheckInsPageKeepsWhatIsChosen() {
        SocialNudge.setEnabled(ctx, true)
        SocialNudge.setMinutes(ctx, 15)
        compose.setContent { AppBlockerTheme(darkTheme = true) { SocialNudgeScreen(onBack = {}) } }
        val half = ctx.getString(R.string.nudge_minutes_chip, 30)

        compose.onNodeWithText(half).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(30, SocialNudge.minutes(ctx)) }

        compose.onNode(isToggleable()).performScrollTo().performClick()
        compose.runOnIdle { assertFalse(SocialNudge.enabled(ctx)) }
        compose.waitUntil(5_000) { compose.onAllNodesWithText(half).fetchSemanticsNodes().isEmpty() }

        compose.onNode(isToggleable()).performClick()
        compose.runOnIdle { assertTrue(SocialNudge.enabled(ctx)) }
        compose.waitUntil(5_000) { compose.onAllNodesWithText(half).fetchSemanticsNodes().size == 1 }
        compose.onAllNodesWithText(half).assertCountEquals(1)
    }
}
