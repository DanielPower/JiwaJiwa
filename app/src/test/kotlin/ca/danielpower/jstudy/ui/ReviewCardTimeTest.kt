package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.SittingPace
import org.junit.Assert.assertEquals
import org.junit.Test

/** Home's review card says about how long the reviews take, not only how many there are (#1547). */
class ReviewCardTimeTest {
    private val pace = Pace(newToday = 0, limit = 20, reviewsDue = 52, reviewNudge = 50)
    private val backlog = NextUp.Review<Unit>(52, backlog = true, orRead = null)

    // 45 reviews and 7 of yesterday's words, which are answered at each learning step: at the default 1 in 8 missed,
    // 45 × 8/7 + 7 × 2.45 = 69 answers.
    private val due = CardsDue(fresh = 7, settled = 45)

    private fun line(next: NextUp.Review<Unit>, due: CardsDue, later: Int = 0, pace: Pace = this.pace, yours: SittingPace = SittingPace.DEFAULT) =
        reviewCardLine(next, later, pace, yours, due).replace('\u00A0', ' ')

    @Test
    fun `the time stays together when the line wraps`() {
        assertEquals("52 due today ·\u00A0About\u00A013\u00A0minutes", reviewCardLine(backlog, 0, pace, SittingPace.DEFAULT, due))
    }

    @Test
    fun `no dot is left at a line's end, as each one wraps with what follows it`() {
        // The only places a line can break are plain spaces, and none comes after a dot (#1575).
        val line = reviewCardLine(backlog, 512, pace, SittingPace.DEFAULT, due)
        assertEquals("52 today ·\u00A0512 more after that ·\u00A0About\u00A013\u00A0minutes", line)
    }

    @Test
    fun `at the device run's 11 percent Wrong, 52 due read as about 12 minutes`() {
        // 10 s an answer and 5 s more for a Wrong: 67 answers, 1.3 a card.
        val measured = SittingPace.DEFAULT.copy(cardSeconds = 10 + 0.11 * 5, cardMisses = 0.11)
        assertEquals("52 due today · About 12 minutes", line(backlog, due, yours = measured))
    }

    @Test
    fun `reviews waiting say how long they take, every answer counted`() {
        assertEquals("52 due today · About 13 minutes", line(backlog, due))
        // All past their learning steps, there are fewer answers to give.
        assertEquals("52 due today · About 11 minutes", line(backlog, CardsDue(settled = 52)))
    }

    @Test
    fun `reviews past today's limit aren't in the time`() {
        assertEquals("52 today · 512 more after that · About 13 minutes", line(backlog, due, later = 512))
    }

    @Test
    fun `reviews at the day's stop say why they lead, then how long they take`() {
        val next = NextUp.Review<Unit>(1, backlog = false, orRead = null)
        assertEquals("That's today's new words · About 1 minute", line(next, CardsDue(settled = 1), pace = pace.copy(newToday = 20)))
    }

    @Test
    fun `the time counts the cards the sitting takes ahead, though the due count doesn't`() {
        // Day 2 after reading (#1635): 16 due, and 6 words just read that the sitting asks as well.
        val next = NextUp.Review<Unit>(16, backlog = true, orRead = null)
        assertEquals("16 due today · About 7 minutes", line(next, CardsDue(fresh = 16)))
        assertEquals("16 due today · About 10 minutes", line(next, CardsDue(fresh = 16, ahead = CardsDue(fresh = 6))))
    }

    @Test
    fun `the time goes by your own pace`() {
        val quick = SittingPace(kanaSeconds = 3.0, cardSeconds = 5.0, kanaMisses = 0.1, cardMisses = 0.1)
        assertEquals("52 due today · About 6 minutes", line(backlog, due, yours = quick))
    }
}
