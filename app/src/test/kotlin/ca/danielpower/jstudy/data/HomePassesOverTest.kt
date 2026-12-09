package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Home passes over a story with nothing new in any chapter it has left, for the first with something (#293, #1264). */
@RunWith(RobolectricTestRunner::class)
class HomePassesOverTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `after a chapter of a story with nothing new left, Home goes on to the first story with something`() {
        val fixture = RepositoryFixture(easy = true)
        val repo = fixture.repo
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        repo.finishChapter(fixture.saved("easy/1"), now + 60_000, emptySet(), emptySet())
        // Easy's three chapters left wait their turn, but none has anything new: Alpha 2 brings in three words.
        assertEquals("alpha/two", repo.suggestedChapter(now + 120_000)?.chapter?.story?.id)
        // Passed over, not closed: its next chapter is still open on the Read tab.
        assert(fixture.entry("easy/2").ready)
    }

    @Test
    fun `with two chapters left, the story you're reading carries on to its end`() {
        val fixture = RepositoryFixture(easy = true)
        val repo = fixture.repo
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        repo.finishChapter(fixture.saved("easy/1"), now + 60_000, emptySet(), emptySet())
        repo.finishChapter(fixture.saved("easy/2"), now + 120_000, emptySet(), emptySet())
        assertEquals("easy/3", repo.suggestedChapter(now + 180_000)?.chapter?.story?.id)
    }
}
