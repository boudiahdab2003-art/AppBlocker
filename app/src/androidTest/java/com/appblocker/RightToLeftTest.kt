package com.appblocker

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.appblocker.data.Schedule
import com.appblocker.data.ScheduleType
import com.appblocker.ui.BarChart
import com.appblocker.ui.INSIGHTS_BARS_TAG
import com.appblocker.ui.ScheduleCard
import com.appblocker.ui.theme.AppBlockerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What Compose does not turn round for Arabic by itself (invariant 147): a picture drawn on a Canvas, and the
 * place and the way of a finger. The labels around them do turn. So every hour and day on Insights stood
 * under another one's bar, and a schedule went against the finger that swiped it.
 */
@RunWith(AndroidJUnit4::class)
class RightToLeftTest {

    @get:Rule
    val compose = createComposeRule()

    private var way by mutableStateOf(LayoutDirection.Ltr)

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides way) {
            AppBlockerTheme(darkTheme = true) { content() }
        }
    }

    private fun bothWays(check: (LayoutDirection) -> Unit) {
        for (each in LayoutDirection.values()) {
            compose.runOnUiThread { way = each }
            compose.waitForIdle()
            check(each)
        }
    }

    /** Every window's texts and where they are. These tests run on a phone nobody watches, so a failure has to tell. */
    private fun screen() = compose.onAllNodes(isRoot()).printToString(maxDepth = 20)

    private fun boxOf(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

    /** The middle of what is drawn in [colour] inside [box], read off the picture itself. */
    private fun drawnMiddle(colour: Int, box: Rect): Float {
        val view = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(picture)) }
        val y = (box.top + box.height * 0.75f).toInt()
        val hits = (box.left.toInt() until box.right.toInt()).filter { picture.getPixel(it, y) == colour }
        assertTrue("no bar was drawn in the picked bar's colour", hits.isNotEmpty())
        return hits.average().toFloat()
    }

    /** The picked bar is drawn over its own label, and a finger over a label reads that label's hour. */
    @Test
    fun everyBarStandsOverItsOwnHour() {
        val hours = listOf(0, 6, 12, 18, 23)
        val values = IntArray(24) { if (it == 6) 60 else 0 }
        var read = -1
        var colour = 0
        show {
            colour = MaterialTheme.colorScheme.primary.toArgb()
            Column {
                BarChart(
                    values = values, maxMinutes = 60,
                    bottomLabels = hours.map { "label $it" }, yLabels = listOf("1h", "30m", "0s"),
                    readoutLabel = { read = it; "hour $it" },
                )
            }
        }
        bothWays { way ->
            val bars = compose.onNodeWithTag(INSIGHTS_BARS_TAG)
            val box = bars.fetchSemanticsNode().boundsInRoot
            fun hourUnder(x: Float): Float {
                bars.performTouchInput { click(Offset(x - box.left, centerY)) }
                compose.waitForIdle()
                return read.toFloat()
            }
            val drawn = drawnMiddle(colour, box)
            assertEquals("$way, drawn", boxOf("label 6").center.x, drawn, box.width / 24 * 2)
            for (hour in hours) {
                assertEquals("$way, a finger over $hour", hour.toFloat(), hourUnder(boxOf("label $hour").center.x), 2f)
            }
            assertEquals("$way, a finger on the drawn bar", 6f, hourUnder(drawn), 0f)
        }
    }

    /** Towards "Delete" the card goes along with the finger and asks. The other way it stays where it is. */
    @Test
    fun aSwipedScheduleGoesWithTheFinger() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val schedule = Schedule(
            id = 1L, name = "Evening", type = ScheduleType.TIME, startMinutes = 18 * 60, endMinutes = 23 * 60,
            daysMask = 0b1111111, packages = listOf("com.example.app"), enabled = true,
        )
        show { ScheduleCard(schedule, strictActive = false, onToggle = {}, onClick = {}, onDelete = {}) }
        val asks = ctx.getString(R.string.sched_delete_title)
        bothWays { way ->
            val name = compose.onNodeWithText("Evening")
            fun place() = name.fetchSemanticsNode().positionInRoot.x
            val start = place()
            val width = compose.onRoot().fetchSemanticsNode().size.width
            val step = width * 0.05f * if (way == LayoutDirection.Rtl) 1 else -1

            name.performTouchInput { down(center); repeat(10) { moveBy(Offset(-step, 0f)) }; up() }
            compose.waitForIdle()
            assertEquals("$way: there is nothing on that side", start, place(), 1f)
            compose.onNodeWithText(asks).assertDoesNotExist()

            name.performTouchInput { down(center); repeat(10) { moveBy(Offset(step, 0f)) } }
            compose.waitForIdle()
            assertTrue("$way: the card went against the finger", (place() - start) * step > 0)
            val pulled = place()
            name.performTouchInput { up() }
            compose.waitForIdle()
            val atOnce = screen()
            try {
                compose.onNodeWithText(asks).assertIsDisplayed()
            } catch (e: AssertionError) {
                Thread.sleep(1_000)
                compose.waitForIdle()
                throw AssertionError(
                    "$way: let go at $pulled of $width, now at ${place()}, and no question to be seen." +
                        "\n--- at once\n$atOnce\n--- a second later\n${screen()}", e,
                )
            }
            compose.onNodeWithText(ctx.getString(R.string.common_cancel)).performClick()
            compose.waitForIdle()
            assertEquals("$way: Cancel puts it back", start, place(), 1f)
        }
    }
}
