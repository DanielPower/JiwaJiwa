package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class NewWordsLineTest {
    @Test
    fun `a chapter with no new words is an easy read`() {
        assertEquals("Arrival · Easy read", newWordsLine("Arrival", 0, lesson = false))
    }

    @Test
    fun `under a grammar lesson it says no new words, not easy read`() {
        assertEquals("Arrival · no new words", newWordsLine("Arrival", 0, lesson = true))
        assertEquals("no new words", newWordsLine(null, 0, lesson = true))
    }

    @Test
    fun `new words are counted either way`() {
        assertEquals("Arrival · 1 new word", newWordsLine("Arrival", 1, lesson = true))
        assertEquals("4 new words", newWordsLine(null, 4, lesson = false))
    }
}
