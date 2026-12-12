package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Once the day's share of reviews is done, Keep reviewing takes the reviews past today's limit and nothing of
 * tomorrow's, and Study ahead, offered only after them, counts only tomorrow's cards (#1896, #1897).
 */
@RunWith(RobolectricTestRunner::class)
class PastLimitTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    /** [today] reviews due today and [tomorrow] due tomorrow, with a review limit of [cap]. */
    private fun reviews(today: Int, tomorrow: Int, cap: Int) {
        repo.saveSettings(repo.settings().copy(reviewCap = cap))
        val clock = repo.clock()
        store.transaction { db ->
            for (i in 0 until today + tomorrow) {
                val id = store.insertNewCard(db, 200L + i, Direction.RECOGNITION, 0)
                val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
                val due = clock.startOf(clock.dayOf(now) + if (i < today) 0 else 1)
                store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 5.0, difficulty = 5.0, dueAt = due, lastReviewAt = now - 5 * day))
            }
        }
    }

    private fun answerAll() {
        val session = repo.session(now)
        val endOfDay = repo.clock().let { it.startOf(it.dayOf(now) + 1) }
        while (true) repo.answer(session.next(now) ?: break, correct = true, now = now).also { session.answered(it.first.card, endOfDay) }
    }

    @Test
    fun `Keep reviewing takes the reviews past the limit, and then Study ahead counts only tomorrow's`() {
        reviews(today = 7, tomorrow = 4, cap = 2)
        answerAll()
        val pace = repo.pace(now)
        assertEquals(0, pace.reviewsDue)
        assertEquals(5, pace.reviewsOverLimit)
        assertNotNull(pace.pastLimitLabel)
        assertEquals("Keep reviewing · 5 past today's limit · About ${pace.overLimitMinutes} minute${if (pace.overLimitMinutes == 1) "" else "s"}", pace.pastLimitLabel)

        repo.reviewPastLimit(now)
        // Today's five, not tomorrow's: no schedule moves.
        assertEquals(5, repo.session(now).reviewRemaining)
        assertEquals(0, repo.pace(now).reviewsOverLimit)
        answerAll()
        val after = repo.pace(now)
        assertNull(after.pastLimitLabel)
        assertEquals(0, after.reviewsDue)
        // Now Study ahead: tomorrow's cards only, within a day's more limit (2 × 2 − 7 done leaves none).
        assertEquals(StudyAheadOffer(0, false), repo.summary(now).studyAhead)
    }

    @Test
    fun `with none past the limit, Study ahead counts tomorrow's cards`() {
        reviews(today = 2, tomorrow = 3, cap = 5)
        answerAll()
        val pace = repo.pace(now)
        assertEquals(0, pace.reviewsOverLimit)
        assertNull(pace.pastLimitLabel)
        // Two of today's done, so a day's more limit leaves 8: all three of tomorrow's.
        assertEquals(StudyAheadOffer(3, false), repo.summary(now).studyAhead)
    }

    @Test
    fun `the lift is for the day it's chosen only`() {
        reviews(today = 7, tomorrow = 0, cap = 2)
        answerAll()
        repo.reviewPastLimit(now)
        assertEquals(0, repo.pace(now).reviewsOverLimit)
        // The next day the limit holds again.
        assertEquals(2, repo.session(now + day).reviewRemaining)
    }
}
