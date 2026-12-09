package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** A story that continues another lists the people met there ([markCarriedCast], #1312). */
class CarriedCastTest {
    private fun story(id: String, who: String?, read: Boolean, continues: String? = null): SeriesEntry {
        val meets = listOfNotNull(who?.let { CastMember(it, "") })
        val series = PathSeries(id, id, "", emptyList(), listOf(Chapter(PathStory("$id/1", "$id 1", "", emptyList()), 1, null, meets)), continues = continues)
        return SeriesEntry(series, series.chapters.map { c ->
            ChapterEntry(series, c, StoryRow(0, c.story.id, readAt = if (read) 1L else null), StepGap(emptyList(), emptyList(), 3), null)
        })
    }

    @Test
    fun `a continuing story lists the people met in the story before it, once that's read`() {
        val path = markCarriedCast(listOf(story("house", "ユキ", read = true), story("snow", null, read = false, continues = "house")))
        assertEquals(listOf("ユキ"), path[1].cast.map { it.name })
    }

    @Test
    fun `a reader who skipped the story before it sees nobody they haven't met`() {
        val path = markCarriedCast(listOf(story("house", "ユキ", read = false), story("snow", null, read = false, continues = "house")))
        assertEquals(emptyList(), path[1].cast)
    }

    @Test
    fun `people carry down a chain and are listed once`() {
        val path = markCarriedCast(listOf(
            story("a", "ユキ", read = true), story("b", "ケンタ", read = true, continues = "a"), story("c", "ユキ", read = true, continues = "b"),
        ))
        assertEquals(listOf("ユキ", "ケンタ"), path[2].cast.map { it.name })
    }
}
