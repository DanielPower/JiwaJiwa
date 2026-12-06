package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun `when its story has no next chapter, the end page goes where Home goes`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val (after, other) = repo.nextAfter(fixture.entry("alpha/one"), now)
        assertEquals("alpha/two", after?.chapter?.story?.id)
        assertNull(other)

        repo.finishChapter(fixture.saved("alpha/two"), now, emptySet(), emptySet())
        val (none, elsewhere) = repo.nextAfter(fixture.entry("alpha/two"), now)
        assertNull(none)
        assertNotNull(elsewhere)
        assertEquals(repo.suggestedChapter(now)?.chapter?.story?.id, elsewhere?.chapter?.story?.id)
    }
}
