package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = Repository.get(context)
    private val store = Repository::class.java.getDeclaredField("store").apply { isAccessible = true }.get(repo) as ProgressStore
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Before
    fun fresh() = repo.resetAll()

    /** An unlocked English → Japanese card, first due at the start of the study day [daysOn] from today. */
    private fun production(wordId: Long, daysOn: Int): Long {
        val clock = repo.clock()
        return store.transaction { db -> store.insertNewCard(db, wordId, Direction.PRODUCTION, 0, dueAt = clock.startOf(clock.dayOf(now) + daysOn)) }
    }

    @Test
    fun noneAreNamedWhenNoneAreWaiting() {
        assertFalse(repo.studyMoreAddsProduction(now))
    }

    @Test
    fun aCardUnlockedTodayIsWaitingAndStudyMoreBringsItIn() {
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
        production(7, daysOn = 2)
        assertFalse(repo.studyMoreAddsProduction(now))
        // After one Study more, the next would reach it.
        repo.studyMore(now)
        assertTrue(repo.studyMoreAddsProduction(now))
    }

    @Test
    fun aSuspendedWordsCardIsNotNamed() {
        production(7, daysOn = 1)
        store.transaction { db -> store.setSuspended(db, 7, true) }
        assertFalse(repo.studyMoreAddsProduction(now))
    }
}
