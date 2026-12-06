package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A library story opens whole for a learner who could read it all in order, its assumed words they lack
 * counted as new (#706), and stays open once started. That only adds: every chapter open before is open after.
 */
@RunWith(RobolectricTestRunner::class)
class LibraryOpeningTest {
    private val fixture = RepositoryFixture(assumes = true)
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun read(vararg ids: String) = ids.forEachIndexed { i, id -> repo.finishChapter(fixture.saved(id), now + i, emptySet(), emptySet()) }

    private fun open() = repo.storyPath().flatMap { it.chapters }.filter { it.ready && !it.read }.map { it.chapter.story.id }.toSet()

    private fun delta() = repo.storyPath().single { it.series.id == "delta" }

    @Test
    fun `a learner who knows the words it assumes gets the whole story`() {
        read("alpha/one", "alpha/two")
        // Delta 2 alone has 4 new words, one over its allowance, but read after Delta 1 it has 2.
        assertEquals(4, fixture.entry("delta/two").gap.words.size)
        // Open before #706: Delta 1 by its own words. Delta 2 is the one this opens, once Delta 1 is read (#800).
        assertTrue(fixture.entry("delta/two").keptOpen)
        assertEquals(1, fixture.entry("delta/two").waitsFor)
        assertEquals(setOf("beta/one", "delta/one"), open())
        assertTrue(delta().shown)
        assertEquals("delta/one", delta().next?.chapter?.story?.id)
    }

    @Test
    fun `a learner missing many of the words it assumes doesn't get it`() {
        read("alpha/one")
        assertFalse(fixture.entry("delta/one").ready)
        assertFalse(fixture.entry("delta/two").ready)
        assertFalse(delta().shown)
        assertEquals(null, delta().next)
    }

    @Test
    fun `a story you've started stays open whatever its words say`() {
        read("alpha/one", "alpha/two", "delta/one")
        // Forgetting what Delta 1 taught would lock Delta 2 by its words; the story is started, so it stays open.
        repo.reset(110)
        repo.reset(107)
        assertEquals(4, fixture.entry("delta/two").gap.words.size)
        assertTrue(fixture.entry("delta/two").ready)
        assertEquals("delta/two", delta().next?.chapter?.story?.id)
    }

    @Test
    fun `a story you left part way opens whole`() {
        read("alpha/one")
        repo.saveReaderPlace(ReaderPlace(fixture.saved("delta/one").id, 0, 1, null))
        // Delta 2 is open too, after Delta 1 (#800).
        assertEquals(setOf("alpha/two", "beta/one", "delta/one"), open())
        assertTrue(fixture.entry("delta/two").keptOpen)
    }

    @Test
    fun `every chapter open before is open after`() {
        // Each saved state, with the chapters open there on main before #706 (9880d8e6): this test run there.
        val states = listOf(
            emptyList<String>() to setOf("alpha/one", "beta/one"),
            listOf("alpha/one") to setOf("alpha/two", "beta/one"),
            listOf("alpha/one", "alpha/two") to setOf("beta/one", "delta/one"),
            listOf("alpha/one", "alpha/two", "beta/one") to setOf("delta/one", "delta/two"),
            listOf("alpha/one", "alpha/two", "delta/one") to setOf("beta/one", "delta/two"),
        )
        for ((saved, before) in states) {
            val f = RepositoryFixture(assumes = true)
            saved.forEachIndexed { i, id -> f.repo.finishChapter(f.saved(id), now + i, emptySet(), emptySet()) }
            val chapters = f.repo.storyPath().flatMap { it.chapters }
            val open = chapters.filter { it.ready && !it.read }.map { it.chapter.story.id }.toSet()
            // Except a chapter waiting for an earlier one in its story: they come in order now (#800).
            val inOrder = chapters.filter { it.waitsFor != 0 }.map { it.chapter.story.id }.toSet()
            assertTrue("$saved closed: ${before - open - inOrder}", open.containsAll(before - inOrder))
        }
    }
}
