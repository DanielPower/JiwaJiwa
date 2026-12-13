package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ChapterNameTest {
    /** A story titled [title] with chapters titled [chapters], or a kana prologue's warm-ups. */
    private fun story(title: String, vararg chapters: String, prologue: Boolean = false): List<ChapterEntry> {
        val list = chapters.mapIndexed { i, t -> Chapter(PathStory("s/$i", t, "", emptyList()), i + 1, null, emptyList()) }
        val series = PathSeries("s", title, "", emptyList(), list, prologue = prologue)
        return list.mapIndexed { i, c -> ChapterEntry(series, c, StoryRow(i.toLong(), c.story.id), StepGap(emptyList(), emptyList(), 3), null) }
    }

    @Test
    fun `an announced chapter keeps its name when easy reads are added before it`() {
        // Day 121 said "Yuki's Song 11 tomorrow"; four easy reads went in ahead of it and it opened as Ch. 15 (#1923).
        val before = story("Yuki's Song", *Array(10) { "Chapter $it" }, "Front row").last()
        val after = story("Yuki's Song", *Array(14) { "Chapter $it" }, "Front row").last()
        assertEquals("Yuki's Song: Front row", chapterName(before))
        assertEquals(chapterName(before), chapterName(after))
        assertEquals("Front row", before.tag)
        assertEquals(before.tag, after.tag)
        assertEquals(chapterHeading(before), chapterHeading(after))
    }

    @Test
    fun `a chapter is named by its story and title, and headed by its title alone`() {
        val narita = story("Arrival", "Narita", "The house")[0]
        assertEquals("Arrival: Narita", chapterName(narita))
        assertEquals("Narita", narita.tag)
        assertEquals("Narita", chapterHeading(narita))
    }

    @Test
    fun `a title naming its narrator reads after its story with the same colon as any other`() {
        val flyer = story("Yuki's Song", "The live house", "Kenta: Every last flyer")[1]
        assertEquals("Yuki's Song: Kenta: Every last flyer", chapterName(flyer))
        assertEquals("Kenta: Every last flyer", flyer.tag)
    }

    @Test
    fun `a chapter titled as its story keeps its number, as its title alone would read as a typo`() {
        val letter = story("The Letter", "The letter", "The reply")[0]
        assertEquals("The Letter 1", chapterName(letter))
        assertEquals("Ch. 1", letter.tag)
        assertEquals("Ch. 1 · The letter", chapterHeading(letter))
    }

    @Test
    fun `a one-chapter story is its title, and a warm-up is numbered`() {
        assertEquals("Rush Hour", chapterName(story("Rush Hour", "Rush hour")[0]))
        val warmUp = story("Kana", "Aiueo", "Kakikukeko", prologue = true)[1]
        assertEquals("Warm-up 2", chapterName(warmUp))
        assertEquals("Warm-up 2", warmUp.tag)
        assertEquals("Warm-up 2 · Kakikukeko", chapterHeading(warmUp))
    }
}
