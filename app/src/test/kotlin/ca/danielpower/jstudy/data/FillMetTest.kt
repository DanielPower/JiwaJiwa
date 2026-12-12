package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FillStatus
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.StartSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A word the reading level filled in meets the stories (#793): it stays the fill's while a chapter only
 * uses it, and becomes an ordinary card, with its English → Japanese card, when you look it up or the
 * chapter brings it in. Answered Right first, it's known and out of reviews until then. Raising the
 * level never takes over a story word.
 */
@RunWith(RobolectricTestRunner::class)
class FillMetTest {
    // Most tests here fill in at N4, so the N5 words they read are at mastery 70, where an English → Japanese card
    // unlocks (#1820); the level's own words, at 50, wait until a review takes them there.
    private val fixture = RepositoryFixture(library = true)
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val tomorrow get() = repo.clock().startOf(repo.clock().dayOf(now) + 1)

    private fun recognition(wordId: Long) =
        store.cards("word_id = ? AND direction = ?", arrayOf(wordId.toString(), Direction.RECOGNITION.value.toString()), "id").single()

    /** Whether [wordId]'s Japanese → English card is the fill's first review, held to the daily budget. */
    private fun inFill(wordId: Long) =
        store.count("SELECT COUNT(*) FROM card WHERE word_id = ? AND ${ProgressStore.FILL_FIRST}", wordId) > 0

    /** The words of every card a session at [at] would show. */
    private fun sessionWords(at: Long): List<Long> {
        val session = repo.session(at)
        return generateSequence { session.next(at)?.also { session.drop(it.id) } }.map { it.wordId }.toList()
    }

    private fun production(wordId: Long) =
        store.count("SELECT COUNT(*) FROM card WHERE word_id = ? AND direction = ?", wordId, Direction.PRODUCTION.value)

    @Test
    fun `a chapter that brings filled words in makes them ordinary cards, looked up or not`() {
        repo.setReadLevel(4, now - 2 * day)
        // Alpha 1 is the first chapter with 猫 (101), 犬 (102) and 見る (103), all filled in two days ago.
        for (id in 101L..103L) assertTrue(inFill(id))

        repo.finishChapter(fixture.saved("alpha/one"), now, lookedUp = setOf(102L), forgotten = emptySet())

        for (id in 101L..103L) {
            assertEquals("$id", FillStatus.ORDINARY, store.fillStatus(id))
            // Its first review, not answered yet, still waits on the daily budget.
            assertTrue("$id", inFill(id))
            assertEquals("$id gets its English → Japanese card", 1, production(id))
        }
        // 犬, looked up, has its review by tomorrow.
        assertTrue(recognition(102).dueAt <= tomorrow)
        // A word the chapter doesn't use stays in the fill.
        assertTrue(inFill(104))
        assertEquals(0, production(104))
    }

    @Test
    fun `a chapter that only uses filled words leaves them in the fill, unless looked up`() {
        repo.setReadLevel(4, now - 2 * day)
        val before = recognition(101)
        // Gamma 2 uses 猫, 犬 and 見る, which Alpha 1 brings in.
        repo.finishChapter(fixture.saved("gamma/two"), now, lookedUp = setOf(102L), forgotten = emptySet())

        for (id in listOf(101L, 103L)) {
            assertNull("$id", store.fillStatus(id))
            assertTrue("$id", inFill(id))
            assertEquals("$id has no English → Japanese card", 0, production(id))
        }
        // Read without a look-up, its first review still counts the read, and still waits on the budget.
        assertEquals(1, recognition(101).reps)
        assertTrue(recognition(101).dueAt >= before.dueAt)
        assertEquals(FillStatus.ORDINARY, store.fillStatus(102))
        assertTrue(recognition(102).dueAt <= tomorrow)
        assertEquals(1, production(102))
    }

    @Test
    fun `a filled word's English to Japanese card waits until the fill's first reviews are in`() {
        repo.setReadLevel(4, now - 2 * day)
        repo.finishChapter(fixture.saved("alpha/one"), now, lookedUp = emptySet(), forgotten = emptySet())
        assertEquals(3, store.count("SELECT COUNT(*) FROM card WHERE direction = ?", Direction.PRODUCTION.value))
        // Every first review is far off or held back: no English → Japanese card joins reviews yet.
        val later = now + 200 * day
        assertTrue(repo.session(later).newRemaining == 0)
        // Once each first review is answered, they come in.
        for (c in store.cards("direction = ? AND start_source = ?", arrayOf(Direction.RECOGNITION.value.toString(), StartSource.LEVEL.value.toString()), "id")) {
            repo.answer(c, correct = true, now = later)
        }
        assertEquals(0, store.count("SELECT COUNT(*) FROM card WHERE ${ProgressStore.FILL_FIRST}"))
        assertEquals(3, repo.session(later + day).newRemaining)
        // Answered as ordinary cards, Alpha 1's words stay in reviews; the rest are known and out.
        assertEquals(FillStatus.ORDINARY, store.fillStatus(101))
        assertEquals(FillStatus.KNOWN, store.fillStatus(104))
    }

    @Test
    fun `a filled word answered right first leaves reviews until you look it up`() {
        repo.setReadLevel(4, now - 2 * day)
        val (right, undo) = repo.answer(recognition(101), correct = true, now = now)
        assertEquals(FillStatus.KNOWN, store.fillStatus(101))
        assertEquals(0, production(101))
        // Undone, it's the fill's again.
        repo.undo(undo)
        assertNull(store.fillStatus(101))
        repo.answer(recognition(101), correct = true, now = now)

        // Long past the day it would have been due, it's in no review.
        val later = right.card.dueAt + 30 * day
        for (d in listOf(now + day, right.card.dueAt + day, later)) assertTrue(101L !in sessionWords(d))
        // A chapter that only uses it leaves it known; looked up, it's an ordinary card again, due tomorrow.
        repo.finishChapter(fixture.saved("gamma/two"), now + day, lookedUp = emptySet(), forgotten = emptySet())
        assertEquals(FillStatus.KNOWN, store.fillStatus(101))
        repo.finishChapter(fixture.saved("gamma/two"), now + day, lookedUp = setOf(101L), forgotten = emptySet())
        assertEquals(FillStatus.ORDINARY, store.fillStatus(101))
        assertTrue(recognition(101).dueAt <= repo.clock().startOf(repo.clock().dayOf(now) + 2))
        assertEquals(1, production(101))
    }

    @Test
    fun `a filled word missed first is an ordinary card`() {
        repo.setReadLevel(5, now - 2 * day)
        repo.answer(recognition(101), correct = false, now = now)
        assertEquals(FillStatus.ORDINARY, store.fillStatus(101))
        assertEquals(CardState.RELEARNING, recognition(101).state)
        // Raising the level later leaves it on its own schedule.
        val before = recognition(101)
        repo.setReadLevel(4, now + day)
        assertEquals(before, recognition(101))
    }

    @Test
    fun `raising the level never takes over a word a story started`() {
        val reviewer = Reviewer(Fsrs(), repo.clock())
        store.transaction { db ->
            val id = store.insertNewCard(db, 104, Direction.RECOGNITION, 0)
            store.updateCard(db, reviewer.introduce(store.card(id)!!, now - 3 * day))
        }
        val before = recognition(104)

        repo.setReadLevel(5, now)

        assertEquals(before, recognition(104))
        assertEquals(CardState.LEARNING, recognition(104).state)
        assertEquals(StartSource.STORY, recognition(104).startSource)
        // The level's other words are filled in as usual.
        assertEquals(StartSource.LEVEL, recognition(105).startSource)
    }
}
