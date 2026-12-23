package com.appblocker

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.data.AdultOff
import com.appblocker.data.DeviceBoot
import com.appblocker.data.LearnedSites
import com.appblocker.data.SettingsStore
import com.appblocker.ui.GATE_PARAGRAPH_TAG
import com.appblocker.ui.KeywordsScreen
import com.appblocker.ui.LearnedSiteGates
import com.appblocker.ui.LearnedSiteList
import com.appblocker.ui.rememberLearnedSites
import com.appblocker.ui.theme.AppBlockerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Taking a wrongly learned website off, as it is on the phone (invariant 149): the bin asks for the paragraph,
 * nothing changes until the wait is over, and afterwards the site stays off. What this writes is put back.
 *
 * The clock is stopped wherever the paragraph can open, for the reason [FrictionGateTest] gives.
 */
@RunWith(AndroidJUnit4::class)
class LearnedSiteListTest {

    @get:Rule
    val compose = createComposeRule()

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val settings: SharedPreferences get() = ctx.getSharedPreferences("appblocker_prefs", Context.MODE_PRIVATE)
    private val sets = listOf("learned_domains", "learned_sites_freed", "danger_site_evidence")
    private var before = emptyMap<String, Set<String>?>()

    private val wrong = "wrong.example"
    private val other = "other.example"
    private val chrome = "com.android.chrome"
    private val firefox = "org.mozilla.firefox"
    private val minute = 60_000L

    @Before
    fun twoLearnedSites() {
        compose.mainClock.autoAdvance = false
        before = sets.associateWith { settings.getStringSet(it, null)?.toSet() }
        settings.edit().apply { sets.forEach(::remove) }.commit()
        SettingsStore.setLearnedDomains(ctx, setOf(wrong, other))
    }

    @After
    fun putBack() {
        settings.edit().apply {
            for ((key, value) in before) if (value == null) remove(key) else putStringSet(key, value)
        }.commit()
        for (site in listOf(wrong, other)) SettingsStore.clearAdultOffRequest(ctx, AdultOff.Site(site))
    }

    private fun settle() {
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    private fun show(strict: Boolean = false, fontScale: Float = 1f) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppBlockerTheme(darkTheme = true) {
                    val sites = rememberLearnedSites()
                    Box(Modifier.fillMaxSize()) {
                        LearnedSiteList(sites, strictActive = strict)
                        LearnedSiteGates(sites)
                    }
                }
            }
        }
        settle()
    }

    private fun openTheList() {
        compose.onNodeWithText(ctx.getString(R.string.learned_title)).performClick()
        settle()
    }

    private fun bin(site: String) = compose.onNodeWithContentDescription(ctx.getString(R.string.learned_remove, site))

    /** A wait for [site] that ended [ago] milliseconds before now. */
    private fun waitOver(site: String, ago: Long) =
        SettingsStore.setAdultOffRequest(ctx, AdultOff.Site(site), -ago, DeviceBoot.count(ctx))

    private fun learned() = SettingsStore.learnedDomains(ctx)

    @Test
    fun theNamesAreOutOfSightAndTheBinAsksForTheParagraph() {
        show()
        compose.onNodeWithText(wrong).assertDoesNotExist()
        openTheList()
        compose.onNodeWithText(wrong).assertIsDisplayed()
        bin(wrong).performClick()
        settle()

        compose.onNodeWithTag(GATE_PARAGRAPH_TAG).assertIsDisplayed()
        compose.onNodeWithText(ctx.getString(R.string.gate_site_title)).assertIsDisplayed()
        assertNull("the wait starts once the paragraph is typed", SettingsStore.adultOffRequest(ctx, AdultOff.Site(wrong)))
        AdultOff.set(ctx, AdultOff.Site(wrong), on = false, strict = false)
        assertEquals("the write refuses it too", setOf(wrong, other), learned())
    }

    @Test
    fun whileTheWaitRunsTheBinIsAsleepAndCancelEndsIt() {
        AdultOff.startWait(ctx, AdultOff.Site(wrong))
        show(fontScale = 1.5f)
        openTheList()
        compose.onNodeWithText("stays blocked for another", substring = true).assertIsDisplayed()
        bin(wrong).assertIsNotEnabled()
        bin(other).assertIsEnabled()
        AdultOff.set(ctx, AdultOff.Site(wrong), on = false, strict = false)
        assertEquals(setOf(wrong, other), learned())

        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertNull(SettingsStore.adultOffRequest(ctx, AdultOff.Site(wrong)))
        bin(wrong).assertIsEnabled()
    }

    /** The list on the screen follows, the other site stays, and two more browsers do not bring it back. */
    @Test
    fun onceTheWaitIsOverItComesOffForGood() {
        waitOver(wrong, ago = minute)
        show()
        openTheList()
        compose.onNodeWithText("You can remove it now", substring = true).assertIsDisplayed()
        AdultOff.set(ctx, AdultOff.Site(other), on = false, strict = false)
        assertEquals("the other one has not waited", setOf(wrong, other), learned())
        bin(wrong).performClick()
        settle()

        assertEquals(setOf(other), learned())
        compose.onNodeWithText(wrong).assertDoesNotExist()
        compose.onNodeWithText(other).assertIsDisplayed()
        compose.onAllNodesWithTag(GATE_PARAGRAPH_TAG).assertCountEquals(0)
        assertNull("used up", SettingsStore.adultOffRequest(ctx, AdultOff.Site(wrong)))

        for (browser in listOf(chrome, firefox)) {
            LearnedSites.caught(ctx, wrong, browser)
            LearnedSites.caught(ctx, "third.example", browser)
        }
        assertEquals("the phone still learns, only not this one", setOf(other, "third.example"), learned())
    }

    @Test
    fun strictModeAndAMissedHalfHourBothHoldIt() {
        waitOver(wrong, ago = minute)
        show(strict = true)
        openTheList()
        bin(wrong).assertIsNotEnabled()
        AdultOff.set(ctx, AdultOff.Site(wrong), on = false, strict = true)
        assertNotNull(SettingsStore.adultOffRequest(ctx, AdultOff.Site(wrong)))
        waitOver(wrong, ago = 31 * minute)
        AdultOff.set(ctx, AdultOff.Site(wrong), on = false, strict = false)
        assertEquals(setOf(wrong, other), learned())
    }

    /** The whole screen it lives on: at the bottom, and not there at all while there is nothing to show. */
    @Test
    fun theBlockedWordsScreenHasItAtTheBottom() {
        compose.mainClock.autoAdvance = true
        compose.setContent { AppBlockerTheme(darkTheme = true) { KeywordsScreen(strictActive = false, onBack = {}) } }
        val title = ctx.getString(R.string.learned_title)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(title))
        compose.onNodeWithText(title).assertIsDisplayed()

        compose.runOnUiThread { SettingsStore.setLearnedDomains(ctx, emptySet()) }
        compose.waitForIdle()
        compose.onNodeWithText(title).assertDoesNotExist()
    }
}
