package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaLesson
import ca.danielpower.jstudy.core.KanaLookNote
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The kana chart's three states, and its legend, tell apart at a glance and to TalkBack (#1670). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class KanaChartTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val today = 20_000L

    private fun met(kana: String, on: Long, stage: KanaStage) =
        kana.split(' ').associateWith { KanaProgress(it, stage, introducedDay = on) }

    /** The vowels clear, the k row learning, the s row new today, the rest not started. */
    private val chart = KanaChart(
        KanaState(
            KanaKnown.NONE,
            met("あ い う え お", today - 30, KanaStage.CLEAR) + met("か き く け こ", today - 3, KanaStage.LEARNING) +
                met("さ し す せ そ", today, KanaStage.LEARNING),
        ),
        today,
    )

    private fun show(fontScale: Float, dark: Boolean = false) {
        compose.setContent {
            WithDefaultFonts {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    JStudyTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        KanaChartView(chart, onSay = {}, Modifier.fillMaxSize().verticalScroll(rememberScrollState()), legend = true)
                    }
                }
            }
        }
    }

    private fun stateOf(kana: String): String? =
        compose.onNode(hasText(kana), useUnmergedTree = false).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    @Test
    fun `each state has its own look, and new today is learning met today`() {
        assertEquals(KanaTileLook.CLEAR, KanaTileLook.of(KanaStage.CLEAR, newToday = false))
        assertEquals(KanaTileLook.LEARNING, KanaTileLook.of(KanaStage.LEARNING, newToday = false))
        assertEquals(KanaTileLook.NEW_TODAY, KanaTileLook.of(KanaStage.LEARNING, newToday = true))
        assertEquals(KanaTileLook.NOT_STARTED, KanaTileLook.of(KanaStage.NEW, newToday = false))
        assertEquals(listOf("new today", "learning", "clear", "not started"), KanaTileLook.entries.map { it.said })
    }

    private fun saysEachState(fontScale: Float, dark: Boolean = false) {
        show(fontScale, dark)
        assertEquals("clear", stateOf("あ"))
        assertEquals("learning", stateOf("か"))
        assertEquals("new today", stateOf("さ"))
        assertEquals("not started", stateOf("た"))
    }

    @Test
    fun `TalkBack says each tile's state`() = saysEachState(1f)

    @Test
    fun `TalkBack says each tile's state at text size 2 in dark`() = saysEachState(2f, dark = true)

    private fun legendFits(fontScale: Float) {
        show(fontScale)
        val width = compose.onRoot().getUnclippedBoundsInRoot().right
        for (look in KanaTileLook.entries) {
            // Each name once, read as itself: its tile only shows it, so it says no state of its own.
            compose.onAllNodesWithText(look.said).assertCountEquals(1)
            val name = compose.onNodeWithText(look.said)
            name.assertIsDisplayed()
            assertTrue("${look.said} at $fontScale", name.getUnclippedBoundsInRoot().right <= width)
            assertEquals(null, name.fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
        }
    }

    @Test
    fun `the legend names every state on screen`() = legendFits(1f)

    @Test
    fun `the legend holds up at text size 2`() = legendFits(2f)

    @Test
    fun `small tsu's, the long vowel's and the borrowed sounds' lessons go straight on to practice, others to their set's intro`() {
        fun lesson(kana: String, line: String? = null, looks: List<KanaLookNote> = emptyList()): KanaStep.Lesson {
            val set = KanaCourse.sets.first { kana in it.kana }
            val intro = KanaStep.Intro(set.kana.map { KanaCourse.unit(it)!! }, emptyMap(), 11, line ?: KanaCourse.introLine(set), looks)
            return KanaStep.Lesson(set.lesson!!, intro)
        }
        assertTrue(lesson("あ").goesToPractice)
        assertTrue(lesson("っ").goesToPractice)
        assertTrue(lesson("ー").goesToPractice)
        // The borrowed sounds' page shows the day's five rows itself, so its intro would only repeat them (#1689).
        assertTrue(lesson("ファ").goesToPractice)
        assertFalse(lesson("ファ", line = "Sounds from other languages. Katakana and hiragana now take turns by day.").goesToPractice)
        assertFalse(lesson("が").goesToPractice)
        assertEquals(KanaLesson.KATAKANA, lesson("ア").lesson)
        assertFalse(lesson("ア").goesToPractice)
        // A day whose intro has news of its own, as the scripts taking turns, keeps it.
        assertFalse(lesson("っ", line = "Hiragana and katakana now take turns by day.").goesToPractice)
    }
}
