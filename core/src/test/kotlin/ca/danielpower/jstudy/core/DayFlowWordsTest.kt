package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** The counts and phrases every day-flow screen shares, each built in one place. */
class DayFlowWordsTest {
    @Test
    fun `a count of cards says card for one and cards for more`() {
        assertEquals("1 card", cardCount(1))
        assertEquals("0 cards", cardCount(0))
        assertEquals("34 cards", cardCount(34))
    }

    @Test
    fun `a count of new words says word for one and words for more`() {
        assertEquals("1 new word", newWordCount(1))
        assertEquals("0 new words", newWordCount(0))
        assertEquals("17 new words", newWordCount(17))
    }

    @Test
    fun `a sitting's time says minute for one and minutes for more`() {
        assertEquals("About 1 minute", aboutMinutes(1))
        assertEquals("About 12 minutes", aboutMinutes(12))
    }

    @Test
    fun `what keeps for tomorrow agrees with its count`() {
        assertEquals("1 card keeps for tomorrow", keepsForTomorrow(cardCount(1), 1))
        assertEquals("34 cards keep for tomorrow", keepsForTomorrow(cardCount(34), 34))
    }

    @Test
    fun `the sitting's end, Good for today and the done screen say what keeps as before`() {
        val pace = Pace(newToday = 5, limit = 20, reviewsDue = 34, dayMinutes = 20, minutesToday = 25.0, readToday = true)
        assertEquals("You've done a full day's study. The other 34 cards keep for tomorrow.", pace.sittingEndLine())
        assertEquals("You've done a full day's study. 34 cards keep for tomorrow.", pace.sittingEndLine(answered = false))
        assertEquals("You've done a full day's study. The last card keeps for tomorrow.", pace.copy(reviewsDue = 1).sittingEndLine())
        assertEquals("34 cards keep for tomorrow", pace.leftLine)
        assertEquals("1 card keeps for tomorrow, and 3 more past today's limit", pace.copy(reviewsDue = 1, reviewsOverLimit = 3).leftLine)
        assertEquals("1 review past today's limit keeps for tomorrow", pace.copy(reviewsDue = 0, reviewsOverLimit = 1).leftLine)
        assertEquals("1 card you're learning keeps for tomorrow.", StudySession.comingBackLine(StudySession.ComingDue(1, 0), carriedOver = true))
        assertEquals("3 cards you're learning keep for tomorrow.", StudySession.comingBackLine(StudySession.ComingDue(1, 2), carriedOver = true))
    }
}
