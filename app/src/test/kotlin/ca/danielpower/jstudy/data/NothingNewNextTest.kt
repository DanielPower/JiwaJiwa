package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NothingNewNextTest {
    /**
     * A story whose chapters are each read ("r"), open with nothing new ("o"), open with a new word ("n"), locked ("l"),
     * already at your level ("f"), or that and just added to it ("a").
     */
    private fun story(chapters: String): SeriesEntry {
        val path = PathSeries("s", "S", "", emptyList(), chapters.indices.map { Chapter(PathStory("s/${it + 1}", "S ${it + 1}", "", emptyList()), it + 1, null, emptyList()) })
        return SeriesEntry(path, path.chapters.mapIndexed { i, c ->
            val gap = when (chapters[i]) {
                'n' -> StepGap(listOf(StepWord(1, "語")), emptyList(), 3)
                'l' -> StepGap(listOf(StepWord(1, "語")), emptyList(), 0)
                else -> StepGap(emptyList(), emptyList(), 3)
            }
            ChapterEntry(path, c, SavedStory(i.toLong(), c.story.id, c.story.title, "", readAt = if (chapters[i] == 'r') 1L else null), gap, null, atLevel = chapters[i] in "fa", added = chapters[i] == 'a')
        })
    }

    @Test
    fun `a story with nothing new offers its next chapter`() {
        assertEquals(1, story("oo").nothingNewNext?.chapter?.number)
        assertEquals(3, story("rro").nothingNewNext?.chapter?.number)
    }

    @Test
    fun `nothing new never skips ahead in a story`() {
        // Chapter 2 has nothing new, but chapter 1 comes first: unstarted, locked, or with a new word.
        assertNull(story("lo").nothingNewNext)
        assertNull(story("no").nothingNewNext)
        assertNull(story("rlo").nothingNewNext)
        assertNull(story("rr").nothingNewNext)
    }

    @Test
    fun `a chapter added to a story you'd finished is its next, even at your level`() {
        // Sora's First Term carries on, and you know every word of it: pointed out once, "Sora's First Term continues · easy read" (#430).
        val sora = story("raff")
        assertEquals(2, sora.next?.chapter?.number)
        assertEquals(true, sora.next?.nothingNew)
        // Once pointed out, it folds back with the rest.
        assertNull(story("rfff").next)
    }
}
