package ca.danielpower.jstudy.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What changes under a screen reader is read to it: a new card takes focus, and a page turn is said (#1151). */
@RunWith(RobolectricTestRunner::class)
class ChangesSaidTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val airport = Word(
        1, "空港", "くうこう", false, listOf(FuriganaSegment("空", "くう"), FuriganaSegment("港", "こう")), 5,
        listOf(Sense(emptyList(), listOf("airport"), null)),
    )
    private val finally = Word(2, null, "ついに", false, null, 3, listOf(Sense(emptyList(), listOf("finally"), null)))

    private var state: Screen.Review? by mutableStateOf(null)

    private fun review(word: Word, direction: Direction = Direction.RECOGNITION) = Screen.Review(
        reviewCard(Card(word.id * 10 + direction.ordinal, word.id, direction), word, 10, null, null),
        revealed = false, furiganaVisible = true, counts = ReviewCounts(1, 0, 0), canUndo = true,
    )

    private fun show(first: Screen.Review) {
        state = first
        val actions = ReviewActions(
            reveal = { state = state!!.copy(revealed = true) },
            toggleFurigana = {}, answer = {}, say = {}, openWord = {}, close = {}, undo = {},
        )
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { ReviewScreen(state!!, actions) } } }
    }

    private fun tapLabel(label: String) = SemanticsMatcher("click is labelled $label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    @Test
    fun `a card comes up with focus on its question, not on Close`() {
        show(review(airport))
        compose.onNodeWithText("くうこう").assertIsFocused()
    }

    @Test
    fun `the focused question still shows the answer on a double tap`() {
        show(review(finally))
        compose.onNodeWithText("ついに").assertIsFocused().assert(tapLabel("Show answer"))
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("finally").assertExists()
    }

    @Test
    fun `the card after a grade takes focus`() {
        show(review(airport))
        compose.onNodeWithText("Show answer").performClick()
        state = review(finally)
        compose.onNodeWithText("ついに").assertIsFocused()
    }

    @Test
    fun `a card that replaces another's front, as Undo does, takes focus`() {
        show(review(airport))
        state = review(finally)
        compose.onNodeWithText("ついに").assertIsFocused()
    }

    @Test
    fun `an English to Japanese card's meaning takes focus, and again for the next`() {
        show(review(airport, Direction.PRODUCTION))
        compose.onNodeWithText("airport").assertIsFocused().assert(tapLabel("Show answer"))
        compose.onNodeWithText("Show answer").performClick()
        compose.onNodeWithText("くうこう").assertIsFocused()
        state = review(finally, Direction.PRODUCTION)
        compose.onNodeWithText("finally").assertIsFocused()
    }

    private fun live(mode: LiveRegionMode?) = SemanticsMatcher("live region is $mode") {
        it.config.getOrNull(SemanticsProperties.LiveRegion) == mode
    }

    @Test
    fun `a page turn is said as Page 2 of 3`() {
        var page by mutableStateOf(0)
        compose.setContent { WithDefaultFonts { PageNumber(page, count = 4, announce = true) } }
        compose.onNodeWithContentDescription("Page 1 of 3").assert(live(LiveRegionMode.Polite))
        page = 1
        compose.onNodeWithContentDescription("Page 2 of 3").assert(live(LiveRegionMode.Polite))
        compose.onNodeWithText("2 / 3").assertExists()
    }

    @Test
    fun `pages turned by reading aloud aren't said over it`() {
        compose.setContent { WithDefaultFonts { PageNumber(1, count = 4, announce = false) } }
        compose.onNodeWithContentDescription("Page 2 of 3").assert(live(null))
    }

    private fun pager(startPage: Int) = compose.setContent {
        WithDefaultFonts {
            JStudyTheme(ThemeMode.LIGHT) {
                val place = remember { mutableStateOf<Pair<Int, Int>?>(null) }
                StoryPager(
                    firsts = listOf(0 to 0, 1 to 0), pageOf = { it.first }, place = place, reverse = false,
                    startPage = startPage, onPageShown = { _, _ -> }, followPage = null, onFinish = {},
                ) { Text("text") }
            }
        }
    }

    private val stamp = SemanticsMatcher("is the finish stamp") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == "Finish reading"
    }

    @Test
    fun `the Finish link turns to the stamp and focus goes with it`() {
        pager(startPage = 1)
        compose.onNodeWithText("Finish").performClick()
        compose.waitForIdle()
        compose.onNode(stamp).assertIsFocused()
    }
}
