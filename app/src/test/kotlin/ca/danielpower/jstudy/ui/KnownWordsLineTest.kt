package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class KnownWordsLineTest {
    @Test
    fun `the end page counts every word you already know`() {
        assertEquals("You read this one with words you already know, all 11 of them.", knownWordsLine(11))
    }

    @Test
    fun `one word or none has no count`() {
        assertEquals("You read this one with words you already know.", knownWordsLine(1))
        assertEquals("You read this one with words you already know.", knownWordsLine(0))
    }
}
