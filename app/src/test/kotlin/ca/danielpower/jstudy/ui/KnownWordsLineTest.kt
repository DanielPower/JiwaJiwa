package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.StopReason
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
    fun `Home's reviews card says that's today's new words only at the limit`() {
        assertEquals("The next chapter would take you past today's new words", reviewsLine(Pace(17, 20, 5, 20), nextWouldPass = true, StopReason.NEW_WORDS))
        assertEquals("That's today's new words", reviewsLine(Pace(20, 20, 5, 20), nextWouldPass = true, StopReason.NEW_WORDS))
    }

    @Test
    fun `after a day of reviews, Home's lines say so, not new words`() {
        // #1611: 21 minutes of kana, cards and reading, past a 20-minute day, short of the day's new words (#1655).
        val reviewed = Pace(4, 20, 3, 20, minutesToday = 21.0, readToday = true)
        assertEquals("A full day's study", reviewsLine(reviewed, nextWouldPass = false, StopReason.REVIEWS))
        assertEquals("A full day's study, every review done.", doneLine(reviewed.copy(reviewsDue = 0), StopReason.REVIEWS))
        // Its heading is about the reviews too, not the day's new words (#1663), and never "Nearly done": after
        // reading, the sitting is mostly the words just met, 21 answers on day 11 (#1681).
        assertEquals("To end the day", reviewsTag(reviewed, nextWouldPass = false, StopReason.REVIEWS))
        assertEquals("To end the day", reviewsTag(reviewed, nextWouldPass = false, null))
        assertEquals("4 new words today", reviewsTag(reviewed, nextWouldPass = true, StopReason.NEW_WORDS))
        assertEquals("4 new words today", reviewsTag(reviewed.copy(readToday = false), nextWouldPass = false, null))
        // With no chapter to stop before, the reason is the day's own (Pace.today), at the day's new words too (#1927):
        // Home had said "That's today's new words" where every other screen said a full day's study.
        val atLimit = reviewed.copy(newToday = 20)
        assertEquals(StopReason.REVIEWS, atLimit.today(0).reason)
        assertEquals("A full day's study", reviewsLine(atLimit, nextWouldPass = false, null))
        assertEquals("To end the day", reviewsTag(atLimit, nextWouldPass = false, null))
        // The new-word stop keeps its own lines.
        assertEquals("The next chapter would take you past today's new words", reviewsLine(reviewed.copy(newToday = 18), nextWouldPass = true, StopReason.NEW_WORDS))
        assertEquals("20 new words, every review done.", doneLine(Pace(20, 20, 0, 20, minutesToday = 21.0, readToday = true), StopReason.NEW_WORDS))
        assertEquals("4 new words, every review done.", doneLine(Pace(4, 20, 0, 20), StopReason.NEW_WORDS))
    }

    @Test
    fun `with no chapter to stop before, Home's reviews line names the reviews that took the day, else the new words`() {
        // #1666: reviews leading with no chapter left to offer carry no stop reason; the line still names what filled the day.
        assertEquals("A full day's study", reviewsLine(Pace(4, 20, 3, 20, minutesToday = 21.0, readToday = true), nextWouldPass = false, null))
        // At the limit too, as the day's own reason (Pace.today) is the day's time, which every other screen gives (#1927).
        assertEquals("A full day's study", reviewsLine(Pace(20, 20, 3, 20, minutesToday = 21.0, readToday = true), nextWouldPass = false, null))
        assertEquals("A full day's study", reviewsLine(Pace(20, 20, 3, 20, minutesToday = 21.0, readToday = true), nextWouldPass = false, StopReason.REVIEWS))
        // The new words, when they're what stopped the day.
        assertEquals("That's today's new words", reviewsLine(Pace(20, 20, 3, 20, readToday = true), nextWouldPass = false, StopReason.NEW_WORDS))
    }
}

class CardsLineTest {
    @Test
    fun `the first chapter says its words come back as cards`() {
        assertEquals("These 3 words come back as cards in Review.", cardsLine(3))
        assertEquals("This word comes back as a card in Review.", cardsLine(1))
    }
}
