package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The first 3 days a Japanese → English card was shown, which a card front's "What does it mean?" line lasts (UX's days 15-28 pass, W4). */
@RunWith(RobolectricTestRunner::class)
class FirstStudyDaysTest {
    private val fixture = RepositoryFixture()
    private val repo = fixture.repo
    private val day = 86_400_000L
    private val now = 20_000 * day + 15 * 3_600_000L
    private var next = 300L

    private fun card(direction: Direction): Card {
        val db = repo.store
        var id = 0L
        db.transaction { id = db.insertNewCard(it, next++, direction, 0) }
        return db.cards("id = ?", arrayOf(id.toString()), "id").single()
    }

    private fun answerOn(daysAgo: Int, direction: Direction = Direction.RECOGNITION) {
        repo.answer(card(direction), correct = true, now = now - daysAgo * day)
    }

    @Test
    fun `a first day, and the second and third, are in them`() {
        assertTrue(repo.inFirstStudyDays(now))
        answerOn(1)
        assertTrue("today the second", repo.inFirstStudyDays(now))
        answerOn(2)
        assertTrue("today the third", repo.inFirstStudyDays(now))
    }

    @Test
    fun `the fourth day with a card shown is out`() {
        answerOn(3)
        answerOn(2)
        answerOn(1)
        assertFalse(repo.inFirstStudyDays(now))
    }

    @Test
    fun `calendar days skipped don't count, only days a card was shown`() {
        answerOn(20)
        answerOn(9)
        assertTrue(repo.inFirstStudyDays(now))
        answerOn(15)
        assertFalse(repo.inFirstStudyDays(now))
    }

    @Test
    fun `a day of kana, reading or English to Japanese cards alone doesn't use one up`() {
        answerOn(5)
        answerOn(4)
        // Three more days that had no Japanese to English card: kana checks, a chapter read, a production card.
        for (ago in 3 downTo 2) {
            val on = repo.clock().dayOf(now - ago * day)
            repo.store.saveKana(KanaProgress("あ$ago", KanaStage.LEARNING, introducedDay = on, lastDay = on), now - ago * day, on, true, 900)
        }
        repo.finishChapter(fixture.saved("alpha/one"), now - 2 * day, emptySet(), emptySet())
        answerOn(1, Direction.PRODUCTION)
        assertTrue("today is only the third", repo.inFirstStudyDays(now))
    }

    @Test
    fun `a long history still tells the first 3 days from the fourth, whenever it was answered`() {
        // Months of daily answers, the earliest three days first.
        for (ago in 90 downTo 1) answerOn(ago)
        assertFalse(repo.inFirstStudyDays(now))
        assertTrue("the store gives only the first four", repo.store.recognitionDays().size == 4)
        assertTrue(repo.store.recognitionDays().min() == repo.clock().dayOf(now - 90 * day))
    }
}
