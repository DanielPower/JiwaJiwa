package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The streak, the Review tab and Stats count the same study days (#1250). */
@RunWith(RobolectricTestRunner::class)
class StudyDaysTest {
    private val repo = RepositoryFixture().repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun aDayOfKanaAloneIsAStudyDayEverywhere() {
        val today = repo.clock().dayOf(now)
        repo.store.writableDatabase.execSQL("INSERT INTO kana_log (text, answered_at, day, correct, millis) VALUES ('あ', ?, ?, 1, 900)", arrayOf<Any>(now, today))
        assertEquals(1, repo.stats(now).studyDays)
        assertEquals(setOf(today), repo.summary(now).kanaDays)
        assertEquals(setOf(today), repo.dashboard(now).activeDays)
    }
}
