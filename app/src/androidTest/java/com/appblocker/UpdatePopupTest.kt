package com.appblocker

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.data.Updater
import com.appblocker.ui.UPDATE_POPUP_TAG
import com.appblocker.ui.UpdatePopup
import com.appblocker.ui.UpdateState
import com.appblocker.ui.UpdateStop
import com.appblocker.ui.theme.AppBlockerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The update popup as it is drawn (invariant 150). It covers the whole app, so what must never happen is that
 * its way out is not there: "Update now", "Later" and "Cancel" stay on screen however long the notes, however
 * large the letters, and on a phone on its side. And a tap beside it puts an offer off but never stops a
 * download that is running.
 */
@RunWith(AndroidJUnit4::class)
class UpdatePopupTest {

    @get:Rule
    val compose = createComposeRule()

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = ctx.getString(id)

    private val calls = mutableListOf<String>()
    private val shortNotes = "A tidier app.\n- **New popup.** This one.\n- **Fixed:** nothing."
    private val longNotes = "The whole app was checked.\n" +
        (1..30).joinToString("\n") { "- **Point $it:** a line that is long enough to need a second one." }

    private fun release(notes: String) = Updater.Release("1.999", notes, "")

    private fun show(state: UpdateState, width: Dp = 360.dp, height: Dp = 640.dp, letters: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, letters)) {
                AppBlockerTheme(darkTheme = true) {
                    Box(Modifier.size(width, height).testTag(WINDOW)) {
                        UpdatePopup(
                            state = state,
                            current = "1.213",
                            onUpdate = { calls += "update ${it.version}" },
                            onLater = { calls += "later" },
                            onCancel = { calls += "cancel" },
                        )
                    }
                }
            }
        }
    }

    /** On screen, and whole: `assertIsDisplayed` is content with a sliver of a button. */
    private fun assertWhole(id: Int) {
        val window = compose.onNodeWithTag(WINDOW).getUnclippedBoundsInRoot()
        val button = compose.onNodeWithText(text(id)).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(
            "\"${text(id)}\" at $button is not whole inside $window",
            button.top >= window.top && button.bottom <= window.bottom &&
                button.left >= window.left && button.right <= window.right,
        )
    }

    @Test
    fun longNotesAndLargeLettersLeaveBothButtonsThere() {
        show(UpdateState.Available(release(longNotes)), width = 320.dp, height = 480.dp, letters = 1.5f)
        assertWhole(R.string.update_now)
        assertWhole(R.string.update_later)
    }

    @Test
    fun onAPhoneOnItsSideBothButtonsAreThere() {
        show(UpdateState.Available(release(longNotes)), width = 640.dp, height = 320.dp)
        assertWhole(R.string.update_now)
        assertWhole(R.string.update_later)
    }

    @Test
    fun theNotesShowNoMarks() {
        show(UpdateState.Available(release(shortNotes)))
        compose.onNodeWithText("New popup. This one.").assertIsDisplayed()
        compose.onNodeWithText("Fixed: nothing.").assertIsDisplayed()
        compose.onAllNodes(hasText("*", substring = true)).assertCountEquals(0)
        compose.onAllNodes(hasText("- ", substring = true)).assertCountEquals(0)
    }

    @Test
    fun aTapBesideTheOfferPutsItOffAndATapOnItDoesNot() {
        show(UpdateState.Available(release(shortNotes)))
        compose.onNodeWithTag(UPDATE_POPUP_TAG).performTouchInput { click(Offset(centerX, 12f)) }
        compose.runOnIdle { assertEquals(emptyList<String>(), calls) }
        compose.onNodeWithTag(WINDOW).performTouchInput { click(Offset(3f, 3f)) }
        compose.runOnIdle { assertEquals(listOf("later"), calls) }
        compose.onNodeWithText(text(R.string.update_now)).performClick()
        compose.runOnIdle { assertEquals(listOf("later", "update 1.999"), calls) }
    }

    @Test
    fun aRunningDownloadStopsOnlyWithCancel() {
        show(UpdateState.Downloading(release(shortNotes), 42))
        compose.onNodeWithText(ctx.getString(R.string.update_percent, 42)).assertIsDisplayed()
        compose.onNodeWithTag(WINDOW).performTouchInput { click(Offset(3f, 3f)) }
        compose.runOnIdle { assertEquals(emptyList<String>(), calls) }
        assertWhole(R.string.common_cancel)
        compose.onNodeWithText(text(R.string.common_cancel)).performClick()
        compose.runOnIdle { assertEquals(listOf("cancel"), calls) }
    }

    @Test
    fun aDownloadThatDidNotComeSaysWhyAndIsOfferedAgain() {
        show(UpdateState.Stopped(release(shortNotes), UpdateStop.DOWNLOAD))
        compose.onNodeWithText(text(R.string.update_failed_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.update_failed_body)).assertIsDisplayed()
        assertWhole(R.string.update_later)
        compose.onNodeWithText(text(R.string.update_try_again)).performClick()
        compose.runOnIdle { assertEquals(listOf("update 1.999"), calls) }
    }

    private companion object {
        const val WINDOW = "window"
    }
}
