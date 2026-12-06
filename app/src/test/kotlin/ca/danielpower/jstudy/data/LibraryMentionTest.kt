package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.BranchMention
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.ui.homeBranch
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home's "or New story" line over eight open library stories (#937): a different one each day until all have
 * had a day, then round again, and `branch_mention` holds only the ones Home named.
 */
@RunWith(RobolectricTestRunner::class)
class LibraryMentionTest {
    private val fixture = RepositoryFixture(shelf = true, shelfFlag = "early_tier")
    private val repo = fixture.repo
    private val day = 86_400_000L
    private var now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `each day names a library story not named yet, and only those named are recorded`() {
        // Nothing read, so every day's card is Alpha 1, which can carry the line.
        val named = mutableListOf<String>()
        repeat(10) { n ->
            now += day
            val shown = homeBranch(repo, repo.dashboard(now))?.series?.id
            assertNotNull("day ${n + 1} names a library story", shown)
            // Home again later that day: the same one.
            assertEquals(shown, homeBranch(repo, repo.dashboard(now + 3_600_000))?.series?.id)
            named += shown!!
            val covered = BranchMention.Record.parse(repo.store.getValue("branch_mention"))!!.covered
            assertTrue("recorded $covered, named $named", named.containsAll(covered))
        }
        // All eight had a day before any came round again.
        assertEquals((1..8).map { "lib$it" }.toSet(), named.take(8).toSet())
        assertEquals(named.take(2), named.drop(8))
    }

    @Test
    fun `the day's story changes at 4am, not at midnight`() {
        // Local times, as the study day goes by the phone's time zone.
        val zone = ZoneId.systemDefault()
        val date = LocalDate.of(2026, 3, 10)
        fun at(day: LocalDate, hour: Int, minute: Int) = day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
        val first = homeBranch(repo, repo.dashboard(at(date, 15, 0)))?.series?.id
        // Past midnight, before 4am: still the same study day.
        assertEquals(first, homeBranch(repo, repo.dashboard(at(date.plusDays(1), 3, 30)))?.series?.id)
        val morning = at(date.plusDays(1), 4, 30)
        val next = homeBranch(repo, repo.dashboard(morning))?.series?.id
        assertNotNull(next)
        assertTrue("$first, then $next", next != first)
    }

    @Test
    fun `while reviews are due the line says so, and the day's library story comes once they're done`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        now += day
        val due = repo.dashboard(now).next as NextUp.Read
        assertTrue("reviews due: ${due.orReview}", due.orReview > 0)
        assertNull(homeBranch(repo, repo.dashboard(now)))
        // Nothing named, so nothing recorded.
        assertNull(repo.store.getValue("branch_mention"))
        // Answer every card due, coming back for learning ones until none is left.
        repeat(50) {
            val card = repo.session(now).next(now) ?: return@repeat
            repo.answer(card, correct = true, now = now)
            now += 60_000
        }
        assertEquals(0, (repo.dashboard(now).next as NextUp.Read).orReview)
        assertNotNull(homeBranch(repo, repo.dashboard(now)))
    }
}
