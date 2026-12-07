package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.data.RepositoryFixture
import ca.danielpower.jstudy.data.suggestOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Stories set in the foundation that wait on the chapter they carry on from ([SeriesEntry.waitsOnScene], #711, #1183),
 * from the path as the app builds it: offered nowhere until that chapter is read, though open by their words. Here the
 * fixture's eight shelf stories, set in the foundation from Alpha 1 and made of its words.
 */
@RunWith(RobolectricTestRunner::class)
class SceneWaitsTest {
    private val fixture = RepositoryFixture(shelf = true, shelfFlag = "set_in_foundation")
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val shelves = (1..8).map { "lib$it" }.toSet()

    /** Every place a story is offered: Home's card, its "or" line and "or New story", Nothing new, Home's order and Read's library. */
    private fun offered(): Set<String> {
        val path = repo.storyPath()
        val d = repo.dashboard(now)
        val next = d.next
        val card = when (next) {
            is NextUp.Read -> listOfNotNull(next.chapter.item, next.orRead?.item)
            is NextUp.Review -> listOfNotNull(next.orRead?.item)
            else -> emptyList()
        }.map { it.series.id }
        val state = Screen.Stories(path, sceneWaits = repo.sceneWaitNotes(path))
        val library = readRows(state, false, false, LibraryView(open = setOf(LibraryFold.OPENS, LibraryFold.ALL)))
            .map { it.key }.filter { it.startsWith("library:") }.map { it.removePrefix("library:") }
        return (card + listOfNotNull(homeBranch(repo, d)?.series?.id) + repo.nothingNew(path).map { it.series.id } +
            suggestOrder(path, emptySet(), null).map { path[it].series.id } + library).toSet()
    }

    @Test
    fun `a story waiting on its scene is offered nowhere, though its words would open it`() {
        val path = repo.storyPath()
        assertEquals(shelves, path.filter { it.waitsOnScene }.map { it.series.id }.toSet())
        assertTrue(path.filter { it.waitsOnScene }.all { it.sceneWait == "alpha/one" })
        assertTrue(path.filter { it.series.id in shelves }.all { it.next != null })
        assertEquals(emptySet<String>(), offered() intersect shelves)
        // Read lists them under "Opens as you learn", each with its note.
        val state = Screen.Stories(path, sceneWaits = repo.sceneWaitNotes(path))
        val opens = readRows(state, false, false, LibraryView(open = setOf(LibraryFold.OPENS, LibraryFold.ALL)))
            .filterIsInstance<ReadRow.Locked>().filter { it.key.startsWith("opens:") }
        assertEquals(shelves, opens.map { it.entry.series.id }.toSet())
        assertTrue(opens.map { it.scene }.toString(), opens.all { it.scene?.startsWith("Opens after Alpha") == true })
    }

    @Test
    fun `read the chapter it carries on from and it's offered like any story`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        val path = repo.storyPath()
        assertFalse(path.any { it.waitsOnScene })
        assertTrue(offered().containsAll(shelves))
    }

    @Test
    fun `have the chapter it carries on from at your level and it's offered, though you never read it`() {
        // Alpha 1's words known from your level, so the path starts past it: at your level, not read.
        fixture.store.transaction { db ->
            for (word in listOf(101L, 102L, 103L)) {
                val id = fixture.store.insertNewCard(db, word, Direction.RECOGNITION, 0)
                fixture.store.updateCard(db, fixture.store.card(id)!!.copy(state = CardState.REVIEW, stability = 15.0, difficulty = 5.0, dueAt = now + 30 * day, startSource = StartSource.LEVEL))
            }
        }
        val alpha = fixture.entry("alpha/one")
        assertTrue(alpha.atLevel)
        assertFalse(alpha.read)
        assertFalse(repo.storyPath().any { it.waitsOnScene })
        assertTrue(offered().containsAll(shelves))
    }
}
