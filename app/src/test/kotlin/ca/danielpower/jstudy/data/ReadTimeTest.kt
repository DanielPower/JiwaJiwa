package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.PageTime
import ca.danielpower.jstudy.core.SittingPace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The day's time takes the reading the reader timed, and only a chapter finished with none of it timed is estimated
 * (#1694); a restart keeps it, and the next day starts from nothing.
 */
@RunWith(RobolectricTestRunner::class)
class ReadTimeTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val minute = 60_000L

    @Test
    fun `a timed chapter counts its pages' time, an untimed one the fixed rate`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        // Two pages of Alpha 1, four and a half minutes in all, then its finish.
        repo.addReadTime(PageTime("alpha/one", 150, 3 * minute), now)
        repo.addReadTime(PageTime("alpha/one", 60, 90_000), now + 3 * minute)
        repo.finishChapter(fixture.saved("alpha/one"), now + 5 * minute, emptySet(), emptySet())
        assertEquals(4.5, repo.pace(now + 5 * minute).minutesToday, 1e-9)
        assertEquals(4.5, fixture.reopened().pace(now + 6 * minute).minutesToday, 1e-9)

        // Alpha 2 finished with nothing timed: estimated, at 9 s a counted word, as no pace is measured yet.
        repo.finishChapter(fixture.saved("alpha/two"), now + 7 * minute, emptySet(), emptySet())
        val words = (repo.pace(now + 7 * minute).minutesToday - 4.5) * 60 / SittingPace.READ_SECONDS_PER_WORD
        assertTrue("$words words", words >= 1)
        assertEquals(Math.round(words).toDouble(), words, 1e-6)

        // Tomorrow starts from nothing.
        assertEquals(0.0, repo.pace(now + day).minutesToday, 1e-9)
        assertFalse(repo.pace(now + day).readToday)
    }

    @Test
    fun `answers count their gaps, capped, not a fixed rate`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val read = repo.pace(now).minutesToday
        // Answer the words just started: 6 s apart, but one after a ten-minute break.
        val start = now + 10 * minute
        val times = listOf(start, start + 6_000, start + 12_000 + 10 * minute, start + 18_000 + 10 * minute)
        val session = repo.session(start)
        val end = repo.endOfToday(start)
        var answers = 0
        for (at in times) {
            val card = session.next(at) ?: break
            session.answered(repo.answer(card, correct = true, now = at).first.card, end)
            answers++
        }
        assertTrue("$answers answered", answers >= 3)
        val at = times[answers - 1]
        val pace = repo.sittingPace(at)
        // The first answer and the one after the break count your mean; the other two 6 s each.
        val expected = read + (2 * pace.cardSeconds + (answers - 2) * 6.0) / 60
        assertEquals(expected, repo.pace(at).minutesToday, 1e-6)
    }
}
