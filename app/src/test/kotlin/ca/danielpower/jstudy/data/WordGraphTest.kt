package ca.danielpower.jstudy.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.ReviewLog
import ca.danielpower.jstudy.core.StartSource
import ca.danielpower.jstudy.core.WordProgress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WordGraphTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var store: ProgressStore
    private lateinit var graph: WordGraph
    private val active = sortedSetOf<Long>()

    @Before
    fun open() {
        context.deleteDatabase(ProgressStore.NAME)
        store = ProgressStore(context)
        graph = WordGraph(store)
    }

    @After
    fun close() {
        store.close()
    }

    /** A recognition answer (or read, or mark) for [word] on [day], taking mastery from [before] to [after]; returns the log id. */
    private fun log(word: Long, day: Long, before: Int, after: Int, kind: LogKind = LogKind.ANSWER, source: StartSource = StartSource.STORY): Long =
        store.transaction { db ->
            store.insertNewCard(db, word, Direction.RECOGNITION, word)
            val card = store.cards("word_id = ? AND direction = ?", arrayOf(word.toString(), Direction.RECOGNITION.value.toString()), "id").first()
            if (card.state == CardState.NEW) {
                store.updateCard(db, card.copy(state = CardState.REVIEW, stability = 10.0, difficulty = 5.0, introducedDay = day, startSource = source))
            }
            store.saveProgress(db, WordProgress(word, after))
            active += day
            store.insertLog(
                db,
                ReviewLog(
                    cardId = card.id, reviewedAt = day * 86_400_000L, day = day, correct = after >= before,
                    stateBefore = CardState.REVIEW, stateAfter = CardState.REVIEW, elapsedDays = 1,
                    stabilityAfter = 10.0, difficultyAfter = 5.0, dueAt = 0, masteryBefore = before, masteryAfter = after, kind = kind,
                ),
            )
        }

    /** The kept graph for [today], after checking it's the one a full replay gives. */
    private fun shown(today: Long): WordGraph.Graph {
        val started = store.startedWords()
        val kept = graph.of(started, active, today)
        assertEquals(WordGraph(store).of(started, active, today), kept)
        assertEquals(graph.replay(started, active.minOrNull(), today), kept)
        return kept
    }

    private fun history() {
        log(1, day = 100, before = 0, after = 20)
        log(1, day = 103, before = 20, after = 45)
        log(2, day = 101, before = 0, after = 30)
        log(3, day = 90, before = 0, after = 50, kind = LogKind.KNOWN, source = StartSource.LEVEL)
        log(2, day = 104, before = 30, after = 75, kind = LogKind.READ)
    }

    @Test
    fun `the same day with nothing new keeps the same graph`() {
        history()
        val first = shown(110)
        assertSame(first, shown(110))
    }

    @Test
    fun `new answers show on the graph`() {
        history()
        val before = shown(110)
        log(3, day = 110, before = 50, after = 75)
        log(4, day = 110, before = 0, after = 10)
        val after = shown(110)
        assertNotEquals(before, after)
        assertEquals(4, after.days.last().seen)
    }

    @Test
    fun `a new study day extends the graph`() {
        history()
        val before = shown(110)
        val after = shown(111)
        assertEquals(before.days.size + 1, after.days.size)
        assertEquals(111L, after.days.last().day)
    }

    @Test
    fun `an undone answer leaves the graph`() {
        history()
        val id = log(1, day = 110, before = 45, after = 80)
        val answered = shown(110)
        store.transaction { db ->
            store.deleteLog(db, id)
            store.saveProgress(db, WordProgress(1, 45))
        }
        val undone = shown(110)
        assertNotEquals(answered, undone)
        // Answered again after the undo, the log's count is back where it was, but its last id isn't.
        log(1, day = 110, before = 45, after = 60)
        shown(110)
    }

    @Test
    fun `resetting a word takes it off the graph`() {
        history()
        val before = shown(110)
        store.transaction { db -> store.deleteWord(db, 2) }
        val after = shown(110)
        assertEquals(before.days.last().seen - 1, after.days.last().seen)
    }

    @Test
    fun `a reopened database is replayed`() {
        history()
        shown(110)
        // A restore or reset reopens the database; a restored log can have the same count and last id.
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        active.clear()
        log(1, day = 105, before = 0, after = 75)
        log(2, day = 106, before = 0, after = 45)
        log(1, day = 107, before = 75, after = 80)
        log(3, day = 108, before = 0, after = 10)
        log(2, day = 109, before = 45, after = 80)
        shown(110)
    }
}
