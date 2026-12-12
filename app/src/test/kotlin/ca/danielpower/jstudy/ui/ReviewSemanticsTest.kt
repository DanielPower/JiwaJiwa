package ca.danielpower.jstudy.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a screen reader gets from a review card (#673). */
@RunWith(RobolectricTestRunner::class)
class ReviewSemanticsTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val airport = Word(
        1, "空港", "くうこう", false, listOf(FuriganaSegment("空", "くう"), FuriganaSegment("港", "こう")), 5,
        listOf(Sense(emptyList(), listOf("airport"), null)),
    )

    private val said = mutableListOf<String>()

    private fun show(direction: Direction = Direction.RECOGNITION, mastery: Int = 10, word: Word = airport, asVerb: Boolean = false, storySpelling: String? = null) {
        val card = reviewCard(Card(1, word.id, direction), word, mastery, storySpelling, null, asVerb = asVerb)
        var state by mutableStateOf(
            Screen.Review(card, revealed = false, furiganaVisible = mastery < 40, counts = ReviewCounts(1, 0, 0), canUndo = false),
        )
        val actions = ReviewActions(
            reveal = { state = state.copy(revealed = true) },
            toggleFurigana = { state = state.copy(furiganaVisible = !state.furiganaVisible) },
            answer = {}, say = { said += it }, openWord = {}, close = {}, undo = {},
        )
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { ReviewScreen(state, actions) } } }
    }

    private val inJapanese = SemanticsMatcher("is marked as Japanese") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.single()?.spanStyles?.single()?.item?.localeList == WordSpeech.JAPANESE
    }

    @Test
    fun `a noun met as a verb is said with its suru, never its brackets`() {
        val shippai = Word(2, "失敗", "しっぱい", false, listOf(FuriganaSegment("失", "しっ"), FuriganaSegment("敗", "ぱい")), 4, listOf(Sense(emptyList(), listOf("failure"), null)))
        show(word = shippai, asVerb = true)
        compose.onNodeWithText("しっぱいする").assert(inJapanese)
    }

    @Test
    fun `in kana too a noun met as a verb is said with its suru`() {
        val shippai = Word(2, "失敗", "しっぱい", false, null, 4, listOf(Sense(emptyList(), listOf("failure"), null)))
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { WordFace(shippai, showFurigana = true, asVerb = true) } } }
        compose.onNodeWithText("しっぱいする").assert(inJapanese)
    }

    @Test
    fun `the word is marked as Japanese, in kanji or kana`() {
        show()
        compose.onNodeWithText("くうこう").assert(inJapanese)
    }

    @Test
    fun `a word in kana is marked as Japanese too`() {
        compose.setContent { WithDefaultFonts { WordFace(airport.copy(kanji = null, furigana = null, usuallyKana = false), showFurigana = true) } }
        compose.onNodeWithText("くうこう").assert(inJapanese)
    }

    private fun tapLabel(label: String) = SemanticsMatcher("click is labelled $label") {
        it.config.getOrNull(SemanticsActions.OnClick)?.label == label
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun `the word on the front is one button, read by its reading`() {
        show()
        compose.onNodeWithText("くうこう").assert(isButton).assert(tapLabel("Hide reading"))
        compose.onNodeWithText("くう").assertDoesNotExist()
    }

    @Test
    fun `a hidden reading isn't read out until it's tapped`() {
        show(mastery = 50)
        compose.onNodeWithText("くうこう").assertDoesNotExist()
        compose.onNodeWithText("空港").assert(tapLabel("Show reading")).performClick()
        compose.onNodeWithText("くうこう").assert(tapLabel("Hide reading"))
    }

    @Test
    fun `showing the answer moves focus to the word, not to Wrong`() {
        show()
        compose.onNodeWithText("Show answer").performClick()
        compose.onNodeWithText("くうこう").assertIsFocused().assertHasNoClickAction()
        // The meaning is a stop of its own, no longer lumped into a clickable card read before the word.
        compose.onNodeWithText("airport").assertHasNoClickAction()
        compose.onNodeWithText("Wrong").assertHasClickAction()
    }

    @Test
    fun `on an English to Japanese card focus goes to the Japanese`() {
        show(Direction.PRODUCTION)
        compose.onNodeWithText("Show answer").performClick()
        compose.onNodeWithText("くうこう").assertIsFocused()
    }

    private val achira = Word(4, "彼方", "あちら", true, null, 5, listOf(Sense(emptyList(), listOf("that way"), null)))

    /** The speaker names and says the word the card shows, not the entry's main form (#1252). */
    private fun assertSpeakerSays(direction: Direction) {
        show(direction, word = achira, storySpelling = "あっち")
        compose.onNodeWithText("Show answer").performClick()
        // Its label is text marked Japanese, so a Japanese voice says the kana (#1792).
        compose.onNodeWithText("Say あちら").assertDoesNotExist()
        compose.onNodeWithText("Say あっち").performClick()
        assertEquals(listOf("あっち"), said)
    }

    @Test
    fun `the speaker says the word on a Japanese to English card`() = assertSpeakerSays(Direction.RECOGNITION)

    @Test
    fun `the speaker says the word on an English to Japanese card`() = assertSpeakerSays(Direction.PRODUCTION)

    private val doko = Word(3, "何処", "どこ", true, null, 5, listOf(Sense(emptyList(), listOf("where"), null)))

    @Test
    fun `a card's front leaves out the other spelling, and its back shows it`() {
        show(word = doko)
        compose.onNodeWithText("どこ").assertExists()
        compose.onNodeWithText(wholeNames("sometimes written 何処")).assertDoesNotExist()
        compose.onNodeWithText("Show answer").performClick()
        compose.onNodeWithText(wholeNames("sometimes written 何処")).assertExists()
    }

    @Test
    fun `an English to Japanese card's answer shows the other spelling`() {
        show(Direction.PRODUCTION, word = doko)
        compose.onNodeWithText("Show answer").performClick()
        compose.onNodeWithText(wholeNames("sometimes written 何処")).assertExists()
    }
}
