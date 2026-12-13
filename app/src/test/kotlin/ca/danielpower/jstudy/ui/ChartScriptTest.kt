package ca.danielpower.jstudy.ui

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.Script
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Dictionary's kana chart and the done page's open on the same script: today's, katakana on a katakana day (#1990). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class ChartScriptTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val today = 20_000L

    private fun met(kana: Collection<String>, on: Long) = kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = on, lastDay = on) }

    /** A Neither learner on day 7: plain hiragana and っ met by yesterday, so today is katakana's turn. */
    private val morning = KanaState(KanaKnown.NONE, met(KanaCourse.plainHiragana, today - 1))

    /** The same day once practice has brought in ア's row. */
    private val evening = morning.copy(progress = morning.progress + met(KanaCourse.sets.first { it.script == Script.KATAKANA }.kana, today))

    private fun dictionary(state: KanaState) {
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { KanaChartView(KanaChart(state, today), onSay = {}) } } }
        compose.waitForIdle()
    }

    private fun opensOnKatakana() {
        compose.onNodeWithText("Katakana").assertIsSelected()
        compose.onNodeWithText("Hiragana").assertIsNotSelected()
    }

    @Test
    fun `on a katakana day the Dictionary's chart opens on katakana, before practice and after`() {
        assertEquals(Script.KATAKANA, morning.scriptOn(today))
        dictionary(morning)
        opensOnKatakana()
    }

    @Test
    fun `after practice the Dictionary's chart opens where the done page's does`() {
        dictionary(evening)
        opensOnKatakana()
    }

    @Test
    fun `the done page's chart opens on katakana too`() {
        val done = KanaStep.Done(learned = 5, checked = 0, chart = KanaChart(evening, today), laterAt = null, more = 0, cardsNext = 0)
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { KanaDonePage(done, onSay = {}, onClose = {}, onMain = {}, onMore = {}) } } }
        compose.onNodeWithText("Kana chart", ignoreCase = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Katakana").performScrollTo()
        opensOnKatakana()
    }

    @Test
    fun `a hiragana day still opens on hiragana`() {
        dictionary(KanaState(KanaKnown.NONE, met(listOf("あ", "い", "う", "え", "お"), today - 1)))
        compose.onNodeWithText("Hiragana").assertIsSelected()
        compose.onNodeWithText("Katakana").assertIsNotSelected()
    }
}
