package com.appblocker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.appblocker.ui.ADD_TIME_CHIP_TAG
import com.appblocker.ui.ADD_TIME_CHOOSE_TAG
import com.appblocker.ui.STRICT_ACTIVATE_TAG
import com.appblocker.ui.STRICT_HERO_TAG
import com.appblocker.ui.STRICT_PRESET_TAG
import com.appblocker.ui.STRICT_RELAPSE_TAG
import com.appblocker.ui.StrictModeContent
import com.appblocker.ui.theme.AppBlockerTheme
import com.appblocker.ui.theme.PageWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rendering tests for the redesigned Strict Mode screen ("Calm Shield Card").
 *
 * Verifies both Locked and Ready states across light/dark, 1.5× large system font, and 1000dp
 * tablet width so controls never clip, shrink below touch targets, or stretch edge-to-edge.
 */
@RunWith(AndroidJUnit4::class)
class StrictModeScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun setStrict(
        active: Boolean,
        darkTheme: Boolean = true,
        fontScale: Float = 1f,
        width: Dp? = null,
        onActivate: (Int) -> Unit = {},
        onExtend: (Int) -> Unit = {},
    ) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppBlockerTheme(darkTheme = darkTheme) {
                    val modifier = if (width == null) Modifier.fillMaxWidth() else Modifier.width(width)
                    Box(modifier) {
                        StrictModeContent(
                            active = active,
                            remaining = if (active) 6_138_000L else 0L, // 1:42:18
                            progress = if (active) 0.34f else null,
                            canActivate = true,
                            summary = "Locks 12 apps · 2 schedules · 18 words · adult filter.",
                            onActivate = onActivate,
                            onExtend = onExtend,
                            onRelapse = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun readyStateSurvivesLargeSystemFontInLightMode() {
        setStrict(active = false, darkTheme = false, fontScale = 1.5f)

        compose.onNodeWithTag(STRICT_HERO_TAG).assertIsDisplayed()
        val presets = compose.onAllNodesWithTag(STRICT_PRESET_TAG)
        presets.assertCountEquals(3)
        repeat(3) { i -> presets[i].performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(44.dp) }
        compose.onNodeWithTag(STRICT_ACTIVATE_TAG).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag(STRICT_RELAPSE_TAG).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun lockedStateSurvivesLargeSystemFontInDarkMode() {
        setStrict(active = true, darkTheme = true, fontScale = 1.5f)

        compose.onNodeWithTag(STRICT_HERO_TAG).assertIsDisplayed()
        val chips = compose.onAllNodesWithTag(ADD_TIME_CHIP_TAG)
        chips.assertCountEquals(3)
        repeat(3) { i -> chips[i].performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(40.dp) }
        compose.onNodeWithTag(ADD_TIME_CHOOSE_TAG).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(40.dp)
        compose.onNodeWithTag(STRICT_RELAPSE_TAG).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun tabletWidthCapsHeroAndActivateInsidePageWidth() {
        setStrict(active = false, width = 1000.dp)

        val heroWidth = compose.onNodeWithTag(STRICT_HERO_TAG).getUnclippedBoundsInRoot().width
        val btnWidth = compose.onNodeWithTag(STRICT_ACTIVATE_TAG).getUnclippedBoundsInRoot().width
        assertTrue("Hero stretched to $heroWidth past $PageWidth", heroWidth <= PageWidth)
        assertTrue("Activate button stretched to $btnWidth past $PageWidth", btnWidth <= PageWidth)
    }

    @Test
    fun selectingPresetAndConfirmingStartsChosenDuration() {
        var startedMinutes = 0
        setStrict(active = false, onActivate = { startedMinutes = it })

        compose.onNodeWithText("2 hours").performScrollTo().performClick()
        compose.onNodeWithTag(STRICT_ACTIVATE_TAG).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Start lock").performClick()
        compose.waitForIdle()

        assertEquals(120, startedMinutes)
    }
}
