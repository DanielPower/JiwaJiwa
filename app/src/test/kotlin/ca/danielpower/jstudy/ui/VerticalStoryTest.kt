package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VerticalStoryTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(surface: String, reading: String = surface, id: Long? = null) =
        ReadingWord(surface, surface, reading, WordKind.WORD, id, emptyList(), listOf(Ruby(surface, null)))
    private fun mark(surface: String) =
        ReadingWord(surface, surface, "", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby(surface, null)))

    // Long enough lines that each wraps onto a second column.
    private val narration = listOf(word("ひこうき"), word("が"), word("つきました"), word("ながい"), word("たびでした"), mark("。"))
    private val line = listOf(mark("「"), word("ただいま"), word("みんな"), word("げんきかな"), word("どうかな"), mark("」"))
    private val reading = StoryReading(
        story = SavedStory(1, "ch1", "Narita", ""),
        paragraphs = listOf(narration, line),
        speakers = listOf(null, "ユキ"),
        words = emptyMap(),
        statuses = emptyMap(),
    )

    private val hasAnyText = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }
    private val SemanticsNode.said get() = config[SemanticsProperties.Text].joinToString("") { it.text }

    @Test
    fun `vertical text is read a word at a time, top to bottom and right to left`() {
        compose.setContent {
            Box(Modifier.size(320.dp, 360.dp)) {
                VerticalStory(
                    reading = reading, size = 22f, family = FontFamily.Default,
                    selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                    onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                    startPage = 0, onPageShown = { _, _, _, _, _ -> },
                )
            }
        }
        // The text's stops, not the page number or Finish link under it.
        val nodes = compose.onAllNodes(hasAnyText).fetchSemanticsNodes().filter { it.said != "Finish" && " / " !in it.said }
        // The lines wrap, so going by position (top row first) would hop between columns.
        assertTrue(nodes.map { it.boundsInRoot.left }.distinct().size > 2)
        // Each word one stop, the speaker's name before their line, in the order they're read.
        val order = nodes.sortedBy { it.config[SemanticsProperties.TraversalIndex] }.map { it.said }
        assertEquals(listOf("ひこうき", "が", "つきました", "ながい", "たびでした。", "ユキ", "「ただいま", "みんな", "げんきかな", "どうかな」"), order)
        // They share the page's traversal group, so the order holds among them.
        val groups = nodes.map { node -> generateSequence(node.parent) { it.parent }.first { it.config.getOrNull(SemanticsProperties.IsTraversalGroup) == true }.id }
        assertEquals(1, groups.distinct().size)
    }

    @Test
    fun `a kanji speaker's name is said by its reading, as the line's words are, even with its kanji known`() {
        val man = listOf(
            ReadingWord("男", "男", "おとこ", WordKind.WORD, 1, emptyList(), listOf(Ruby("男", "おとこ"))),
            ReadingWord("の", "の", "の", WordKind.GRAMMAR, null, emptyList(), listOf(Ruby("の", null))),
            ReadingWord("人", "人", "ひと", WordKind.WORD, 2, emptyList(), listOf(Ruby("人", "ひと"))),
        )
        // Both words mastered: no furigana over the name, but it's still said おとこのひと, not 男の人.
        val known = WordStatus(CardState.REVIEW, suspended = false, mastery = 80)
        val labelled = reading.copy(speakers = listOf(null, "男の人"), labels = listOf(null, man), statuses = mapOf(1L to known, 2L to known))
        compose.setContent {
            Box(Modifier.size(320.dp, 360.dp)) {
                VerticalStory(
                    reading = labelled, size = 22f, family = FontFamily.Default,
                    selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                    onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                    startPage = 0, onPageShown = { _, _, _, _, _ -> },
                )
            }
        }
        val said = compose.onAllNodes(hasAnyText).fetchSemanticsNodes().map { it.said }
        assertTrue("おとこのひと" in said)
        assertTrue("男の人" !in said)
    }
}
