package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.test.core.app.ApplicationProvider
import org.junit.rules.RuleChain
import org.junit.runners.model.Statement
import org.robolectric.Shadows.shadowOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WordSpeechTest {
    private val compose = createComposeRule()

    // The app's fonts are resources, which these tests don't load, so they draw in the default font.
    // Robolectric's test app has no manifest listing the activity the compose rule starts.
    @get:Rule val rules: RuleChain = RuleChain.outerRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
                base.evaluate()
            }
        }
    }.around(compose)

    private val open = ReadingWord("「", "「", "", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("「", null)))
    private val nihon = ReadingWord("日本", "日本", "にほん", WordKind.WORD, 1, emptyList(), listOf(Ruby("日本", "にほん")))
    private val wa = ReadingWord("は", "は", "は", WordKind.GRAMMAR, null, emptyList(), listOf(Ruby("は", null)), particles = listOf(0))
    private val ooi = ReadingWord("多い", "多い", "おおい", WordKind.WORD, 2, emptyList(), listOf(Ruby("多", "おお"), Ruby("い", null)))
    private val stop = ReadingWord("。", "。", "", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("。", null)))
    private val space = ReadingWord(" ", " ", "", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby(" ", null)))
    private val line = listOf(open, nihon, wa, ooi, stop)

    private fun heard(words: List<ReadingWord>) = words.indices.map { WordSpeech.label(words, it)?.text }

    @Test
    fun `each word is said once by its reading, with the punctuation after it`() {
        assertEquals(listOf(null, "「にほん", "わ", "おおい。", null), heard(line))
    }

    @Test
    fun `a space is never a stop of its own`() {
        val ie = ReadingWord("いえ", "家", "いえ", WordKind.WORD, 3, emptyList(), listOf(Ruby("いえ", null)))
        assertEquals(listOf("いえ", null, "いえ"), heard(listOf(ie, space, ie)))
    }

    @Test
    fun `a line of only punctuation is still read`() {
        val dots = ReadingWord("……", "……", "", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("……", null)))
        assertEquals(listOf("……"), heard(listOf(dots)))
    }

    @Test
    fun `the label is marked as Japanese`() {
        val label = WordSpeech.label(line, 1)!!
        assertEquals(LocaleList("ja"), label.spanStyles.single().item.localeList)
    }

    @Test
    fun `the state says what the colour shows`() {
        assertEquals("New word", WordSpeech.state(newWord = true, newGrammar = false))
        assertEquals("New grammar", WordSpeech.state(newWord = false, newGrammar = true))
        assertEquals("New word, new grammar", WordSpeech.state(newWord = true, newGrammar = true))
        assertNull(WordSpeech.state(newWord = false, newGrammar = false))
    }

    private val reading = StoryReading(
        story = SavedStory(1, "ch1", "Japan", "日本は多い。"),
        paragraphs = listOf(line),
        words = emptyMap(),
        // 日本 is new; 多い is known, so its furigana is hidden.
        statuses = mapOf(2L to WordStatus(CardState.REVIEW, suspended = false, mastery = 80)),
    )

    private fun hasText(text: String) = SemanticsMatcher("text is $text") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } == text
    }
    private val hasAnyText = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }

    @Test
    fun `a story line is one stop a word, with its state and actions`() {
        var tapped = 0
        var held = 0
        compose.setContent {
            Row {
                line.forEachIndexed { i, word ->
                    StoryWord(
                        word = word, next = line.getOrNull(i + 1), heard = WordSpeech.label(line, i), reading = reading,
                        selected = false, lit = false, washed = false, spoken = false,
                        onTap = { tapped++ }, onHold = { held++ }, size = 22.sp, rubySize = 10.sp, family = FontFamily.Default,
                    )
                }
            }
        }
        val texts = compose.onAllNodes(hasAnyText).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].joinToString("") { t -> t.text } }
        // Not "にほん", "日本", "は", "多", "い", "。" a stop each.
        assertEquals(listOf("「にほん", "わ", "おおい。"), texts)

        val nihonNode = compose.onNode(hasText("「にほん")).fetchSemanticsNode()
        assertEquals("New word", nihonNode.config[SemanticsProperties.StateDescription])
        assertEquals(WordSpeech.LOOK_UP, nihonNode.config[SemanticsActions.OnClick].label)
        assertEquals(WordSpeech.SHOW_ENGLISH, nihonNode.config[SemanticsActions.OnLongClick].label)
        nihonNode.config[SemanticsActions.OnClick].action!!()
        nihonNode.config[SemanticsActions.OnLongClick].action!!()
        assertEquals(1, tapped)
        assertEquals(1, held)

        val ooiNode = compose.onNode(hasText("おおい。")).fetchSemanticsNode()
        assertTrue(SemanticsProperties.StateDescription !in ooiNode.config)
    }

    @Test
    fun `a note's marker is read as Note`() {
        compose.setContent { NoteMarker(textSize = 22.sp, open = false, onClick = {}, family = FontFamily.Default) }
        compose.onNodeWithContentDescription("Note").fetchSemanticsNode()
        assertEquals(0, compose.onAllNodesWithContentDescription("注").fetchSemanticsNodes().size)
    }
}
