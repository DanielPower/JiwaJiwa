package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home and the Review tab offer the reviews past today's limit with one count, the cards the sitting the link opens
 * asks (#1942): Home had said 15 where the sitting took 6 learning cards and the 15, 21 in all.
 */
@RunWith(RobolectricTestRunner::class)
class PastLimitCountTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `Home, the Review tab and the sitting the link opens give the same count`() {
        repo.saveSettings(repo.settings().copy(reviewCap = 2))
        val clock = repo.clock()
        store.transaction { db ->
            // Seven reviews due today, five of them past a limit of two, and one card you're learning that comes back later today.
            for (i in 0 until 8) {
                val id = store.insertNewCard(db, 200L + i, Direction.RECOGNITION, 0)
                val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
                store.updateCard(
                    db,
                    if (i < 7) card.copy(state = CardState.REVIEW, step = null, stability = 5.0, difficulty = 5.0, dueAt = clock.startOf(clock.dayOf(now)), lastReviewAt = now - 5 * day)
                    else card.copy(state = CardState.LEARNING, step = 0, stability = 1.0, difficulty = 5.0, dueAt = now + 2 * 3_600_000L, lastReviewAt = now - 60_000),
                )
            }
        }
        val session = repo.session(now)
        val endOfDay = clock.startOf(clock.dayOf(now) + 1)
        while (true) repo.answer(session.next(now) ?: break, correct = true, now = now).also { session.answered(it.first.card, endOfDay) }
        val pace = repo.pace(now)
        assertEquals("not today's share done with reviews past the limit and a card coming back: $pace", Triple(0, 5, 1), Triple(pace.reviewsDue, pace.reviewsOverLimit, pace.reviewsAhead))

        val home = orPastLimitLine(pace)
        val tab = reviewTabWayOn(pace, repo.summary(now)).pastLimit
        assertEquals("Home's offer vs the Review tab's", tab?.replaceFirstChar { it.lowercase() }, home)

        repo.reviewPastLimit(now)
        val sitting = repo.session(now)
        val cards = sitting.newRemaining + sitting.reviewRemaining + sitting.learningRemaining
        assertEquals("the offer vs the sitting it opens", "Keep reviewing · $cards cards, 5 past today's limit", tab?.substringBefore(" · About"))
    }

    /**
     * Reading counts as a review (#1820): a due word read untapped is credited Right, outside the review limit, so one of
     * the reviews past it moves inside. The count falls as you read, with nothing reviewed (#1951): intended.
     */
    @Test
    fun `reading credits due words, and the reviews past the limit move inside it`() {
        repo.saveSettings(repo.settings().copy(reviewCap = 1))
        val clock = repo.clock()
        val today = clock.startOf(clock.dayOf(now))
        // Alpha 1's three words and 本, all due today: one inside a limit of one, three past it.
        store.transaction { db ->
            for (word in listOf(101L, 102L, 103L, 104L)) {
                val id = store.insertNewCard(db, word, Direction.RECOGNITION, 0)
                val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
                store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 5.0, difficulty = 5.0, dueAt = today, lastReviewAt = now - 5 * day))
            }
        }
        assertEquals(1 to 3, repo.pace(now).let { it.reviewsDue to it.reviewsOverLimit })
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val after = repo.pace(now)
        // 本 alone is due, inside the limit, and nothing was answered.
        assertEquals(1 to 0, after.reviewsDue to after.reviewsOverLimit)
        assertEquals(0, repo.summary(now).reviewedToday)
    }

    /** Alpha 1's three words and three others, all due on the study day of [at]: one inside a limit of one, five past it. */
    private fun sixDue(at: Long) {
        repo.saveSettings(repo.settings().copy(reviewCap = 1))
        val clock = repo.clock()
        store.transaction { db ->
            for (word in listOf(101L, 102L, 103L, 104L, 105L, 106L)) {
                val card = store.cards("word_id = ? AND direction = ?", arrayOf(word.toString(), Direction.RECOGNITION.value.toString()), "id").singleOrNull()
                    ?: store.insertNewCard(db, word, Direction.RECOGNITION, 0).let { store.cards("id = ?", arrayOf(it.toString()), "id").single() }
                store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 5.0, difficulty = 5.0, dueAt = clock.startOf(clock.dayOf(at)), lastReviewAt = at - 5 * day, readingHeld = false))
            }
        }
    }

    @Test
    fun `reading's credits bring the line, once a day, and it comes back the next day (#1951)`() {
        sixDue(now)
        assertNull("nothing credited yet", repo.pace(now).readCreditLine)
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        // The chapter's three left the count: 3 due, one inside the limit, 2 past it.
        assertEquals(2, repo.pace(now).reviewsOverLimit)
        assertEquals(READ_CREDIT_LINE_TEXT, repo.pace(now).readCreditLine)
        repo.readCreditNoteSeen(now)
        assertNull("seen today", repo.pace(now).readCreditLine)
        assertNull("still seen, later that day", repo.pace(now + 3_600_000L).readCreditLine)

        // The next day nothing is lowered yet, and the day after reading does again.
        val next = now + day
        assertNull(repo.pace(next).readCreditLine)
        sixDue(next)
        repo.readWords(fixture.saved("alpha/one"), emptySet(), next)
        assertEquals(READ_CREDIT_LINE_TEXT, repo.pace(next).readCreditLine)
    }

    @Test
    fun `an answer, not a credit, lowering the count brings no line`() {
        sixDue(now)
        val session = repo.session(now)
        repo.answer(session.next(now)!!, correct = true, now = now)
        assertNull(repo.pace(now).readCreditLine)
    }

    private companion object {
        const val READ_CREDIT_LINE_TEXT = "Some words you read counted as reviews, so fewer wait."
    }
}
