package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.MasteryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** #2075: the card's back and the word's page say why a Wrong took mastery down, only while it's true. */
@RunWith(RobolectricTestRunner::class)
class MissedLineTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val store = fixture.store
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private val cat = 101L

    private fun card(): Card = store.cards("word_id = $cat AND direction = ?", arrayOf(Direction.RECOGNITION.value.toString()), "id").single()

    private fun mastery() = store.wordStatuses().getValue(cat).mastery

    /** Alpha 1 read, then 猫 a review card at mastery 63, due now. */
    private fun at63() {
        val stability = MasteryRules.stabilityFor(63)
        repo.finishChapter(fixture.saved("alpha/one"), now - 30 * day, emptySet(), emptySet())
        store.writableDatabase.execSQL("UPDATE card SET state = 2, step = NULL, stability = $stability, difficulty = 5.0, last_review_at = ${now - 21 * day}, due_at = $now WHERE word_id = $cat AND direction = 0")
        store.writableDatabase.execSQL("INSERT OR REPLACE INTO word_progress (word_id, mastery, production_unlocked) VALUES ($cat, 63, 0)")
    }

    @Test
    fun `a wrong at 63 says missed today on the card and the word page, and not the next day on the card`() {
        at63()
        repo.answer(card(), correct = false, now = now)
        assertEquals(42, mastery())
        val line = "Missed today, so it comes back sooner."
        assertEquals(line, repo.missedTodayLine(cat, mastery(), now + 60_000))
        val detail = repo.wordDetail(cat)!!
        assertEquals(63, detail.setback!!.before)
        assertEquals(line, detail.setback!!.line(repo.clock().dayOf(now)))
        // The next day the card has nothing to say, but the page still says why the number's lower.
        assertNull(repo.missedTodayLine(cat, mastery(), now + day))
        assertEquals("Missed yesterday, so it comes back sooner.", detail.setback!!.line(repo.clock().dayOf(now + day)))
    }

    @Test
    fun `the word page drops it at the first right after the miss`() {
        at63()
        repo.answer(card(), correct = false, now = now)
        repo.answer(card(), correct = true, now = now + 10 * 60_000)
        assertEquals(42, mastery())
        assertNull(repo.wordDetail(cat)!!.setback)
        assertNull(repo.missedTodayLine(cat, mastery(), now + 20 * 60_000))
    }

    @Test
    fun `a right says nothing`() {
        at63()
        repo.answer(card(), correct = true, now = now)
        assertNull(repo.missedTodayLine(cat, mastery(), now + 60_000))
        assertNull(repo.wordDetail(cat)!!.setback)
    }
}
