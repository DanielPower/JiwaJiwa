package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.NextUp
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home always shows the main line as one of its two picks (#952): a library story you only looked into waits on
 * the "or" line, one you read last leads with the main line under it, and reading on brings the main line back.
 */
@RunWith(RobolectricTestRunner::class)
class LibraryPeekTest {
    private val fixture = RepositoryFixture(assumes = true)
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun read(vararg ids: String) = ids.forEachIndexed { i, id -> repo.finishChapter(fixture.saved(id), now + i * 1000L, emptySet(), emptySet()) }

    // The next morning, before any reading: once a chapter is read today the words it started lead as reviews (#1714).
    private fun card() = repo.dashboard(now + day).next as NextUp.Read

    private fun NextUp.Read<ca.danielpower.jstudy.core.ChapterEntry>.lead() = chapter.item.chapter.story.id
    private fun NextUp.Read<ca.danielpower.jstudy.core.ChapterEntry>.or() = orRead?.item?.chapter?.story?.id

    @Test
    fun `a library chapter opened and left doesn't take over Home, it waits on the or line`() {
        read("alpha/one", "alpha/two")
        repo.saveReaderPlace(ReaderPlace(fixture.saved("delta/one").id, 2, 11, null))
        val card = card()
        assertEquals("beta/one", card.lead())
        assertEquals("delta/one", card.or())
        // Read and the end page go by the same pick.
        assertEquals("beta/one", repo.suggestedChapter(now)?.chapter?.story?.id)
        assertEquals("beta/one", repo.nextAfter(now)?.chapter?.story?.id)
    }

    @Test
    fun `a library story read last leads, with the main line under it, until you read something else`() {
        read("alpha/one", "alpha/two", "delta/one")
        val card = card()
        assertEquals("delta/two", card.lead())
        assertEquals("beta/one", card.or())
        assertEquals("delta/two", repo.nextAfter(now)?.chapter?.story?.id)
    }

    @Test
    fun `back on the main line, the library story you'd been reading is on the or line`() {
        read("alpha/one", "alpha/two", "delta/one")
        // Beta 1 opened and left part way: the main line leads again.
        repo.saveReaderPlace(ReaderPlace(fixture.saved("beta/one").id, 0, 3, null))
        val card = card()
        assertEquals("beta/one", card.lead())
        assertEquals("delta/two", card.or())
    }

    @Test
    fun `a main-line chapter left part way still leads`() {
        read("alpha/one")
        repo.saveReaderPlace(ReaderPlace(fixture.saved("alpha/two").id, 1, 3, null))
        assertEquals("alpha/two", card().lead())
    }
}
