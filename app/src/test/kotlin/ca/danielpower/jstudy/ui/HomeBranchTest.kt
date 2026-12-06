package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import ca.danielpower.jstudy.core.BranchPoint
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.data.ChapterEntry
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.data.StoryRow
import ca.danielpower.jstudy.data.SeriesEntry
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBranchTest {
    /** A two-chapter story: its first [read] chapters read, those in [locked] locked, and its first [atLevel] at your level. */
    private fun series(
        id: String, number: Int, read: Int = 0, locked: Set<Int> = emptySet(), library: Boolean = false, setInFoundation: Boolean = false,
        prologue: Boolean = false, atLevel: Int = 0,
    ): SeriesEntry {
        val stories = (1..2).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val path = PathSeries(id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue, kind = if (library) StoryKind.LIBRARY else if (prologue) StoryKind.PROLOGUE else StoryKind.FOUNDATION, setInFoundation = setInFoundation)
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(
                path, c, StoryRow(number * 10L + n, c.story.id, readAt = if (n < read) 1L else null),
                StepGap(emptyList(), if (n + 1 in locked) listOf("te", "ni") else emptyList(), 0), null, atLevel = n < atLevel,
            )
        })
    }

    private fun point(at: Int, read: Boolean = true) = BranchPoint(at, read, "After $at", "After $at")

    @Test
    fun `Home can name unstarted open branches off a chapter you've read, the newest first`() {
        val path = listOf(
            series("old", 1), series("new", 2), series("ahead", 3), series("locked", 4, locked = setOf(1, 2)),
            series("started", 5, read = 1), series("opened", 6), series("library", 7, library = true), series("side", 11, library = true, setInFoundation = true), series("main", 8),
            series("warm-ups", 9, prologue = true), series("level", 10, atLevel = 2),
        )
        val points = mapOf(
            "old" to point(1), "new" to point(5), "ahead" to point(9, read = false), "locked" to point(6),
            "started" to point(7), "opened" to point(8), "library" to point(4), "side" to point(4), "warm-ups" to point(3), "level" to point(2),
        )
        // "opened" was left part way, so it's started.
        val place = ReaderPlace(60, 0, 2, null)
        // A library story is named like any other branch (#705), but a side story never is.
        assertEquals(listOf("new", "library", "old"), openBranches(path, points, place).map { it.series.id })
    }

    @Test
    fun `a new story is never started part way in`() {
        // Chapter 2 is open, but chapter 1 isn't yet: it gets its day once chapter 1 opens.
        val waiting = series("waiting", 1, locked = setOf(1))
        assertEquals(emptyList<String>(), openBranches(listOf(waiting), mapOf("waiting" to point(1)), null).map { it.series.id })
        // A first chapter already at your level is passed over, as everywhere on the path.
        val past = series("past", 2, atLevel = 1)
        assertEquals(listOf("past"), openBranches(listOf(past), mapOf("past" to point(1)), null).map { it.series.id })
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
