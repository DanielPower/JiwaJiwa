package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.GrammarUse
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.grammarPoints
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A grammar point opened in the word pane draws its example, and the Japanese in its note, with furigana and romaji
 * as the reader gives them this learner (#1693): 食券 has its reading on day 2, not once it's mastered.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GrammarPopupFuriganaTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val wo = grammarPoints().single { it.id == "wo" }

    private fun word(id: Long?, kind: WordKind, vararg ruby: Pair<String, String?>) = ruby.joinToString("") { it.first }.let { surface ->
        ReadingWord(surface, surface, ruby.joinToString("") { it.second ?: it.first }, kind, id, emptyList(), ruby.map { Ruby(it.first, it.second) })
    }

    /** を in a story's line, tapped: the particle's card. */
    private val particle = word(null, WordKind.GRAMMAR, "を" to null).copy(grammar = listOf(GrammarUse(wo, 0, 0)))

    /** 食券を買う。 as the story tools read it. */
    private val example = listOf(
        word(10, WordKind.WORD, "食券" to "しょっけん"),
        word(null, WordKind.GRAMMAR, "を" to null),
        word(11, WordKind.WORD, "買" to "か", "う" to null),
        word(null, WordKind.PUNCTUATION, "。" to null),
    )

    private fun reading(statuses: Map<Long, WordStatus>, unread: Set<String>) = StoryReading(
        story = SavedStory(1, "s", "S", ""), paragraphs = listOf(listOf(particle)), words = emptyMap(), statuses = statuses,
        pointRuns = mapOf(wo.id to Lessons.pointRuns(wo).dropLast(1).map { emptyList<ReadingWord>() } + listOf(example)),
        unreadKana = unread,
    )

    private fun open(reading: StoryReading, scale: Float = 1f) = compose.setContent {
        WithDefaultFonts {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                // Tall enough to hold the whole card at text size 2, which would scroll in the pane.
                Box(Modifier.size(360.dp, 700.dp)) {
                    WordCard(particle, reading, emptySet(), {}, {}, {}, {}, followed = null, onFollow = {})
                }
            }
        }
    }

    private fun drawn(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }

    private val hasAnyText = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }
    private fun said() = compose.onAllNodes(hasAnyText).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString("") { t -> t.text } }

    private val known = WordStatus(CardState.REVIEW, suspended = false, mastery = 90)

    @Test
    fun `on day 2, 食券 in を's example has its reading and を not practised yet has romaji`() {
        open(reading(emptyMap(), unread = setOf("を")))
        assertEquals(1, drawn("しょっけん").size)
        assertEquals(1, drawn("か").size)
        // The particle's romaji, as the reader puts it over a kana not practised.
        assertTrue(drawn("o").isNotEmpty())
    }

    @Test
    fun `a learner who has mastered 食券 and 買う sees them bare, and no romaji over kana practised`() {
        open(reading(mapOf(10L to known, 11L to known), unread = emptySet()))
        assertEquals("しょっけん", 0, drawn("しょっけん").size)
        assertEquals("か", 0, drawn("か").size)
        assertEquals("o", 0, drawn("o").size)
    }

    @Test
    fun `a screen reader hears the example by its readings, as a line in the reader is said`() {
        open(reading(emptyMap(), unread = setOf("を")))
        assertTrue(said().toString(), "しょっけんをかう。" in said())
    }

    @Test
    fun `at text size 2 a long example breaks between words and stays inside the pane`() {
        // ～ので's example, read a word at a time, wider than the pane at this size.
        val long = listOf(
            word(20, WordKind.WORD, "今日" to "きょう"), word(null, WordKind.GRAMMAR, "は" to null), word(null, WordKind.PUNCTUATION, "、" to null),
            word(21, WordKind.WORD, "大学" to "だいがく"), word(null, WordKind.GRAMMAR, "が" to null), word(22, WordKind.WORD, "休" to "やす", "み" to null),
            word(null, WordKind.GRAMMAR, "なので" to null), word(null, WordKind.PUNCTUATION, "、" to null),
            word(23, WordKind.WORD, "一人" to "ひとり"), word(null, WordKind.GRAMMAR, "で" to null), word(24, WordKind.WORD, "来" to "き", "た" to null),
            word(null, WordKind.PUNCTUATION, "。" to null),
        )
        open(reading(emptyMap(), emptySet()).copy(pointRuns = mapOf(wo.id to listOf(long))), scale = 2f)
        val pane = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val words = listOf("今日", "大学", "休", "一人", "来", "ひとり").flatMap { drawn(it) }
        assertTrue(words.isNotEmpty())
        for (w in words) assertTrue("${w.boundsInRoot} past ${pane.right}", w.boundsInRoot.right <= pane.right + 1)
        // On more than one line, the first word's reading over it.
        assertTrue(listOf("今日", "一人").map { drawn(it).map { n -> n.boundsInRoot } }.toString(), drawn("一人").single().boundsInRoot.top > drawn("今日").single().boundsInRoot.top)
        val kyou = drawn("きょう").single().boundsInRoot
        val kanji = drawn("今日").single().boundsInRoot
        assertTrue("きょう $kyou over 今日 $kanji", kyou.bottom <= kanji.top + 1 && kyou.left < kanji.right && kyou.right > kanji.left)
    }
}
