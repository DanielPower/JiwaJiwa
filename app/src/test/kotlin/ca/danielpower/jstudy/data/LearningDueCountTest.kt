package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.StudySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The due count takes a learning card once it's due, not before (#940, #1297). */
@RunWith(RobolectricTestRunner::class)
class LearningDueCountTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = Repository.get(context)
    private val store = repo.store
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L

    @Before
    fun fresh() = repo.resetAll()

    private fun learning(wordId: Long, dueIn: Long, state: CardState = CardState.LEARNING, step: Int? = 0) {
        store.transaction { db ->
            val id = store.insertNewCard(db, wordId, Direction.RECOGNITION, 0)
            val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
            store.updateCard(db, card.copy(state = state, step = step, stability = 0.4, difficulty = 5.0, dueAt = now + dueIn, lastReviewAt = now))
        }
    }

    @Test
    fun learningCardsCountOnceTheirTimeComes() {
        learning(1, dueIn = 0)
        learning(2, dueIn = -5 * 60_000L)
        // Within the learn-ahead window, a sitting would show it, but outside one it isn't due yet (#1297).
        learning(3, dueIn = 5 * 60_000L)
        assertEquals(2, repo.cardsDue(now))
        assertEquals(3, repo.cardsDue(now + 5 * 60_000L))
    }

    @Test
    fun learningCardsFurtherOffAreNotCountedAsDue() {
        learning(1, dueIn = 35 * 60_000L)
        learning(2, dueIn = -60_000L)
        assertEquals(1, repo.cardsDue(now))
    }

    @Test
    fun aCardADoneForNowSittingLeftForLaterIsntDueUntilItsTimeComes() {
        // The last card, answered Right at its first step: the sitting ends as done for now (#1291).
        learning(1, dueIn = -60_000L)
        val session = repo.session(now)
        val card = session.next(now)!!
        val (answer, _) = repo.answer(card, true, now)
        session.answered(answer.card, repo.endOfToday(now))
        assertNull(session.next(now + 1_000))
        assertEquals(1, session.leftForLater)
        // Home, the badge and Today's practice don't offer it straight back.
        assertEquals(0, repo.cardsDue(now + 1_000))
        assertEquals(0, repo.cardSteps(now + 1_000).words)
        // Once its step falls due, it's counted, and a sitting asks it.
        val due = answer.card.dueAt
        assertEquals(1, repo.cardsDue(due))
        assertEquals(1, repo.cardSteps(due).words)
        assertEquals(card.id, repo.session(due).next(due)!!.id)
    }

    @Test
    fun aSittingStillShowsALearningCardWithinTheLearnAheadWindow() {
        // Inside a sitting, learn-ahead works as before: Home doesn't count it, but Review shows it.
        learning(1, dueIn = 5 * 60_000L)
        assertEquals(0, repo.cardsDue(now))
        assertEquals(1L, repo.session(now).next(now)!!.wordId)
    }

    @Test
    fun homesEstimateSplitsTheDueCardsByLearningStep() {
        // A word at its first step, one past it, one relearning and a review: the estimate counts each by its steps (#1114).
        learning(1, dueIn = -5 * 60_000L)
        learning(2, dueIn = 0, step = 1)
        learning(3, dueIn = -5 * 60_000L, state = CardState.RELEARNING)
        learning(4, dueIn = -86_400_000L, state = CardState.REVIEW, step = null)
        // Not due yet, it's in none of them, as it isn't in the due count (#1297), but apart as one taken ahead.
        learning(5, dueIn = 10 * 60_000L, step = 1)
        val steps = repo.cardSteps(now)
        assertEquals(CardsDue(fresh = 1, stepped = 1, settled = 2, ahead = CardsDue(stepped = 1)), steps)
        assertEquals(repo.cardsDue(now), steps.words)
    }

    @Test
    fun homesEstimateHasTheCardsASittingTakesAhead() {
        // Words just read, due in a few minutes: the sitting asks them, so Home's time counts them (#1635).
        learning(1, dueIn = -60_000L)
        learning(2, dueIn = 60_000L)
        learning(3, dueIn = 10 * 60_000L)
        learning(4, dueIn = StudySession.LEARN_AHEAD_MILLIS, step = 1)
        learning(5, dueIn = 5 * 60_000L, state = CardState.RELEARNING)
        // Past the window, a sitting doesn't take it, and neither does the time.
        learning(6, dueIn = StudySession.LEARN_AHEAD_MILLIS + 1)
        val steps = repo.cardSteps(now)
        assertEquals(CardsDue(fresh = 1, ahead = CardsDue(fresh = 2, stepped = 1, settled = 1)), steps)
        assertEquals(1, repo.cardsDue(now))
        // The same answers the sitting itself has left, every one Right.
        val sure = SittingPace.DEFAULT.copy(cardSeconds = 60.0, cardMisses = 0.0)
        assertEquals(repo.session(now).asksLeft(now), sure.minutes(null, steps.words, steps))
    }

    @Test
    fun theReviewTabAndItsBadgeCountTheCardsASittingTakes() {
        // Right after reading: 2 due and 3 words just read coming due. Home's card says "Review 5 cards" (#1681) and the sitting's
        // header 5, so Today and the badge say 5 too (#1696); the due count itself is as before (#1297).
        learning(1, dueIn = -60_000L)
        learning(2, dueIn = -86_400_000L, state = CardState.REVIEW, step = null)
        learning(3, dueIn = 60_000L)
        learning(4, dueIn = 10 * 60_000L, step = 1)
        learning(5, dueIn = 5 * 60_000L, state = CardState.RELEARNING)
        learning(6, dueIn = StudySession.LEARN_AHEAD_MILLIS + 1)
        assertEquals(2, repo.cardsDue(now))
        assertEquals(3, repo.learningAhead(now))
        assertEquals(repo.cardSteps(now).ahead?.words, repo.learningAhead(now))
        assertEquals(5, repo.sittingCardsNow(now))
    }

    @Test
    fun theBadgeCountsNothingAheadWithNoneDue() {
        // With nothing due there's no sitting to offer, so the words just read wait for their time.
        learning(1, dueIn = 60_000L)
        assertEquals(0, repo.sittingCardsNow(now))
    }
}
