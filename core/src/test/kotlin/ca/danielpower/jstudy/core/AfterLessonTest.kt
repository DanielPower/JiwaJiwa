package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class AfterLessonTest {
    private fun chapter(series: String, title: String, number: Int, of: Int): ChapterEntry {
        val chapters = (1..of).map { Chapter(PathStory("s/$it", if (it == number) title else "Chapter $it", "", emptyList()), it, null, emptyList()) }
        val path = PathSeries("s", series, "", emptyList(), chapters)
        return ChapterEntry(path, chapters[number - 1], StoryRow(1, "s/$number", readAt = null), StepGap(emptyList(), emptyList(), 0), null)
    }

    @Test
    fun `a lesson card goes on to the chapter by its title`() {
        assertEquals("The stalls", afterLesson(chapter("Arrival", "The stalls", 2, of = 3)))
    }

    @Test
    fun `a chapter titled as its story is goes by its number, whatever its capitals`() {
        assertEquals("The Letter 1", afterLesson(chapter("The Letter", "The letter", 1, of = 13)))
        assertEquals("One Run 4", afterLesson(chapter("One Run", "One Run", 4, of = 10)))
    }

    @Test
    fun `a one-chapter story goes by its title`() {
        assertEquals("Rush Hour", afterLesson(chapter("Rush Hour", "Rush hour", 1, of = 1)))
    }
}
