package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import ca.danielpower.jstudy.core.BranchPoint
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.data.ChapterEntry
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.data.SavedStory
import ca.danielpower.jstudy.data.SeriesEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBranchTest {
    private fun series(id: String, number: Int, read: Int = 0, open: Boolean = true, side: Boolean = false): SeriesEntry {
        val stories = (1..2).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, side = side)
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(
                path, c, SavedStory(number * 10L + n, c.story.id, c.story.title, "", readAt = if (n < read) 1L else null),
                StepGap(emptyList(), if (open) emptyList() else listOf("te"), 0), null,
            )
        })
    }

    private fun point(at: Int, read: Boolean = true) = BranchPoint(at, read, "After $at", "After $at")

    @Test
    fun `Home can name unstarted open branches off a chapter you've read, the newest first`() {
        val path = listOf(
            series("old", 1), series("new", 2), series("ahead", 3), series("locked", 4, open = false),
            series("started", 5, read = 1), series("opened", 6), series("side", 7, side = true), series("main", 8),
        )
        val points = mapOf(
            "old" to point(1), "new" to point(5), "ahead" to point(9, read = false), "locked" to point(6),
            "started" to point(7), "opened" to point(8), "side" to point(4),
        )
        // "opened" was left part way, so it's started.
        val place = ReaderPlace(60, 0, 2, null)
        assertEquals(listOf("new", "old"), openBranches(path, points, place).map { it.series.id })
    }

    @Test
    fun `the new story takes the line from the reviews and opens its first open chapter`() {
        var opened = 0L
        var reviewed = false
        val card = NextContent("Next", Color.Black, "Ch. 17", "The Share House", {}, "review 6 due", { reviewed = true })
        val named = card.naming(series("Sora", 3)) { opened = it }
        assertEquals("New story: Sora", named.alt)
        assertEquals("Ch. 17", named.title)
        named.onAlt()
        assertEquals(30L, opened)
        assertEquals(false, reviewed)
        // With no branch to name, the reviews keep it.
        assertEquals("review 6 due", card.naming(null) {}.alt)
    }
}
