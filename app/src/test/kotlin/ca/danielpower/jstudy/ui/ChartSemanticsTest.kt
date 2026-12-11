package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The study days and Stats charts as one item each, tapped anywhere (#678). */
@RunWith(RobolectricTestRunner::class)
class ChartSemanticsTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val today = LocalDate.of(2026, 12, 5).toEpochDay() // a Saturday, so the last week is full

    // Older than the calendar's six weeks, so it shows the latest of them (#1807).
    private val old = today - 7 * 30

    // A phone's row, which the calendar fills: seven days of 40 dp, 4 apart, 44 across and 32 down.
    private val row = 304.dp

    private fun show(content: @Composable () -> Unit) =
        compose.setContent { MaterialTheme { content() } } // not JStudyTheme, whose fonts unit tests lack

    @Test
    fun `the study days are one item with no buttons`() {
        show { Box(Modifier.width(row)) { StudyHeatmap(mapOf(today - 1 to 3, old to 1), setOf(today), emptySet(), today) } }
        compose.onNodeWithContentDescription("Chart: 2 study days in the last 6 weeks").assertExists()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
        compose.onNodeWithText("Some reading today").assertExists()
        // The colour key means nothing unseen.
        compose.onAllNodesWithText("Less").assertCountEquals(0)
    }

    @Test
    fun `a tap between squares picks the nearest day`() {
        show { Box(Modifier.width(row)) { StudyHeatmap(mapOf(today - 7 to 3, old to 1), emptySet(), emptySet(), today) } }
        // The gap just right of last Saturday's square, in the fifth of six weeks, nearer to it than to that Sunday's.
        compose.onNodeWithContentDescription("Chart: 1 study day in the last 6 weeks").performTouchInput {
            click(Offset((5 * 44 + 41.5f).dp.toPx(), (4 * 32 + 14).dp.toPx()))
        }
        compose.onNodeWithText("3 answers on", substring = true).assertExists()
    }

    @Test
    fun `a tap anywhere on the bars picks the nearest one`() {
        var picked: Int? = null
        show {
            Box(Modifier.width(300.dp)) {
                Bars(List(30) { it to it }, Color.Black, picked, "the bars") { picked = it }
            }
        }
        // Above a short bar counts as that bar.
        compose.onNodeWithContentDescription("the bars").performTouchInput { click(Offset(width * 2.5f / 30, 1f)) }
        compose.runOnIdle { assertEquals(2, picked) }
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun `right to left, a tap picks the bar and day drawn under it`() {
        var picked: Int? = null
        show {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.width(row)) {
                    Bars(List(30) { it to it }, Color.Black, picked, "the bars") { picked = it }
                    StudyHeatmap(mapOf(today - 7 to 3, old to 1), emptySet(), emptySet(), today)
                }
            }
        }
        // The first bar and Monday are on the right.
        compose.onNodeWithContentDescription("the bars").performTouchInput { click(Offset(width - 2f, 1f)) }
        compose.runOnIdle { assertEquals(0, picked) }
        compose.onNodeWithContentDescription("Chart: 1 study day in the last 6 weeks").performTouchInput {
            click(Offset(width - (5 * 44 + 20).dp.toPx(), (4 * 32 + 14).dp.toPx()))
        }
        compose.onNodeWithText("3 answers on", substring = true).assertExists()
    }

    @Test
    fun `the study day line counts answers and never chapters`() {
        assertEquals("13 answers and some reading today", studyDayLine(13, read = true, kana = false, "today"))
        assertEquals("1 answer today", studyDayLine(1, read = false, kana = false, "today"))
        assertEquals("13 answers, some kana and some reading today", studyDayLine(13, read = true, kana = true, "today"))
        assertEquals("Some kana and some reading today", studyDayLine(0, read = true, kana = true, "today"))
        assertEquals("Some kana today", studyDayLine(0, read = false, kana = true, "today"))
        assertEquals("Some reading today", studyDayLine(0, read = true, kana = false, "today"))
        assertEquals("Nothing studied today", studyDayLine(0, read = false, kana = false, "today"))
    }

    @Test
    fun `a few days' study is a calendar a week a row, said as the weeks so far (#1778)`() {
        show { Box(Modifier.width(row)) { StudyHeatmap(mapOf(today - 1 to 3), setOf(today), emptySet(), today) } }
        val chart = compose.onNodeWithContentDescription("Chart: 2 study days in the last week")
        // The whole row, not a column of small squares at its left.
        chart.assertWidthIsEqualTo(row)
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
        // Yesterday, Friday, is the fifth square of the week's row, Monday first.
        chart.performTouchInput { click(Offset((4 * 44 + 20).dp.toPx(), 14.dp.toPx())) }
        compose.onNodeWithText("3 answers on", substring = true).assertExists()
    }

    @Test
    fun `a day of kana alone is a study day on the map`() {
        show { Box(Modifier.width(row)) { StudyHeatmap(emptyMap(), emptySet(), setOf(today, old), today) } }
        compose.onNodeWithContentDescription("Chart: 1 study day in the last 6 weeks").assertExists()
        compose.onNodeWithText("Some kana today").assertExists()
    }

    @Test
    fun `the bar charts say how many days have anything and the fullest`() {
        assertEquals(
            "Chart: reviews due on 2 of 4 days, most tomorrow, 12 reviews",
            barsSummary(listOf(5, 12, 0, 0), "review", " due", today, firstOffset = 0),
        )
        assertEquals(
            "Chart: answers on 1 of 3 days, most today, 1 answer",
            barsSummary(listOf(0, 0, 1), "answer", "", today, firstOffset = -2),
        )
        assertEquals("Chart: no answers on any of 3 days", barsSummary(listOf(0, 0, 0), "answer", "", today, firstOffset = -2))
    }

    @Test
    fun `six months of study days are still a calendar that fills the row, its latest six weeks (#1807)`() {
        val days = (0L until 182L).associate { today - it to 1 + (it % 5).toInt() }
        show { Box(Modifier.width(row)) { StudyHeatmap(days, emptySet(), emptySet(), today) } }
        val chart = compose.onNodeWithContentDescription("Chart: 41 study days in the last 6 weeks")
        chart.assertWidthIsEqualTo(row).assertHeightIsEqualTo((6 * 28 + 5 * 4).dp)
        // Its first square is the Monday six weeks back.
        chart.performTouchInput { click(Offset(20.dp.toPx(), 14.dp.toPx())) }
        compose.onNodeWithText("on Oct 26, 2026", substring = true).assertExists()
    }

    @Test
    fun `on a wide screen the calendar's days stop at 48 dp`() {
        show { Box(Modifier.requiredWidth(600.dp)) { StudyHeatmap(mapOf(today to 1), emptySet(), emptySet(), today) } }
        compose.onNodeWithContentDescription("Chart: 1 study day in the last week").assertWidthIsEqualTo((7 * 48 + 6 * 4).dp)
    }

    @Test
    fun `the Stats link is 48 dp to touch`() {
        show { Box(Modifier.testTag("row")) { StatsLink {} } }
        compose.onNodeWithText("Stats").assertHasClickAction().assertHeightIsAtLeast(48.dp)
        // The row it sits in is no taller than its text and padding.
        val link = compose.onNodeWithText("Stats").getUnclippedBoundsInRoot()
        assertTrue(compose.onNodeWithTag("row").getUnclippedBoundsInRoot().height < link.height)
    }
}
