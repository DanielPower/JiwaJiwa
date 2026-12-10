package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A chapter's end page and Home name the same next chapter (#828), except past today's new-word limit (#282, #994). */
@RunWith(RobolectricTestRunner::class)
class EndPageNextTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `the end page goes on to the next chapter of its story, then where Home goes`() {
        val fixture = RepositoryFixture(library = true)
        val repo = fixture.repo
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertEquals("alpha/two", repo.nextAfter(now)?.chapter?.story?.id)

        repo.finishChapter(fixture.saved("alpha/two"), now, emptySet(), emptySet())
        assertNotNull(repo.nextAfter(now))
        assertEquals(repo.suggestedChapter(now)?.story?.id, repo.nextAfter(now)?.story?.id)
    }

    @Test
    fun `past the limit, Next is still the path's next, with Home's nothing-new pick beside it`() {
        // Alpha 1 brings in 3 words, which is the whole day's limit; Home then offers a library story with nothing new.
        val fixture = RepositoryFixture(library = true, shelf = true)
        val repo = fixture.repo
        repo.saveSettings(repo.settings().copy(newPerDay = 3))
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())

        val end = repo.endNext(now)
        assertEquals("alpha/two", end.chapter?.chapter?.story?.id)
        assertTrue(end.overLimit)
        assertEquals("lib1/one", end.nothingNew?.chapter?.story?.id)
        // The same chapter is the easy read under Good for today, there and on Home (#1634).
        assertEquals("lib1/one", end.easyRead?.chapter?.story?.id)
    }

    @Test
    fun `at the day's stop Read leads with the path's next, not the easy read (#1662)`() {
        // Short of the limit and at it: Alpha 2 would take the day past it either way.
        for (limit in listOf(5, 3)) {
            val fixture = RepositoryFixture(library = true, shelf = true)
            val repo = fixture.repo
            repo.saveSettings(repo.settings().copy(newPerDay = limit))
            repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())

            assertEquals("lib1/one", repo.endNext(now).easyRead?.chapter?.story?.id)
            assertEquals("alpha/two", repo.suggestedChapter(now)?.chapter?.story?.id)
        }
    }

    @Test
    fun `past the limit with nothing new open, Next is still the path's next`() {
        val fixture = RepositoryFixture(library = true)
        val repo = fixture.repo
        repo.saveSettings(repo.settings().copy(newPerDay = 3))
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())

        val end = repo.endNext(now)
        assertEquals("alpha/two", end.chapter?.chapter?.story?.id)
        assertTrue(end.overLimit)
        assertNull(end.nothingNew)
        assertNull(end.easyRead)
    }

    @Test
    fun `within the limit nothing is said about it`() {
        val fixture = RepositoryFixture(library = true, shelf = true)
        val repo = fixture.repo
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())

        val end = repo.endNext(now)
        assertEquals(repo.suggestedChapter(now)?.story?.id, end.chapter?.story?.id)
        assertFalse(end.overLimit)
        assertNull(end.nothingNew)
    }
}
