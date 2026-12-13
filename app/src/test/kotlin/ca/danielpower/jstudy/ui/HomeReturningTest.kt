package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.data.Returning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeReturningTest {
    private val arrival = run {
        val stories = (1..8).map { PathStory("arrival/$it", "Chapter $it", "", emptyList()) }
        PathSeries("arrival", "Arrival", "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, kind = StoryKind.FOUNDATION)
    }

    private fun chapter(number: Int) = arrival.chapters[number - 1].let { c ->
        ChapterEntry(arrival, c, StoryRow(number.toLong(), c.story.id, readAt = 1L), StepGap(emptyList(), emptyList(), 0), null)
    }

    @Test
    fun `the day back says what was kept, not the streak`() {
        assertEquals("Nothing lost: 7 chapters read, 17 words started.", keptLine(Returning(7, 17, chapter(7))))
        assertEquals("Nothing lost: 1 chapter read, 1 word started.", keptLine(Returning(1, 1, chapter(1))))
        assertEquals("Nothing lost: 12 words started.", keptLine(Returning(0, 12, null)))
        assertNull(keptLine(Returning(0, 0, null)))
    }

    @Test
    fun `the chapter read last is offered again only when the card offers no chapter (#1999)`() {
        val back = Returning(7, 17, chapter(7))
        assertEquals("read Arrival: Chapter 7 again", rereadChapter(back, null)?.let { rereadLine(it) })
        assertNull(rereadChapter(back, chapter(7)))
        assertNull(rereadChapter(Returning(0, 3, null), null))
    }

    @Test
    fun `beside a chapter to read first, the day back offers no re-read as a second way on (#1999)`() {
        // The welcome back's kana card with "or read Chapter 8 first" under it had "or read Chapter 7 again" too.
        assertNull(rereadChapter(Returning(7, 17, chapter(7)), chapter(8)))
    }
}
