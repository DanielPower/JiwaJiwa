package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.NotReviewed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Stats shows words by JLPT level only once a reading level is picked (#610). */
@RunWith(RobolectricTestRunner::class)
class StatsLevelsTest {
    @Test
    fun noLevelsUntilAReadingLevelIsPicked() {
        val repo = Repository.get(ApplicationProvider.getApplicationContext<Context>())
        repo.resetAll()
        assertTrue(repo.stats(1_700_000_000_000L).levels.isEmpty())
    }

    @Test
    fun levelsRunFromN5ToN1AndCountStartedWords() {
        val statuses = mapOf(
            1L to WordStatus(CardState.REVIEW, suspended = false, mastery = 100),
            2L to WordStatus(CardState.REVIEW, suspended = false, mastery = 40),
            3L to WordStatus(CardState.LEARNING, suspended = false, mastery = 0),
            4L to WordStatus(CardState.NEW, suspended = false, mastery = 0),
            5L to WordStatus(CardState.REVIEW, suspended = true, mastery = 100),
        )
        val levels = levelStats((1L..5L).associateWith { 5 }, mapOf(5 to 800, 1 to 3000), statuses)
        assertEquals(listOf("N5", "N4", "N3", "N2", "N1"), levels.map { it.label })
        assertEquals(LevelStats("N5", total = 800, started = 3, known = 2, mastered = 1), levels.first())
        assertEquals(LevelStats("N1", total = 3000, started = 0, known = 0, mastered = 0), levels.last())
    }

    @Test
    fun wordsNeverReviewedAreLeftOutOfTheirLevel() {
        val ah = NotReviewed.IDS.first()
        val statuses = mapOf(1L to WordStatus(CardState.REVIEW, suspended = false, mastery = 50), ah to WordStatus(CardState.REVIEW, suspended = false, mastery = 50))
        val n5 = levelStats(mapOf(1L to 5, ah to 5), mapOf(5 to 800), statuses).first()
        assertEquals(LevelStats("N5", total = 799, started = 1, known = 1, mastered = 0), n5)
    }
}
