package ca.danielpower.jstudy.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The learner's first 3 study days, which a card front's "What does it mean?" line lasts (UX's days 15-28 pass, W4). */
@RunWith(RobolectricTestRunner::class)
class FirstStudyDaysTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun readOn(pathId: String, daysAgo: Int) {
        repo.finishChapter(fixture.saved(pathId), now - daysAgo * day, emptySet(), emptySet())
    }

    @Test
    fun `a first day, and the second and third, are in them`() {
        assertTrue(repo.inFirstStudyDays(now))
        readOn("alpha/one", 1)
        assertTrue("today the second", repo.inFirstStudyDays(now))
        readOn("alpha/two", 2)
        assertTrue("today the third", repo.inFirstStudyDays(now))
    }

    @Test
    fun `the fourth study day is out`() {
        readOn("alpha/one", 3)
        readOn("alpha/two", 2)
        readOn("beta/one", 1)
        assertFalse(repo.inFirstStudyDays(now))
    }

    @Test
    fun `calendar days skipped don't count, only study days`() {
        // Three study days over twenty calendar days, today the third.
        readOn("alpha/one", 20)
        readOn("alpha/two", 9)
        assertTrue(repo.inFirstStudyDays(now))
        // A fourth, long ago, still makes today the fourth.
        readOn("beta/one", 15)
        assertFalse(repo.inFirstStudyDays(now))
    }
}
