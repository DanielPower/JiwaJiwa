package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.FormRow
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.LessonForms
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.data.StoryLine
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LessonSpeechTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val readings = mapOf("日本" to "にほん", "空港" to "くうこう")

    private fun word(surface: String, kind: WordKind = WordKind.WORD) =
        ReadingWord(surface, surface, readings[surface] ?: surface, kind, 1, emptyList(), listOf(Ruby(surface, readings[surface])))
    private fun mark(surface: String) = word(surface, WordKind.PUNCTUATION)

    private val topic = GrammarTopic(
        "da", "だ", "Is", listOf("da"), "だ ends a sentence: 日本だ, it's 日本.",
        PathStory("grammar/da", "だ", "日本だ。", listOf("It's Japan.")),
        forms = LessonForms(listOf("Word", "Is"), listOf(FormRow("空港", "空港だ", "it's an airport"))),
    )

    private val reading = StoryReading(
        story = SavedStory(1, "grammar/da", "だ", "日本だ。", listOf("It's Japan.")),
        paragraphs = listOf(listOf(word("日本"), word("だ"), mark("。"))),
        speakers = listOf("ユキ"),
        words = emptyMap(),
        statuses = emptyMap(),
        lesson = topic,
        // The summary's 日本だ and 日本 (its lone だ is only written), then the forms table's two cells.
        extra = listOf(
            listOf(word("日本"), word("だ")),
            listOf(word("日本")),
            listOf(word("空港")),
            listOf(word("空港"), word("だ")),
        ),
        fromStories = listOf(StoryLine("I'm here", null, listOf(word("空港"), mark("！")), "The airport!", "空港！", null)),
    )

    private val looked = mutableListOf<Pair<Int, Int>>()
    private val held = mutableListOf<Pair<Int, Int>>()

    private fun show(selected: Pair<Int, Int>? = null) = compose.setContent {
        MaterialTheme {
            LessonPage(
                state = Screen.StoryReader(reading, ReaderStyle()), topic = topic, size = 26f, family = FontFamily.Default,
                selected = selected, lit = emptySet(), washed = emptySet(), spoken = null,
                onTap = { looked += it }, onHold = { held += it }, onBlank = {}, onRead = {}, onPlayLine = {},
            )
        }
    }

    private fun actions(said: String) = compose.onNodeWithText(said).fetchSemanticsNode().config[SemanticsActions.CustomActions]

    private val oneText = SemanticsMatcher("is one piece of text with nothing under it") {
        it.config[SemanticsProperties.Text].size == 1 && it.children.isEmpty()
    }

    @Test
    fun `a paragraph is one stop read as a sentence`() {
        show()
        compose.onNodeWithText("だ ends a sentence: にほんだ, it's にほん.").assert(oneText)
        // "ends " would be a stop of its own: only the paragraph has it now.
        compose.onAllNodesWithText("ends", substring = true).assertCountEquals(1)
    }

    @Test
    fun `its Japanese is said by the pinned reading, marked as Japanese`() {
        show()
        val text = compose.onNodeWithText("だ ends a sentence: にほんだ, it's にほん.").fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(listOf("だ", "にほんだ", "にほん"), text.spanStyles.filter { it.item.localeList == WordSpeech.JAPANESE }.map { text.text.substring(it.start, it.end) })
    }

    @Test
    fun `its Japanese words are looked up from actions, once each`() {
        show()
        val actions = actions("だ ends a sentence: にほんだ, it's にほん.")
        assertEquals(listOf("Look up にほん", "Look up だ"), actions.map { it.label })
        compose.runOnIdle { actions[0].action() }
        assertEquals(listOf(1 to 0), looked)
    }

    @Test
    fun `looking up the word already open doesn't close it`() {
        show(selected = 1 to 0)
        val actions = actions("だ ends a sentence: にほんだ, it's にほん.")
        compose.runOnIdle { actions[0].action() }
        assertEquals(emptyList<Pair<Int, Int>>(), looked)
    }

    @Test
    fun `an example line is read after its speaker, with its words to look up`() {
        show()
        compose.onNodeWithText("ユキ: にほんだ。").assert(oneText)
        assertEquals(listOf("Look up にほん", "Look up だ"), actions("ユキ: にほんだ。").map { it.label })
    }

    @Test
    fun `an example line says which of its words are new`() {
        show()
        val line = compose.onNodeWithText("ユキ: にほんだ。").fetchSemanticsNode()
        // Both are the one word here (id 1), not started; the full stop is no word.
        assertEquals("New words: にほん、だ", line.config[SemanticsProperties.StateDescription])
    }

    @Test
    fun `a word written once and read two ways keeps both look-ups`() {
        val words = listOf(
            ReadingWord("方", "方", "かた", WordKind.WORD, 1, emptyList(), listOf(Ruby("方", "かた"))),
            ReadingWord("方", "方", "ほう", WordKind.WORD, 2, emptyList(), listOf(Ruby("方", "ほう"))),
        )
        compose.setContent {
            Box(Modifier.size(10.dp).readAsOne(spokenWords(words), lookUps(0, words), {}))
        }
        assertEquals(listOf("Look up かた", "Look up ほう"), actions("かたほう").map { it.label })
    }

    @Test
    fun `a forms cell of two words is one stop`() {
        show()
        compose.onNodeWithText("くうこうだ").assert(oneText)
        assertEquals(listOf("Look up くうこう", "Look up だ"), actions("くうこうだ").map { it.label })
    }

    @Test
    fun `a line from your stories can still show its English`() {
        show()
        val actions = actions("くうこう！")
        assertEquals(listOf("Look up くうこう", "Show English"), actions.map { it.label })
        compose.runOnIdle { actions[1].action() }
        assertEquals(1, held.size)
    }
}
