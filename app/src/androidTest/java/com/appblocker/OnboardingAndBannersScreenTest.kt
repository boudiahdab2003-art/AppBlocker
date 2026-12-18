package com.appblocker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.appblocker.ui.BANNER_PAUSED_TAG
import com.appblocker.ui.BANNER_SETUP_TAG
import com.appblocker.ui.BANNER_STOPPED_TAG
import com.appblocker.ui.ONBOARDING_HERO_TAG
import com.appblocker.ui.ONBOARDING_NAME_CONTINUE_TAG
import com.appblocker.ui.ONBOARDING_PRIMARY_CTA_TAG
import com.appblocker.ui.ONBOARDING_STEPPER_TAG
import com.appblocker.ui.OnboardingScreen
import com.appblocker.ui.SetupBanner
import com.appblocker.ui.StoppedBanner
import com.appblocker.ui.UpdatePausedBanner
import com.appblocker.ui.theme.AppBlockerTheme
import com.appblocker.ui.theme.PageWidth
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rendering tests for the redesigned First-Time Setup wizard (Option A — Calm Journey Cards) and
 * the Light/Dark-safe Home Screen banners.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingAndBannersScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun welcomeAndCoachSurviveLargeFontInLightMode() {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, 1.5f)) {
                AppBlockerTheme(darkTheme = false) {
                    OnboardingScreen(onDone = {})
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(ONBOARDING_HERO_TAG).assertIsDisplayed()
        compose.onNodeWithTag(ONBOARDING_PRIMARY_CTA_TAG).assertIsDisplayed().performClick()
        compose.waitForIdle()

        // Name step -> advance to AI Coach step
        compose.onNodeWithTag(ONBOARDING_STEPPER_TAG).assertIsDisplayed()
        compose.onNodeWithTag(ONBOARDING_NAME_CONTINUE_TAG).assertIsDisplayed().performClick()
        compose.waitForIdle()

        // AI Coach step: hero, feature cards, and pinned CTA all survive 1.5x font scale
        compose.onNodeWithTag(ONBOARDING_HERO_TAG).assertIsDisplayed()
        compose.onNodeWithText("Knows your real numbers").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sets goals with you").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(ONBOARDING_PRIMARY_CTA_TAG).assertIsDisplayed()
    }

    @Test
    fun tabletWidthCapsOnboardingHeroAndCtaInsidePageWidth() {
        compose.setContent {
            AppBlockerTheme(darkTheme = true) {
                Box(Modifier.width(1000.dp)) {
                    OnboardingScreen(onDone = {})
                }
            }
        }
        compose.waitForIdle()

        val heroW = compose.onNodeWithTag(ONBOARDING_HERO_TAG).getUnclippedBoundsInRoot().width
        val ctaW = compose.onNodeWithTag(ONBOARDING_PRIMARY_CTA_TAG).getUnclippedBoundsInRoot().width
        assertTrue("Onboarding hero ($heroW) must stay within PageWidth ($PageWidth)", heroW <= PageWidth)
        assertTrue("Onboarding CTA ($ctaW) must stay within PageWidth ($PageWidth)", ctaW <= PageWidth)
    }

    @Test
    fun homeBannersRenderLegiblyInLightModeAtLargeFont() {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, 1.5f)) {
                AppBlockerTheme(darkTheme = false) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SetupBanner(missing = 2, onClick = {})
                        StoppedBanner(onClick = {})
                        UpdatePausedBanner(onReactivate = {})
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag(BANNER_SETUP_TAG).assertIsDisplayed()
        compose.onNodeWithText("Finish setup").assertIsDisplayed()
        compose.onNodeWithTag(BANNER_STOPPED_TAG).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Blocking has stopped").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag(BANNER_PAUSED_TAG).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Reactivate blocking").performScrollTo().assertIsDisplayed()
    }
}
