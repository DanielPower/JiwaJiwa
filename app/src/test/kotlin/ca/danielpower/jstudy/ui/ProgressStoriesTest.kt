package ca.danielpower.jstudy.ui

import androidx.compose.ui.text.SpanStyle
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.data.ChapterEntry
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.SeriesEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressStoriesTest {
    private fun series(id: String, chapters: Int, read: Int, prologue: Boolean = false): SeriesEntry {
        val stories = (1..chapters).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue)
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(path, c, SavedStory(n.toLong(), c.story.id, c.story.title, "", readAt = if (n < read) 1L else null), StepGap(emptyList(), emptyList(), 0), null)
        })
    }

    private fun counted(path: List<SeriesEntry>) = progressStories(path).map { it.series.id to it.chapters.size }

    @Test
    fun `the warm-ups count while you're on them, before any chapter of the stories`() {
        val path = listOf(series("warm-ups", 5, read = 2, prologue = true), series("arrival", 14, read = 0))
        assertEquals(listOf("warm-ups" to 5, "arrival" to 14), counted(path))
    }

    @Test
    fun `once a chapter of the stories is read, the warm-ups are off the path's count (#224)`() {
        // Read warm-ups 1 and 2, then Arrival 1: "1 of 14 chapters", "story 1 of 1", not 3 of 19 and story 2 of 2.
        val path = listOf(series("warm-ups", 2, read = 2, prologue = true), series("arrival", 14, read = 1))
        assertEquals(listOf("arrival" to 14), counted(path))
        assertEquals(1, progressStories(path).sumOf { it.readCount })
    }

    @Test
    fun `you're in the first unfinished main-line story, ahead of a branch listed earlier (#516)`() {
        val path = listOf(series("housemate", 2, read = 2), series("sora", 8, read = 0), series("job", 10, read = 0))
        assertEquals(2, nowIn(path, next = null, offMain = setOf("sora")))
        // Only the branch left: you're in it. With nothing left, nowhere.
        assertEquals(1, nowIn(listOf(series("housemate", 2, read = 2), series("sora", 8, read = 0)), null, setOf("sora")))
        assertEquals(-1, nowIn(listOf(series("housemate", 2, read = 2)), null, emptySet()))
    }

    @Test
    fun `you're in the story Home is on, a started branch included, not an unstarted main-line one`() {
        val path = listOf(series("housemate", 2, read = 2), series("sora", 8, read = 3), series("job", 10, read = 0))
        assertEquals(1, nowIn(path, next = "sora", offMain = setOf("sora")))
        // Home on a side story, which isn't counted, or on a finished one read again: the main line.
        assertEquals(2, nowIn(path, "stalls", setOf("sora", "stalls")))
        assertEquals(2, nowIn(path, "housemate", setOf("sora")))
    }

    private fun SeriesEntry.movedIn(vararg numbers: Int) =
        copy(chapters = chapters.map { if (it.chapter.number in numbers) it.copy(movedIn = true) else it })

    private fun where(path: List<SeriesEntry>, next: String?) = whereLine(path, nowIn(path, next, emptySet()), SpanStyle()).text

    @Test
    fun `reading in order, the line says which story you're in`() {
        val path = listOf(series("arrival", 15, read = 15), series("job", 10, read = 2))
        assertEquals("Now in job · story 2 of 2", where(path, next = "job"))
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
        assertEquals("Now in job · story 2 of 2", where(path, next = "job"))
        val two = listOf(series("arrival", 15, read = 13).movedIn(14, 15))
        assertEquals("2 chapters were added to arrival", where(two, next = "arrival"))
    }

    @Test
    fun `a story with other chapters left is still one you're in, moved chapter or not`() {
        val path = listOf(series("arrival", 16, read = 14).movedIn(15))
        assertEquals("Now in arrival · story 1 of 1", where(path, next = "arrival"))
    }
}
