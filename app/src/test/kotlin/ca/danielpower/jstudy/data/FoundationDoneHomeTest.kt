package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.StoryTotals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Finishing the foundation is said on its end page and once on Home after (#1486), counted from the learner's own record. */
@RunWith(RobolectricTestRunner::class)
class FoundationDoneHomeTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Test
    fun `Home says the foundation is done once, then gives way`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        assertNull(repo.dashboard(now).foundationDone)
        repo.markFoundationDone()
        assertEquals("You've read the whole beginner path: 0 chapters.", repo.dashboard(now).foundationDone?.line)
        repo.foundationNoteShown(now)
        assertNull(repo.dashboard(now).foundationDone)
        // Shown already, a second showing changes nothing.
        repo.foundationNoteShown(now)
        assertNull(repo.dashboard(now).foundationDone)
    }

    @Test
    fun `the Read tab says the foundation is done until Home has, and for the rest of that day`() {
        val repo = RepositoryFixture().repo
        assertNull(repo.foundationHeading(now))
        repo.markFoundationDone()
        assertEquals("Beginner stories done", repo.foundationHeading(now))
        // Not seen on Home yet, so it still stands days later.
        assertEquals("Beginner stories done", repo.foundationHeading(now + 3 * day))
        repo.foundationNoteShown(now + 3 * day)
        assertEquals("Beginner stories done", repo.foundationHeading(now + 3 * day))
        assertNull(repo.foundationHeading(now + 4 * day))
        // A later visit to Home doesn't bring it back.
        repo.foundationNoteShown(now + 4 * day)
        assertNull(repo.foundationHeading(now + 4 * day))
    }

    @Test
    fun `the foundation's totals are the chapters read and the words they started`() {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        for (id in listOf("alpha/one", "alpha/two")) repo.finishChapter(fixture.saved(id), now, emptySet(), emptySet())
        val done = repo.foundationDone(repo.storyPath())
        // 猫 犬 見る, then 本 水 山; Beta's chapters, unread, add nothing.
        assertEquals(StoryTotals(2, 0, words = 6), done.totals)
        // The fixture has no core story, so only the Library is next.
        assertNull(done.next)
    }
}
