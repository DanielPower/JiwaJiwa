package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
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

    private fun learning(wordId: Long, dueIn: Long) {
        store.transaction { db ->
            val id = store.insertNewCard(db, wordId, Direction.RECOGNITION, 0)
            val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
            store.updateCard(db, card.copy(state = CardState.LEARNING, step = 0, stability = 0.4, difficulty = 5.0, dueAt = now + dueIn, lastReviewAt = now))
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
}
