package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Test

/** A small っ you haven't practised reads with the sound it doubles, never as a lone letter (#1289). */
class SmallTsuRomajiTest {
    private fun word(vararg ruby: Pair<String, String?>, kind: WordKind = WordKind.WORD) =
        ruby.joinToString("") { it.first }.let { surface ->
            ReadingWord(surface, surface, ruby.joinToString("") { it.second ?: it.first }, kind, null, emptyList(), ruby.map { Ruby(it.first, it.second) })
        }

    private fun reading(words: List<ReadingWord>, unread: Set<String>) = StoryReading(
        story = SavedStory(1, "ch1", "Ch", words.joinToString("") { it.surface }),
        paragraphs = listOf(words),
        speakers = emptyList(),
        words = emptyMap(),
        statuses = emptyMap(),
        unreadKana = unread,
    )

    private fun StoryReading.drawn() = paragraphs[0].indices.map { i -> pieces(paragraphs[0], i) }

    @Test
    fun `within a word the small tsu and the kana it doubles share one reading`() {
        val r = reading(listOf(word("あっち" to null)), setOf("っ"))
        assertEquals(listOf(listOf(RubyPiece("あ", null), RubyPiece("っち", "cchi", true))), r.drawn())
    }

    @Test
    fun `a word-final small tsu says the pair, and the next word's kana is left bare under it`() {
        // だった as the tokenizer splits it: だっ and た.
        val words = listOf(word("だっ" to null, kind = WordKind.GRAMMAR), word("た" to null, kind = WordKind.GRAMMAR))
        assertEquals(
            listOf(listOf(RubyPiece("だ", null), RubyPiece("っ", "tta", true, runsOn = true)), listOf(RubyPiece("た", null))),
            reading(words, setOf("っ")).drawn(),
        )
        // With た unread too it's the same: its sound is already in "tta".
        assertEquals(
            listOf(listOf(RubyPiece("だ", null), RubyPiece("っ", "tta", true, runsOn = true)), listOf(RubyPiece("た", null))),
            reading(words, setOf("っ", "た")).drawn(),
        )
        // Once っ is practised, た has its own romaji while it's unread.
        assertEquals(
            listOf(listOf(RubyPiece("だっ", null)), listOf(RubyPiece("た", "ta", true))),
            reading(words, setOf("た")).drawn(),
        )
    }
}
