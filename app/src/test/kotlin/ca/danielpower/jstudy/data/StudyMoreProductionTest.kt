package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "Done for today" names English → Japanese cards only when Study more would bring some in (#606). */
@RunWith(RobolectricTestRunner::class)
class StudyMoreProductionTest {
    // A repository with a story path: before the day's first chapter, the plan asks Home's chapter for its words (#1800).
    private val repo = RepositoryFixture().repo
    private val store = repo.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Before
    fun fresh() = repo.resetAll()

    /** An unlocked English → Japanese card, first due at the start of the study day [daysOn] from today. */
    private fun production(wordId: Long, daysOn: Int): Long {
        val clock = repo.clock()
        return store.transaction { db -> store.insertNewCard(db, wordId, Direction.PRODUCTION, 0, dueAt = clock.startOf(clock.dayOf(now) + daysOn)) }
    }

    /** An English → Japanese card answered long ago and not due for months: the learner has met these cards (W6). */
    private fun metOne() = store.transaction { db ->
        db.execSQL(
            "INSERT INTO card (word_id, direction, state, stability, difficulty, due_at, last_review_at, reps, lapses, start_source, sort_key) " +
                "VALUES (99, ${Direction.PRODUCTION.value}, 2, 30, 5, ${now + 400 * day}, ${now - day}, 3, 0, 0, 0)",
        )
    }

    @Test
    fun noneAreNamedWhenNoneAreWaiting() {
        assertFalse(repo.studyMoreAddsProduction(now))
    }

    @Test
    fun aCardUnlockedTodayIsWaitingAndStudyMoreBringsItIn() {
        metOne()
        production(7, daysOn = 1)
        assertEquals(0, repo.cardsDue(now))
        assertTrue(repo.studyMoreAddsProduction(now))
        // Asking changes nothing.
        assertNull(store.getValue("days_ahead"))
        repo.studyMore(now)
        assertEquals(1, repo.session(now).newRemaining)
    }

    @Test
    fun aCardOneStudyMoreWouldNotReachIsNotNamed() {
        metOne()
        production(7, daysOn = 2)
        assertFalse(repo.studyMoreAddsProduction(now))
        // After one Study more, the next would reach it.
        repo.studyMore(now)
        assertTrue(repo.studyMoreAddsProduction(now))
    }

    @Test
    fun noneAreNamedToALearnerWhoHasNotMetOne() {
        production(7, daysOn = 1)
        assertFalse(repo.studyMoreAddsProduction(now))
        assertEquals(StudyAheadOffer(1, false), repo.summary(now).studyAhead)
    }

    @Test
    fun aSuspendedWordsCardIsNotNamed() {
        metOne()
        production(7, daysOn = 1)
        store.transaction { db -> store.setSuspended(db, 7, true) }
        assertFalse(repo.studyMoreAddsProduction(now))
    }

    @Test
    fun theTabSaysHowManyCardsStudyingAheadPullsIn() {
        metOne()
        // Nothing due and nothing to pull in: no offer of any size.
        assertEquals(StudyAheadOffer(0, false), repo.summary(now).studyAhead)
        production(7, daysOn = 1)
        production(8, daysOn = 1)
        production(9, daysOn = 2)
        // Tomorrow's two, not the day after's, and asking changes nothing (#1851).
        assertEquals(StudyAheadOffer(2, true), repo.summary(now).studyAhead)
        assertEquals(0, repo.cardsDue(now))
        // With cards due today it isn't offered, so it isn't counted.
        repo.studyMore(now)
        assertNull(repo.summary(now).studyAhead)
    }
}
