package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Reviews past the day's review limit (#1826): the welcome back and the sitting's end count the cards a sitting takes,
 * which stops at the limit, and say how many more wait past it, as Home's reviews card does, in one phrase (#1889).
 */
class OverLimitTest {
    // JWJ Returning Student's day 47: 207 cards in today's share (200 reviews, 6 new, 1 learning), 45 reviews past it.
    private val morning = Pace(newToday = 0, limit = 20, reviewsDue = 207, dayMinutes = 20, dueMinutes = 29.0, reviewsOverLimit = 45)

    // The sitting ended at the day's time with 85 of today's share left and 24 reviews past the limit.
    private val evening = Pace(newToday = 4, limit = 20, reviewsDue = 75, dayMinutes = 20, minutesToday = 20.1, readToday = true, reviewsAhead = 10, reviewsOverLimit = 24)

    @Test
    fun `the welcome back names the reviews past today's limit`() {
        assertEquals("About 207 reviews come after, and 45 more past today's limit.", Suggest.welcomeBackLine(morning))
        assertEquals("1 review comes after, and 45 more past today's limit.", Suggest.welcomeBackLine(morning.copy(reviewsDue = 1)))
    }

    @Test
    fun `the sitting's end and Good for today name the reviews past today's limit`() {
        assertEquals("You've done a full day's study. The other 85 cards keep for tomorrow, with 24 more past today's limit.", evening.sittingEndLine())
        assertEquals("You've done a full day's study. 85 cards keep for tomorrow, with 24 more past today's limit.", evening.sittingEndLine(answered = false))
        assertEquals("You've done a full day's study. The last card keeps for tomorrow, with 1 more past today's limit.", evening.copy(reviewsDue = 1, reviewsAhead = 0, reviewsOverLimit = 1).sittingEndLine())
        assertEquals("85 cards keep for tomorrow, with 24 more past today's limit", evening.leftLine)
        // Keep reviewing takes today's share only, so it still counts 85.
        assertEquals("Keep reviewing · 85 cards", evening.keepReviewingLabel)
    }

    @Test
    fun `under the limit the lines are as before`() {
        val under = morning.copy(reviewsOverLimit = 0)
        assertEquals("About 207 reviews come after, spread over the next few days.", Suggest.welcomeBackLine(under))
        assertEquals("About 60 reviews come after, later today.", Suggest.welcomeBackLine(under.copy(reviewsDue = 60, dueMinutes = 15.0)))
        val end = evening.copy(reviewsOverLimit = 0)
        assertEquals("You've done a full day's study. The other 85 cards keep for tomorrow.", end.sittingEndLine())
        assertEquals("You've done a full day's study. 85 cards keep for tomorrow.", end.sittingEndLine(answered = false))
        assertEquals("85 cards keep for tomorrow", end.leftLine)
    }
}
