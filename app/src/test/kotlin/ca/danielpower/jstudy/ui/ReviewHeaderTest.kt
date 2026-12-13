package ca.danielpower.jstudy.ui

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.SittingCue
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A review card's header says one thing about the sitting: the cards it has left (#1995). */
@RunWith(RobolectricTestRunner::class)
class ReviewHeaderTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val fireworks = Word(
        1, "花火", "はなび", false, listOf(FuriganaSegment("花", "はな"), FuriganaSegment("火", "び")), 4,
        listOf(Sense(emptyList(), listOf("fireworks"), null)),
    )

    private fun show(counts: ReviewCounts, progress: SittingCue) {
        val card = reviewCard(Card(1, fireworks.id, Direction.RECOGNITION), fireworks, 10, null, null)
        val state = Screen.Review(card, revealed = false, furiganaVisible = true, counts = counts, canUndo = true, progress = progress)
        val actions = ReviewActions(reveal = {}, toggleFurigana = {}, answer = {}, say = {}, openWord = {}, close = {}, undo = {})
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { ReviewScreen(state, actions) } } }
    }

    @Test
    fun `the header is one count of the cards left, not learning and due beside answers`() {
        // Day 15's card: "5 learning · 21 due" over "4 of about 33", three numbers that didn't add up.
        show(ReviewCounts(new = 0, learning = 5, review = 21), SittingCue(4, 33, 4f / 33))
        compose.onNodeWithTag(REVIEW_HEADER).assertTextEquals("26 cards left")
        compose.onNodeWithText("5 learning").assertDoesNotExist()
        compose.onNodeWithText("21 due").assertDoesNotExist()
        compose.onNodeWithText("4 of about 33").assertDoesNotExist()
    }

    @Test
    fun `new cards count among the cards left`() {
        show(ReviewCounts(new = 2, learning = 0, review = 3), SittingCue(0, 6, 0f))
        compose.onNodeWithTag(REVIEW_HEADER).assertTextEquals("5 cards left")
    }

    @Test
    fun `the last card is one card left`() {
        show(ReviewCounts(new = 0, learning = 1, review = 0), SittingCue(7, 8, 7f / 8))
        compose.onNodeWithTag(REVIEW_HEADER).assertTextEquals("1 card left")
    }
}
