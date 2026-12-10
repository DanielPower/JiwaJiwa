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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class WordGraphTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var store: ProgressStore
    private lateinit var graph: WordGraph
    private val active = sortedSetOf<Long>()
    private val file get() = File(context.noBackupFilesDir, "word_graph")

    @Before
    fun open() {
        context.deleteDatabase(ProgressStore.NAME)
        file.delete()
        store = ProgressStore(context)
        graph = WordGraph(store, file)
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
        assertEquals(graph.replay(started, active.minOrNull(), today), kept)
        return kept
    }

    /** The graph a cold start draws for [today] from what [graph] saved, after checking it's the one a full replay gives. */
    private fun coldStart(today: Long, fullReplays: Int): WordGraph.Graph {
        graph.save()
        val cold = WordGraph(store, file)
        val started = store.startedWords()
        val drawn = cold.of(started, active, today)
        assertEquals(cold.replay(started, active.minOrNull(), today), drawn)
        assertEquals(fullReplays, cold.fullReplays)
        return drawn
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
    fun `the graph starts at the first study day, not a week before it`() {
        log(1, day = 100, before = 0, after = 20)
        assertEquals(listOf(100L), shown(100).days.map { it.day })
        assertEquals(listOf(100L, 101L), shown(101).days.map { it.day })
    }

    @Test
    fun `a day of study with no words yet starts the graph too`() {
        active += 98L
        log(1, day = 100, before = 0, after = 20)
        assertEquals(98L, shown(100).days.first().day)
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

    @Test
    fun `a cold start carries on from the saved replay with the rows logged since`() {
        history()
        shown(110)
        graph.save()
        log(3, day = 110, before = 50, after = 75)
        log(4, day = 110, before = 0, after = 10)
        log(1, day = 110, before = 45, after = 30)
        assertEquals(4, coldStart(110, fullReplays = 0).days.last().seen)
        // And again from what that one saved.
        log(4, day = 110, before = 10, after = 45)
        coldStart(110, fullReplays = 0)
    }

    @Test
    fun `a cold start on a new study day carries on`() {
        history()
        shown(110)
        graph.save()
        log(2, day = 111, before = 75, after = 40)
        log(5, day = 112, before = 0, after = 45)
        assertEquals(112L, coldStart(112, fullReplays = 0).days.last().day)
    }

    @Test
    fun `a cold start after an undo replays the whole log`() {
        history()
        val id = log(1, day = 110, before = 45, after = 80)
        shown(110)
        graph.save()
        store.transaction { db ->
            store.deleteLog(db, id)
            store.saveProgress(db, WordProgress(1, 45))
        }
        // Answered again, the log's count is back where it was.
        log(2, day = 110, before = 75, after = 80)
        coldStart(110, fullReplays = 1)
    }

    @Test
    fun `a cold start after a word is reset replays the whole log`() {
        history()
        shown(110)
        graph.save()
        store.transaction { db -> store.deleteWord(db, 2) }
        coldStart(110, fullReplays = 1)
    }

    @Test
    fun `a cold start after a restore or reset replays the whole log`() {
        history()
        shown(110)
        graph.save()
        val saved = file.readBytes()
        store.close()
        context.deleteDatabase(ProgressStore.NAME)
        graph.forget()
        active.clear()
        log(1, day = 105, before = 0, after = 75)
        log(2, day = 106, before = 0, after = 45)
        log(1, day = 107, before = 75, after = 80)
        log(3, day = 108, before = 0, after = 10)
        log(2, day = 109, before = 45, after = 80)
        coldStart(110, fullReplays = 1)
        // Even with the old save still there: the same count and last id, but not the same last row.
        file.writeBytes(saved)
        val cold = WordGraph(store, file)
        val started = store.startedWords()
        assertEquals(cold.replay(started, active.minOrNull(), 110), cold.of(started, active, 110))
        assertEquals(1, cold.fullReplays)
    }

    @Test
    fun `a damaged save is replayed in full`() {
        history()
        shown(110)
        graph.save()
        file.writeBytes(file.readBytes().copyOf(40))
        val cold = WordGraph(store, file)
        val started = store.startedWords()
        assertEquals(cold.replay(started, active.minOrNull(), 110), cold.of(started, active, 110))
        assertEquals(1, cold.fullReplays)
    }

    @Test
    fun `a save in another format is replayed in full`() {
        history()
        shown(110)
        graph.save()
        // A save from before the replay's rules or the mastery thresholds changed: the same rows under another header.
        val bytes = file.readBytes()
        java.nio.ByteBuffer.wrap(bytes).putInt(0, WordGraph.FORMAT + 1)
        file.writeBytes(bytes)
        val cold = WordGraph(store, file)
        val started = store.startedWords()
        assertEquals(cold.replay(started, active.minOrNull(), 110), cold.of(started, active, 110))
        assertEquals(1, cold.fullReplays)
        // Saved again in its own format, the next cold start carries on.
        cold.save()
        val again = WordGraph(store, file)
        again.of(started, active, 110)
        assertEquals(0, again.fullReplays)
    }

    @Test
    fun `a cold start after a row is deleted from the middle of the log replays the whole log`() {
        history()
        val middle = log(1, day = 105, before = 45, after = 60)
        log(2, day = 106, before = 75, after = 80)
        shown(110)
        graph.save()
        store.transaction { db -> store.deleteLog(db, middle) }
        // One more row brings the count back level, with a new last row.
        log(3, day = 110, before = 50, after = 55)
        coldStart(110, fullReplays = 1)
    }

    @Test
    fun `a cold start after a word moves to another dictionary entry replays the whole log`() {
        history()
        shown(110)
        graph.save()
        // An update that moves word 2: opening the store re-keys its card, and so its history.
        store.close()
        store = ProgressStore(context, listOf(2L to 20L))
        graph = WordGraph(store, file)
        coldStart(110, fullReplays = 1)
        assertEquals(setOf(1L, 3L, 20L), store.startedWords().map { it.wordId }.toSet())
    }

    @Test
    fun `a save that fails leaves no half-written file`() {
        history()
        shown(110)
        // A folder in the save's place, so the finished file can't be moved there.
        File(file, "in the way").mkdirs()
        graph.save()
        assertFalse(File(file.path + ".new").exists())
        file.deleteRecursively()
    }
}
