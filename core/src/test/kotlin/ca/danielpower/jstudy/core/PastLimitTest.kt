package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Once the day's share of reviews is done, the way on is the reviews past today's limit, with their count and time,
 * and Study ahead only once none are left (#1896, #1897, JWJ Orchestrator).
 */
class PastLimitTest {
    private val done = Pace(newToday = 12, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 14.0, readToday = true)

    @Test
    fun `with today's share done and some past the limit, Keep reviewing offers them with their count and time`() {
        val over = done.copy(reviewsOverLimit = 24, overLimitMinutes = 3)
        assertEquals("Keep reviewing · 24 past today's limit · About 3 minutes", over.pastLimitLabel)
        assertEquals("Keep reviewing · 1 past today's limit · About 1 minute", done.copy(reviewsOverLimit = 1).pastLimitLabel)
        // Past the day's time too: they're still optional, and the sitting's other cards are done.
        assertEquals("Keep reviewing · 24 past today's limit · About 3 minutes", over.copy(minutesToday = 25.0).pastLimitLabel)
    }

    @Test
    fun `with learning cards still to come back, it counts the cards its sitting asks (#1942)`() {
        // Day 60 of JWJ Returning Student's replay: 6 learning cards later today and 15 past a limit of 50. Home said 15,
        // the sitting asked 21.
        val day60 = done.copy(reviewsAhead = 6, reviewsOverLimit = 15, overLimitMinutes = 4)
        assertEquals(21, day60.pastLimitCards)
        assertEquals("Keep reviewing · 21 cards, 15 past today's limit · About 4 minutes", day60.pastLimitLabel)
        assertEquals("Keep reviewing · 21 cards, 15 past today's limit · About 4 minutes", day60.copy(minutesToday = 25.0).wayOn().pastLimit)
    }

    @Test
    fun `it isn't offered while any of today's share is due, nor with none past the limit`() {
        assertNull(done.pastLimitLabel)
        assertNull(done.copy(reviewsDue = 5, reviewsOverLimit = 24).pastLimitLabel)
        assertNull(done.copy(reviewsDue = 5, reviewsOverLimit = 24, minutesToday = 25.0).pastLimitLabel)
    }

    @Test
    fun `Study ahead has a floor of 3 cards, the reviews past the limit none (#2036)`() {
        assertEquals(WayOn.None, done.wayOn(1))
        assertEquals(WayOn.None, done.wayOn(2))
        assertEquals(WayOn.StudyAhead, done.wayOn(Pace.STUDY_AHEAD_MIN))
        val over = done.copy(reviewsOverLimit = 1, overLimitMinutes = 1)
        assertEquals(true, over.wayOn(0) is WayOn.PastLimit)
    }

    @Test
    fun `the way on is the reviews past the limit while any wait, then Study ahead, chosen in one place (#1926)`() {
        val over = done.copy(reviewsOverLimit = 24, overLimitMinutes = 3)
        // Study ahead had offered 39 of tomorrow's cards over 176 already due (#1897).
        assertEquals(WayOn.PastLimit("Keep reviewing · 24 past today's limit · About 3 minutes"), over.wayOn(studyAheadCards = 39))
        assertEquals(over.pastLimitLabel, over.wayOn().pastLimit)
        assertEquals(WayOn.StudyAhead, done.wayOn(studyAheadCards = 39))
        assertNull(done.wayOn(39).pastLimit)
        assertEquals(WayOn.None, done.wayOn(0))
        // While today's own are due, the reviews past the limit wait behind them; the screens pass no Study ahead then,
        // as there's none to offer (Summary.studyAhead is null while cards are due).
        assertEquals(WayOn.StudyAhead, done.copy(reviewsDue = 5, reviewsOverLimit = 24).wayOn(39))
    }

    @Test
    fun `the reviews past the limit aren't promised a day`() {
        val over = done.copy(reviewsOverLimit = 176)
        assertEquals("176 reviews are past today's limit", over.leftLine)
        assertFalse("tomorrow" in over.leftLine!!)
        // The day's own cards still keep for tomorrow, past the day's time.
        val evening = over.copy(minutesToday = 25.0, reviewsDue = 12)
        assertEquals("12 cards keep for tomorrow, with 176 more past today's limit", evening.leftLine)
    }

    @Test
    fun `keeping on past the limit lifts it for that day only, and moves no schedule`() {
        val today = 20_000L
        val ahead = StudyAhead().pastLimit(today)
        assertTrue(ahead.pastLimitOn(today))
        assertFalse(ahead.pastLimitOn(today + 1))
        assertEquals(0, ahead.extraOn(today))
        // Study ahead comes after, with a day's more limit of its own: the lift goes, so it counts only tomorrow's.
        val more = ahead.studyMore(today)
        assertFalse(more.pastLimitOn(today))
        assertEquals(1, more.extraOn(today))
    }

    @Test
    fun `the read credit line shows when reading's credits lowered the count, once a day (#1951)`() {
        val over = done.copy(reviewsOverLimit = 15)
        assertNull(over.readCreditLine)
        val lowered = over.copy(creditsLoweredToday = true)
        assertEquals("Some words you read counted as reviews, so fewer wait.", lowered.readCreditLine)
        // Seen today: gone until the next day starts.
        assertNull(lowered.copy(creditNoteSeenToday = true).readCreditLine)
        // Nothing left past the limit to name: nothing to explain.
        assertNull(lowered.copy(reviewsOverLimit = 0).readCreditLine)
    }
}
