package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a chapter's end page says it finished (#951): its story, or every story on the path. */
class FinishedTest {
    /** A story [id] of [kind] whose chapters are each read ("r"), unread ("u", each with a word to learn) or already at your level ("f"). */
    private fun story(id: String, chapters: String, kind: StoryKind = StoryKind.CORE): SeriesEntry {
        val series = PathSeries(id, id, "", emptyList(), chapters.indices.map { Chapter(PathStory("$id/${it + 1}", "C ${it + 1}", "", emptyList()), it + 1, null, emptyList()) }, kind = kind)
        return SeriesEntry(series, series.chapters.mapIndexed { i, c ->
            ChapterEntry(series, c, StoryRow(i.toLong(), c.story.id, readAt = if (chapters[i] == 'r') 1L else null), if (chapters[i] == 'u') newWord else StepGap(emptyList(), emptyList(), 3), null, atLevel = chapters[i] == 'f')
        })
    }

    private val newWord = StepGap(listOf(StepWord(1L, "新")), emptyList(), 3)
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
    fun `chapters Home passes over don't hold the path open for a level entrant`() {
        // An N4 entrant: Arrival at their level, and House 3 and 4 have nothing to learn, so Home passes them over (#1294).
        val easy = StepGap(emptyList(), emptyList(), 3)
        val house = story("house", "rruu").let { e -> e.copy(chapters = e.chapters.map { if (it.read) it else it.copy(gap = easy) }) }
        val path = listOf(foundation, house, story("spring", "rr"), library)
        assertEquals(Finished.PATH, Finished.of(path, "spring/2", firstRead = true))
        assertEquals(Finished.PATH, Finished.of(path, "house/2", firstRead = true))
        // They stay unread: still the story's own chapters to read when you like.
        assertEquals(2, house.readCount)
        // One with something to learn still holds the path open, and its story isn't finished.
        val left = house.copy(chapters = house.chapters.mapIndexed { i, c -> if (i == 3) c.copy(gap = newWord) else c })
        assertEquals(Finished.STORY, Finished.of(listOf(foundation, left, story("spring", "rr"), library), "spring/2", firstRead = true))
        assertNull(Finished.of(listOf(foundation, left, story("spring", "rr"), library), "house/2", firstRead = true))
    }

    @Test
    fun `the chapter that finishes the foundation says so, once`() {
        val village = story("village", "rr", StoryKind.FOUNDATION)
        val path = listOf(story("arrival", "rr", StoryKind.FOUNDATION), village, story("letter", "uu"), library)
        assertEquals(Finished.FOUNDATION, Finished.of(path, "village/2", firstRead = true))
        // Read again, it's the story's end as any other.
        assertNull(Finished.of(path, "village/2", firstRead = false))
        // A foundation story finished while another is left is only that story.
        val left = listOf(story("arrival", "ru", StoryKind.FOUNDATION), village, story("letter", "uu"), library)
        assertEquals(Finished.STORY, Finished.of(left, "village/2", firstRead = true))
    }

    @Test
    fun `a foundation already behind you isn't finished again`() {
        // At your level (an N5 entrant reading its last chapter anyway), the chapter finishes only its story.
        val atLevel = story("village", "ff", StoryKind.FOUNDATION).let { e -> e.copy(chapters = e.chapters.map { it.copy(story = it.story.copy(readAt = 1L)) }) }
        assertEquals(Finished.STORY, Finished.of(listOf(foundation, atLevel, story("letter", "uu")), "village/2", firstRead = true))
        // A core story never finishes the foundation, and the whole path's end says that instead.
        assertEquals(Finished.STORY, Finished.of(listOf(story("arrival", "rr", StoryKind.FOUNDATION), story("letter", "rr"), story("spring", "uu")), "letter/2", firstRead = true))
        assertEquals(Finished.PATH, Finished.of(listOf(story("arrival", "rr", StoryKind.FOUNDATION), story("letter", "rr"), library), "arrival/2", firstRead = true))
    }

    @Test
    fun `what comes after the foundation is the first core story left to read`() {
        val path = listOf(story("arrival", "rr", StoryKind.FOUNDATION), story("letter", "rr"), story("saturdays", "ru"), library)
        assertEquals("saturdays", FoundationDone.nextStory(path))
        assertNull(FoundationDone.nextStory(listOf(story("arrival", "rr", StoryKind.FOUNDATION), story("letter", "rr"), library)))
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
    fun `a story's totals read as one quiet line, leaving out a zero part`() {
        assertEquals("15 chapters · 8 lessons", StoryTotals(15, 8).line())
        assertEquals("1 chapter · 1 lesson", StoryTotals(1, 1).line())
        assertEquals("3 chapters", StoryTotals(3, 0).line())
        assertEquals("15 chapters · 38 words · 8 lessons", StoryTotals(15, 8, words = 38).line())
        assertEquals("2 chapters · 1 word", StoryTotals(2, words = 1).line())
    }

    @Test
    fun `a story counts the words it started, not ones an earlier story used first or reading never started`() {
        assertEquals(2, StoryTotals.wordsStarted(listOf(1L, 2L, 2L, 3L, 4L), earlier = setOf(3L), startedByStory = setOf(1L, 2L, 3L)))
    }

    @Test
    fun `words read in an earlier chapter by read time aren't the story's, whatever the catalog order`() {
        // "late" comes first in the catalog but was read after "band"; "mine" is the story's own.
        val words = mapOf("late/1" to listOf(1L, 2L), "band/1" to listOf(2L, 3L), "mine/1" to listOf(3L, 4L, 5L))
        val readAt = mapOf("band/1" to 100L, "mine/1" to 200L, "late/1" to 300L)
        val earlier = StoryTotals.readBefore(readAt, setOf("mine/1")) { words.getValue(it) }
        assertEquals(setOf(2L, 3L), earlier)
        assertEquals(2, StoryTotals.wordsStarted(words.getValue("mine/1"), earlier, setOf(3L, 4L, 5L)))
    }

    @Test
    fun `the warm-ups say how many kana they taught`() {
        assertEquals("Your first 25 kana", StoryTotals(5, 0, 25).line())
    }
}

class FoundationDoneTest {
    private val totals = StoryTotals(190, 40, words = 1050)

    @Test
    fun `finishing the foundation counts what you did and names what comes next`() {
        val done = FoundationDone(totals, "The Letter", levels = true)
        assertEquals("N5 stories done", done.title)
        assertEquals("You've read the whole N5 path: 190 chapters, 40 lessons and 1,050 words from the N5 stories.", done.line)
        assertEquals("Next, The Letter starts the N4 stories, and the Library has more to read whenever you like.", done.nextLine)
    }

    @Test
    fun `without JLPT levels shown they're the beginner stories, with no N4`() {
        val done = FoundationDone(totals, "The Letter", levels = false)
        assertEquals("Beginner stories done", done.title)
        assertEquals("You've read the whole beginner path: 190 chapters, 40 lessons and 1,050 words from the beginner stories.", done.line)
        assertEquals("Next, the path goes on with The Letter, and the Library has more to read whenever you like.", done.nextLine)
    }

    @Test
    fun `a zero part is left out, and with the core read only the Library is next`() {
        val done = FoundationDone(StoryTotals(12, 0, words = 1), null, levels = true)
        assertEquals("You've read the whole N5 path: 12 chapters and 1 word from the N5 stories.", done.line)
        assertEquals("From here, read what you like from the Library.", done.nextLine)
    }
}
