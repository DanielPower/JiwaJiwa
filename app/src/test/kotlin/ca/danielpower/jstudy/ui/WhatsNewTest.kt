package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.topicLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A chapter's "what's new" keeps vermilion for its words: the grammar topic it names is indigo (#1533). */
class WhatsNewTest {
    private val topic = GrammarTopic("naru", "～ことになる", "It's been decided", emptyList(), "", PathStory("g/naru", "", "", emptyList()))
    private val indigo = Color.Blue

    @Test
    fun `only the topic's name is coloured as grammar`() {
        val line = whatsNew("Ch. 1 · 4 new words · ${topicLabel(topic)}", topic, indigo)
        assertEquals(heldDots(wholeWords("Ch. 1 · 4 new words · ")) + wholeWords(topicLabel(topic)), line.text)
        val span = line.spanStyles.single()
        assertEquals(indigo, span.item.color)
        assertEquals(wholeWords(topicLabel(topic)), line.text.substring(span.start, span.end))
    }

    @Test
    fun `a topic with no new words is all grammar`() {
        val line = whatsNew(topicLabel(topic), topic, indigo)
        val span = line.spanStyles.single()
        assertEquals(0, span.start)
        assertEquals(line.length, span.end)
    }

    @Test
    fun `a line that names no topic, or a quiet one, stays plain`() {
        assertTrue(whatsNew("4 new words", null, indigo).spanStyles.isEmpty())
        assertTrue(whatsNew("Read again", topic, indigo).spanStyles.isEmpty())
        assertTrue(whatsNew("4 new words · ${topicLabel(topic)}", topic, null).spanStyles.isEmpty())
    }
}
