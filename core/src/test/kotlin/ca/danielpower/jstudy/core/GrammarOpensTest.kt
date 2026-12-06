package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class GrammarOpensTest {
    @Test
    fun `an unmet topic says the series and chapter that bring its lesson in`() {
        assertEquals("Opens before The White Car, ch. 2", GrammarOpens.line(GrammarOpens.Where("The White Car", 2, single = false)))
    }

    @Test
    fun `a one-chapter story is named without a chapter number`() {
        assertEquals("Opens before Grandma's Eightieth", GrammarOpens.line(GrammarOpens.Where("Grandma's Eightieth", 1, single = true)))
    }

    @Test
    fun `a topic no open chapter brings in says a story will`() {
        assertEquals("Opens when a story needs it", GrammarOpens.line(null))
    }

    @Test
    fun `the spoken row says it is not open yet`() {
        assertEquals(
            "～たら, If, when. Not open yet, opens before The White Car, ch. 2",
            GrammarOpens.spoken("～たら", "If, when", "Opens before The White Car, ch. 2"),
        )
    }

    @Test
    fun `the first open unread chapter that brings a topic in is where it opens`() {
        val gaps = listOf(
            "a" to StepGap(List(5) { StepWord(it.toLong(), "w") }, listOf("te"), 3),
            "b" to StepGap(emptyList(), listOf("te"), 3),
            "c" to StepGap(emptyList(), listOf("te"), 3),
        )
        assertEquals("b", StoryPath.lessonChapters(gaps) { it.second }["te"]?.first()?.first)
    }
}
