package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.SpeakerLabels
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A text message (#2117): a named line in 『』 has "Text message from" before its sender's name for a screen reader,
 * then its words as any line's; its phone mark says nothing. An unnamed 『』 (a sign) and a named 「」 (speech) don't.
 */
@RunWith(RobolectricTestRunner::class)
class TextMessageTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(surface: String) = ReadingWord(surface, surface, surface, WordKind.WORD, null, emptyList(), listOf(Ruby(surface, null)))
    private fun mark(surface: String) = ReadingWord(surface, surface, "", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby(surface, null)))

    private val reading = StoryReading(
        story = SavedStory(1, "ch1", "Landed?", ""),
        paragraphs = listOf(
            listOf(mark("『"), word("ついた"), mark("？"), mark("』")),
            listOf(mark("「"), word("でしょ"), mark("？"), mark("」")),
            listOf(mark("『"), word("しもきたざわ"), mark("』")),
        ),
        speakers = listOf("ユキ", "ユキ", null),
        words = emptyMap(),
        statuses = emptyMap(),
    )

    private val hasAnyText = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }
    private val SemanticsNode.said get() = config[SemanticsProperties.Text].joinToString("") { it.text }

    private fun said(): List<String> = compose.onAllNodes(hasAnyText).fetchSemanticsNodes()
        .map { it.said }.filter { it != "Finish" && " / " !in it }

    private fun draw(content: @Composable () -> Unit) = compose.setContent { WithAppFonts { Box(Modifier.size(360.dp, 600.dp)) { content() } } }

    @Test
    fun `a sender's name is said by its reading, as a speaker's is`() {
        val sister = listOf(ReadingWord("姉", "姉", "あね", WordKind.WORD, 1, emptyList(), listOf(Ruby("姉", "あね"))))
        assertEquals("Text message from あね", WordSpeech.messageFrom(sister).text)
    }

    @Test
    fun `only the named line in double brackets is a text message`() {
        assertEquals(listOf(true, false, false), reading.messages)
    }

    @Test
    fun `horizontal, a text's sender is said as a text message, then the line, and the phone says nothing`() {
        draw {
            HorizontalStory(
                reading = reading, size = 22f, family = FontFamily.Default,
                selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                startPage = 0, onPageShown = { _, _, _, _, _ -> },
            )
        }
        assertEquals(listOf("Text message from ユキ", "『ついた？』", "ユキ", "「でしょ？」", "『しもきたざわ』"), said())
    }

    @Test
    fun `a text keeps its sender where the story hides speakers' names`() {
        draw {
            HorizontalStory(
                reading = reading.copy(speakerLabels = SpeakerLabels.HIDDEN), size = 22f, family = FontFamily.Default,
                selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                startPage = 0, onPageShown = { _, _, _, _, _ -> },
            )
        }
        assertEquals(listOf("Text message from ユキ", "『ついた？』", "「でしょ？」", "『しもきたざわ』"), said())
    }

    @Test
    fun `vertical, a text's sender is said as a text message just before the line, and the phone says nothing`() {
        draw {
            VerticalStory(
                reading = reading, size = 22f, family = FontFamily.Default,
                selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                startPage = 0, onPageShown = { _, _, _, _, _ -> },
            )
        }
        val order = compose.onAllNodes(hasAnyText).fetchSemanticsNodes()
            .filter { it.config.getOrNull(SemanticsProperties.TraversalIndex) != null }
            .sortedBy { it.config[SemanticsProperties.TraversalIndex] }.map { it.said }
        assertEquals(listOf("Text message from ユキ", "『ついた？』", "ユキ", "「でしょ？」", "『しもきたざわ』"), order)
    }
}
