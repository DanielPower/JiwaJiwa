package ca.danielpower.jstudy.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.Script
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The kana done page leads with that it's done and what the sitting did, then today's new kana; the chart is a
 * tap away, and opens on today's script (#1414).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class KanaDonePageTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val today = 20_000L

    private fun met(kana: String, on: Long, stage: KanaStage = KanaStage.LEARNING) =
        kana.split(' ').associateWith { KanaProgress(it, stage, introducedDay = on) }

    /** A katakana day: the hiragana's plain rows learned weeks ago, ア's row new today. */
    private val katakanaDay = KanaChart(
        KanaState(KanaKnown.NONE, met("あ い う え お か き く け こ さ し す せ そ", on = today - 14) + met("ア イ ウ エ オ", on = today)),
        today,
    )

    private val done = KanaStep.Done(learned = 5, checked = 12, chart = katakanaDay, laterAt = LATER, more = 5, cardsNext = 0)

    private fun show(fontScale: Float, step: KanaStep.Done = done) {
        compose.setContent {
            WithDefaultFonts {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    JStudyTheme(ThemeMode.LIGHT) {
                        KanaDonePage(step, onSay = {}, onClose = {}, onMain = {}, onMore = {})
                    }
                }
            }
        }
    }

    @Test
    fun `the line under the heading says what the sitting did`() {
        assertEquals(
            // The next check by its time, as Home and the Review tab give it (#1776).
            "5 new kana, 12 checked. ${kanaCheckLine(LATER)}. " +
                "A kana turns clear once you've answered it quickly and right on 2 more days.",
            kanaDoneLine(done),
        )
        val clear = KanaChart(KanaState(KanaKnown.NONE, met("あ", on = today - 30, stage = KanaStage.CLEAR)), today)
        assertEquals("1 new kana.", kanaDoneLine(done.copy(learned = 1, checked = 0, laterAt = null, chart = clear)))
        assertNull(kanaDoneLine(done.copy(learned = 0, checked = 0, laterAt = null, chart = clear)))
    }

    /** A hiragana reader with every katakana met, the latest ones on [last]. */
    private fun allMet(last: Long): KanaStep.Done {
        val state = KanaState(KanaKnown.HIRAGANA, emptyMap())
        val latest = state.sets.last().kana.toSet()
        val progress = state.toLearn.associateWith {
            KanaProgress(it, KanaStage.LEARNING, introducedDay = if (it in latest) last else today - 30)
        }
        return done.copy(chart = KanaChart(KanaState(KanaKnown.HIRAGANA, progress), today))
    }

    @Test
    fun `the day the last new kana comes in, the page says so`() {
        show(2f, allMet(last = today))
        compose.onNodeWithText("That's every new kana. From now on, checks just keep them fresh.").assertExists()
    }

    @Test
    fun `the line isn't there before the last new kana, or after its day`() {
        assertNull(kanaCourseLine(done))
        assertNull(kanaCourseLine(allMet(last = today - 1)))
    }

    @Test
    fun `the chart opens on the script of today's new kana`() {
        assertEquals(Script.KATAKANA, kanaChartScript(katakanaDay))
        val hiraganaDay = KanaChart(KanaState(KanaKnown.NONE, met("あ い う え お", on = today)), today)
        assertEquals(Script.HIRAGANA, kanaChartScript(hiraganaDay))
        // With none new today, the script whose turn it is: here hiragana, as plain hiragana isn't all met (#1990).
        assertEquals(Script.HIRAGANA, kanaChartScript(KanaChart(KanaState(KanaKnown.NONE, met("あ", on = today - 3)), today)))
    }

    private fun leadsWithDone(scale: Float) {
        show(scale)
        val heading = compose.onNodeWithText("Kana practice done").fetchSemanticsNode()
        assertTrue(heading.config.getOrNull(SemanticsProperties.Heading) != null)
        compose.onNodeWithText("New today", ignoreCase = true).assertExists()
        // Today's ア row is on the page; the chart's tabs and legend aren't, until asked for.
        compose.onAllNodesWithText("ア").assertCountEquals(1)
        compose.onAllNodesWithText("Hiragana").assertCountEquals(0)
        compose.onAllNodesWithText("new today").assertCountEquals(0)
        // The done line is on the first screen of a 360 × 640 phone.
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        val line = compose.onNodeWithText("5 new kana, 12 checked.", substring = true).getUnclippedBoundsInRoot()
        assertTrue("line at ${line.top} on a ${screen.bottom} screen at $scale", line.bottom < screen.bottom)
    }

    @Test
    fun `at text size 1 the page leads with done and the new kana, and the chart waits under a fold`() = leadsWithDone(1f)

    @Test
    fun `at text size 2 the page leads with done and the new kana, and the chart waits under a fold`() = leadsWithDone(2f)

    private fun states() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
        .fetchSemanticsNodes().map { it.config[SemanticsProperties.StateDescription] }

    @Test
    fun `under New today a kana is just itself and its sound, and the fold says whether it's open`() {
        show(1f)
        // Only the fold has a state: the heading has said these kana are new today (#1574).
        assertEquals(listOf("Collapsed"), states())
        compose.onNodeWithText("Kana chart", ignoreCase = true).performScrollTo().performClick()
        assertTrue("Expanded" in states())
        // The chart still says where each kana is.
        assertEquals(5, states().count { it == "new today" })
    }

    @Test
    fun `opening the chart shows katakana on a katakana day`() {
        show(1f)
        compose.onNodeWithText("Kana chart", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithText("Katakana").assertIsSelected()
        compose.onNodeWithText("Hiragana").assertIsNotSelected()
        // ア in New today and again in the chart.
        compose.onAllNodesWithText("ア").assertCountEquals(2)
    }

    private companion object {
        const val LATER = 20_000 * 86_400_000L + 12 * 3_600_000L
    }
}
