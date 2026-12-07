package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.StartSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** One Home build ([Repository.onePath]) keeps the cards and the queue it read (#980), but not past a write that moves them. */
@RunWith(RobolectricTestRunner::class)
class OnePathTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store

    @Test
    fun theLevelFillSpreadInsideOnePathIsSeenByWhatComesAfterIt() {
        val now = System.currentTimeMillis()
        val clock = repo.clock()
        val today = clock.dayOf(now)
        // A fill from before first reviews trickled in: every card due today, not yet spread ([ProgressStore.respreadLevelFill]).
        store.transaction { db ->
            for (word in 1L..40L) {
                val id = store.insertNewCard(db, word, Direction.RECOGNITION, word)
                store.updateCard(
                    db,
                    store.card(id)!!.copy(
                        state = CardState.REVIEW, stability = 15.0, difficulty = 5.0, dueAt = clock.startOf(today),
                        reps = 0, introducedDay = today - 2, startSource = StartSource.LEVEL,
                    ),
                )
            }
        }
        val (before, after) = repo.onePath {
            val before = repo.cardsDue(now)
            // The path's first build saves the stories, and spreads the fill as it does.
            repo.storyPath()
            before to repo.cardsDue(now)
        }
        assertTrue("the fill was due before the spread", before > 0)
        assertEquals(repo.cardsDue(now), after)
        assertEquals(0, after)
    }
}
