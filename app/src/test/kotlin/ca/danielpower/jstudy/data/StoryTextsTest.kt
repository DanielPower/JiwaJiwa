package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaNotes
import ca.danielpower.jstudy.core.KanaState
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.StoryText
import ca.danielpower.jstudy.core.WordKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryTextsTest {
    private fun word(surface: String, particles: List<Int> = emptyList()) =
        ReadingWord(surface, surface, surface, WordKind.WORD, null, emptyList(), listOf(Ruby(surface, null)), particles = particles)

    private val pages = mapOf(
        "a/one" to listOf(listOf(word("私"), word("は", listOf(0)), word("行っ"), word("た"))),
        "a/two" to listOf(listOf(word("ちょっと"))),
        "b/one" to listOf(listOf(word("して"), word("を", listOf(0)))),
        "b/two" to listOf(listOf(word("つ"))),
    )
    private val files = StoryText.write(pages)
    private val learning = KanaState(KanaKnown.NONE, emptyMap()).unclear
    private val read = listOf("a/one", "a/two", "b/one")

    private fun notes(text: (String) -> List<List<ReadingWord>>) =
        KanaNotes.shownBefore(read.asSequence().map { Triple(it, text(it), emptyList<String>()) }, learning)

    @Test
    fun `a one-time pass over the chapters read gives the same notes without keeping them`() {
        val cached = StoryTexts { files.getValue(it) }
        val expected = notes { cached[it] }
        assertEquals(setOf("wa", "small-tsu", "chi", "shi", "o"), expected.keys)

        val texts = StoryTexts { files.getValue(it) }
        texts["b/two"]
        assertEquals(expected, notes(texts.once()))
        assertEquals(setOf("b.json"), texts.kept)
    }

    @Test
    fun `the pass reads each story's file once, and not one already kept`() {
        val opened = mutableListOf<String>()
        val texts = StoryTexts { opened += it; files.getValue(it) }
        texts["b/two"]
        assertEquals(read.map { pages.getValue(it) }, read.map(texts.once()))
        assertEquals(listOf("b.json", "a.json"), opened)
        assertTrue(texts["a/one"].isNotEmpty())
        assertEquals(setOf("a.json", "b.json"), texts.kept)
    }
}
