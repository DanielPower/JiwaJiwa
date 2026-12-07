package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.Direction
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The due count leaves out learning cards a sitting would only wait for (#940). */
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
    fun learningCardsWithinTheLearnAheadWindowAreCounted() {
        learning(1, dueIn = 5 * 60_000L)
        learning(2, dueIn = 19 * 60_000L)
        assertEquals(2, repo.cardsDue(now))
    }

    @Test
    fun learningCardsFurtherOffAreNotCountedAsDue() {
        learning(1, dueIn = 35 * 60_000L)
        learning(2, dueIn = 5 * 60_000L)
        assertEquals(1, repo.cardsDue(now))
    }

    @Test
    fun homesEstimateSplitsTheDueCardsByLearningStep() {
        // A word at its first step, one past it, one relearning and a review: the estimate counts each by its steps (#1114).
        learning(1, dueIn = 5 * 60_000L)
        learning(2, dueIn = 10 * 60_000L, step = 1)
        learning(3, dueIn = 5 * 60_000L, state = CardState.RELEARNING)
        learning(4, dueIn = -86_400_000L, state = CardState.REVIEW, step = null)
        // Past the learn-ahead window, it's in none of them, as it isn't in the due count.
        learning(5, dueIn = 35 * 60_000L, step = 1)
        val steps = repo.cardSteps(now)
        assertEquals(CardsDue(fresh = 1, stepped = 1, settled = 2), steps)
        assertEquals(repo.cardsDue(now), steps.words)
    }
}
