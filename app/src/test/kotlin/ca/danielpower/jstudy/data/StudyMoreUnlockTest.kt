package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.WordProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * An English → Japanese card unlocked in a Study more sitting waits for the next rollover, as one
 * unlocked in any sitting does (#116), so "Done for now" isn't followed at once by "Review 1 due" (#1730).
 */
@RunWith(RobolectricTestRunner::class)
class StudyMoreUnlockTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = Repository.get(context)
    private val store = repo.store
    private val day = 86_400_000L
    private val minute = 60_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Before
    fun fresh() = repo.resetAll()

    /** A story word's card at mastery 30, due today, that a Right takes to 40 and unlocks its English → Japanese card. */
    private fun nearlyKnown(wordId: Long) {
        store.transaction { db ->
            val id = store.insertNewCard(db, wordId, Direction.RECOGNITION, 0)
            store.updateCard(
                db,
                store.card(id)!!.copy(state = CardState.REVIEW, stability = 5.0, difficulty = 5.0, lastReviewAt = now - 9 * day, dueAt = now - day),
            )
            store.saveProgress(db, WordProgress(wordId, mastery = 30))
        }
    }

    private fun unlockInSitting(at: Long) {
        val card = repo.session(at).next(at)!!
        assertTrue(repo.answer(card, correct = true, now = at).first.unlockedProduction)
    }

    @Test
    fun aCardUnlockedInAStudyMoreSittingIsNotDueWhenItEnds() {
        nearlyKnown(7)
        repo.studyMore(now)
        unlockInSitting(now + minute)
        assertEquals(0, repo.cardsDue(now + 2 * minute))
        assertEquals(0, repo.session(now + 2 * minute).newRemaining)
        // It joins the next day's reviews, as any card unlocked in a sitting does.
        assertEquals(1, repo.cardsDue(now + day))
    }

    @Test
    fun aCardUnlockedBeforeStudyMoreIsStillBroughtIn() {
        nearlyKnown(7)
        unlockInSitting(now)
        assertEquals(0, repo.cardsDue(now + minute))
        repo.studyMore(now + 2 * minute)
        assertEquals(1, repo.session(now + 3 * minute).newRemaining)
    }

    @Test
    fun anotherStudyMoreBringsInWhatTheLastOneUnlocked() {
        nearlyKnown(7)
        repo.studyMore(now)
        unlockInSitting(now + minute)
        repo.studyMore(now + 2 * minute)
        assertEquals(1, repo.session(now + 3 * minute).newRemaining)
    }
}
