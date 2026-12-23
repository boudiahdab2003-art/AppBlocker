package com.appblocker

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.appblocker.data.changelog
import com.appblocker.ui.ChangelogScreen
import com.appblocker.ui.theme.AppBlockerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The page he opens after an update. Every bold sentence on it used to stand between two pairs of stars. */
@RunWith(AndroidJUnit4::class)
class ChangelogScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun boldIsBoldAndNotStars() {
        compose.setContent { AppBlockerTheme(darkTheme = true) { ChangelogScreen(onBack = {}) } }
        val first = changelog.first().points.first { it.startsWith("**") }.replace("**", "")
        compose.onNodeWithText(first).assertExists()
        compose.onAllNodes(hasText("**", substring = true)).assertCountEquals(0)
    }
}
