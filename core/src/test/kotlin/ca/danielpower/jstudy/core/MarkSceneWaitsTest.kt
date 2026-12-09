package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The path's one mark for a story waiting on its scene ([markSceneWaits]): the chapter it waits on, set once a path. */
class MarkSceneWaitsTest {
    /** A one-chapter story; unread, its chapter has a word to learn unless [easy]. */
    private fun story(id: String, kind: StoryKind, read: Boolean = false, set: Boolean = false, from: String? = null, easy: Boolean = false): SeriesEntry {
        val series = PathSeries(id, id, "", emptyList(), listOf(Chapter(PathStory("$id/1", "$id 1", "", emptyList()), 1, null, emptyList())), kind = kind, from = from, setInFoundation = set)
        return SeriesEntry(series, series.chapters.map { c ->
            ChapterEntry(series, c, StoryRow(0, c.story.id, readAt = if (read) 1L else null), StepGap(if (read || easy) emptyList() else listOf(StepWord(1L, "新")), emptyList(), 3), null)
        })
    }

    @Test
    fun `a story waiting on its scene is marked with the chapter it waits on, and no other is`() {
        val path = markSceneWaits(listOf(
            story("house", StoryKind.FOUNDATION),
            story("sora", StoryKind.LIBRARY, set = true, from = "house/1"),
            story("curry", StoryKind.LIBRARY, from = "house/1"),
        ))
        assertEquals(listOf(null, "house/1", null), path.map { it.sceneWait })
        assertEquals(listOf(false, true, false), path.map { it.waitsOnScene })
    }

    @Test
    fun `marking again clears a mark the scene no longer holds`() {
        val sora = story("sora", StoryKind.LIBRARY, set = true, from = "house/1")
        markSceneWaits(listOf(story("house", StoryKind.FOUNDATION), sora))
        assertEquals("house/1", sora.sceneWait)
        markSceneWaits(listOf(story("house", StoryKind.FOUNDATION, read = true), sora))
        assertNull(sora.sceneWait)
    }

    @Test
    fun `a chapter Home passes over counts as read for the scene that carries on from it`() {
        // Nothing to learn in what's left of house, so Home never offers it (#1264): sora mustn't wait on it for good (#1294).
        val path = markSceneWaits(listOf(story("house", StoryKind.FOUNDATION, easy = true), story("sora", StoryKind.LIBRARY, set = true, from = "house/1")))
        assertNull(path[1].sceneWait)
        assertNull(path[0].chapters[0].story.readAt)
    }

    @Test
    fun `a copy doesn't keep the mark, so a path is marked once it's built`() {
        val sora = markSceneWaits(listOf(story("house", StoryKind.FOUNDATION), story("sora", StoryKind.LIBRARY, set = true, from = "house/1")))[1]
        assertNull(sora.copy().sceneWait)
    }
}
