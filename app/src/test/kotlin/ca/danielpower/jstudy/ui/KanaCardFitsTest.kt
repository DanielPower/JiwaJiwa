package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.core.KanaResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The kana practice card shows the whole kana, both kana of a miss with their sounds, and "Can't listen now", at
 * any text size on a small phone (#1570). 500 dp is a 360 × 568 dp phone less its status and navigation bars.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h500dp")
class KanaCardFitsTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val kana = listOf("あ", "い", "う", "え")
    private val byKana = KanaQuestion(KanaCourse.unit("お")!!, false, "お", listOf("o", "a", "u", "e"), "o", listOf("お", "あ", "う", "え"))
    private val bySound = KanaQuestion(KanaCourse.unit("あ")!!, true, "a", kana, "あ", kana)
    private val fa = KanaQuestion(KanaCourse.unit("ファ")!!, false, "ファ", listOf("fa", "fo", "fi", "fe"), "fa", listOf("ファ", "フォ", "フィ", "フェ"))
    private val mark = KanaQuestion(KanaCourse.unit("っ")!!, false, "もっと", listOf("motto", "mota"), "motto", listOf(null, null))

    private fun missed(q: KanaQuestion, picked: String) = KanaStep.Ask(
        q, 0, false, picked = picked, result = KanaResult(false, false, KanaProgress(q.unit.text), q.optionUnits[q.options.indexOf(picked)]), answeredAt = 0,
    )

    // The phone's own text size, so it's scaled as Android scales it (not linearly past 1.3).
    private fun show(step: KanaStep.Ask) = compose.setContent {
        WithDefaultFonts {
            JStudyTheme(ThemeMode.LIGHT) {
                KanaQuestionPage(Screen.Kana(step), step, {}, {}, {}, {}, {}, FontFamily.Default)
            }
        }
    }

    /** Drawn whole: nothing clipped by the card or a scroll, and on the screen. */
    private fun assertWhole(node: SemanticsNode, what: String) {
        val clipped = node.boundsInRoot
        assertEquals("$what is cut off", node.size.height.toFloat(), clipped.height, 1f)
        assertEquals("$what is cut off", node.size.width.toFloat(), clipped.width, 1f)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("$what is off the screen", clipped.top >= root.top && clipped.bottom <= root.bottom)
    }

    private fun assertPromptWhole(q: KanaQuestion) {
        show(KanaStep.Ask(q, 0, false))
        assertWhole(compose.onNodeWithTag("kana-prompt", useUnmergedTree = true).fetchSemanticsNode(), q.prompt)
    }

    private fun assertMissWhole() {
        show(missed(fa, "fo"))
        val kana = compose.onAllNodesWithTag("kana-feedback", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(2, kana.size)
        for (node in kana) assertWhole(node, "a kana of the miss")
        assertWhole(compose.onNodeWithContentDescription("Say fa", useUnmergedTree = true).fetchSemanticsNode(), "Say fa")
        assertWhole(compose.onNodeWithContentDescription("Say fo", useUnmergedTree = true).fetchSemanticsNode(), "Say fo")
    }

    private fun assertCantListenWhole() {
        show(KanaStep.Ask(bySound, 0, false))
        assertWhole(compose.onNodeWithText("Can't listen now", useUnmergedTree = true).fetchSemanticsNode(), "Can't listen now")
        assertWhole(compose.onNodeWithContentDescription("Play it again", useUnmergedTree = true).fetchSemanticsNode(), "the speaker")
    }

    @Test fun `the question kana is drawn whole`() = assertPromptWhole(byKana)

    @Test fun `a word's question is drawn whole`() = assertPromptWhole(mark)

    @Test fun `a miss shows both kana with their sounds`() = assertMissWhole()

    @Test fun `a sound question keeps can't listen now on the card`() = assertCantListenWhole()

    @Test @Config(fontScale = 2.0f)
    fun `at text size 2, the question kana is drawn whole`() = assertPromptWhole(byKana)

    @Test @Config(fontScale = 2.0f)
    fun `at text size 2, a word's question is drawn whole`() = assertPromptWhole(mark)

    @Test @Config(fontScale = 2.0f)
    fun `at text size 2, a miss shows both kana with their sounds`() = assertMissWhole()

    @Test @Config(fontScale = 2.0f)
    fun `at text size 2, a sound question keeps can't listen now on the card`() = assertCantListenWhole()

    // A 360 × 640 dp phone, the usual size.
    @Test @Config(qualifiers = "w360dp-h570dp")
    fun `the question kana keeps its size at text size 1`() {
        show(KanaStep.Ask(byKana, 0, false))
        val node = compose.onNodeWithTag("kana-prompt", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(124f * node.layoutInfo.density.density, node.size.height.toFloat(), 1f)
    }

    @Test
    fun `a kana is fitted to its room, never past its size or under its least`() {
        assertEquals(Glyph(112.dp, 124.dp), fitGlyph(128.dp, 112.dp, 124.dp))
        assertEquals(Glyph(56.dp, 62.dp), fitGlyph(66.dp, 112.dp, 124.dp))
        assertEquals(24f, fitGlyph(0.dp, 112.dp, 124.dp).size.value, 0.01f)
    }
}
