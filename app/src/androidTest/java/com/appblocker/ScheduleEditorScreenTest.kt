package com.appblocker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.appblocker.data.Schedule
import com.appblocker.data.ScheduleType
import com.appblocker.ui.AppItem
import com.appblocker.ui.SCHED_DAY_CHIP_TAG
import com.appblocker.ui.SCHED_HERO_TAG
import com.appblocker.ui.SCHED_LIST_TAG
import com.appblocker.ui.SCHED_SAVE_BTN_TAG
import com.appblocker.ui.SCHED_STEPPER_TAG
import com.appblocker.ui.ScheduleEditorContent
import com.appblocker.ui.theme.AppBlockerTheme
import com.appblocker.ui.theme.PageWidth
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rendering tests for the redesigned Schedule Editor ("Calm Blueprint Cards").
 *
 * Verifies Time schedules at 1.5× large font in Light Mode, stacked Usage Limit steppers and
 * presets in Dark Mode, and tablet width capping on both the hero card and bottom Save button.
 */
@RunWith(AndroidJUnit4::class)
class ScheduleEditorScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val sampleApps = listOf(
        AppItem(packageName = "com.google.android.youtube", label = "YouTube", icon = null, isBlocked = false),
        AppItem(packageName = "com.instagram.android", label = "Instagram", icon = null, isBlocked = false),
    )

    private val sampleTimeSchedule = Schedule(
        id = 1L,
        name = "Work & Focus",
        type = ScheduleType.TIME,
        startMinutes = 9 * 60,
        endMinutes = 17 * 60,
        daysMask = 0b0111110,
        packages = listOf("com.google.android.youtube"),
        enabled = true,
    )

    private fun showEditor(
        type: ScheduleType,
        existing: Schedule? = null,
        darkTheme: Boolean = true,
        fontScale: Float = 1f,
        widthDp: Int? = null,
        onSave: (Schedule) -> Unit = {},
    ) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppBlockerTheme(darkTheme = darkTheme) {
                    val mod = if (widthDp != null) Modifier.requiredWidth(widthDp.dp) else Modifier
                    Box(mod) {
                        ScheduleEditorContent(
                            type = type,
                            existing = existing,
                            strictActive = false,
                            installedApps = sampleApps,
                            savedPlaces = emptyList(),
                            hasUsageAccess = true,
                            hasFineLocation = true,
                            hasBackgroundLocation = true,
                            onBack = {},
                            onDelete = {},
                            onToggleEnabledImmediate = {},
                            onSave = onSave,
                            onOpenUsageAccess = {},
                            onRequestLocationPermission = {},
                            onOpenAppDetails = {},
                            onCaptureLocation = {},
                            onSavePlace = { _, _, _ -> },
                            onDeletePlace = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun timeScheduleSurvivesLargeFontInLightMode() {
        showEditor(
            type = ScheduleType.TIME,
            existing = sampleTimeSchedule,
            darkTheme = false,
            fontScale = 1.5f,
        )

        compose.onNodeWithTag(SCHED_HERO_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SCHED_SAVE_BTN_TAG).assertIsDisplayed()
        compose.onNodeWithTag(SCHED_LIST_TAG).performScrollToNode(hasText("Weekdays"))
        compose.onAllNodesWithTag(SCHED_DAY_CHIP_TAG).assertCountEquals(7)
    }

    /** Invariant 147. The dial as well: a phone that counts to 24 has no AM or PM to choose. */
    @Test
    fun timesAreShownAndPickedOnThePhonesClock24() = timesFollowThePhone("24", "09:00", "17:00")

    @Test
    fun timesAreShownAndPickedOnThePhonesClock12() = timesFollowThePhone("12", "9:00 AM", "5:00 PM")

    private fun timesFollowThePhone(hours: String, start: String, end: String) = PhoneSettings.withHours(hours) {
        showEditor(type = ScheduleType.TIME, existing = sampleTimeSchedule)

        compose.onNodeWithText("$start – $end").assertExists()
        compose.onNodeWithTag(SCHED_LIST_TAG).performScrollToNode(hasText(start))
        compose.onNodeWithText(end).assertIsDisplayed()
        compose.onNodeWithText(start).performClick()
        compose.waitForIdle()
        for (half in listOf("AM", "PM")) {
            if (hours == "24") compose.onNodeWithText(half).assertDoesNotExist()
            else compose.onNodeWithText(half).assertIsDisplayed()
        }
    }

    @Test
    fun usageLimitPresetsAndSteppersWorkAtLargeFont() {
        var saved: Schedule? = null
        showEditor(
            type = ScheduleType.USAGE_LIMIT,
            existing = sampleTimeSchedule.copy(type = ScheduleType.USAGE_LIMIT, limitMinutes = 30),
            darkTheme = true,
            fontScale = 1.5f,
            onSave = { saved = it },
        )

        compose.onNodeWithTag(SCHED_LIST_TAG).performScrollToNode(hasText("1 hour"))
        compose.onAllNodesWithTag(SCHED_STEPPER_TAG).assertCountEquals(2)
        compose.onNodeWithText("1 hour").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(SCHED_SAVE_BTN_TAG).performClick()
        compose.waitForIdle()

        assertTrue("expected saved limitMinutes == 60, got ${saved?.limitMinutes}", saved?.limitMinutes == 60)
    }

    @Test
    fun tabletWidthCapsHeroAndBottomSaveInsidePageWidth() {
        showEditor(
            type = ScheduleType.TIME,
            existing = sampleTimeSchedule,
            darkTheme = true,
            widthDp = 900,
        )

        val heroBounds = compose.onNodeWithTag(SCHED_HERO_TAG).getUnclippedBoundsInRoot()
        val heroW = heroBounds.right - heroBounds.left
        assertTrue("hero stretched to $heroW past $PageWidth", heroW <= PageWidth)

        val saveBounds = compose.onNodeWithTag(SCHED_SAVE_BTN_TAG).getUnclippedBoundsInRoot()
        val saveW = saveBounds.right - saveBounds.left
        assertTrue("bottom Save button stretched to $saveW past $PageWidth", saveW <= PageWidth)
    }
}
