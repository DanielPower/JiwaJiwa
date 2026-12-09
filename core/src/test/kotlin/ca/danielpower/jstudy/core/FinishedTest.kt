package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a chapter's end page says it finished (#951): its story, or every story on the path. */
class FinishedTest {
    /** A story [id] of [kind] whose chapters are each read ("r"), unread ("u") or already at your level ("f"). */
    private fun story(id: String, chapters: String, kind: StoryKind = StoryKind.CORE): SeriesEntry {
        val series = PathSeries(id, id, "", emptyList(), chapters.indices.map { Chapter(PathStory("$id/${it + 1}", "C ${it + 1}", "", emptyList()), it + 1, null, emptyList()) }, kind = kind)
        return SeriesEntry(series, series.chapters.mapIndexed { i, c ->
            ChapterEntry(series, c, StoryRow(i.toLong(), c.story.id, readAt = if (chapters[i] == 'r') 1L else null), StepGap(emptyList(), emptyList(), 3), null, atLevel = chapters[i] == 'f')
        })
    }

    private val foundation = story("arrival", "fr", StoryKind.FOUNDATION)
    private val library = story("umbrella", "uu", StoryKind.LIBRARY)

    @Test
    fun `a story's last chapter finishes the story`() {
        val path = listOf(foundation, story("house", "rr"), story("spring", "ru"), library)
        assertEquals(Finished.STORY, Finished.of(path, "house/2", firstRead = true))
        // Read again, or with chapters still to read, it's one more chapter.
        assertNull(Finished.of(path, "house/2", firstRead = false))
        assertNull(Finished.of(path, "spring/1", firstRead = true))
    }

    @Test
    fun `the path's last story finishes the path, whatever the library has left`() {
        val path = listOf(foundation, story("house", "rr"), story("spring", "rr"), library)
        assertEquals(Finished.PATH, Finished.of(path, "spring/2", firstRead = true))
        // A chapter at your level you never read doesn't hold it open, as Arrival 1 here.
        assertEquals(Finished.PATH, Finished.of(path, "house/2", firstRead = true))
    }

    @Test
    fun `a library story finishes only itself, and a one-chapter one nothing`() {
        val path = listOf(foundation, story("spring", "rr"), story("umbrella", "rr", StoryKind.LIBRARY), story("rush", "r", StoryKind.LIBRARY))
        assertEquals(Finished.STORY, Finished.of(path, "umbrella/2", firstRead = true))
        assertNull(Finished.of(path, "rush/1", firstRead = true))
    }
}

class StoryTotalsTest {
    @Test
    fun `a story's totals read as one quiet line with singular and plural right`() {
        assertEquals("15 chapters · 31 words · 8 grammar topics", StoryTotals(15, 31, 8).line())
        assertEquals("1 chapter · 1 word · 1 grammar topic", StoryTotals(1, 1, 1).line())
        assertEquals("3 chapters · 12 words", StoryTotals(3, 12, 0).line())
    }

    @Test
    fun `the warm-ups say how many kana they taught`() {
        assertEquals("Your first 25 kana", StoryTotals(5, 0, 0, 25).line())
    }
}
