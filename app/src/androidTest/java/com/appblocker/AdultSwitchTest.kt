package com.appblocker

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.data.AdultOff
import com.appblocker.data.DeviceBoot
import com.appblocker.data.SettingsStore
import com.appblocker.ui.AdultOffGate
import com.appblocker.ui.AdultSwitchRow
import com.appblocker.ui.GATE_PARAGRAPH_TAG
import com.appblocker.ui.rememberAdultSwitch
import com.appblocker.ui.theme.AppBlockerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The way out of an adult switch, as it is on the phone (invariant 146). Two taps used to switch the whole
 * site list off; the tap has to open the paragraph instead, and nothing may change before the wait is over.
 *
 * The clock is stopped before anything is drawn, for the reason [FrictionGateTest] gives: the paragraph's
 * countdown never lets the screen go idle. This writes the app's own settings on the device under test and
 * puts them back; rendering tests run on an emulator, never on the owner's phone.
 */
@RunWith(AndroidJUnit4::class)
class AdultSwitchTest {

    @get:Rule
    val compose = createComposeRule()

    private val ctx: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val sites = AdultOff.Switch.SITES
    private val minute = 60_000L

    /** What the row asked its screen for, in order. */
    private val asked = mutableListOf<Boolean>()

    @Before
    fun freezeTheCountdown() {
        compose.mainClock.autoAdvance = false
        putBack()
    }

    @After
    fun putBack() {
        SettingsStore.setBlockAdult(ctx, true)
        SettingsStore.clearAdultOffRequest(ctx, sites)
    }

    private fun settle() {
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    private fun show() {
        compose.setContent {
            AppBlockerTheme(darkTheme = true) {
                val state = rememberAdultSwitch(sites)
                Box(Modifier.fillMaxSize()) {
                    Column {
                        AdultSwitchRow(
                            state = state,
                            title = "Porn sites blocking",
                            desc = "Detects and blocks adult sites in your browsers.",
                            on = true,
                            strictActive = false,
                            waiting = R.string.editor_porn_waiting,
                            unlocked = R.string.editor_porn_unlocked,
                        ) { asked += it }
                    }
                    AdultOffGate(state, detail = R.string.gate_sites_detail)
                }
            }
        }
        settle()
    }

    private fun tapTheSwitch() {
        compose.onNode(isToggleable()).performClick()
        settle()
    }

    /** A wait that ended [ago] milliseconds before now. */
    private fun waitOver(ago: Long) =
        SettingsStore.setAdultOffRequest(ctx, sites, -ago, DeviceBoot.count(ctx))

    @Test
    fun aTapOpensTheParagraphAndChangesNothing() {
        show()
        tapTheSwitch()

        compose.onNodeWithTag(GATE_PARAGRAPH_TAG).assertIsDisplayed()
        assertEquals(emptyList<Boolean>(), asked)
        assertNull("the wait starts once the paragraph is typed", SettingsStore.adultOffRequest(ctx, sites))
        AdultOff.set(ctx, sites, on = false, strict = false)
        assertTrue("the write refuses it too", SettingsStore.blockAdult(ctx))
    }

    @Test
    fun whileTheWaitRunsNothingSwitchesItOff() {
        AdultOff.startWait(ctx, sites)
        show()
        compose.onNodeWithText("Adult sites stay blocked for another", substring = true).assertIsDisplayed()
        tapTheSwitch()

        compose.onAllNodesWithTag(GATE_PARAGRAPH_TAG).assertCountEquals(0)
        assertEquals(emptyList<Boolean>(), asked)
        AdultOff.set(ctx, sites, on = false, strict = false)
        assertTrue(SettingsStore.blockAdult(ctx))

        // Saving something else on the same page leaves the wait alone; Cancel ends it.
        AdultOff.set(ctx, sites, on = true, strict = false)
        assertTrue(SettingsStore.adultOffRequest(ctx, sites) != null)
        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertNull(SettingsStore.adultOffRequest(ctx, sites))
    }

    @Test
    fun onceTheWaitIsOverItWorksExceptDuringStrict() {
        waitOver(ago = minute)
        show()
        compose.onNodeWithText("then Save", substring = true).assertIsDisplayed()
        tapTheSwitch()
        assertEquals(listOf(false), asked)

        AdultOff.set(ctx, sites, on = false, strict = true)
        assertTrue("Strict Mode refuses it", SettingsStore.blockAdult(ctx))
        AdultOff.set(ctx, sites, on = false, strict = false)
        assertFalse(SettingsStore.blockAdult(ctx))
        assertNull("used up", SettingsStore.adultOffRequest(ctx, sites))

        AdultOff.set(ctx, sites, on = true, strict = true)
        assertTrue("on is always allowed", SettingsStore.blockAdult(ctx))
    }

    @Test
    fun aHalfHourThatWasMissedStartsOver() {
        waitOver(ago = 31 * minute)
        show()
        AdultOff.set(ctx, sites, on = false, strict = false)
        assertTrue(SettingsStore.blockAdult(ctx))
        tapTheSwitch()

        compose.onNodeWithTag(GATE_PARAGRAPH_TAG).assertIsDisplayed()
        assertEquals(emptyList<Boolean>(), asked)
    }

    /** The editor's switch can be ahead of what is stored. Taking back an "on" that was never saved weakens
     *  nothing, so it needs no paragraph. */
    @Test
    fun takingBackAnUnsavedOnIsFree() {
        SettingsStore.setBlockAdult(ctx, false)
        show()
        tapTheSwitch()

        compose.onAllNodesWithTag(GATE_PARAGRAPH_TAG).assertCountEquals(0)
        assertEquals(listOf(false), asked)
    }
}
