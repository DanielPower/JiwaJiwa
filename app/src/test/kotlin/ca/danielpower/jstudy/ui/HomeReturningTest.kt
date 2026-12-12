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
    fun `the chapter read last is offered again, unless the card already offers it`() {
        val back = Returning(7, 17, chapter(7))
        assertEquals("read Chapter 7 again", rereadChapter(back, chapter(8))?.let { rereadLine(it, chapter(8)) })
        assertEquals("read Arrival: Chapter 7 again", rereadChapter(back, null)?.let { rereadLine(it, null) })
        assertNull(rereadChapter(back, chapter(7)))
        assertNull(rereadChapter(Returning(0, 3, null), chapter(1)))
    }
}
