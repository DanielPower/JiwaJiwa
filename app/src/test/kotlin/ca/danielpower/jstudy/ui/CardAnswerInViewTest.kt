package ca.danielpower.jstudy.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.height
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The answer is on screen when it shows, on a short phone at any text size (#1571). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h568dp")
class CardAnswerInViewTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val train = Word(
        1, "電車", "でんしゃ", false, listOf(FuriganaSegment("電", "でん"), FuriganaSegment("車", "しゃ")), 5,
        listOf(Sense(emptyList(), listOf("train", "electric train"), null)),
    )
    private val mountain = Word(2, "山", "やま", false, listOf(FuriganaSegment("山", "やま")), 5, listOf(Sense(emptyList(), listOf("mountain"), null)))

    private var state by mutableStateOf(front(train, Direction.RECOGNITION))
    private var scale by mutableStateOf(1f)

    private fun front(word: Word, direction: Direction) = Screen.Review(
        reviewCard(Card(word.id, word.id, direction), word, 10, null, null),
        revealed = false, furiganaVisible = true, counts = ReviewCounts(1, 0, 0), canUndo = false,
    )

    private fun show(
        fontScale: Float,
        direction: Direction = Direction.RECOGNITION,
        setContent: (@Composable () -> Unit) -> Unit = compose::setContent,
    ) {
        scale = fontScale
        state = front(train, direction)
        val actions = ReviewActions(
            reveal = { state = state.copy(revealed = true) },
            toggleFurigana = {}, answer = {}, say = {}, openWord = {}, close = {}, undo = {},
        )
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { ReviewScreen(state, actions) } }
            }
        }
    }

    private fun assertAboveTheButtons(text: String) {
        compose.waitForIdle()
        compose.onNodeWithText(text).assertIsDisplayed()
        val answer = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
        val buttons = compose.onNodeWithText("Wrong").getBoundsInRoot()
        assertTrue("$text ends at ${answer.bottom}, buttons start at ${buttons.top}", answer.bottom < buttons.top)
    }

    @Test
    fun `at text size 2 showing the answer brings the meaning onto the card`() {
        show(2f)
        compose.onNodeWithText("Show answer").performClick()
        assertAboveTheButtons("train; electric train")
    }

    @Test
    fun `at normal text size too`() {
        show(1f)
        compose.onNodeWithText("Show answer").performClick()
        assertAboveTheButtons("train; electric train")
    }

    @Test
    fun `an English to Japanese card brings the word into view`() {
        show(2f, Direction.PRODUCTION)
        compose.onNodeWithText("Show answer").performClick()
        assertAboveTheButtons("でんしゃ")
    }

    @Test
    fun `the next card starts at the top`() {
        show(1f)
        val topAtFirst = compose.onNodeWithText("N5").getUnclippedBoundsInRoot().top
        compose.onNodeWithText("Show answer").performClick()
        compose.waitForIdle()
        assertTrue("the card scrolled", compose.onNodeWithText("N5").getUnclippedBoundsInRoot().top < topAtFirst)
        state = front(mountain, Direction.RECOGNITION)
        compose.waitForIdle()
        assertEquals(topAtFirst, compose.onNodeWithText("N5").getUnclippedBoundsInRoot().top)
    }

    private fun levelTop() = compose.onNodeWithText("N5").getUnclippedBoundsInRoot().top

    @Test
    fun `a learner who scrolls back up isn't pulled down again`() {
        show(1f)
        val topAtFirst = levelTop()
        compose.onNodeWithText("Show answer").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("N5").performScrollTo()
        compose.waitForIdle()
        // The answer changes size.
        scale = 1.1f
        compose.waitForIdle()
        assertTrue("back at the top, not pulled down to ${levelTop()}", levelTop() >= topAtFirst)
    }

    @Test
    fun `the place on a card is kept when the screen is rebuilt`() {
        val restoration = StateRestorationTester(compose)
        show(1f, setContent = restoration::setContent)
        compose.onNodeWithText("Show answer").performClick()
        compose.waitForIdle()
        val scrolled = levelTop()
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertEquals(scrolled, levelTop())
    }

    @Test
    fun `a card's word stays its normal size at large text`() {
        show(1f)
        val normal = compose.onNodeWithText("でんしゃ").getUnclippedBoundsInRoot().height
        scale = 2f
        compose.waitForIdle()
        assertEquals(normal, compose.onNodeWithText("でんしゃ").getUnclippedBoundsInRoot().height)
    }
}
