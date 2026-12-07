package ca.danielpower.jstudy.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Review says "Done for today" only once something's been answered that day (#1188). */
@RunWith(RobolectricTestRunner::class)
class NothingDueYetTest {
    private val repo = RepositoryFixture().repo
    private val store = repo.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun today() = repo.clock().dayOf(now)

    @Test
    fun nothingHasBeenDueOnAFreshInstall() {
        assertTrue(repo.summary(now).nothingDueYet)
    }

    @Test
    fun aKanaAnsweredTodayCounts() {
        store.writableDatabase.execSQL("INSERT INTO kana_log (text, answered_at, day, correct, millis) VALUES ('あ', ?, ?, 1, 900)", arrayOf<Any>(now, today()))
        assertFalse(repo.summary(now).nothingDueYet)
        // Tomorrow starts afresh.
        assertTrue(repo.summary(now + day).nothingDueYet)
    }
}
