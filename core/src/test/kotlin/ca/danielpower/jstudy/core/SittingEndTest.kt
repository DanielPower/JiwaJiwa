package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A review sitting ends at the day's time (#1412): when it ends ([Pace.sittingEnds]), what's asked before then
 * ([StudySession.byRisk], [StudySession.next]'s plan for today's new words), and Home and the finish page agreeing
 * with it ([Pace.today]).
 */
class SittingEndTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone, rolloverHour = 4)

    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private val now = at("2026-12-10T10:00")
    private val today = clock.dayOf(now)

    /** A review card last answered [daysAgo] study days ago with [stability], due [dueDaysAgo] days ago (0: today). */
    private fun review(id: Long, stability: Double, daysAgo: Int, dueDaysAgo: Int = 0, lapses: Int = 0) = Card(
        id = id, wordId = id, direction = Direction.RECOGNITION, state = CardState.REVIEW,
        stability = stability, difficulty = 5.0, lapses = lapses,
        lastReviewAt = clock.startOf(today - daysAgo) + 3_600_000,
        dueAt = clock.startOf(today - dueDaysAgo),
    )

    /** A word started on [day] still in its learning steps, due at [dueAt]. */
    private fun learning(id: Long, dueAt: Long, day: Long = today, step: Int = 0) = Card(
        id = id, wordId = id, direction = Direction.RECOGNITION, state = CardState.LEARNING, step = step,
        stability = 1.0, difficulty = 5.0, dueAt = dueAt, introducedDay = day, lastReviewAt = dueAt - 60_000,
    )

    private fun newCard(id: Long) = Card(id = id, wordId = id, direction = Direction.PRODUCTION)

    private fun pace(minutes: Double, due: Int = 30, read: Boolean = true, keep: Boolean = false, newToday: Int = 5) =
        Pace(newToday, 20, due, 20, minutesToday = minutes, readToday = read, keepReviewing = keep)

    /** Every card a sitting shows from [now], each answered Right as it's shown and graduating at once. */
    private fun asked(s: StudySession, secondsLeft: (Int) -> Double? = { null }): List<Long> = buildList {
        var t = now
        while (true) {
            val card = s.next(t, secondsLeft(size)) ?: break
            add(card.id)
            s.answered(card.copy(state = CardState.REVIEW, dueAt = t + 5 * 86_400_000L), clock.startOf(today + 1))
            t += 10_000
        }
    }

    // ------------------------------------------------------------------ when it ends

    @Test
    fun `a sitting ends once the day's time is used with something read`() {
        assertTrue(pace(20.0).sittingEnds)
        assertTrue(pace(26.5).sittingEnds)
        assertFalse(pace(19.9).sittingEnds)
        // Reading first (#1412, #1655): a day with nothing read is never full, so its sitting never ends at the time.
        assertFalse(pace(60.0, read = false).sittingEnds)
        // The guide off.
        assertFalse(Pace(5, 20, 30, 0, minutesToday = 60.0, readToday = true).sittingEnds)
    }

    @Test
    fun `keep reviewing carries on for the rest of the day`() {
        assertFalse(pace(25.0, keep = true).sittingEnds)
        assertNull(pace(25.0, keep = true).secondsLeft, "no time left to plan by once kept")
    }

    @Test
    fun `the time left is what's left of the day's minutes, and none with nothing read`() {
        assertEquals(330.0, pace(14.5).secondsLeft!!, 1e-9)
        assertEquals(0.0, pace(22.0).secondsLeft!!, 1e-9)
        assertNull(pace(10.0, read = false).secondsLeft)
    }

    @Test
    fun `the end's line gives the finish page's reason and the cards that keep for tomorrow`() {
        val p = pace(20.5, due = 34)
        assertEquals("You've done a full day's study. The other 34 cards keep for tomorrow.", p.sittingEndLine())
        assertEquals("You've done a full day's study. The last card keeps for tomorrow.", pace(20.5, due = 1).sittingEndLine())
        // Counted as Home and Keep reviewing count them: the words just read coming due too.
        assertEquals("You've done a full day's study. The other 37 cards keep for tomorrow.", p.copy(reviewsAhead = 3).sittingEndLine())
        // Ended before its first card, there's no "other".
        assertEquals("You've done a full day's study. 34 cards keep for tomorrow.", p.sittingEndLine(answered = false))
        assertEquals("You've done a full day's study. 1 card keeps for tomorrow.", pace(20.5, due = 1).sittingEndLine(answered = false))
        assertEquals("You've done a full day's study.", pace(20.5, due = 0).sittingEndLine())
        // The words just read keep too, though not due yet, so Home's count after it doesn't grow as they come due.
        assertEquals("You've done a full day's study. The other 3 cards keep for tomorrow.", pace(20.5, due = 0).copy(reviewsAhead = 3).sittingEndLine())
        // The same reason as the finish page's line at the day's time.
        assertEquals(p.today(4).line!!.substringBefore(". "), p.sittingEndLine(adding = 4).substringBefore(". "))
        // Where the chapter you're on would pass the guide, the new words, as Home and the finish page say (#1649).
        val words = pace(20.5, due = 19, newToday = 19)
        assertEquals(StopReason.NEW_WORDS, words.today(3).reason)
        assertEquals("19 new words is enough for one day. The other 19 cards keep for tomorrow.", words.sittingEndLine(adding = 3))
        assertEquals("You've done a full day's study. The other 19 cards keep for tomorrow.", words.sittingEndLine(adding = 1))
        assertEquals("The next chapter would take you past today's new words. The last card keeps for tomorrow.", pace(20.5, due = 1, newToday = 0).sittingEndLine(adding = 25))
    }

    @Test
    fun `past the day's time every way into reviews is Keep reviewing`() {
        assertEquals("Keep reviewing · 30 cards", pace(20.5).keepReviewingLabel)
        assertEquals("Keep reviewing · 33 cards", pace(20.5).copy(reviewsAhead = 3).keepReviewingLabel)
        assertEquals("Keep reviewing · 1 card", pace(20.5, due = 1).keepReviewingLabel)
        assertNull(pace(15.0).keepReviewingLabel, "short of the day's time it's plain reviews")
        assertNull(pace(25.0, keep = true).keepReviewingLabel, "once kept, plain reviews")
        assertNull(pace(25.0, read = false).keepReviewingLabel, "nothing read, nothing ends")
    }

    @Test
    fun `past the day's time a kana sitting leading Home goes on to no cards, whatever leads after it`() {
        // With no chapter to offer, reviews are the card after the kana: past the time they'd end at once.
        val past = Suggest.next<String>(pace(20.5), due = 30, current = null, nothingNew = null, anyRead = true)
        assertTrue(past is NextUp.Review, "$past")
        assertEquals(0, Suggest.kanaFirst(past, daysAway = 0).reviews)
        assertEquals(30, Suggest.kanaFirst(Suggest.next<String>(pace(10.0), due = 30, current = null, nothingNew = null, anyRead = true), daysAway = 0).reviews)
        // Back after days away, reviews lead too; past the time the kana still go on to none.
        val back = Suggest.next<String>(pace(20.5), due = 30, current = null, nothingNew = null, anyRead = true, daysAway = Suggest.AWAY_DAYS)
        assertEquals(0, Suggest.kanaFirst(back, daysAway = Suggest.AWAY_DAYS).reviews)
    }

    @Test
    fun `past the day's time the over-limit sheet never offers reviews, which would end at once`() {
        assertEquals(SheetLead.GOOD_FOR_TODAY, pace(20.5).today(4).sheetLead(easyRead = false))
        assertEquals(SheetLead.EASY_READ, pace(20.5).today(4).sheetLead(easyRead = true))
        assertEquals(SheetLead.REVIEWS, pace(20.5, keep = true).today(4).sheetLead(easyRead = false))
        assertEquals(SheetLead.REVIEWS, pace(10.0, newToday = 19).today(4).sheetLead(easyRead = false))
    }

    // ------------------------------------------------------------------ Home and the finish page agree

    @Test
    fun `at the day's time Home and the finish page lead with Good for today, the reviews offered as Keep reviewing`() {
        for (due in listOf(10, 50, 120)) {
            val stop = pace(21.0, due = due).today(4)
            assertEquals(StopReason.REVIEWS, stop.reason)
            assertEquals(StopLead.GOOD_FOR_TODAY, stop.lead, "$due due: the finish page")
            assertEquals(StopLead.GOOD_FOR_TODAY, stop.homeLead, "$due due: Home")
            assertEquals(ReviewsAs.LINK, stop.reviews)
            assertTrue(stop.keepReviewing)
        }
        // A pile no longer leads once the day's time is used: the sitting it would start would end at once.
        assertFalse(pace(21.0, due = 120).backlog)
        assertTrue(pace(15.0, due = 120).backlog)
        // No Next: reviews don't lead either.
        assertEquals(StopLead.NONE, pace(21.0, due = 50).today(0, hasNext = false).lead)
    }

    @Test
    fun `once keep reviewing is chosen, the reviews lead Home at the stop again`() {
        val stop = pace(21.0, due = 10, keep = true).today(4)
        assertEquals(StopReason.REVIEWS, stop.reason)
        assertEquals(StopLead.REVIEWS, stop.homeLead)
        assertFalse(stop.keepReviewing)
    }

    @Test
    fun `the new words' stop short of the day's time still leads Home with reviews`() {
        val stop = pace(12.0, due = 10, newToday = 20).today(4)
        assertEquals(StopReason.NEW_WORDS, stop.reason)
        assertEquals(StopLead.REVIEWS, stop.homeLead)
        assertFalse(stop.keepReviewing)
    }

    @Test
    fun `Home's kana card stops at the kana once the day's time is used`() {
        val read = Candidate(item = "Arrival 3", newWords = 0, teachesGrammar = false)
        // Past it, the easy read is tomorrow's (#1905), and the card's kana go on to no cards.
        val next = Suggest.next(pace(21.0, due = 30), due = 30, current = null, nothingNew = read, anyRead = true)
        assertEquals(NextUp.Done(read, read, timeLeft = false), next)
        assertEquals(0, Suggest.kanaFirst(next, 0).reviews)
        // Short of it, after a chapter, the reviews lead and the kana go on to them (#1714).
        val before = Suggest.next(pace(12.0, due = 30), due = 30, current = null, nothingNew = read, anyRead = true)
        assertEquals(30, (before as NextUp.Review).afterKana)
        assertEquals(30, Suggest.kanaFirst(before, 0).reviews)
    }

    // ------------------------------------------------------------------ the order

    @Test
    fun `overdue and lapsed reviews come first, the least likely recalled first, the safest last`() {
        val overdueLong = review(1, stability = 3.0, daysAgo = 9, dueDaysAgo = 6)
        val overdueShort = review(2, stability = 3.0, daysAgo = 4, dueDaysAgo = 1)
        val lapsed = review(3, stability = 2.0, daysAgo = 2, lapses = 1)
        val dueToday = review(4, stability = 4.0, daysAgo = 4)
        val safe = review(5, stability = 100.0, daysAgo = 10)
        val order = StudySession.byRisk(listOf(safe, dueToday, lapsed, overdueShort, overdueLong), emptyList(), clock, now)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), order.map { it.id })
    }

    @Test
    fun `new cards are spread through the safer reviews, after every one at risk`() {
        val risky = (1L..3L).map { review(it, stability = 2.0, daysAgo = 5, dueDaysAgo = 2) }
        val rest = (4L..7L).map { review(it, stability = 10.0, daysAgo = 10) }
        val fresh = listOf(newCard(8), newCard(9))
        val order = StudySession.byRisk(rest + risky, fresh, clock, now, random = Random(3)).map { it.id }
        assertEquals(setOf(1L, 2L, 3L), order.take(3).toSet())
        assertTrue(order.indexOf(8L) > 3 && order.indexOf(9L) > 3)
        assertTrue(order.last() !in setOf(8L, 9L) || order.size == 9)
    }

    @Test
    fun `cards alike in risk come in a shuffled order`() {
        val alike = (1L..12L).map { review(it, stability = 5.0, daysAgo = 5) }
        val orders = (1..5).map { seed -> StudySession.byRisk(alike, emptyList(), clock, now, random = Random(seed)).map { it.id } }.toSet()
        assertTrue(orders.size > 1, "words met together don't always come back in the order they were read (#336)")
    }

    @Test
    fun `a sitting with a clock asks in that order, due learning cards first`() {
        val dueLearning = learning(10, dueAt = now - 60_000)
        val overdue = review(1, stability = 3.0, daysAgo = 8, dueDaysAgo = 5)
        val today = review(2, stability = 8.0, daysAgo = 8)
        val s = StudySession(listOf(today, overdue), emptyList(), listOf(dueLearning), clock = clock, startedAt = now)
        assertEquals(listOf(10L, 1L, 2L), asked(s))
    }

    @Test
    fun `next day the reviews carried over come before the ones due today`() {
        // Yesterday's sitting ended at the day's time with these two left; today they're overdue, so they lead.
        val carried = listOf(review(1, stability = 6.0, daysAgo = 7, dueDaysAgo = 1), review(2, stability = 6.0, daysAgo = 7, dueDaysAgo = 1))
        val dueToday = (3L..8L).map { review(it, stability = 6.0, daysAgo = 6) }
        val s = StudySession(dueToday + carried, emptyList(), emptyList(), random = Random(1), clock = clock, startedAt = now)
        assertEquals(setOf(1L, 2L), asked(s).take(2).toSet())
    }

    @Test
    fun `today's new words in their steps are asked before the day's time runs out`() {
        // Five words from this morning's chapter, back in 10 minutes; 30 reviews ahead of them; 3 minutes of the day left.
        val words = (101L..105L).map { learning(it, dueAt = now + 8 * 60_000, step = 1) }
        val reviews = (1L..30L).map { review(it, stability = 6.0, daysAgo = 6) }
        val s = StudySession(reviews, emptyList(), words, clock = clock, startedAt = now)
        // At 10 s an answer, 3 minutes is 18 answers; the five need five, so they wait until about 50 s are left.
        val order = asked(s) { n -> 180.0 - 10.0 * n }
        val firstWord = order.indexOfFirst { it > 100 }
        assertEquals((101L..105L).toSet(), order.subList(firstWord, firstWord + 5).toSet(), "asked one after another: $order")
        assertTrue(firstWord + 5 <= 18, "all five before the time runs out at answer 18: $order")
        assertTrue(firstWord >= 10, "the reviews come first while there's time: $order")
    }

    @Test
    fun `with time to spare, or no day's time, the steps keep their spacing`() {
        val words = (101L..103L).map { learning(it, dueAt = now + 8 * 60_000, step = 1) }
        val reviews = (1L..10L).map { review(it, stability = 6.0, daysAgo = 6) }
        val spare = asked(StudySession(reviews, emptyList(), words, clock = clock, startedAt = now)) { 1200.0 }
        assertEquals((1L..10L).toSet(), spare.take(10).toSet())
        val none = asked(StudySession(reviews, emptyList(), words, clock = clock, startedAt = now)) { null }
        assertEquals((1L..10L).toSet(), none.take(10).toSet())
    }

    @Test
    fun `a word started on an earlier day isn't one of today's to put first`() {
        val yesterday = learning(101, dueAt = now + 8 * 60_000, day = today - 1, step = 1)
        val reviews = (1L..5L).map { review(it, stability = 6.0, daysAgo = 6) }
        val order = asked(StudySession(reviews, emptyList(), listOf(yesterday), clock = clock, startedAt = now)) { 5.0 }
        assertEquals(101L, order.last())
    }

    @Test
    fun `the cards left count what keeps for tomorrow`() {
        val s = StudySession((1L..4L).map { review(it, 6.0, 6) }, listOf(newCard(9)), listOf(learning(101, now + 600_000)), clock = clock, startedAt = now)
        assertEquals(6, s.cardsLeft)
        val c = s.next(now)!!
        s.answered(c.copy(state = CardState.REVIEW, dueAt = now + 5 * 86_400_000L), clock.startOf(today + 1))
        assertEquals(5, s.cardsLeft)
    }
}
