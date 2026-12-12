package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.PageTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Once the day's time is used, the easy read is offered as Home offers it (#1882): Home's Good for today names it only
 * when it's short ([NextUp.Done.shortRead]), and the finish page before it, whose quiet "or read … · Easy read" link is
 * Home's pick ([Repository.EndNext.nothingNew]), names it only then too. It had named a long one Home left out.
 */
@RunWith(RobolectricTestRunner::class)
class EasyReadPastTimeTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val minute = 60_000L

    /** Alpha read yesterday; today Easy 1, read slowly enough that the day's one minute is used and Easy 2 isn't short. */
    private fun fullDay(slow: Boolean): Repository {
        val fixture = RepositoryFixture(easy = true)
        val repo = fixture.repo
        repo.saveSettings(repo.settings().copy(dayMinutes = 1))
        repo.finishChapter(fixture.saved("alpha/one"), now - day, emptySet(), emptySet())
        repo.finishChapter(fixture.saved("alpha/two"), now - day, emptySet(), emptySet())
        // Nothing due today, so neither screen leads with reviews.
        val tomorrow = repo.clock().let { it.startOf(it.dayOf(now) + 1) }
        fixture.store.transaction { db ->
            for (c in fixture.store.cards("1", emptyArray(), "id")) fixture.store.updateCard(db, c.copy(state = CardState.REVIEW, step = null, stability = 3.0, difficulty = 5.0, dueAt = tomorrow))
        }
        // Five pages make a reading pace: 40 characters an hour is past any short read; in 20 seconds, well inside.
        repeat(5) { repo.addReadTime(PageTime("easy/1", 40, if (slow) 60 * minute else 20_000L), now) }
        repo.finishChapter(fixture.saved("easy/1"), now, emptySet(), emptySet())
        val pace = repo.pace(now + minute)
        assertTrue("the day's time isn't used: $pace", pace.reviewsTookDay && pace.reviewsDue == 0)
        return repo
    }

    @Test
    fun `after a full day, a long easy read is on neither Home nor the finish page`() {
        val repo = fullDay(slow = true)
        val home = repo.dashboard(now + minute).next
        assertTrue("Home leads with $home", home is NextUp.Done)
        home as NextUp.Done
        assertEquals("easy/2", home.orRead.item.chapter.story.id)
        assertNull("a long read isn't offered past the day's time", home.shortRead)
        val end = repo.endNext(now + minute)
        assertEquals("beta/one", end.chapter?.chapter?.story?.id)
        assertNull("the finish page offers ${end.nothingNew?.chapter?.story?.id} where Home offers none", end.nothingNew)
    }

    @Test
    fun `after a full day, a short easy read is on both`() {
        val repo = fullDay(slow = false)
        val home = repo.dashboard(now + minute).next as NextUp.Done
        assertEquals("easy/2", home.shortRead?.item?.chapter?.story?.id)
        assertEquals("easy/2", repo.endNext(now + minute).nothingNew?.chapter?.story?.id)
    }

    /** Home, the finish page and the Read tab call an easy read short by one rule (#1929, #1928). */
    @Test
    fun `Home, the finish page and the Read tab agree on which easy reads are short`() {
        for (slow in listOf(true, false)) {
            val repo = fullDay(slow)
            val home = repo.dashboard(now + minute).next as NextUp.Done
            val easy = home.orRead
            val readTab = repo.shortReadIds(listOf(easy.item)).isNotEmpty()
            assertEquals("slow=$slow: Home's short vs the Read tab's", easy.short, readTab)
            assertEquals("slow=$slow: Home's offer vs the Read tab's", home.shortRead != null, readTab)
            assertEquals("slow=$slow: the finish page's link vs the Read tab's", repo.endNext(now + minute).nothingNew != null, readTab)
        }
    }
}
