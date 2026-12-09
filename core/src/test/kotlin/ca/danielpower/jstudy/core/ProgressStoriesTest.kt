package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.Test

class ProgressStoriesTest {
    private fun series(id: String, chapters: Int, read: Int, prologue: Boolean = false): SeriesEntry {
        val stories = (1..chapters).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue)
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(path, c, StoryRow(n.toLong(), c.story.id, readAt = if (n < read) 1L else null), StepGap(emptyList(), emptyList(), 0), null)
        })
    }

    private fun counted(path: List<SeriesEntry>) = progressStories(path).map { it.series.id to it.chapters.size }

    @Test
    fun `the warm-ups count while you're on them, before any chapter of the stories`() {
        val path = listOf(series("warm-ups", 5, read = 2, prologue = true), series("arrival", 14, read = 0))
        assertEquals(listOf("warm-ups" to 5, "arrival" to 14), counted(path))
    }

    @Test
    fun `warm-ups you read stay in the count once a chapter of the stories is read, so it only goes up (#1325)`() {
        val path = listOf(series("warm-ups", 5, read = 5, prologue = true), series("arrival", 14, read = 1))
        assertEquals(listOf("warm-ups" to 5, "arrival" to 14), counted(path))
        assertEquals(6, progressStories(path).sumOf { it.readCount })
        assertEquals(1, nowIn(progressStories(path), next = null, offMain = emptySet()))
    }

    @Test
    fun `warm-ups you skipped are off the path once you're on the stories (#224)`() {
        val path = listOf(series("warm-ups", 5, read = 0, prologue = true), series("arrival", 14, read = 1))
        assertEquals(listOf("arrival" to 14), counted(path))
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
        // Home on a library story, which isn't counted, or on a finished one read again: the main line.
        assertEquals(2, nowIn(path, "stalls", setOf("sora", "stalls")))
        assertEquals(2, nowIn(path, "housemate", setOf("sora")))
    }

    @Test
    fun `while Home offers something off the path you stay in the story you're reading, not the first on the main line (#875)`() {
        // New Housemate read, Kenta's First Job not started, The Band part way: past the day's limit Home offers a library chapter.
        val path = listOf(series("housemate", 2, read = 2), series("job", 10, read = 0), series("band", 24, read = 7))
        assertEquals(2, nowIn(path, next = "rush-hour", offMain = emptySet(), reading = "band"))
        assertEquals(2, nowIn(path, next = null, offMain = emptySet(), reading = "band"))
        // Home's pick still comes first, and a finished or uncounted story you read last falls back to the main line.
        assertEquals(1, nowIn(path, next = "job", offMain = emptySet(), reading = "band"))
        assertEquals(1, nowIn(path, next = null, offMain = emptySet(), reading = "housemate"))
        assertEquals(1, nowIn(path, next = null, offMain = emptySet(), reading = "rush-hour"))
    }
}
