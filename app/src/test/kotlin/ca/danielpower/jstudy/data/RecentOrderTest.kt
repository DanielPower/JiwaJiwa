package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Home's Recent leads with the words started last, within a day too (#1398). */
@RunWith(RobolectricTestRunner::class)
class RecentOrderTest {
    private val repo = RepositoryFixture().repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun words() = repo.dashboard(now + 3 * 3_600_000L).recent.filterIsInstance<RecentItem.NewWord>().map { it.word.id }

    @Test
    fun `the words of the chapter read later on the same day lead`() {
        // Two chapters one day: the first starts 猫 and 犬, the second 水 and 山.
        for (id in listOf(101L, 102L)) repo.startWord(id, now)
        for (id in listOf(105L, 106L)) repo.startWord(id, now + 3_600_000L)
        assertEquals(listOf(106L, 105L, 102L, 101L), words())
    }

    @Test
    fun `an earlier day's words follow a later day's`() {
        repo.startWord(101, now - day)
        repo.startWord(102, now)
        assertEquals(listOf(102L, 101L), words())
    }
}
