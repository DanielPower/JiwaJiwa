package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * A learner who stops by the clock (#1802, #1753): JWJ Student's hiragana-only learner, who reads a chapter a day for 2
 * or 3 new words, then reviews until 20 minutes are up, with 29 to 67 cards left. The day's stop is the app's own count
 * of that time ([SittingPace.spentToday]), each page and answer as long as it was in front, capped. Read at the
 * learner's pace it comes within a card or two of the learner's own 20 minutes. The tester's emulator walk swiped each
 * page after about 4 s, so the app counted about a minute of a 15-minute chapter and never came to the stop: the walk
 * was wrong, not the count.
 */
class ClockStopTest {
    private val start = 1_000_000_000L

    /** Miho's Manga 5 on day 90: 9 pages, 592 characters. */
    private val pages = List(8) { 66 } + 64

    /**
     * A day read at [pageMillis] a page and then reviewed at JWJ Student's model (4 s a kana check, 10 s a card, every
     * eighth Wrong 5 s more), until the learner's own clock, reading at 10 s and 1.2 s a character, says [stopAt]
     * minutes. Gives the app's minutes then, and how many cards the learner answered.
     */
    private fun day(pageMillis: (Int) -> Long, stopAt: Double = 20.0): Pair<Double, Int> {
        var t = start
        var modelled = 0.0
        // The morning's kana checks.
        val kana = (1..3).map { t += 4_000; KanaAnswer(t, correct = true) }
        modelled += 3 * 4.0
        // The chapter, a page at a time.
        val timer = PageTimer()
        var read = ReadToday(0)
        pages.forEachIndexed { i, chars ->
            timer.show(TimedPage("miho/5#$i", "mihos-manga/no-time", chars), t)?.let { read = read.plus(it, 0) }
            t += pageMillis(chars)
            modelled += 10 + 1.2 * chars
        }
        timer.close(t)?.let { read = read.plus(it, 0) }
        // Then the cards, until the learner's 20 minutes.
        val cards = mutableListOf<CardAnswer>()
        while (modelled < stopAt * 60) {
            val wrong = (cards.size + 1) % 8 == 0
            val took = if (wrong) 15_000L else 10_000L
            t += took
            modelled += took / 1000.0
            cards += CardAnswer(t, correct = !wrong)
        }
        return SittingPace.DEFAULT.spentToday(kana, cards, sets = 0, read = read) / 60 to cards.size
    }

    /** The learner's own pace: 10 s and 1.2 s a character a page. */
    private fun atPace(chars: Int) = 10_000L + 1_200L * chars

    @Test
    fun `read at JWJ Student's pace, the app counts the day's 20 minutes as the learner does`() {
        val (app, answered) = day(::atPace)
        // The app's count is the learner's, but for the first card, which has no gap before it and counts a mean answer.
        assertTrue(app in 19.8..20.2, "the app counted $app minutes of the learner's 20")
        // A card more, and it's a full day.
        val (more, _) = day(::atPace, stopAt = 20.0 + 15.0 / 60)
        assertTrue(Pace(2, 20, 58, 20, minutesToday = more, readToday = true).reviewsTookDay, "$more minutes after $answered cards")
    }

    @Test
    fun `swiped through at the walk's 4 s a page, the app counts a minute of the chapter and the stop never comes`() {
        val (app, answered) = day({ 4_100L })
        // The walk's 20 modelled minutes come to about 7 as the app timed them: 37 s of reading, not the 13 its model gave.
        assertTrue(app < 8.0, "the app counted $app minutes")
        val pace = Pace(2, 20, 80 - answered, 20, minutesToday = app, readToday = true)
        assertFalse(pace.reviewsTookDay)
        assertFalse(pace.today(3).stopped)
        assertEquals("2 of about 20 words today", pace.meterLine(pace.today(3)))
    }

    @Test
    fun `stopped by the day's time with cards left, Home says Good for today and the Read tab what the day gave`() {
        // Day 90: 2 new words, a chapter read, the day's 20 minutes used, 58 cards left, and Miho's Manga 6 adds 3.
        val pace = Pace(2, 20, 58, 20, minutesToday = 20.1, readToday = true)
        val stop = pace.today(3)
        assertTrue(stop.stopped && stop.dayDone)
        assertEquals(StopReason.REVIEWS, stop.reason)
        // Home's card is Good for today, not the reviews: a sitting would end before its first card (#1412).
        assertEquals(StopLead.GOOD_FOR_TODAY, stop.homeLead)
        val next = Suggest.next(pace, 58, Candidate("mihos-manga/6", newWords = 3, teachesGrammar = false), null, anyRead = true)
        assertIs<NextUp.Done<String>>(next)
        // The cards are still there, as keeping on.
        assertTrue(stop.keepReviewing)
        assertEquals("Keep reviewing · 58 cards", pace.keepReviewingLabel)
        // The Read tab's meter says what the day gave, not 2 of about 20 (#1753).
        assertEquals("2 new words today", pace.meterLine(stop))
        // A minute short, it's the day as it was.
        val short = pace.copy(minutesToday = 19.0)
        assertEquals("2 of about 20 words today", short.meterLine(short.today(3)))
    }
}
