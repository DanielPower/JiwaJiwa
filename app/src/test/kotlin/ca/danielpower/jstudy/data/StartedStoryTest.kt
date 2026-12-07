package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.sceneWaits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Home's Waiting card and lastResort count a library story as yours by a chapter read or [ChapterEntry.keptOpen],
 * where sceneWaits asks [SeriesEntry.started] (#1183). They could disagree for a story kept open by its words alone
 * (#706): this pins that they don't, as such a story's first unread chapter is always open, even when a gated topic
 * holds it (Epsilon 1), so neither asks about it.
 */
@RunWith(RobolectricTestRunner::class)
class StartedStoryTest {
    private val fixture by lazy { RepositoryFixture(gatedLibrary = true) }
    private val repo get() = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    /** [words], of the gate's common words, started as reviews. */
    private fun started(words: List<Long>) = fixture.store.transaction { db ->
        words.forEach { word ->
            val id = fixture.store.insertNewCard(db, word, Direction.RECOGNITION, 0)
            fixture.store.updateCard(db, fixture.store.card(id)!!.copy(state = CardState.REVIEW, stability = 15.0, difficulty = 5.0, dueAt = now + 30 * day))
        }
    }

    private fun epsilon() = repo.storyPath().single { it.series.id == "epsilon" }

    /** The chapter Home's card names, whatever kind of card. */
    private fun named(next: NextUp<*>): Any? = when (next) {
        is NextUp.Read<*> -> next.chapter.item
        is NextUp.Waiting<*> -> next.chapter
        else -> null
    }

    @Test
    fun `a gated first chapter keeps the story from opening whole by its words`() {
        // Short of the gate by Alpha 1's three words, so reading it reaches the gate: so Epsilon isn't stuck for good either.
        started(RepositoryFixture.COMMON.drop(3))
        val e = epsilon()
        assertFalse(fixture.entry("epsilon/one").ready)
        assertFalse(fixture.entry("epsilon/one").unstuck)
        assertTrue(e.chapters.none { it.keptOpen })
        assertFalse(e.started)
        assertEquals(e.started, e.chapters.any { it.read || it.keptOpen })
        assertEquals("alpha/one", (named(repo.dashboard(now).next) as? ChapterEntry)?.chapter?.story?.id)
    }

    @Test
    fun `a story kept open by its words alone has its first chapter open`() {
        // Past the gate: Epsilon reads in order, so Epsilon 2 is kept open, though nothing of it has been opened.
        started(RepositoryFixture.COMMON)
        val e = epsilon()
        assertTrue(fixture.entry("epsilon/two").keptOpen)
        assertFalse(e.started)
        // The two meanings differ here, but the story's next chapter is open, so the Waiting card never names it
        // and lastResort, which only runs with every first chapter locked, never reaches it.
        assertEquals("epsilon/one", e.first?.chapter?.story?.id)
        assertTrue(e.first!!.ready)
        val next = repo.dashboard(now).next
        assertFalse("$next", next is NextUp.Waiting<*>)
    }

    @Test
    fun `a scene kept open by its words still waits for its scene, and Home never names it`() {
        // Epsilon set in the foundation, from Alpha 1, unread: kept open by its words, but waiting on its scene (#1183).
        val gated = RepositoryFixture(gatedLibrary = true, epsilonInFoundation = true)
        gated.store.transaction { db ->
            RepositoryFixture.COMMON.forEach { word ->
                val id = gated.store.insertNewCard(db, word, Direction.RECOGNITION, 0)
                gated.store.updateCard(db, gated.store.card(id)!!.copy(state = CardState.REVIEW, stability = 15.0, difficulty = 5.0, dueAt = now + 30 * day))
            }
        }
        val path = gated.repo.storyPath()
        val e = path.single { it.series.id == "epsilon" }
        assertTrue(gated.entry("epsilon/two").keptOpen)
        assertFalse(e.started)
        assertTrue("epsilon" in sceneWaits(path))
        // The Waiting card tries only suggestOrder's stories and lastResort only those not in sceneWaits, so neither
        // can name it; Home's card is Alpha 1, the chapter it waits on.
        assertFalse("epsilon" in suggestOrder(path, emptySet(), null).map { path[it].series.id })
        assertEquals("alpha/one", (named(gated.repo.dashboard(now).next) as? ChapterEntry)?.chapter?.story?.id)
    }
}
