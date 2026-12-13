package ca.danielpower.jstudy.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A card front's faint "What does it mean? Then tap Show answer." in the first study days (UX's days 15-28 pass, W4). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class AskMeaningLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val dog = Word(1, "犬", "いぬ", false, listOf(FuriganaSegment("犬", "いぬ")), 5, listOf(Sense(emptyList(), listOf("dog"), null)))

    private fun show(direction: Direction, askMeaning: Boolean, reviewIntro: Boolean = false) {
        val state = Screen.Review(
            reviewCard(Card(1, 1, direction), dog, 10, null, null),
            revealed = false, furiganaVisible = true, counts = ReviewCounts(1, 0, 0), canUndo = false,
            reviewIntro = reviewIntro, askMeaning = askMeaning,
        )
        val actions = ReviewActions(reveal = {}, toggleFurigana = {}, answer = {}, say = {}, openWord = {}, close = {}, undo = {})
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { ReviewScreen(state, actions) } } }
        compose.waitForIdle()
    }

    @Test
    fun `a Japanese to English front names the button that shows the answer`() {
        show(Direction.RECOGNITION, askMeaning = true)
        compose.onNodeWithText(ASK_MEANING_LINE).assertIsDisplayed()
        compose.onNodeWithText("Show answer").assertIsDisplayed()
    }

    @Test
    fun `no line past the first study days`() {
        show(Direction.RECOGNITION, askMeaning = false)
        compose.onNodeWithText(ASK_MEANING_LINE).assertDoesNotExist()
    }

    @Test
    fun `an English to Japanese front never has it`() {
        show(Direction.PRODUCTION, askMeaning = true)
        compose.onNodeWithText(ASK_MEANING_LINE).assertDoesNotExist()
    }

    @Test
    fun `the first card ever keeps its own line and not this one`() {
        show(Direction.RECOGNITION, askMeaning = true, reviewIntro = true)
        compose.onNodeWithText(REVIEW_INTRO_FRONT).assertExists()
        compose.onNodeWithText(ASK_MEANING_LINE).assertDoesNotExist()
    }
}
