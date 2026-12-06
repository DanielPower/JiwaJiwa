package ca.danielpower.jstudy.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Where the path starts as the app works it out (#707): the foundation and core set it, a library story listed
 * among them never folds, and Home's start ([Dashboard.start]) agrees with what the path folds.
 */
@RunWith(RobolectricTestRunner::class)
class PathStartTest {
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun check(fixture: RepositoryFixture) {
        val path = fixture.repo.storyPath()
        val start = fixture.repo.dashboard(now).start
        for ((i, e) in path.withIndex()) for ((j, c) in e.chapters.withIndex()) {
            assertEquals("${c.chapter.story.id} folded", c.atLevel, start.before(i, j))
        }
        assertFalse(path.single { it.series.id == "gamma" }.chapters.any { it.atLevel })
    }

    @Test
    fun `an N5 learner's start folds the foundation they know, never the library story listed in it`() {
        val fixture = RepositoryFixture(library = true, libraryBetween = true)
        fixture.repo.setReadLevel(5, now)
        val path = fixture.repo.storyPath()
        assertEquals(listOf("alpha", "gamma", "beta"), path.map { it.series.id })
        // Beta 2 brings in しか, an N4 topic: the start. Gamma, listed before it, keeps every chapter.
        assertEquals(listOf("alpha/one", "alpha/two", "beta/one"), path.flatMap { it.chapters }.filter { it.atLevel }.map { it.chapter.story.id })
        check(fixture)
    }

    @Test
    fun `with no level nothing folds`() {
        check(RepositoryFixture(library = true, libraryBetween = true))
    }
}
