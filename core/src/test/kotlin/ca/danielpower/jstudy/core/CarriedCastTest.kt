package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** A story that continues another lists the people met there ([markCarriedCast], #1312). */
class CarriedCastTest {
    private fun story(id: String, who: String?, read: Boolean, continues: String? = null, after: String? = continues): SeriesEntry {
        val meets = listOfNotNull(who?.let { CastMember(it, "") })
        val series = PathSeries(id, id, "", listOfNotNull(after), listOf(Chapter(PathStory("$id/1", "$id 1", "", emptyList()), 1, null, meets)), continues = continues)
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
    fun `someone met further back than the story it continues is listed too`() {
        // Summer to Snow continues The Share House, which only follows Ramen Night, which follows Arrival, where ユキ is met.
        val path = markCarriedCast(listOf(
            story("arrival", "ユキ", read = true), story("ramen", "店長", read = true, after = "arrival"),
            story("house", "ケンタ", read = true, after = "ramen"), story("snow", null, read = false, continues = "house"),
        ))
        assertEquals(listOf("ユキ", "店長", "ケンタ"), path[3].cast.map { it.name })
        // A story that only follows another is a new one, and lists its own people.
        assertEquals(listOf("ケンタ"), path[2].cast.map { it.name })
    }

    @Test
    fun `a story in between that wasn't read brings nobody, and the ones further back still do`() {
        val path = markCarriedCast(listOf(
            story("arrival", "ユキ", read = true), story("ramen", "店長", read = false, after = "arrival"),
            story("house", "ケンタ", read = true, after = "ramen"), story("snow", null, read = false, continues = "house"),
        ))
        assertEquals(listOf("ユキ", "ケンタ"), path[3].cast.map { it.name })
    }

    @Test
    fun `people carry down a chain and are listed once`() {
        val path = markCarriedCast(listOf(
            story("a", "ユキ", read = true), story("b", "ケンタ", read = true, continues = "a"), story("c", "ユキ", read = true, continues = "b"),
        ))
        assertEquals(listOf("ユキ", "ケンタ"), path[2].cast.map { it.name })
    }
}

/** The end page's "New face" leaves out anyone met in a chapter already read, in any story ([metBefore], #1265). */
class MetBeforeTest {
    private fun story(id: String, vararg chapters: Pair<String, Boolean>, who: String): SeriesEntry {
        val series = PathSeries(id, id, "", emptyList(), chapters.mapIndexed { i, (cid, _) ->
            Chapter(PathStory(cid, cid, "", emptyList()), i + 1, null, listOf(CastMember(who, "")))
        })
        return SeriesEntry(series, series.chapters.mapIndexed { i, c ->
            ChapterEntry(series, c, StoryRow(0, c.story.id, readAt = if (chapters[i].second) 1L else null), StepGap(emptyList(), emptyList(), 3), null)
        })
    }

    @Test
    fun `someone met in a chapter of another story already read isn't new`() {
        val path = listOf(story("housemate", "h/1" to true, who = "アレックス"), story("arrival", "a/9" to false, who = "アレックス"))
        assertEquals(setOf("アレックス"), metBefore(path, "a/9"))
    }

    @Test
    fun `someone met in an earlier chapter of the same story isn't new`() {
        val path = listOf(story("arrival", "a/3" to true, "a/9" to false, who = "ユキ"))
        assertEquals(setOf("ユキ"), metBefore(path, "a/9"))
    }

    @Test
    fun `the chapter itself and chapters not read bring nobody in`() {
        val path = listOf(story("arrival", "a/3" to false, "a/9" to true, who = "ユキ"))
        assertEquals(emptySet(), metBefore(path, "a/9"))
    }
}
