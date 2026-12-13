package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.SittingPace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home's review card says about how long the reviews take, not only how many there are (#1547). */
class ReviewCardTimeTest {
    private val pace = Pace(newToday = 0, limit = 20, reviewsDue = 52, dayMinutes = 20)
    private val backlog = NextUp.Review<Unit>(52, backlog = true, orRead = null)

    // 45 reviews and 7 of yesterday's words, which are answered at each learning step: at the default 1 in 8 missed,
    // 45 × 8/7 + 7 × 2.45 = 69 answers.
    private val due = CardsDue(fresh = 7, settled = 45)

    // The card counts from Home's pace, which holds the same reviews as [next] and [due] ([Pace.reviewsLabel]).
    private fun paceFor(next: NextUp.Review<Unit>, due: CardsDue, later: Int = 0, pace: Pace = this.pace) =
        pace.copy(reviewsDue = next.due, reviewsAhead = due.ahead?.words ?: 0, reviewsOverLimit = later)

    private fun line(next: NextUp.Review<Unit>, due: CardsDue, later: Int = 0, pace: Pace = this.pace, yours: SittingPace = SittingPace.DEFAULT) =
        reviewCardLine(next, paceFor(next, due, later, pace), yours, due).replace('\u00A0', ' ')

    @Test
    fun `the time stays together when the line wraps`() {
        assertEquals("52 due today · About\u00A013\u00A0minutes", reviewCardLine(backlog, paceFor(backlog, due), SittingPace.DEFAULT, due))
    }

    @Test
    fun `a pile that waited past yesterday says so, not that it's due today (W4)`() {
        val late = NextUp.Review<Unit>(52, backlog = true, orRead = null, catchUp = true)
        assertEquals("52 due, some from earlier · About 13 minutes", line(late, due))
        assertEquals("52 due, some from earlier · About 13 minutes\n512 more past today's limit", line(late, due, later = 512))
        // One card is "from earlier", not "some".
        val one = NextUp.Review<Unit>(1, backlog = true, orRead = null, catchUp = true)
        assertTrue(line(one, CardsDue(settled = 1)).startsWith("1 due, from earlier · About"))
    }

    @Test
    fun `no line starts with a dot, as each one stays with what's before it`() {
        // The card holds its line's dots (#1699): the only places it can break are plain spaces, and none comes before one.
        val line = heldLine(reviewCardLine(backlog, paceFor(backlog, due, later = 512), SittingPace.DEFAULT, due))
        assertEquals("52 today\u00A0· About\u00A013\u00A0minutes\n512 more past today's limit", line)
    }

    @Test
    fun `at the device run's 11 percent Wrong, 52 due read as about 12 minutes`() {
        // 10 s an answer and 5 s more for a Wrong: 67 answers, 1.3 a card.
        val measured = SittingPace.DEFAULT.copy(cardSeconds = 10 + 0.11 * 5, cardMisses = 0.11, newWordMisses = 0.11)
        assertEquals("52 due today · About 12 minutes", line(backlog, due, yours = measured))
    }

    @Test
    fun `reviews waiting say how long they take, every answer counted`() {
        assertEquals("52 due today · About 13 minutes", line(backlog, due))
        // All past their learning steps, there are fewer answers to give.
        assertEquals("52 due today · About 11 minutes", line(backlog, CardsDue(settled = 52)))
    }

    @Test
    fun `reviews past today's limit aren't in the time, and go under it`() {
        // After the count and the time, not between them: "512 more past today's limit · About 13 minutes" read as the 512's time.
        assertEquals("52 today · About 13 minutes\n512 more past today's limit", line(backlog, due, later = 512))
    }

    @Test
    fun `reviews at the day's stop say how long they take, then why they lead, on a line of its own`() {
        // "That's today's new words · About 1 minute" read as the new words' time (newcomer pass 2).
        val next = NextUp.Review<Unit>(1, backlog = false, orRead = null)
        assertEquals("About 1 minute\nThat's today's new words", line(next, CardsDue(settled = 1), pace = pace.copy(newToday = 20)))
    }

    @Test
    fun `the time and the count take the cards the sitting takes ahead`() {
        // Day 2 after reading (#1635): 16 due, and 6 words just read that the sitting asks as well, counted as the sitting's
        // header counts them, now that reviews lead after a chapter (#1681, #1706, #1714).
        val next = NextUp.Review<Unit>(16, backlog = true, orRead = null)
        assertEquals("16 due today · About 7 minutes", line(next, CardsDue(fresh = 16)))
        assertEquals("22 cards today · About 10 minutes", line(next, CardsDue(fresh = 16, ahead = CardsDue(fresh = 6))))
        assertEquals("22 cards today · About 10 minutes\n512 more past today's limit", line(next, CardsDue(fresh = 16, ahead = CardsDue(fresh = 6)), later = 512))
    }

    @Test
    fun `the time goes by your own pace`() {
        val quick = SittingPace(kanaSeconds = 3.0, cardSeconds = 5.0, kanaMisses = 0.1, cardMisses = 0.1)
        assertEquals("52 due today · About 6 minutes", line(backlog, due, yours = quick))
    }

    @Test
    fun `under a chapter that leads, the or line gives the reviews' time as the review card would`() {
        // Both kana, day 3 (#1659): no kana card in the morning, 25 due, under the nudge, so Ramen Night 1 leads.
        val both = CardsDue(fresh = 9, settled = 16)
        val card = line(NextUp.Review(25, backlog = true, orRead = null), both)
        assertEquals("review 25 due · ${card.substringAfter("due today · ")}", orReviewLine(25, SittingPace.DEFAULT, both)!!.replace('\u00A0', ' '))
        assertEquals("review 25 due · About 8 minutes", orReviewLine(25, SittingPace.DEFAULT, both)!!.replace('\u00A0', ' '))
    }

    @Test
    fun `a reader at N5 sees the time on the or line on their second morning`() {
        // Both at N5, day 2 (#1659): 7 due under Summer to Snow 8, the words read on day 1, and the one the sitting takes
        // ahead, counted as the sitting counts it (#1681).
        val n5 = CardsDue(fresh = 7, ahead = CardsDue(fresh = 1))
        assertEquals("review 8 cards · About 4 minutes", orReviewLine(7, SittingPace.DEFAULT, n5)!!.replace('\u00A0', ' '))
    }

    @Test
    fun `the or line's time stays together, and there's none with nothing due`() {
        assertEquals("review 52 due · About\u00A013\u00A0minutes", orReviewLine(52, SittingPace.DEFAULT, due))
        assertEquals(null, orReviewLine(0, SittingPace.DEFAULT, CardsDue()))
    }

    @Test
    fun `the or line counts the cards the sitting takes, the words just read coming due too`() {
        // Hiragana only, day 11 (#1681): 6 due and 3 words just read, which the sitting header counts as 9 learning.
        val read = CardsDue(fresh = 6, ahead = CardsDue(fresh = 3))
        assertEquals("review 9 cards · About 4 minutes", orReviewLine(6, SittingPace.DEFAULT, read)!!.replace('\u00A0', ' '))
        assertEquals("review 6 due · About 3 minutes", orReviewLine(6, SittingPace.DEFAULT, CardsDue(fresh = 6))!!.replace('\u00A0', ' '))
    }
}
