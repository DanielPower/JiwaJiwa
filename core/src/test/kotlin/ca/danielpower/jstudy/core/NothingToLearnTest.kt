package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Home passes over a story with nothing new in any chapter it has left, for the first with something (#293), though
 * a story's chapters wait their turn (#800): only its next is open, and the rest still count as nothing new (#1264).
 */
class NothingToLearnTest {
    private val word = StepWord(1, "猫")

    /** A story [id] whose chapters are each read ("r"), unread with nothing new ("e"), with a new word ("n") or locked by its words ("l"). */
    private fun story(id: String, chapters: String, kind: StoryKind = StoryKind.CORE): SeriesEntry {
        val series = PathSeries(id, id, "", emptyList(), chapters.indices.map { Chapter(PathStory("$id/${it + 1}", "C ${it + 1}", "", emptyList()), it + 1, null, emptyList()) }, kind = kind)
        return SeriesEntry(series, inOrder(series.chapters.mapIndexed { i, c ->
            val words = when (chapters[i]) { 'n' -> listOf(word); 'l' -> List(5) { word }; else -> emptyList() }
            ChapterEntry(series, c, StoryRow(i.toLong(), c.story.id, readAt = if (chapters[i] == 'r') 1L else null), StepGap(words, emptyList(), 3), null)
        }))
    }

    /** The chapter Home's card leads with, as the app's Repository asks it, after a chapter of [path]'s story [last]. */
    private fun home(path: List<SeriesEntry>, last: Int?): String? = Suggest.current(
        path.map { it.chapters }, PathStart(0, 0), open = { it.ready }, read = { it.read }, last = last, resumed = null,
        new = { !it.nothingToLearn },
    )?.chapter?.story?.id

    @Test
    fun `a chapter waiting its turn in a story with nothing new has nothing to learn, though it isn't open yet`() {
        val house = story("house", "reee")
        val third = house.chapters[2]
        assertFalse(third.ready)
        assertFalse(third.nothingNew)
        assertTrue(third.nothingToLearn)
        // Locked by its own words, it's locked for what it brings.
        assertFalse(story("house", "rel").chapters[2].nothingToLearn)
    }

    @Test
    fun `a story with nothing new in any chapter it has left is passed over for the next with something`() {
        // An N5 reader in The Share House, every chapter of it at their level, with Kenta's First Job still to teach.
        val path = listOf(story("house", "reee"), story("kenta", "nn"))
        assertEquals("kenta/1", home(path, last = 0))
        // Passed over, not closed: it stays readable, and comes back with two chapters left (#344).
        assertEquals("house/3", home(listOf(story("house", "rree"), story("kenta", "nn")), last = 0))
    }

    @Test
    fun `a story with something new further on keeps its next chapter, in order`() {
        val path = listOf(story("house", "reen"), story("kenta", "nn"))
        assertEquals("house/2", home(path, last = 0))
    }

    @Test
    fun `a newcomer is never sent past the story they're in`() {
        val path = listOf(story("arrival", "rnnnn", StoryKind.FOUNDATION), story("ramen", "nn"))
        assertEquals("arrival/2", home(path, last = 0))
        assertEquals("arrival/1", home(listOf(story("arrival", "nnnnn", StoryKind.FOUNDATION), story("ramen", "nn")), last = null))
    }

    @Test
    fun `with nothing new anywhere, the story you read last carries on`() {
        val path = listOf(story("house", "reee"), story("kenta", "ee"))
        assertEquals("house/2", home(path, last = 0))
    }
}
