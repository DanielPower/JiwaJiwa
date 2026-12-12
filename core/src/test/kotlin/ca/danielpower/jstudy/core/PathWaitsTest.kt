package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Home says when the story on your path waits on words (#946), with the number its row and lock sheet
 * give. Over the bundled stories, so it needs the dictionary built and is skipped where it isn't.
 */
class PathWaitsTest {
    private fun withTools(block: (StoryTools) -> Unit) {
        BundledStories.tools().let(block)
    }

    /**
     * A learner who has read every chapter of the main line before The White Car and knows every word and
     * topic, except enough of The White Car 1's words that [unknown] are new to them, so that chapter waits on words alone.
     */
    private fun path(tools: StoryTools, unknown: Int): Triple<List<SeriesEntry>, Set<String>, Int> {
        val catalog = tools.catalog
        val series = catalog.series.filter { !it.prologue }
        val car = series.first { it.id == "white-car" }
        val first = tools.needs.getValue(car.chapters.first().story.id)
        // A word with no dictionary entry is always new.
        val forgotten = first.words.mapNotNull { it.wordId }.distinct().take(unknown - first.words.count { it.wordId == null }).toSet()
        val known = { id: Long -> id !in forgotten }
        val met = catalog.grammar.flatMap { it.points }.toSet()
        val before = series.takeWhile { it.id != car.id }.filter { !catalog.isBranch(it) }.map { it.id }.toSet()
        var row = 0L
        val path = series.map { s ->
            SeriesEntry(s, s.chapters.map { c ->
                val gap = StoryPath.gap(tools.needs.getValue(c.story.id), known, met, catalog)
                ChapterEntry(s, c, StoryRow(row++, c.story.id, readAt = if (s.id in before) 1L else null), gap, null)
            })
        }
        val offMain = series.filter { catalog.isBranch(it) }.mapTo(HashSet()) { it.id }
        return Triple(path, offMain, first.allowance)
    }

    @Test
    fun `The White Car waiting on words is named with how many more its lock sheet says`() = withTools { tools ->
        val allowance = tools.needs.getValue(tools.catalog.series.first { it.id == "white-car" }.chapters.first().story.id).allowance
        // Two over what it opens at: two more to learn.
        val (path, offMain) = path(tools, unknown = allowance + 2)
        val wait = pathWaitsOnWords(path, offMain, reading = null, offered = "umbrella-thief")
        val car = path.first { it.series.id == "white-car" }
        assertEquals(WordsWait(car, car.chapters.first(), 2), wait)
        // The same number the Read tab's row and the lock sheet give.
        assertEquals("${allowance + 2} new words · learn 2 to open", lockReason(car.chapters.first(), car.chapters))
        assertEquals("Learn 2 more words and it opens. Any of the words below will do.", lockWords(allowance + 2, allowance, null))
        assertEquals("The White Car waits for 2 more words: keep reading, or learn them now", waitsLine(wait!!))
        assertEquals("Waits for 2 more words: keep reading, or learn them now", waitsRow(wait))
    }

    @Test
    fun `one word over says it in the singular`() = withTools { tools ->
        val allowance = tools.needs.getValue(tools.catalog.series.first { it.id == "white-car" }.chapters.first().story.id).allowance
        val (path, offMain) = path(tools, unknown = allowance + 1)
        val wait = pathWaitsOnWords(path, offMain, reading = null)!!
        assertEquals(1, wait.words)
        // Offered nothing, the line names the story that teaches the most of them (#1428).
        assertEquals("The White Car waits for 1 more word: read The Inn in the Mountains, or learn it now", waitsLine(wait))
    }

    @Test
    fun `nothing is said while the story opens, or while Home offers it`() = withTools { tools ->
        val allowance = tools.needs.getValue(tools.catalog.series.first { it.id == "white-car" }.chapters.first().story.id).allowance
        val (open, offMain) = path(tools, unknown = allowance)
        assertNull(pathWaitsOnWords(open, offMain, reading = null))
        val (locked) = path(tools, unknown = allowance + 1)
        assertNull(pathWaitsOnWords(locked, offMain, reading = null, offered = "white-car"))
    }

    @Test
    fun `a chapter waiting on grammar isn't said to wait on words`() = withTools { tools ->
        val (path, _) = path(tools, unknown = 0)
        val car = path.first { it.series.id == "white-car" }.chapters.first()
        val locked = car.copy(gap = car.gap.copy(grammar = listOf("a", "b"), topics = listOf("a", "b")))
        assertNull(wordsWaitedFor(locked))
    }

    @Test
    fun `the end page before a story's chapter waiting on words says what Home says, with the count`() = withTools { tools ->
        val allowance = tools.needs.getValue(tools.catalog.series.first { it.id == "white-car" }.chapters.first().story.id).allowance
        val (path) = path(tools, unknown = allowance + 2)
        val car = path.first { it.series.id == "white-car" }
        // Next going to a story that teaches some of them, as Home's card does (#1428).
        val held = nextHeld(car, path, offered = "umbrella-thief")!!
        assertEquals(car.chapters.first(), held.chapter)
        assertEquals(2, held.words)
        assertEquals("The White Car waits for 2 more words: keep reading, or learn them now", held.line)
    }

    @Test
    fun `the end page says nothing while the story's next chapter is open`() = withTools { tools ->
        val allowance = tools.needs.getValue(tools.catalog.series.first { it.id == "white-car" }.chapters.first().story.id).allowance
        val (open) = path(tools, unknown = allowance)
        assertNull(nextHeld(open.first { it.series.id == "white-car" }, open, offered = null))
    }

    @Test
    fun `a next chapter waiting on grammar is named with what its row says`() = withTools { tools ->
        val (path) = path(tools, unknown = 0)
        val car = path.first { it.series.id == "white-car" }
        val first = car.chapters.first()
        val locked = car.copy(chapters = listOf(first.copy(gap = first.gap.copy(grammar = listOf("a", "b"), topics = listOf("a", "b")))) + car.chapters.drop(1))
        val held = nextHeld(locked, path, offered = null)!!
        assertNull(held.words)
        // By its title, which an added chapter wouldn't move (#1923).
        assertEquals("The White Car, ${first.tag}: " + lockReason(locked.chapters.first(), locked.chapters).replaceFirstChar { it.lowercase() }, held.line)
    }
}
