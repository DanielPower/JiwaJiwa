package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.LogKind
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.WordProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Finishing a chapter answers a card close to due Right when its word was read untapped (#1820, rrw3). */
@RunWith(RobolectricTestRunner::class)
class ReadCreditFinishTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L

    private fun card(wordId: Long) =
        store.cards("word_id = ? AND direction = ?", arrayOf(wordId.toString(), Direction.RECOGNITION.value.toString()), "id").single()

    /** Word [wordId] in review at [mastery], last answered a week before [at], due [inDays] days on. */
    private fun inReview(wordId: Long, mastery: Int, inDays: Int, at: Long) {
        val clock = repo.clock()
        store.transaction { db ->
            store.updateCard(
                db,
                card(wordId).copy(
                    state = CardState.REVIEW, step = null, stability = MasteryRules.stabilityFor(mastery), difficulty = 5.0,
                    dueAt = clock.startOf(clock.dayOf(at) + inDays), lastReviewAt = at - 7 * day,
                ),
            )
            store.saveProgress(db, WordProgress(wordId, mastery = mastery))
        }
    }

    private fun kinds(wordId: Long): List<LogKind> =
        store.readableDatabase.rawQuery("SELECT kind FROM review_log WHERE card_id = ? ORDER BY id", arrayOf(card(wordId).id.toString()))
            .use { c -> buildList { while (c.moveToNext()) add(LogKind.of(c.getInt(0))) } }

    @Test
    fun `an untapped read close to due is a Right, logged apart from answers`() {
        repo.finishChapter(fixture.saved("alpha/one"), now - 30 * day, emptySet(), emptySet())
        val later = now
        inReview(101, mastery = 50, inDays = 2, at = later) // 猫, its furigana faded: credited
        inReview(102, mastery = 30, inDays = 2, at = later) // 犬, read with its furigana: credited too
        inReview(103, mastery = 50, inDays = 4, at = later) // 見る, due in 4 days: not
        val dueBefore = card(101).dueAt
        repo.finishChapter(fixture.saved("alpha/one"), later, emptySet(), emptySet())

        assertEquals(listOf(LogKind.READ_CREDIT), kinds(101))
        assertTrue(card(101).dueAt > dueBefore)
        assertEquals(listOf(LogKind.READ_CREDIT), kinds(102))
        // 犬 crossed known with its furigana over it: held for a bare test (#1142); 猫 was read bare.
        assertTrue(store.progress(102).mastery >= MasteryRules.HIDE_AT)
        assertTrue(card(102).readingHeld)
        assertFalse(card(101).readingHeld)
        assertFalse(LogKind.READ_CREDIT in kinds(103))
        assertFalse("no answer given", store.anyAnswer())
        assertEquals(emptyMap<Long, Int>(), store.answersPerDay(0))

        // Read again the same day: once a day.
        repo.finishChapter(fixture.saved("alpha/one"), later + 60_000, emptySet(), emptySet())
        assertEquals(listOf(LogKind.READ_CREDIT), kinds(101))
    }

    @Test
    fun `a read credit keeps a held reading held`() {
        repo.finishChapter(fixture.saved("alpha/one"), now - 30 * day, emptySet(), emptySet())
        inReview(101, mastery = 50, inDays = 1, at = now)
        store.transaction { db -> store.updateCard(db, card(101).copy(readingHeld = true, heldAt = now - day)) }
        repo.finishChapter(fixture.saved("alpha/one"), now, emptySet(), emptySet())
        assertEquals(listOf(LogKind.READ_CREDIT), kinds(101))
        assertTrue("the story showed its reading", card(101).readingHeld)
        assertEquals(now - day, card(101).heldAt)
    }

    @Test
    fun `a word looked up in the chapter isn't credited`() {
        repo.finishChapter(fixture.saved("alpha/one"), now - 30 * day, emptySet(), emptySet())
        inReview(101, mastery = 50, inDays = 1, at = now)
        repo.finishChapter(fixture.saved("alpha/one"), now, setOf(101L), emptySet())
        assertEquals(emptyList<LogKind>(), kinds(101))
    }
}
