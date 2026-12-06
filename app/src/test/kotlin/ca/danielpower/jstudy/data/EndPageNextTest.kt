package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A chapter's end page and Home name the same next chapter (#828). */
@RunWith(RobolectricTestRunner::class)
class EndPageNextTest {
    private val fixture = RepositoryFixture(library = true)
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `the end page goes on to the next chapter of its story, then where Home goes`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertEquals("alpha/two", repo.nextAfter(now)?.chapter?.story?.id)

        repo.finishChapter(fixture.saved("alpha/two"), now, emptySet(), emptySet())
        assertNotNull(repo.nextAfter(now))
        assertEquals(repo.suggestedChapter(now)?.story?.id, repo.nextAfter(now)?.story?.id)
    }
}
