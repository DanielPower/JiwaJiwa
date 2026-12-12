package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What's left of the day's cards, one count and one phrase (#1887, #1888, #1889): [Pace.reviewsLeft] counts it, and
 * [Pace.leftLine] says it, the reviews past today's limit named one way ([overLimitCount]) wherever a line names them.
 */
class WhatsLeftTest {
    // Past the day's time with a chapter read.
    private val full = Pace(newToday = 4, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 21.0, readToday = true)

    // Short of it: the learning cards come back today.
    private val short = full.copy(minutesToday = 12.0)

    @Test
    fun `the cards left are every card due and every learning card to come, with or without any due`() {
        val p = full.copy(reviewsDue = 25, reviewsAhead = 3, aheadLater = 1)
        assertEquals(28, p.reviewsLeft)
        assertEquals(p.sittingCards, p.reviewsLeft)
        assertEquals(StudySession.ComingDue(2, 1), p.comingDue)
        // With none due no sitting is offered, but the learning cards are still left, and the line counts them.
        val learning = full.copy(reviewsAhead = 3)
        assertEquals(0, learning.sittingCards)
        assertEquals(3, learning.reviewsLeft)
        assertEquals("3 cards keep for tomorrow", learning.leftLine)
        // The reviews past today's limit are never in it.
        assertEquals(28, p.copy(reviewsOverLimit = 24).reviewsLeft)
    }

    @Test
    fun `under the limit, the line is what keeps for tomorrow, or what comes back today`() {
        assertEquals("28 cards keep for tomorrow", full.copy(reviewsDue = 25, reviewsAhead = 3).leftLine)
        assertEquals("1 card keeps for tomorrow", full.copy(reviewsAhead = 1).leftLine)
        assertEquals("3 cards you're learning come back in the next few minutes", short.copy(reviewsAhead = 3).leftLine)
        assertEquals("1 card you're learning comes back later today", short.copy(reviewsAhead = 1, aheadLater = 1).leftLine)
        assertNull(full.leftLine)
        assertNull(short.leftLine)
    }

    @Test
    fun `over the limit, the reviews past it follow, named one way`() {
        assertEquals("28 cards keep for tomorrow, and 24 more past today's limit", full.copy(reviewsDue = 25, reviewsAhead = 3, reviewsOverLimit = 24).leftLine)
        assertEquals("24 reviews past today's limit keep for tomorrow", full.copy(reviewsOverLimit = 24).leftLine)
        assertEquals("1 review past today's limit keeps for tomorrow", short.copy(reviewsOverLimit = 1).leftLine)
        // Short of the day's time the learning cards still come back today; the reviews past the limit don't.
        assertEquals(
            "3 cards you're learning come back later today. 24 reviews past today's limit keep for tomorrow",
            short.copy(reviewsAhead = 3, aheadLater = 3, reviewsOverLimit = 24).leftLine,
        )
    }

    @Test
    fun `every line that names the reviews past today's limit names them the same way`() {
        val phrase = overLimitCount(24)
        assertEquals("24 more past today's limit", phrase)
        assertEquals("24 reviews past today's limit", overLimitCount(24, alone = true))
        val morning = Pace(newToday = 0, limit = 20, reviewsDue = 207, dayMinutes = 20, dueMinutes = 29.0, reviewsOverLimit = 24)
        val evening = full.copy(reviewsDue = 75, reviewsAhead = 10, reviewsOverLimit = 24)
        for (line in listOf(Suggest.welcomeBackLine(morning)!!, evening.sittingEndLine(), evening.leftLine!!)) {
            assertTrue(phrase in line, line)
        }
    }
}
