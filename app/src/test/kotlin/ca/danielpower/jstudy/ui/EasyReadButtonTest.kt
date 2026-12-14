package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StoryRow
import org.junit.Assert.assertEquals
import org.junit.Test

/** The end page's easy read says what a bare title is (#1863). */
class EasyReadButtonTest {
    private fun entry(title: String, chapters: Int, number: Int = 1): ChapterEntry {
        val stories = (1..chapters).map { PathStory("s/$it", "Part $it", "", emptyList()) }
        val path = PathSeries("s", title, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) })
        val c = path.chapters[number - 1]
        return ChapterEntry(path, c, StoryRow(number.toLong(), c.story.id), StepGap(emptyList(), emptyList(), 0), null)
    }

    @Test
    fun `a one-chapter story is called a short story`() {
        assertEquals("Read the short story “Rush\u00a0Hour” · no new words", easyReadButton(entry("Rush Hour", 1)))
    }

    @Test
    fun `a chapter of a longer story is named by its story and title, and no more`() {
        assertEquals("Read Spring Again: Part 3 · no new words", easyReadButton(entry("Spring Again", 8, 3)))
    }

    @Test
    fun `at large text the title and no new words each start a line`() {
        assertEquals("Read the short story\n“Day\u00a0Off”\nno new words", endButtonLines(easyReadButton(entry("Day Off", 1))))
    }
}
