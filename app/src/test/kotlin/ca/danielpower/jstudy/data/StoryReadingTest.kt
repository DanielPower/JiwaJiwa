package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.WordKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoryReadingTest {
    private fun word(id: Long?, kind: WordKind = WordKind.WORD) = ReadingWord("語", "語", "ご", kind, id, emptyList(), emptyList())

    private fun reading(statuses: Map<Long, WordStatus>) = StoryReading(
        story = SavedStory(1, "ch1", "I'm here", "語"),
        paragraphs = listOf(listOf(word(1), word(null, WordKind.NAME), word(null, WordKind.PUNCTUATION))),
        words = emptyMap(),
        statuses = statuses,
    )

    @Test
    fun `a word you haven't started means the text has new words`() {
        assertTrue(reading(emptyMap()).hasNewWords)
        assertTrue(reading(mapOf(1L to WordStatus(CardState.NEW, suspended = false, mastery = 0))).hasNewWords)
    }

    @Test
    fun `names and punctuation alone are never new words`() {
        assertFalse(reading(mapOf(1L to WordStatus(CardState.REVIEW, suspended = false, mastery = 50))).hasNewWords)
        assertFalse(reading(mapOf(1L to WordStatus(CardState.NEW, suspended = true, mastery = 0))).hasNewWords)
    }
}
