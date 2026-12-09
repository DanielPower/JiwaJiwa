package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.WordKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ca.danielpower.jstudy.core.SavedStory

class StoryReadingTest {
    private fun word(id: Long?, kind: WordKind = WordKind.WORD) = ReadingWord("語", "語", "ご", kind, id, emptyList(), emptyList())

    private val started = WordStatus(CardState.REVIEW, suspended = false, mastery = 50)
    private val topic = GrammarTopic("ta", "～た", "Did", listOf("ta"), "", PathStory("grammar/ta", "～た", "来た。", listOf("Came.")))

    private fun reading(statuses: Map<Long, WordStatus>, teaches: GrammarTopic? = null) = StoryReading(
        story = SavedStory(1, "ch1", "I'm here", "語"),
        paragraphs = listOf(listOf(word(1), word(null, WordKind.NAME), word(null, WordKind.PUNCTUATION)), listOf(word(1), word(2))),
        words = emptyMap(),
        statuses = statuses,
        teaches = teaches,
    )

    @Test
    fun `a word you haven't started means the text has new words`() {
        assertTrue(reading(emptyMap()).hasNewWords)
        assertTrue(reading(mapOf(1L to started)).hasNewWords)
        assertTrue(reading(mapOf(1L to WordStatus(CardState.NEW, suspended = false, mastery = 0), 2L to started)).hasNewWords)
    }

    @Test
    fun `names and punctuation alone are never new words`() {
        assertFalse(reading(mapOf(1L to started, 2L to started)).hasNewWords)
        assertFalse(reading(mapOf(1L to WordStatus(CardState.NEW, suspended = true, mastery = 0), 2L to started)).hasNewWords)
    }

    @Test
    fun `a chapter has nothing new only with no new words and no topic to learn`() {
        assertTrue(reading(mapOf(1L to started, 2L to started)).nothingNew)
        assertFalse(reading(mapOf(1L to started)).nothingNew)
        assertFalse(reading(mapOf(1L to started, 2L to started), teaches = topic).nothingNew)
    }

    private val takai = Word(
        1, "高い", "たかい", false, null, 5,
        listOf(Sense(emptyList(), listOf("high", "tall"), null), Sense(emptyList(), listOf("expensive"), null)),
        storySenseIndex = 1,
    )

    @Test
    fun `a warm-up's pane lists only the sense its line uses, with no number`() {
        assertEquals(listOf(null to takai.senses[1].glosses), reading(emptyMap()).copy(warmUp = true).paneSenses(takai))
        assertEquals(listOf(null to takai.senses[0].glosses), reading(emptyMap()).copy(warmUp = true).paneSenses(takai.copy(storySenseIndex = null)))
    }

    @Test
    fun `a story's pane still lists the other senses`() {
        assertEquals(takai.paneSenses(), reading(emptyMap()).paneSenses(takai))
        assertEquals(2, reading(emptyMap()).paneSenses(takai).size)
    }

    @Test
    fun `known words count each started word once`() {
        assertEquals(2, reading(mapOf(1L to started, 2L to started)).knownWords)
        assertEquals(1, reading(mapOf(1L to started)).knownWords)
    }

    @Test
    fun `words met yesterday aren't all known until their mastery reaches 40`() {
        val met = started.copy(mastery = 10)
        val known = started.copy(mastery = 40)
        assertEquals(false, reading(mapOf(1L to met, 2L to known)).allWordsKnown)
        assertEquals(true, reading(mapOf(1L to known, 2L to known)).allWordsKnown)
    }
}
