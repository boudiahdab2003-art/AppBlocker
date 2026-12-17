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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.appblocker.data.ItemLocks
import com.appblocker.ui.ActiveLockEntry
import com.appblocker.ui.LOCKS_ACTIVE_CARD_TAG
import com.appblocker.ui.LOCKS_DAY_CHIP_TAG
import com.appblocker.ui.LOCKS_HERO_TAG
import com.appblocker.ui.LOCKS_LIST_TAG
import com.appblocker.ui.LOCKS_PICKER_CONFIRM_TAG
import com.appblocker.ui.LockDisplayItem
import com.appblocker.ui.LocksContent
import com.appblocker.ui.theme.AppBlockerTheme
import com.appblocker.ui.theme.PageWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rendering tests for the redesigned Locks screen ("Calm Vault Cards").
 *
 * Verifies active lock cards, ready-to-lock rows, the day-picker dialog, 1.5× large system font,
 * light/dark modes, and 1000dp tablet width capping.
 */
@RunWith(AndroidJUnit4::class)
class LocksScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val sampleLocked = listOf(
        ActiveLockEntry(
            item = LockDisplayItem(ItemLocks.Kind.APP, "com.tiktok", "TikTok", accentColor = 0xFF1F2937),
            remainingMs = 30L * 24 * 60 * 60_000L,
            progress = 0.25f,
        ),
        ActiveLockEntry(
            item = LockDisplayItem(ItemLocks.Kind.WORD, "reddit.com", "reddit.com"),
            remainingMs = 50L * 24 * 60 * 60_000L,
            progress = 0.14f,
        ),
    )

    private val sampleFreeApps = listOf(
        LockDisplayItem(ItemLocks.Kind.APP, "com.twitter.android", "X", accentColor = 0xFF111827),
    )

    private val sampleFreeWords = listOf(
        LockDisplayItem(ItemLocks.Kind.WORD, "shorts", "shorts"),
    )

    private fun setLocks(
        darkTheme: Boolean = true,
        fontScale: Float = 1f,
        width: Dp? = null,
        onLock: (LockDisplayItem, Int) -> Unit = { _, _ -> },
    ) {
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                AppBlockerTheme(darkTheme = darkTheme) {
                    val modifier = if (width == null) Modifier.fillMaxWidth() else Modifier.width(width)
                    Box(modifier) {
                        LocksContent(
                            locked = sampleLocked,
                            freeApps = sampleFreeApps,
                            freeWords = sampleFreeWords,
                            onBack = {},
                            onLock = onLock,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun activeLocksAndButtonsSurviveLargeSystemFontInLightMode() {
        setLocks(darkTheme = false, fontScale = 1.5f)

        compose.onNodeWithTag(LOCKS_HERO_TAG).assertIsDisplayed()
        compose.onAllNodesWithTag(LOCKS_ACTIVE_CARD_TAG)[0].assertIsDisplayed()
        compose.onNodeWithText("TikTok").assertIsDisplayed()
    }

    @Test
    fun tabletWidthCapsHeroInsidePageWidth() {
        setLocks(darkTheme = true, width = 1000.dp)

        val heroWidth = compose.onNodeWithTag(LOCKS_HERO_TAG).getUnclippedBoundsInRoot().width
        assertTrue("Locks hero stretched to $heroWidth past $PageWidth", heroWidth <= PageWidth)
    }

    @Test
    fun pickingDaysInDialogConfirmsChosenLengthAtLargeFont() {
        var lockedKey: String? = null
        var lockedDays = 0
        setLocks(darkTheme = true, fontScale = 1.5f, onLock = { item, days ->
            lockedKey = item.key
            lockedDays = days
        })

        // Tap the first Lock row (X) — scroll the LazyColumn to it even at 1.5x font scale.
        compose.onNodeWithTag(LOCKS_LIST_TAG).performScrollToNode(hasText("X"))
        compose.onNodeWithText("X").performClick()
        compose.waitForIdle()

        compose.onAllNodesWithTag(LOCKS_DAY_CHIP_TAG).assertCountEquals(ItemLocks.DAY_CHOICES.size)
        compose.onNodeWithText("50 days").performClick()
        compose.onNodeWithTag(LOCKS_PICKER_CONFIRM_TAG).assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.waitForIdle()

        assertEquals("com.twitter.android", lockedKey)
        assertEquals(50, lockedDays)
    }
}
