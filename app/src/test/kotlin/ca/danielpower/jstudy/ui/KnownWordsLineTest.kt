package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Pace
import org.junit.Assert.assertEquals
import org.junit.Test

class KnownWordsLineTest {
    @Test
    fun `the end page counts every word you already know`() {
        assertEquals("You read this one with words you already know, all 11 of them.", knownWordsLine(11))
    }

    @Test
    fun `words only met are met, not known`() {
        assertEquals("Every word in this one is one you've met, all 11 of them.", knownWordsLine(11, allKnown = false))
        assertEquals("Every word in this one is one you've met.", knownWordsLine(1, allKnown = false))
    }

    @Test
    fun `one word or none has no count`() {
        assertEquals("You read this one with words you already know.", knownWordsLine(1))
        assertEquals("You read this one with words you already know.", knownWordsLine(0))
    }

    @Test
    fun `Home's reviews card says today's new words are in only at the limit`() {
        assertEquals("The next chapter would take you past today's new words", reviewsLine(Pace(17, 20, 5, 50), nextWouldPass = true))
        assertEquals("Today's new words are in", reviewsLine(Pace(20, 20, 5, 50), nextWouldPass = true))
    }
}

class CardsLineTest {
    @Test
    fun `the first chapter says its words come back as cards`() {
        assertEquals("These 3 words come back as cards in Review.", cardsLine(3))
        assertEquals("This word comes back as a card in Review.", cardsLine(1))
    }
}
