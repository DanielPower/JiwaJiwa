package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Dropping the side flag (#705) lets a side story's chapter bring in a lesson, as any chapter can. That may
 * open chapters sooner; none may close, and saved progress reads as before.
 */
@RunWith(RobolectricTestRunner::class)
class LibraryOpensTest {
    private val fixture = RepositoryFixture(library = true)
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    /** The same saved progress each time: Alpha 1 read, then まで's lesson and Beta 1. */
    private fun saved() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val one = fixture.saved("beta/one")
        repo.learnGrammar(fixture.topic("made"), now, before = one.id)
        repo.finishChapter(one, now + 1, emptySet(), emptySet())
    }

    private fun open() = repo.storyPath().flatMap { it.chapters }.filter { it.ready }.map { it.chapter.story.id }.toSet()

    @Test
    fun `every chapter open before the side flag went is open after it`() {
        saved()
        val open = open()
        // Open with this progress on main before #705 (c8da165d), when Gamma was a side story: this test run there.
        val before = setOf("alpha/one", "alpha/two", "beta/one", "beta/three", "gamma/two")
        // Except a chapter waiting for an earlier one in its story: they come in order now (#800).
        val inOrder = repo.storyPath().flatMap { it.chapters }.filter { it.waitsFor != 0 }.map { it.chapter.story.id }.toSet()
        assertEquals(setOf("beta/three", "gamma/two"), inOrder)
        assertTrue("closed: ${before - open - inOrder}", open.containsAll(before - inOrder))
        // Gamma 1 opens sooner: it misses only だけ now, and brings that in itself, its lesson first. Beta 2 waits on
        // しか's gate, which nothing here could reach, so it opens anyway rather than leave Beta stuck (#800).
        assertEquals(before - inOrder + "gamma/one" + "beta/two", open)
        assertTrue(fixture.entry("beta/two").unstuck)
        assertEquals("dake", fixture.entry("gamma/one").gap.lesson)
    }

    @Test
    fun `saved progress keeps its rows and reads the same`() {
        saved()
        val rows = fixture.dump()
        assertEquals(setOf("alpha/one", "beta/one"), repo.storyPath().flatMap { it.chapters }.filter { it.read }.map { it.chapter.story.id }.toSet())
        // Building the path again writes nothing: no row is added, dropped or rewritten.
        repo.storyPath()
        assertEquals(rows, fixture.dump())
    }
}
