package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingHiddenTest {
    private val nihon = ReadingWord("日本", "日本", "にほん", WordKind.WORD, 1, emptyList(), listOf(Ruby("日本", "にほん")))
    private val tsuini = ReadingWord("ついに", "ついに", "ついに", WordKind.WORD, 2, emptyList(), listOf(Ruby("ついに", null)))

    private fun reading(mastery: Int, unreadKana: Set<String> = emptySet()) = StoryReading(
        story = SavedStory(1, "ch1", "I'm here", "日本"),
        paragraphs = listOf(listOf(nihon, tsuini)),
        words = emptyMap(),
        statuses = mapOf(1L to WordStatus(CardState.REVIEW, suspended = false, mastery = mastery), 2L to WordStatus(CardState.REVIEW, suspended = false, mastery = mastery)),
        unreadKana = unreadKana,
    )

    @Test
    fun `a known word's kanji lose their furigana`() {
        assertTrue(reading(40).readingHidden(nihon))
    }

    @Test
    fun `a seen word still shows its reading`() {
        assertFalse(reading(39).readingHidden(nihon))
    }

    @Test
    fun `romaji over kana you haven't practiced isn't hidden`() {
        assertFalse(reading(40, unreadKana = setOf("に")).readingHidden(nihon))
    }

    @Test
    fun `a word in kana has no reading to hide`() {
        assertFalse(reading(40).readingHidden(tsuini))
    }
}
