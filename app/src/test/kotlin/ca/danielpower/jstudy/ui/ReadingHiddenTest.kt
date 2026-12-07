package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.MetReading
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.FuriganaSegment
import ca.danielpower.jstudy.data.Word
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

    private fun untested(mastery: Int) = StoryReading(
        story = SavedStory(1, "ch1", "I'm here", "日本"),
        paragraphs = listOf(listOf(nihon, tsuini)),
        words = emptyMap(),
        statuses = mapOf(
            1L to WordStatus(CardState.REVIEW, suspended = false, mastery = mastery, barePassed = false),
            2L to WordStatus(CardState.REVIEW, suspended = false, mastery = mastery, barePassed = false),
        ),
    )

    @Test
    fun `a known word no card has tested bare keeps its furigana, and the pane doesn't say it's hidden`() {
        assertTrue(untested(50).showsRuby(nihon))
        assertFalse(untested(50).readingHidden(nihon))
        assertFalse(reading(50).showsRuby(nihon))
    }

    @Test
    fun `a word in kana, or one with no card, is as before`() {
        assertFalse(untested(50).readingHidden(tsuini))
        assertFalse(untested(50).showsRuby(tsuini))
        val noCard = reading(50).copy(statuses = emptyMap())
        assertTrue(noCard.showsRuby(nihon))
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

    private val konai = ReadingWord("来ない", "来る", "こない", WordKind.WORD, 3, listOf("negative"), listOf(Ruby("来", "こ"), Ruby("ない", null)))
    private val kuru = Word(3, "来る", "くる", false, listOf(FuriganaSegment("来", "く"), FuriganaSegment("る", null)), 5, emptyList())

    private fun konaiReading(met: Set<MetReading>) = StoryReading(
        story = SavedStory(1, "ch1", "I'm here", "来ない"),
        paragraphs = listOf(listOf(konai)),
        words = mapOf(3L to kuru),
        statuses = mapOf(3L to WordStatus(CardState.REVIEW, suspended = false, mastery = 50)),
        metReadings = met,
    )

    @Test
    fun `a known word keeps furigana over a reading you haven't met, and the pane doesn't say it's hidden`() {
        val reading = konaiReading(emptySet())
        assertTrue(reading.showsRuby(konai))
        assertFalse(reading.readingHidden(konai))
    }

    @Test
    fun `once you've met the reading its furigana hides, and the pane says so`() {
        val reading = konaiReading(setOf(MetReading(3, "来:こ")))
        assertFalse(reading.showsRuby(konai))
        assertTrue(reading.readingHidden(konai))
    }
}
