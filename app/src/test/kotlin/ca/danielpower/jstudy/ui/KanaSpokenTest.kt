package ca.danielpower.jstudy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.FontFamily
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaQuestion
import ca.danielpower.jstudy.core.KanaResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What TalkBack is told in kana practice (#672). */
@RunWith(RobolectricTestRunner::class)
class KanaSpokenTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val kana = listOf("あ", "い", "う", "え")
    private val sounds = listOf("a", "i", "u", "e")
    private val byKana = KanaQuestion(KanaCourse.unit("あ")!!, false, "あ", sounds, "a", kana)
    private val bySound = KanaQuestion(KanaCourse.unit("あ")!!, true, "a", kana, "あ", kana)
    private val mark = KanaQuestion(KanaCourse.unit("っ")!!, false, "もっと", listOf("motto", "mota"), "motto", listOf(null, null))

    private fun missed(q: KanaQuestion, picked: String) = KanaStep.Ask(
        q, 0, false, picked = picked, result = KanaResult(false, false, KanaProgress(q.unit.text), q.optionUnits[q.options.indexOf(picked)]), answeredAt = 0,
    )

    private val step = mutableStateOf(KanaStep.Ask(byKana, 0, false))
    private var wentOn = 0

    private fun show() = compose.setContent {
        MaterialTheme {
            // The app's fonts are resources, which these tests don't load.
            KanaQuestionPage(Screen.Kana(step.value), step.value, {}, {}, { wentOn++ }, {}, {}, FontFamily.Default)
        }
    }

    private val disabled = SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled)
    private val readFirst = SemanticsMatcher("read before the rest of the page, and when it changes") {
        it.config.getOrNull(SemanticsProperties.TraversalIndex) == -1f &&
            it.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite
    }

    @Test
    fun `the question is read first, announced, and nothing is disabled`() {
        show()
        compose.onNodeWithText("Kana to sound. あ").assert(readFirst)
        compose.onAllNodes(disabled).assertCountEquals(0)
        step.value = KanaStep.Ask(byKana.copy(unit = KanaCourse.unit("い")!!, prompt = "い", answer = "i"), 1, false)
        compose.onNodeWithText("Kana to sound. い").assert(readFirst)
    }

    @Test
    fun `a missed answer says what was right and what you picked, and names both speakers`() {
        step.value = missed(byKana, "i")
        show()
        compose.onNodeWithText("Wrong. あ is a. You picked i, い").assert(readFirst)
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, wentOn)
        compose.onNodeWithContentDescription("Say a").assertExists()
        compose.onNodeWithContentDescription("Say i").assertExists()
        // A touch anywhere still goes on.
        compose.onNodeWithText("Wrong. あ is a. You picked i, い").performTouchInput { click(topCenter + Offset(0f, 200f)) }
        compose.runOnIdle { assertEquals(2, wentOn) }
    }

    @Test
    fun `a right answer says what was right`() {
        step.value = KanaStep.Ask(byKana, 0, false, picked = "a", result = KanaResult(true, true, KanaProgress("あ"), null), answeredAt = 0)
        show()
        compose.onNodeWithText("Right. あ is a").assert(readFirst)
        // Once: the button just tapped has no "Right" of its own to say after the card's (#1574).
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)).assertCountEquals(0)
    }

    @Test
    fun `the kana on the card are marked as Japanese`() {
        step.value = missed(byKana, "i")
        show()
        val said = compose.onNodeWithText("Wrong. あ is a. You picked i, い").fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(listOf("あ", "い"), said.spanStyles.filter { it.item.localeList == WordSpeech.JAPANESE }.map { said.substring(it.start, it.end) })
    }

    @Test
    fun `asked by sound, the speaker and can't listen stay buttons of their own`() {
        step.value = KanaStep.Ask(bySound, 0, false)
        show()
        compose.onNodeWithText("Sound to kana. Pick the kana you hear").assert(readFirst)
        compose.onNodeWithContentDescription("Play it again").assertHasClickAction()
        compose.onNodeWithText("Can't listen now").assertHasClickAction()
    }

    @Test
    fun `asked by sound, the card doesn't give the sound away`() {
        assertEquals("Sound to kana. Pick the kana you hear", kanaCardSays(bySound, null, answered = false))
        assertEquals("Wrong. あ is a. You picked い, i", kanaCardSays(bySound, "い", answered = true))
    }

    @Test
    fun `a mark is asked and answered in its word`() {
        assertEquals("Word to sound. もっと. How is it said?", kanaCardSays(mark, null, answered = false))
        assertEquals("Wrong. もっと is motto. っ doubles the next sound. You picked mota", kanaCardSays(mark, "mota", answered = true))
    }
}
