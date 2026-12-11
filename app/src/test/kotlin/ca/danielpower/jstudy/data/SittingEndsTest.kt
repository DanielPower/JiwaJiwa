package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.PageTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A review sitting ends at the day's time, as the app measures it (#1412, #1694): the stop it brings is kept, so it
 * holds on Home and the finish page, Keep reviewing lifts it for the rest of the day, and a restart keeps both.
 */
@RunWith(RobolectricTestRunner::class)
class SittingEndsTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val minute = 60_000L

    /** Alpha 1 read for 18 minutes, three long pages at their 6-minute cap, and finished. */
    private fun readLong(fixture: RepositoryFixture) {
        for (i in 0 until 3) fixture.repo.addReadTime(PageTime("alpha/one", 150, 6 * minute), now + i * 6 * minute)
        fixture.repo.finishChapter(fixture.saved("alpha/one"), now + 18 * minute, emptySet(), emptySet())
    }

    @Test
    fun `answers that take the day's time end the sitting, and the stop it brings holds`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        readLong(fixture)
        val start = now + 19 * minute
        val before = repo.pace(start)
        assertFalse(before.sittingEnds)
        assertEquals((20 - before.minutesToday) * 60, before.secondsLeft!!, 1e-6)
        val session = repo.session(start)
        val end = repo.endOfToday(start)
        var at = start
        var answers = 0
        // Answer the words just started 30 s apart until the day's time is used.
        while (!repo.pace(at).sittingEnds) {
            val card = session.next(at, repo.pace(at).secondsLeft) ?: error("no card at answer $answers")
            session.answered(repo.answer(card, correct = true, now = at).first.card, end)
            answers++
            at += 30_000
        }
        assertTrue("$answers answers", answers in 1..8)
        assertTrue(repo.pace(at).reviewsTookDay)
        repo.sittingEnded(at)
        assertTrue("the stop is kept", repo.pace(at).stopShown)
        assertTrue("and across a restart", fixture.reopened().pace(at).stopShown)
    }

    @Test
    fun `keep reviewing lifts the end for the rest of the day only`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        readLong(fixture)
        val late = now + 21 * minute
        // 18 minutes of reading and a few minutes' gap are 18 timed; the day's time isn't used yet with no answers.
        repo.addReadTime(PageTime("alpha/two", 150, 3 * minute), late)
        assertTrue(repo.pace(late).sittingEnds)
        repo.keepReviewing(late)
        assertFalse(repo.pace(late).sittingEnds)
        assertTrue(repo.pace(late).keepReviewing)
        assertTrue(fixture.reopened().pace(late).keepReviewing)
        assertFalse("tomorrow starts afresh", repo.pace(late + day).keepReviewing)
    }

    @Test
    fun `the stop a sitting's end keeps can be taken back with the answer that crossed the time`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        readLong(fixture)
        val late = now + 21 * minute
        assertTrue("kept just now", repo.sittingEnded(late))
        assertFalse("already kept", repo.sittingEnded(late))
        repo.unkeepStop()
        assertFalse(repo.pace(late).stopShown)
    }

    @Test
    fun `the cards a day leaves are due before the next`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        readLong(fixture)
        val left = repo.dueBefore(repo.endOfToday(now))
        assertTrue("the words just started are due today: $left", left > 0)
        assertEquals(0, repo.dueBefore(now - day))
    }
}
