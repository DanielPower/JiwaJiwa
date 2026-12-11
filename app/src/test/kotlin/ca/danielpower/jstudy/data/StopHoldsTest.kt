package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.NextUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Once the day's soft stop has come, it holds on Home and the finish page until the next study day, whatever the
 * next chapter adds, a restart included (#1620).
 */
@RunWith(RobolectricTestRunner::class)
class StopHoldsTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val minute = 60_000L

    /** Home's card at the day's stop: Good for today, or the reviews due in its place (#1542), never the chapter. */
    private fun stopped(next: NextUp<*>) = next is NextUp.Done || next is NextUp.Review

    @Test
    fun `the stop holds through easy reads and a restart, and lifts the next day`() {
        val fixture = RepositoryFixture(easy = true)
        val repo = fixture.repo
        repo.saveSettings(repo.settings().copy(newPerDay = 4))
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        // 3 of about 4, and Alpha 2 adds 3: the stop, with Easy 1 the easy read on its "or" line.
        val stop = repo.dashboard(now + minute).next
        assertTrue("Home leads with $stop", stopped(stop))
        assertEquals("alpha/two", repo.endNext(now + minute).chapter?.chapter?.story?.id)
        assertTrue(repo.pace(now + minute).stopShown)
        // Two easy reads later Easy 3, adding nothing, is the chapter Home is on. It would fit; the stop holds.
        repo.finishChapter(fixture.saved("easy/1"), now + 2 * minute, emptySet(), emptySet())
        repo.finishChapter(fixture.saved("easy/2"), now + 3 * minute, emptySet(), emptySet())
        for ((label, r) in listOf("now" to repo, "after a restart" to fixture.reopened())) {
            val at = now + 4 * minute
            val home = r.dashboard(at).next
            assertTrue("$label, Home leads with $home", stopped(home))
            // The finish page goes by the same rule: Next is Easy 3, under Good for today.
            val end = r.endNext(at)
            assertEquals("easy/3", end.chapter?.chapter?.story?.id)
            assertTrue(label, r.pace(at).today(0).stopped)
        }
        // The next study day starts afresh.
        val tomorrow = now + day
        assertFalse(repo.pace(tomorrow).stopShown)
        assertFalse(stopped(repo.dashboard(tomorrow).next))
    }

    @Test
    fun `a chapter that fits before the stop has come is Next`() {
        val fixture = RepositoryFixture(easy = true)
        val repo = fixture.repo
        repo.saveSettings(repo.settings().copy(newPerDay = 6))
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        // 3 of about 6, and Alpha 2 adds 3: within the guide, so nothing is held. The words just started are due, so
        // they lead, with Alpha 2 the "or" line (#1714): reviews after a chapter, not the stop's card.
        val home = repo.dashboard(now + minute).next
        assertEquals(NextUp.Review::class, home::class)
        home as NextUp.Review
        assertTrue("$home", home.backlog && home.reason == null && !home.nextWouldPass)
        assertEquals("alpha/two", home.orRead?.item?.chapter?.story?.id)
        assertFalse(repo.pace(now + minute).stopShown)
        assertFalse(repo.pace(now + minute).today(3).stopped)
    }
}
