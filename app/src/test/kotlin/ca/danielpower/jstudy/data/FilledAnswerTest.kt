package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FillStatus
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.WordProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A level-filled word answered right the first time is known for about a month (#539), through the repository. */
@RunWith(RobolectricTestRunner::class)
class FilledAnswerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = Repository.get(context)
    private val store = repo.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    @Before
    fun fresh() = repo.resetAll()

    private fun card(id: Long) = store.card(id)!!

    /** A word the reading level filled in at mastery 50, first due tomorrow; its card id. */
    private fun filled(wordId: Long): Long {
        val reviewer = Reviewer(Fsrs(), repo.clock())
        return store.transaction { db ->
            val id = store.insertNewCard(db, wordId, Direction.RECOGNITION, 0)
            val known = reviewer.markKnownFor(card(id), WordProgress(wordId), 15, 1, now - day)
            store.updateCard(db, known.card)
            store.saveProgress(db, known.progress)
            id
        }
    }

    private fun production(wordId: Long): Card {
        val id = store.transaction { db -> store.insertNewCard(db, wordId, Direction.PRODUCTION, 0) }
        return card(id)
    }

    private fun daysOut(card: Card): Long = repo.clock().dayOf(card.dueAt) - repo.clock().dayOf(now)

    @Test
    fun undoingTheFirstRightAnswerPutsTheFilledWordBackAsItWas() {
        val id = filled(7)
        val before = card(id)
        val (right, undo) = repo.answer(before, correct = true, now = now)
        assertEquals(Reviewer.KNOWN_STABILITY, card(id).stability)
        assertTrue(daysOut(card(id)) in 29L..58L)
        // Known: out of reviews, with no English → Japanese card (#793).
        assertTrue(!right.unlockedProduction)
        assertEquals(FillStatus.KNOWN, store.fillStatus(7))

        repo.undo(undo)
        assertEquals(before, card(id))
        assertNull(store.fillStatus(7))
        assertEquals(50, repo.progress(7).mastery)
        assertEquals(0, store.count("SELECT COUNT(*) FROM card WHERE word_id = 7 AND direction = ?", Direction.PRODUCTION.value))

        // Answered again, Wrong this time: back on the usual schedule.
        repo.answer(before, correct = false, now = now)
        assertEquals(CardState.RELEARNING, card(id).state)
        assertEquals(1, card(id).lapses)
    }

    @Test
    fun aFilledWordsEnglishToJapaneseCardClimbsTheUsualWay() {
        // Only an ordinary card has one (#793), so it never jumps to a month.
        filled(7)
        val (right, _) = repo.answer(production(7), correct = true, now = now)
        assertEquals(CardState.LEARNING, right.card.state)
        assertEquals(StartSource.STORY, right.card.startSource)
    }

    @Test
    fun undoingAnEnglishToJapaneseAnswerPutsTheCardBackAsNew() {
        filled(7)
        val before = production(7)
        val (_, undo) = repo.answer(before, correct = true, now = now)
        repo.undo(undo)
        assertEquals(before, card(before.id))
        val (wrong, _) = repo.answer(before, correct = false, now = now)
        assertEquals(CardState.LEARNING, wrong.card.state)
    }

    @Test
    fun aFilledWordMissedInJapaneseToEnglishGetsNoJumpInEnglishToJapanese() {
        val id = filled(7)
        repo.answer(card(id), correct = false, now = now)
        assertEquals(1, card(id).lapses)
        val (answer, _) = repo.answer(production(7), correct = true, now = now + 3_600_000L)
        assertEquals(CardState.LEARNING, answer.card.state)
    }

    @Test
    fun aStoryWordsCardsClimbTheUsualWay() {
        val id = store.transaction { db -> store.insertNewCard(db, 8, Direction.RECOGNITION, 0) }
        repo.answer(card(id), correct = true, now = now)
        assertEquals(CardState.LEARNING, card(id).state)
        assertNull(card(id).stability?.takeIf { it >= Reviewer.KNOWN_STABILITY })

        val (answer, _) = repo.answer(production(8), correct = true, now = now)
        assertEquals(CardState.LEARNING, answer.card.state)
    }
}
