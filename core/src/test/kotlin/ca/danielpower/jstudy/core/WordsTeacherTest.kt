package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * While the story on your path waits on new words alone, Home goes to the open story that teaches the most of them,
 * the one its lock sheet lists first, not one that teaches none (#1428).
 */
class WordsTeacherTest {
    private var row = 0L

    private fun story(id: String, title: String, kind: StoryKind, vararg chapters: Pair<List<Long>, Boolean>): SeriesEntry {
        val pages = chapters.indices.map { i -> Chapter(PathStory("$id/${i + 1}", "$title ${i + 1}", "", emptyList()), i + 1, null, emptyList()) }
        val series = PathSeries(id, title, "", emptyList(), pages, kind = kind)
        return SeriesEntry(series, chapters.mapIndexed { i, (words, read) ->
            // Three new words at most, as a chapter of 20 running words opens at.
            val gap = StepGap(if (read) emptyList() else words.map { StepWord(it, "w$it") }, emptyList(), 3)
            ChapterEntry(series, pages[i], StoryRow(row++, pages[i].story.id, readAt = if (read) 1L else null), gap, null, waitsFor = if (i > 0 && !chapters[i - 1].second) i else 0)
        })
    }

    /** Miho's Manga: chapter 1 read, chapter 2 waiting on one more of its four new words. */
    private fun miho() = story("miho", "Miho's Manga", StoryKind.CORE, listOf(1L) to true, listOf(11L, 12L, 13L, 14L) to false)

    /** The Bakery on the Hill: open, with new words, none of them Miho's. */
    private fun bakery() = story("bakery", "The Bakery on the Hill", StoryKind.LIBRARY, listOf(21L, 22L) to false)

    /** The Other Entry: open, with three of Miho 2's words. */
    private fun otherEntry() = story("other-entry", "The Other Entry", StoryKind.LIBRARY, listOf(11L, 12L, 13L) to false)

    /** One of Miho 2's words. */
    private fun oneOf() = story("one-of", "One Of Them", StoryKind.LIBRARY, listOf(14L, 23L) to false)

    /** Home's pick as Repository makes it: the story read last, then the path's order, a lock on words going to its teacher. */
    private fun homePick(path: List<SeriesEntry>, last: String? = "miho"): ChapterEntry? {
        val onPath = pathWaitsOnWords(path, path.filter { it.series.kind == StoryKind.LIBRARY }.mapTo(HashSet()) { it.series.id }, reading = last)?.chapter
        return Suggest.current(
            path.map { it.chapters },
            start = PathStart(0, 0),
            open = { it.ready },
            read = { it.read },
            last = path.indexOfFirst { it.series.id == last }.takeIf { it >= 0 },
            resumed = null,
            waits = { it === onPath },
            via = { wordsTeacher(it, path) },
            branch = { path[it].series.kind == StoryKind.LIBRARY },
        )
    }

    @Test
    fun `Home offers the open story that teaches the most of the words the path waits on, as the lock sheet lists first`() {
        // The Bakery comes first in the library, as it did for JWJ Student (#1421), and teaches none of them.
        val path = listOf(miho(), bakery(), oneOf(), otherEntry())
        val waiting = path[0].chapters[1]
        assertEquals(1, wordsWaitedFor(waiting, path[0].chapters))
        assertEquals(listOf("other-entry/1" to 3, "one-of/1" to 1), wordSources(waiting, path).map { it.first.chapter.story.id to it.second })
        assertEquals("other-entry/1", homePick(path)?.chapter?.story?.id)
        // The story read last still leads while it has a chapter open: this only takes Miho's turn.
        assertEquals("bakery/1", homePick(path, last = "bakery")?.chapter?.story?.id)
        // Home's line then says reading on helps, as it does.
        val wait = pathWaitsOnWords(path, emptySet(), reading = "miho", offered = "other-entry")!!
        assertEquals("Miho's Manga waits for 1 more word: keep reading, or learn it now", waitsLine(wait))
    }

    @Test
    fun `with no open story teaching any of them, Home offers what it did and says no story teaches them`() {
        val path = listOf(miho(), bakery())
        val waiting = path[0].chapters[1]
        assertTrue(wordSources(waiting, path).isEmpty())
        assertNull(wordsTeacher(waiting, path))
        assertEquals("bakery/1", homePick(path)?.chapter?.story?.id)
        val wait = pathWaitsOnWords(path, emptySet(), reading = "miho", offered = "bakery")!!
        assertTrue(wait.untaught)
        assertEquals("Miho's Manga waits for 1 more word that no story you can read now teaches: learn it now", waitsLine(wait))
        assertEquals("Waits for 1 more word that no story you can read now teaches: learn it now", waitsRow(wait))
        // The end page before it says the same.
        assertEquals(waitsLine(wait), nextHeld(path[0], path, offered = "bakery")?.line)
    }

    @Test
    fun `offered something else, the line names the story that teaches them`() {
        // As when you left a chapter of The Bakery part way: carrying on with it still leads.
        val path = listOf(miho(), bakery(), otherEntry())
        val wait = pathWaitsOnWords(path, emptySet(), reading = "miho", offered = "bakery")!!
        assertEquals("Miho's Manga waits for 1 more word: read The Other Entry, or learn it now", waitsLine(wait))
        assertEquals("Miho's Manga waits for 1 more word: read The Other Entry, or learn it now", nextHeld(path[0], path, offered = "bakery")?.line)
        assertEquals("Miho's Manga waits for 1 more word: keep reading, or learn it now", nextHeld(path[0], path, offered = "other-entry")?.line)
    }

    @Test
    fun `only the story on your path takes its turn this way, not a later one waiting on words`() {
        // Messages from Canada also waits on words, and One Of Them teaches one; Miho's Manga is the story on your path.
        val miho = story("miho", "Miho's Manga", StoryKind.CORE, listOf(1L) to true, listOf(31L, 32L, 33L, 34L) to false)
        val canada = story("canada", "Messages from Canada", StoryKind.FOUNDATION, listOf(11L, 12L, 13L, 14L) to false)
        val path = listOf(miho, canada, bakery(), oneOf())
        assertEquals("one-of/1", wordsTeacher(canada.chapters[0], path)?.chapter?.story?.id)
        assertEquals("bakery/1", homePick(path)?.chapter?.story?.id)
    }

    @Test
    fun `a story waiting on its scene isn't where Home goes`() {
        val other = otherEntry().also { it.sceneWait = "miho/1" }
        val path = listOf(miho(), bakery(), other)
        assertNull(wordsTeacher(path[0].chapters[1], path))
        assertEquals("bakery/1", homePick(path)?.chapter?.story?.id)
    }
}
