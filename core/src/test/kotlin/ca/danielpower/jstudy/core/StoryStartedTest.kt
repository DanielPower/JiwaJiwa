package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** One meaning of a story you've started ([SeriesEntry.started]): opening whole by its words isn't it (#1183). */
class StoryStartedTest {
    private val series = PathSeries(
        "umbrella", "Umbrella", "", emptyList(),
        (1..2).map { Chapter(PathStory("umbrella/$it", "C $it", "", emptyList()), it, null, emptyList()) },
        kind = StoryKind.LIBRARY,
    )

    /** The story with its first chapter as [first] makes it, the second unread and untouched. */
    private fun story(first: (ChapterEntry) -> ChapterEntry) = SeriesEntry(series, series.chapters.mapIndexed { i, c ->
        val entry = ChapterEntry(series, c, StoryRow(i.toLong(), c.story.id), StepGap(emptyList(), emptyList(), 3), null)
        if (i == 0) first(entry) else entry
    })

    @Test
    fun `a chapter read starts it`() {
        assertTrue(story { it.copy(story = it.story.copy(readAt = 1L), opened = true) }.started)
        // Read counts even where opened wasn't set, as tests that build entries by hand leave it.
        assertTrue(story { it.copy(story = it.story.copy(readAt = 1L)) }.started)
    }

    @Test
    fun `a chapter left part way starts it`() {
        // The reader's place in it: opened, and kept open whatever its gap says.
        assertTrue(story { it.copy(opened = true, keptOpen = true) }.started)
    }

    @Test
    fun `a lesson read before a chapter starts it`() {
        assertTrue(story { it.copy(opened = true, keptOpen = true, newTopic = null) }.started)
    }

    @Test
    fun `opening whole by its words doesn't start it`() {
        assertFalse(story { it.copy(keptOpen = true) }.started)
    }

    @Test
    fun `a chapter at your level doesn't start it`() {
        assertFalse(story { it.copy(atLevel = true) }.started)
    }

    @Test
    fun `an untouched story isn't started`() {
        assertFalse(story { it }.started)
    }
}
