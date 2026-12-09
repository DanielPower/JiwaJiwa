package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.waitsLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * While the story on your path waits on new words alone, Home's card and the end page's Next go to the open story
 * that teaches the most of them, the one its lock sheet lists first (#1428). With none, they go where they did, and
 * the line over them says no story you can read now teaches them.
 */
@RunWith(RobolectricTestRunner::class)
class WordsWaitHomeTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    /** Alpha read, then Zeta 1: Zeta 2 waits on one more of 月 星 海 風. */
    private fun readToZeta(fixture: RepositoryFixture) {
        val repo = fixture.repo
        for (id in listOf("alpha/one", "alpha/two", "zeta/one")) repo.finishChapter(fixture.saved(id), now, emptySet(), emptySet())
    }

    @Test
    fun `Home offers the story that teaches the waited-for words, the lock sheet's first, over Beta, which teaches none`() {
        val fixture = RepositoryFixture(waitsOnWords = true, teacher = true)
        readToZeta(fixture)
        val repo = fixture.repo
        val lock = repo.lockInfo("zeta/two")!!
        assertEquals("theta/one", lock.sources.first().first.chapter.story.id)
        assertEquals("theta/one", repo.suggestedChapter(now)?.chapter?.story?.id)
        val d = repo.dashboard(now)
        assertEquals("theta/one", (d.next as NextUp.Read).chapter.item.chapter.story.id)
        assertEquals("Zeta waits for 1 more word: keep reading, or learn it now", waitsLine(d.pathWaits!!))
    }

    @Test
    fun `the end page's Next follows Home's pick`() {
        val fixture = RepositoryFixture(waitsOnWords = true, teacher = true)
        readToZeta(fixture)
        val repo = fixture.repo
        val end = repo.endNext(now)
        assertEquals("theta/one", end.chapter?.chapter?.story?.id)
        assertEquals(repo.suggestedChapter(now)?.story?.id, end.chapter?.story?.id)
    }

    @Test
    fun `with no open story teaching any of them, Home goes on with the path and says none teaches them`() {
        // Theta teaches them, but opens only after Beta 1, so Zeta 2 isn't stuck for good ([ca.danielpower.jstudy.core.neverOpen]).
        val fixture = RepositoryFixture(waitsOnWords = true, teacherLater = true)
        readToZeta(fixture)
        val repo = fixture.repo
        assertTrue(repo.lockInfo("zeta/two")!!.sources.isEmpty())
        assertEquals("beta/one", repo.suggestedChapter(now)?.chapter?.story?.id)
        assertEquals("beta/one", repo.endNext(now).chapter?.chapter?.story?.id)
        val wait = repo.dashboard(now).pathWaits!!
        assertTrue(wait.untaught)
        assertEquals("Zeta waits for 1 more word that no story you can read now teaches: learn it now", waitsLine(wait))
    }

    @Test
    fun `once the teacher is read, the story on your path opens and Home goes back to it`() {
        val fixture = RepositoryFixture(waitsOnWords = true, teacher = true)
        readToZeta(fixture)
        val repo = fixture.repo
        repo.finishChapter(fixture.saved("theta/one"), now, emptySet(), emptySet())
        assertEquals("zeta/two", repo.suggestedChapter(now)?.chapter?.story?.id)
    }
}
