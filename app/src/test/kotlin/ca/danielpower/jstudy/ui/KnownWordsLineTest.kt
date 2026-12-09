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

    @Test
    fun `the limit line doesn't call a chapter that taught nothing today's new words`() {
        assertEquals("That's today's new words. Reading on adds more.", limitLine(taughtNew = true))
        assertEquals("You've already met today's new words. The next chapter adds more.", limitLine(taughtNew = false))
    }
}

class CardsLineTest {
    @Test
    fun `the first chapter says its words come back as cards`() {
        assertEquals("These 3 words come back as cards in Review, the first ones today.", cardsLine(3))
        assertEquals("This word comes back as a card in Review, the first one today.", cardsLine(1))
    }
}
