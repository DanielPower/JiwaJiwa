package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.data.ReaderPlace
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.SeriesEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBranchTest {
    /**
     * A two-chapter story: its first [read] chapters read, those in [locked] locked, and its first [atLevel] at
     * your level. A [library] one has [genres]; [early] puts it in the early tier, [set] in the foundation's scenes.
     */
    private fun series(
        id: String, number: Int, read: Int = 0, locked: Set<Int> = emptySet(), library: Boolean = true,
        prologue: Boolean = false, atLevel: Int = 0, genres: List<String> = listOf("everyday"), early: Boolean = false, set: Boolean = false,
    ): SeriesEntry {
        val stories = (1..2).map { PathStory("$id/$it", "$id $it", "", emptyList()) }
        val kind = if (prologue) StoryKind.PROLOGUE else if (library) StoryKind.LIBRARY else StoryKind.FOUNDATION
        val path = PathSeries(
            id, id, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue,
            kind = kind, genres = if (library) genres else emptyList(), earlyTier = early, setInFoundation = set,
        )
        return SeriesEntry(path, path.chapters.mapIndexed { n, c ->
            ChapterEntry(
                path, c, StoryRow(number * 10L + n, c.story.id, readAt = if (n < read) 1L else null),
                StepGap(emptyList(), if (n + 1 in locked) listOf("te", "ni") else emptyList(), 0), null, atLevel = n < atLevel,
            )
        })
    }

    /** The foundation, read or not: unread, each chapter has a word to learn, so Home doesn't pass it over (#1294). */
    private fun foundation(read: Boolean) = series("foundation", 0, read = if (read) 2 else 0, library = false).let { e ->
        if (read) e else e.copy(chapters = e.chapters.map { it.copy(gap = StepGap(listOf(StepWord(1L, "新")), emptyList(), 1)) })
    }

    @Test
    fun `Home can name unstarted open library stories, never one set in the foundation or started`() {
        val path = listOf(
            foundation(read = true),
            series("old", 1), series("new", 2), series("locked", 4, locked = setOf(1, 2)),
            series("started", 5, read = 1), series("opened", 6), series("set", 7, set = true),
            series("warm-ups", 9, prologue = true, library = false), series("level", 10, atLevel = 2),
        )
        // "opened" was left part way, so it's started.
        val place = ReaderPlace(60, 0, 2, null)
        assertEquals(listOf("new", "old"), openLibrary(path, emptySet(), place).map { it.series.id })
    }

    @Test
    fun `before the foundation's end, only the early tier is named`() {
        val path = listOf(foundation(read = false), series("grandma", 1), series("curry", 2, early = true))
        assertEquals(listOf("curry"), openLibrary(path, emptySet(), null).map { it.series.id })
    }

    @Test
    fun `a foundation left with nothing to learn is behind you, though unread`() {
        // A level entrant: what's left of the foundation teaches nothing, so Home passes it over and the library opens up (#1294).
        val path = listOf(series("foundation", 0, library = false), series("grandma", 1), series("curry", 2, early = true))
        assertEquals(setOf("grandma", "curry"), openLibrary(path, emptySet(), null).map { it.series.id }.toSet())
        assertTrue(path[0].chapters.none { it.read })
    }

    @Test
    fun `a story in a genre you like is named first`() {
        val path = listOf(foundation(read = true), series("food", 1, genres = listOf("food")), series("mystery", 2, genres = listOf("mystery")))
        assertEquals(listOf("mystery", "food"), openLibrary(path, emptySet(), null).map { it.series.id })
        assertEquals(listOf("food", "mystery"), openLibrary(path, setOf("food"), null).map { it.series.id })
    }

    @Test
    fun `a new story is never started part way in`() {
        // Chapter 2 is open, but chapter 1 isn't yet: it gets its day once chapter 1 opens.
        val waiting = series("waiting", 1, locked = setOf(1))
        assertEquals(emptyList<String>(), openLibrary(listOf(foundation(true), waiting), emptySet(), null).map { it.series.id })
        // A first chapter already at your level is passed over, as everywhere on the path.
        val past = series("past", 2, atLevel = 1)
        assertEquals(listOf("past"), openLibrary(listOf(foundation(true), past), emptySet(), null).map { it.series.id })
    }

    @Test
    fun `the new story takes the line from the reviews, with its genre, and opens its first open chapter`() {
        var opened = 0L
        var reviewed = false
        val card = NextContent("Next", Color.Black, "Ch. 17", "The Share House", {}, "review 6 due", { reviewed = true })
        val named = card.naming(series("Sora", 3), "Food") { opened = it }
        assertEquals("New story: Sora · Food", named.alt)
        assertEquals("Ch. 17", named.title)
        named.onAlt()
        assertEquals(30L, opened)
        assertEquals(false, reviewed)
        assertEquals("New story: Sora", card.naming(series("Sora", 3)) {}.alt)
        // With no story to name, the reviews keep it.
        assertEquals("review 6 due", card.naming(null) {}.alt)
    }
}
