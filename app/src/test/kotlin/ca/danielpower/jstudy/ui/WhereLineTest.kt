package ca.danielpower.jstudy.ui

import androidx.compose.ui.text.SpanStyle
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.SeriesEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import ca.danielpower.jstudy.core.nowIn

class WhereLineTest {
    private fun series(id: String, chapters: Int, read: Int, prologue: Boolean = false): SeriesEntry {
        val stories = (1..chapters).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue)
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(path, c, StoryRow(n.toLong(), c.story.id, readAt = if (n < read) 1L else null), StepGap(emptyList(), emptyList(), 0), null)
        })
    }

    private fun SeriesEntry.movedIn(vararg numbers: Int) =
        copy(chapters = chapters.map { if (it.chapter.number in numbers) it.copy(movedIn = true) else it })

    private fun where(path: List<SeriesEntry>, next: String?) = whereLine(path, nowIn(path, next, emptySet()), SpanStyle()).text

    @Test
    fun `reading in order, the line says which story you're in`() {
        val path = listOf(series("arrival", 15, read = 15), series("job", 10, read = 2))
        assertEquals("Now in job", where(path, next = "job"))
        assertEquals("Every story on the path read", where(listOf(series("arrival", 15, read = 15)), next = null))
    }

    @Test
    fun `a chapter moved into a story you'd passed is said to be added, not where you are (#581)`() {
        val path = listOf(series("arrival", 15, read = 14).movedIn(15), series("job", 10, read = 0))
        assertEquals("A chapter was added to arrival", where(path, next = "arrival"))
        // With Home on nothing counted, and with every other chapter read.
        assertEquals("A chapter was added to arrival", where(path, next = null))
        assertEquals("A chapter was added to arrival", where(path.take(1), next = "arrival"))
        // Home back on the story you're in.
        assertEquals("Now in job", where(path, next = "job"))
        val two = listOf(series("arrival", 15, read = 13).movedIn(14, 15))
        assertEquals("2 chapters were added to arrival", where(two, next = "arrival"))
    }

    @Test
    fun `just after the foundation, the line says it's done before where you are (#1533)`() {
        val path = listOf(series("arrival", 15, read = 15), series("letter", 13, read = 0))
        fun done(path: List<SeriesEntry>) = whereLine(path, nowIn(path, "letter", emptySet()), SpanStyle(), "N5 stories done").text
        assertEquals("N5 stories done\u00a0· Now in letter", done(path))
        assertEquals("N5 stories done\u00a0· Every story on the path read", done(path.take(1)))
    }

    @Test
    fun `a story with other chapters left is still one you're in, moved chapter or not`() {
        val path = listOf(series("arrival", 16, read = 14).movedIn(15))
        assertEquals("Now in arrival", where(path, next = "arrival"))
    }
}
