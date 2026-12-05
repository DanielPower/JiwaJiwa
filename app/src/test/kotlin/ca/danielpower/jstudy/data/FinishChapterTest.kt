package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.WordProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Finishing a chapter through the repository (#661): what it saves, and what it opens next. */
@RunWith(RobolectricTestRunner::class)
class FinishChapterTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun recognition(wordId: Long) =
        store.cards("word_id = ? AND direction = ?", arrayOf(wordId.toString(), Direction.RECOGNITION.value.toString()), "id").singleOrNull()

    private fun logs(wordId: Long, kind: LogKind) = store.count(
        "SELECT COUNT(*) FROM review_log l JOIN card c ON c.id = l.card_id WHERE c.word_id = ? AND l.kind = ?",
        wordId, kind.value,
    )

    /**
     * A word known from before, in review and due a day ago; its card id. Made after the path is first
     * saved, which spreads out level-filled cards once ([ProgressStore.respreadLevelFill]).
     */
    private fun dueReview(wordId: Long): Long {
        val reviewer = Reviewer(Fsrs(), repo.clock())
        return store.transaction { db ->
            val id = store.insertNewCard(db, wordId, Direction.RECOGNITION, 0)
            val known = reviewer.markKnownFor(store.card(id)!!, WordProgress(wordId), 15, 1, now - 20 * day)
            store.updateCard(db, known.card.copy(dueAt = now - day))
            store.saveProgress(db, known.progress)
            id
        }
    }

    @Test
    fun `finishing a chapter marks it read and starts its words`() {
        val one = fixture.saved("alpha/one")
        val started = repo.finishChapter(one, now, emptySet(), emptySet())

        assertEquals(listOf(101L, 102L, 103L), started)
        assertEquals(now, store.story(one.id)!!.readAt)
        for (id in started) assertTrue(recognition(id)!!.state != CardState.NEW)
        // A word the chapter doesn't have isn't touched.
        assertNull(recognition(104))
    }

    @Test
    fun `after finishing the first chapter the second opens`() {
        assertTrue(fixture.entry("alpha/one").ready)
        assertFalse(fixture.entry("alpha/two").ready)
        assertEquals(5, fixture.entry("alpha/two").gap.words.size)

        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())

        val two = fixture.entry("alpha/two")
        assertTrue(two.ready)
        assertEquals(listOf(104L, 105L, 106L), two.gap.words.map { it.wordId })
        assertTrue(fixture.entry("alpha/one").read)
    }

    @Test
    fun `finishing the same chapter again changes nothing`() {
        val one = fixture.saved("alpha/one")
        repo.finishChapter(one, now, emptySet(), emptySet())
        val after = fixture.dump()

        assertEquals(emptyList<Long>(), repo.finishChapter(one, now, emptySet(), emptySet()))
        assertEquals(after, fixture.dump())
    }

    @Test
    fun `reading it again later starts nothing new and keeps each word's one card`() {
        val one = fixture.saved("alpha/one")
        repo.finishChapter(one, now, emptySet(), emptySet())
        val cards = store.count("SELECT COUNT(*) FROM card")

        assertEquals(emptyList<Long>(), repo.finishChapter(one, now + 3 * day, emptySet(), emptySet()))
        assertEquals(cards, store.count("SELECT COUNT(*) FROM card"))
        assertEquals(now + 3 * day, store.story(one.id)!!.readAt)
    }

    @Test
    fun `finishing clears the place you left the chapter at`() {
        val one = fixture.saved("alpha/one")
        repo.saveReaderPlace(ReaderPlace(one.id, 1, 3, 0 to 2))
        repo.finishChapter(one, now, emptySet(), emptySet())
        assertNull(repo.readerPlace())
    }

    @Test
    fun `finishing leaves the place in another chapter alone`() {
        val two = fixture.saved("alpha/two")
        repo.saveReaderPlace(ReaderPlace(two.id, 1, 3, null))
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertEquals(two.id, repo.readerPlace()?.storyId)
    }

    @Test
    fun `a due word read without looking it up gets read credit and one looked up doesn't`() {
        val one = fixture.saved("alpha/one")
        val read = dueReview(101)
        val lookedUp = dueReview(102)
        val readBefore = store.card(read)!!
        val lookedUpBefore = store.card(lookedUp)!!

        val started = repo.finishChapter(one, now, lookedUp = setOf(102L), forgotten = emptySet())

        // Only the word not known before starts.
        assertEquals(listOf(103L), started)
        assertEquals(1, logs(101, LogKind.READ))
        assertTrue(store.card(read)!!.stability!! > readBefore.stability!!)
        assertEquals(0, logs(102, LogKind.READ))
        assertEquals(lookedUpBefore, store.card(lookedUp)!!)
        // A read isn't an answer.
        assertEquals(0, logs(101, LogKind.ANSWER))
    }

    @Test
    fun `a word you said you forgot gets one Wrong answer`() {
        val one = fixture.saved("alpha/one")
        val forgot = dueReview(101)
        repo.finishChapter(one, now, lookedUp = setOf(101L), forgotten = setOf(101L))

        val card = store.card(forgot)!!
        assertEquals(1, card.lapses)
        assertEquals(CardState.RELEARNING, card.state)
        assertEquals(1, logs(101, LogKind.ANSWER))
    }

    @Test
    fun `finishing records the readings the chapter showed`() {
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertTrue(store.metReadings(listOf(101L)).isNotEmpty())
        assertTrue(store.metReadings(listOf(104L)).isEmpty())
    }
}
