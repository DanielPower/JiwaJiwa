package ca.danielpower.jstudy.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A scrolling page shows no half line at its foot (#1732). */
@RunWith(RobolectricTestRunner::class)
class FoldTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun `a line the foot would cut waits below it`() {
        val lines = listOf(0 to 20, 40 to 60, 80 to 100)
        // Cut in half: the page stops above it.
        assertEquals(80, foldCut(lines, 90))
        // Between lines, or at a line's edge, nothing is cut.
        assertEquals(70, foldCut(lines, 70))
        assertEquals(60, foldCut(lines, 60))
        assertEquals(80, foldCut(lines, 80))
    }

    @Test
    fun `stopping above one line doesn't cut the one beside it`() {
        // The study days' line, two lines tall, beside its key: the page stops above both.
        assertEquals(30, foldCut(listOf(40 to 80, 30 to 50), 70))
    }

    @Test
    fun `a line taller than the view never leaves it blank`() {
        // Seen from 50 down, a 100-tall view: the line from 40 to 300 starts above its top, so the foot cuts as it falls.
        assertEquals(100, foldClip(listOf(40 to 300), 50, 100))
        // One starting just at the top is the same.
        assertEquals(100, foldClip(listOf(50 to 300), 50, 100))
        // A short line the foot cuts still waits below it.
        assertEquals(70, foldClip(listOf(120 to 180), 50, 100))
    }

    @Test
    fun `a column knows where its marked lines are, and leaves out one that's gone`() {
        val lines = FoldLines()
        val shown = mutableStateOf(true)
        var px = 0f
        compose.setContent {
            px = LocalDensity.current.density
            FoldColumn(ScrollState(0), Modifier.size(100.dp), lines = lines) {
                Spacer(Modifier.height(90.dp))
                if (shown.value) Spacer(Modifier.fillMaxWidth().height(20.dp).wholeAtFold())
            }
        }
        compose.waitForIdle()
        val (top, bottom) = lines.spans.values.single()
        assertEquals((90 * px).toInt(), top)
        assertEquals((110 * px).toInt(), bottom)
        // It crosses the foot at 100 dp, so the page stops above it.
        assertEquals(top, foldCut(lines.spans.values, (100 * px).toInt()))
        shown.value = false
        compose.waitForIdle()
        assertEquals(0, lines.spans.size)
    }

    @Test
    fun `the study days' calendar starts above the foot and is cut between rows, never through one (#2050)`() {
        val lines = FoldLines()
        var px = 0f
        compose.setContent {
            px = LocalDensity.current.density
            FoldColumn(ScrollState(0), Modifier.size(320.dp), lines = lines) {
                StudyHeatmap(mapOf(100L to 5, 60L to 2), emptySet(), emptySet(), today = 100L)
            }
        }
        compose.waitForIdle()
        // A foot through the third week's row stops the page at that row's top, with the rows above it showing.
        val rows = lines.spans.values.sortedBy { it.first }
        val third = rows[2]
        val foot = (third.first + third.second) / 2
        val cut = foldCut(lines.spans.values, foot)
        assertEquals(third.first, cut)
        assert(cut > (40 * px).toInt()) { "the calendar waited below the foot whole: $cut" }
    }

    @Test
    fun `the study days' heading goes with its initials and first row, never left alone over a gap (#2050)`() {
        val lines = FoldLines()
        var px = 0f
        compose.setContent {
            px = LocalDensity.current.density
            FoldColumn(ScrollState(0), Modifier.size(320.dp), lines = lines) {
                Spacer(Modifier.height(100.dp))
                StudyHeatmap(mapOf(100L to 5), emptySet(), emptySet(), today = 100L) { Spacer(Modifier.fillMaxWidth().height(30.dp)) }
            }
        }
        compose.waitForIdle()
        // A foot through the days' initials, just under the heading: the page stops above the heading too.
        assertEquals((100 * px).toInt(), foldCut(lines.spans.values, (140 * px).toInt()))
    }

    @Test
    fun `the study days' heading stays a heading for TalkBack inside the calendar's block`() {
        compose.setContent {
            StudyHeatmap(mapOf(100L to 5), emptySet(), emptySet(), today = 100L) { SectionLabel("Study days") }
        }
        compose.onNodeWithText("STUDY DAYS").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun `the reviews coming up wait below the foot whole, never bars cut in half`() {
        val lines = FoldLines()
        var px = 0f
        compose.setContent {
            px = LocalDensity.current.density
            FoldColumn(ScrollState(0), Modifier.size(320.dp), lines = lines) {
                Spacer(Modifier.height(100.dp))
                ComingUp(listOf(21, 9, 16, 5, 3, 6, 1), today = 100L)
            }
        }
        compose.waitForIdle()
        // A foot through the bars: the page stops above the heading.
        assertEquals((100 * px).toInt(), foldCut(lines.spans.values, (140 * px).toInt()))
    }
}
