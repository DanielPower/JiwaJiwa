package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The day's stop ([Pace.today]): every rule that decides whether Good for today shows, what leads on the finish page
 * and Home, how Next and the reviews are offered and whether the over-limit sheet asks, in one place (#1487, #1528,
 * #1529, #1597, #1611, #1620). Each surface's own tests only check that it draws what this says.
 */
class DayStopTest {
    private fun pace(newToday: Int, minutes: Double = 0.0, shown: Boolean = false, due: Int = 0, day: Int = 20, limit: Int = 20, read: Boolean = true) =
        Pace(newToday, limit, due, day, minutesToday = minutes, stopShown = shown, readToday = read)

    /** Today's study at Home's first rates ([SittingPace.DEFAULT]), in minutes: [read] counted words of chapters finished. */
    private fun minutes(kana: Int, cards: Int, sets: Int = 0, read: Int = 0) = SittingPace.DEFAULT.spent(kana, cards, sets, read) / 60

    /** One case: the day so far, what Next adds, and what every surface should then show. */
    private data class Case(
        val name: String,
        val pace: Pace,
        val adding: Int,
        val stopped: Boolean,
        val reason: StopReason? = null,
        val lead: StopLead = if (stopped) StopLead.GOOD_FOR_TODAY else StopLead.NEXT,
        val homeLead: StopLead = if (stopped && reason != StopReason.WARM_UPS) StopLead.GOOD_FOR_TODAY else StopLead.NEXT,
        val next: NextAs = if (lead == StopLead.NEXT) NextAs.MAIN else NextAs.OUTLINED,
        val reviews: ReviewsAs = ReviewsAs.NONE,
        val passes: Boolean = false,
        // At the words' stop with Good for today leading, an easy read takes the button under it (#1634); not once the day's
        // time is used, with no time left to fill (#1882).
        val easyRead: Boolean = stopped && reason != StopReason.WARM_UPS && lead == StopLead.GOOD_FOR_TODAY && !pace.reviewsTookDay,
        val keep: Boolean = stopped && reason != StopReason.WARM_UPS && !pace.stopShown,
        val hasNext: Boolean = true,
        val warmUps: Boolean = false,
    )

    private val cases = listOf(
        // Within the guide nothing stops: a day may end at about 20 (17 + 3).
        Case("within the limit", pace(17), adding = 3, stopped = false),
        // The next chapter would pass the limit: the stop comes before the overshoot, not after (#1529).
        Case("Next would pass the limit", pace(17), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        Case("nothing started and a chapter bigger than the limit", pace(0), adding = 25, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        // At the limit, the soft stop (#1487), whatever this chapter taught.
        Case("reached the limit", pace(20), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        Case("past the limit", pace(23), adding = 1, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        // An easy read adds no words, so the words' limit never stops before it.
        Case("a 0-new-word chapter at the limit", pace(20), adding = 0, stopped = false),
        // The day's time does (#1905): reading counts toward it, so an easy read spends it as any chapter does.
        Case("a 0-new-word chapter after a full day", pace(0, minutes = 20.0), adding = 0, stopped = true, reason = StopReason.REVIEWS),
        Case("a 0-new-word chapter just short of a full day", pace(0, minutes = 19.9), adding = 0, stopped = false),
        // Once the stop has come it holds until tomorrow whatever Next adds (#1620), and it's kept only the first time.
        Case("held, Next fits", pace(19, shown = true), adding = 1, stopped = true, reason = StopReason.NEW_WORDS),
        Case("held, Next is an easy read", pace(19, shown = true), adding = 0, stopped = true, reason = StopReason.NEW_WORDS),
        Case("held, Next would pass", pace(19, shown = true), adding = 3, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        Case("the next study day starts afresh", pace(19), adding = 1, stopped = false),
        // Only a chapter bigger than the whole limit stops a day with none started; once it isn't Next, nothing holds.
        Case("shown with no new words today", pace(0, shown = true), adding = 4, stopped = false),
        Case("shown with no new words today, the big chapter still Next", pace(0, shown = true), adding = 25, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        // The day's time used stops it before a chapter with new words (#1611): about 20 minutes of kana, word cards and
        // reading together, with something read today (#1655).
        Case("the day's time used", pace(0, minutes = 20.0), adding = 4, stopped = true, reason = StopReason.REVIEWS),
        Case("the day's time just short", pace(0, minutes = 19.9), adding = 4, stopped = false),
        Case("the guide off", pace(0, minutes = 100.0, day = 0), adding = 4, stopped = false),
        Case("a shorter day", pace(0, minutes = 10.0, day = 10), adding = 4, stopped = true, reason = StopReason.REVIEWS),
        // Reading-first: with nothing read today it never stops the day, however heavy the reviews. The end of N5's
        // mornings, 107 to 141 answers before any reading (#1661), lead with the chapter.
        Case("nothing read, a heavy morning", pace(0, minutes = minutes(kana = 0, cards = 141), read = false), adding = 4, stopped = false),
        Case("nothing read, an hour of reviews", pace(0, minutes = 60.0, read = false), adding = 4, stopped = false),
        // JWJ Student's day 22 (#1655): 64 kana checks and a new set of 5 (about 81 questions), 55 card answers, then
        // Share House 17's 32 words read, 20.4 minutes by the tester's clock. The morning alone doesn't stop it; the day does.
        Case("day 22's morning, before reading", pace(0, minutes = minutes(kana = 81, cards = 55, sets = 1), read = false), adding = 3, stopped = false),
        Case("day 22, after a chapter", pace(3, minutes = minutes(kana = 81, cards = 55, sets = 1, read = 32)), adding = 3, stopped = true, reason = StopReason.REVIEWS),
        Case("a new set's pages count", pace(4, minutes = minutes(kana = 50, cards = 60, sets = 1, read = 34)), adding = 4, stopped = true, reason = StopReason.REVIEWS),
        Case("the same day without the set", pace(4, minutes = minutes(kana = 50, cards = 60, read = 34)), adding = 4, stopped = false),
        // Past the day's new words too, the new words are the reason given.
        Case("reviews took the day and Next would pass", pace(20, minutes = 20.0), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        Case("reviews took the day, held before an easy read", pace(0, minutes = 20.0, shown = true), adding = 0, stopped = true, reason = StopReason.REVIEWS),
        Case("reviews took the day, held", pace(0, minutes = 20.0, shown = true), adding = 4, stopped = true, reason = StopReason.REVIEWS),
        // Today's warm-ups done stop the day on their own (#1147), Next's words not counted, so it's kept by no rule here;
        // Home's card shows them from Suggest.warmUpsDone, not as the words' stop.
        Case("warm-ups done", pace(0), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true),
        Case("warm-ups done, Arrival 1 next", pace(0), adding = 15, stopped = true, reason = StopReason.WARM_UPS, warmUps = true),
        // On a day the words' stop already holds (#1620), the warm-ups' stop is still the reason, and neither keeps it
        // again nor offers the words' easy read (#1666).
        Case("warm-ups done, the words' stop held", pace(19, shown = true), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true, homeLead = StopLead.GOOD_FOR_TODAY),
        // Reviews due at the stop lead both screens (#1852): the words' stop ends new chapters, not the day. Next is
        // outlined under them, and the easy read is a quiet link, as on Home's reviews card.
        Case("at the stop with reviews due", pace(20, due = 10), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN, homeLead = StopLead.REVIEWS),
        // Once the day's time is used, a sitting would end at once: Good for today on both, the reviews Keep reviewing.
        Case("at the stop with reviews due, the day's time used", pace(20, due = 10, minutes = 21.0), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true, reviews = ReviewsAs.LINK),
        // With a backlog they lead both, Next outlined under them: 50 due take about 10 minutes at Home's first rates,
        // half the day's default 20 (#1655).
        Case("at the stop with a backlog", pace(20, due = 50), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN, homeLead = StopLead.REVIEWS),
        Case("a backlog within the limit", pace(5, due = 50), adding = 3, stopped = false, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN),
        // Past the limit any reviews due lead both (#1852), a backlog or not, the guide's time off too.
        Case("past the limit, one short of a backlog", pace(25, due = 49), adding = 3, stopped = true, reason = StopReason.NEW_WORDS, passes = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN, homeLead = StopLead.REVIEWS),
        Case("past the limit, the guide off", pace(25, due = 500, day = 0), adding = 3, stopped = true, reason = StopReason.NEW_WORDS, passes = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN, homeLead = StopLead.REVIEWS),
        // Short of the stop, once a chapter is read today, reviews due lead, however few, Next outlined under them (#1714).
        Case("at the limit, an easy read Next and reviews due", pace(20, due = 10), adding = 0, stopped = false, lead = StopLead.REVIEWS, next = NextAs.OUTLINED, reviews = ReviewsAs.MAIN),
        Case("reviews due within the limit", pace(17, due = 10), adding = 3, stopped = false, lead = StopLead.REVIEWS, next = NextAs.OUTLINED, reviews = ReviewsAs.MAIN),
        Case("one review due within the limit", pace(5, due = 1), adding = 3, stopped = false, lead = StopLead.REVIEWS, next = NextAs.OUTLINED, reviews = ReviewsAs.MAIN),
        // Before the day's first chapter (a finish page always has one; a sheet before a chapter needn't), they wait for it (#1412).
        Case("reviews due, nothing read today", pace(5, due = 10, read = false), adding = 3, stopped = false),
        // The day's first chapter is always offered, however many new words it brings (#1742, Lesson Planner's option (b)):
        // at about 5 a day, a 7-word chapter is read, then the day stops. Not a stop held from another study day either.
        Case("nothing read, a chapter past about 5 a day", pace(0, due = 12, limit = 5, read = false), adding = 7, stopped = false, passes = true),
        Case("nothing read, a chapter bigger than the whole guide", pace(0, read = false), adding = 25, stopped = false, passes = true),
        Case("nothing read, words started by hand past the guide", pace(20, read = false), adding = 4, stopped = false, passes = true),
        // Once it's read, the stop works as before.
        Case("that chapter read, the next past the guide", pace(7, due = 12, limit = 5), adding = 3, stopped = true, reason = StopReason.NEW_WORDS, passes = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN, homeLead = StopLead.REVIEWS),
        // With the guide off, no review-first nudge, as before.
        Case("reviews due within the limit, the guide off", pace(17, due = 10, day = 0), adding = 3, stopped = false),
        // No Next: reviews lead when any are due, else nothing does.
        Case("no Next, reviews due", pace(20, due = 10), adding = 0, stopped = false, lead = StopLead.REVIEWS, next = NextAs.NONE, reviews = ReviewsAs.MAIN, hasNext = false),
        // Held with no Next: nothing to put under Good for today, and Home still holds it.
        Case("held, no Next", pace(19, shown = true), adding = 0, stopped = true, reason = StopReason.NEW_WORDS, lead = StopLead.NONE, next = NextAs.NONE, easyRead = true, hasNext = false),
        // The warm-ups' stop with reviews due: only a backlog leads over Good for today.
        Case("warm-ups done, a few reviews due", pace(0, due = 10), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true),
        Case("warm-ups done, a backlog", pace(0, due = 50), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN),
        Case("no Next, nothing due", pace(20), adding = 0, stopped = false, lead = StopLead.NONE, next = NextAs.NONE, hasNext = false),
    )

    @Test
    fun `once the day's time is used no easy read is offered, so nothing asks about time left`() {
        // JWJ Student's Dec 21 (#1882): a sitting ended at the day's time, then Home asked "Time left? Day Off has no new
        // words." under "A full day's study.". The day's time stop, held or not, and the words' stop past it alike.
        for (p in listOf(pace(5, minutes = 21.0), pace(5, minutes = 21.0, shown = true), pace(20, minutes = 21.0), pace(20, minutes = 21.0, due = 4))) {
            val s = p.today(4)
            assertEquals(StopLead.GOOD_FOR_TODAY, s.homeLead, "$p")
            assertEquals(false, s.easyRead, "$p")
        }
        // Short of the day's time, the words' stop still offers it.
        assertEquals(true, pace(20, minutes = 19.0).today(4).easyRead)
    }

    @Test
    fun `every surface's stop comes from one state`() {
        for (c in cases) {
            val s = c.pace.today(c.adding, hasNext = c.hasNext, warmUps = c.warmUps)
            val expected = listOf(c.stopped, c.reason, c.passes, c.lead, c.next, c.reviews, c.homeLead, c.easyRead, c.keep)
            val actual = listOf(s.stopped, s.reason, s.passes, s.lead, s.next, s.reviews, s.homeLead, s.easyRead, s.keep)
            assertEquals(expected, actual, "${c.name}: stopped, reason, passes, lead, next, reviews, homeLead, easyRead, keep")
        }
    }

    @Test
    fun `the finish page's line over Next agrees with the meter and says why the day stops`() {
        // 17 of about 20, with Next adding 4: the line says why without calling today's new words in under the
        // meter's "17 of about 20" (#1472), naming the guide it would pass (#1598).
        assertEquals(
            "17 new words is enough for one day. The next chapter would take you past about 20 new words today. They'll stick better after a night's sleep.",
            pace(17).today(4).line,
        )
        assertNull(pace(17).today(3).line, "within the limit there's nothing to say")
        assertEquals("20 new words is enough for one day. They'll stick better after a night's sleep.", pace(20).today(4).line)
        assertEquals("23 new words is enough for one day. They'll stick better after a night's sleep.", pace(23).today(1).line)
        assertEquals("1 new word is enough for one day. They'll stick better after a night's sleep.", pace(1, limit = 1).today(1).line)
        assertEquals("The next chapter would take you past today's new words.", pace(0).today(25).line)
        assertNull(pace(20).today(0).line, "an easy read is never a reason to stop")
        // Today's reviews (#1611).
        assertEquals("You've done a full day's study. The next chapter will keep for tomorrow.", pace(0, minutes = 21.5).today(4).line)
        assertEquals("You've done a full day's study. The next chapter will keep for tomorrow.", pace(0, minutes = 1.0, day = 1).today(1).line)
        assertEquals("20 new words is enough for one day. They'll stick better after a night's sleep.", pace(20, minutes = 20.0).today(4).line)
        assertEquals("You've done a full day's study. The next chapter will keep for tomorrow.", pace(0, minutes = 20.0).today(0).line)
        // Held (#1620): Next fits within the guide, so the line doesn't say it would pass it; past the guide it says so.
        val held = pace(19, shown = true)
        assertEquals("19 new words is enough for one day. They'll stick better after a night's sleep.", held.today(1).line)
        assertEquals("19 new words is enough for one day. They'll stick better after a night's sleep.", held.today(0).line)
        assertEquals(pace(19).today(3).line, held.today(3).line)
        assertNull(pace(0, shown = true).today(4).line)
        assertEquals("You've done a full day's study. The next chapter will keep for tomorrow.", pace(0, minutes = 20.0, shown = true).today(0).line)
        // The warm-ups' stop has a line of its own (the kana's), so none from the words.
        assertNull(pace(0).today(15, warmUps = true).line)
    }

    @Test
    fun `the meter says only what the day gave, before the day's stop and after it (#1753, #1993)`() {
        fun meter(pace: Pace, adding: Int) = pace.todayLine.also { assertEquals(it, pace.copy(stopShown = !pace.stopShown).todayLine) }
        // By new words, short of the guide, at it, past it, and held from earlier.
        assertEquals("17 new words today", meter(pace(17), 4))
        assertEquals("20 new words today", meter(pace(20), 4))
        assertEquals("23 new words today", meter(pace(23), 1))
        assertEquals("19 new words today", meter(pace(19, shown = true), 0))
        // By the day's time: a full day that gave 2 words isn't 2 of about 20.
        assertEquals("2 new words today", meter(pace(2, minutes = 21.0), 3))
        assertEquals("1 new word today", meter(pace(1, minutes = 21.0), 3))
        assertEquals("No new words today", meter(pace(0, minutes = 21.0), 3))
        // Before the stop too: the limit is an upper bound, not a target, so never "2 of about 20" (#1993).
        assertEquals("2 new words today", meter(pace(2, minutes = 19.0), 3))
        assertEquals("17 new words today", meter(pace(17), 3))
        assertEquals("1 new word today", meter(pace(1), 3))
        assertEquals("No new words today", meter(pace(0), 0))
        assertTrue(listOf(0, 1, 2, 17, 20, 23).none { "about" in pace(it).todayLine })
    }

    @Test
    fun `the over-limit sheet asks before any chapter the day's stop comes before, saying the meter's count until the limit`() {
        // 18 started and a chapter with 5: it would pass the limit, but 18 isn't more than a day needs (#1527). The count
        // isn't set against the limit as a target; the limit is only what the chapter would pass (#1993).
        assertEquals("You've started 18 new words today. This one adds 5, which takes you past your limit of about 20 a day.", pace(18).today(5).sheet)
        assertEquals("You've started 1 new word today. This one adds 20, which takes you past your limit of about 20 a day.", pace(1).today(20).sheet)
        assertEquals("You've started 20 new words today, more than a day usually needs. This adds 5 more.", pace(20).today(5).sheet)
        assertEquals("You've started 23 new words today, more than a day usually needs. This adds 5 more.", pace(23).today(5).sheet)
        // Nothing started yet, and a chapter bigger than the whole day's limit: no "You've started 0".
        assertEquals("This one adds 27 new words, more than the usual 20 or so a day.", pace(0).today(27).sheet)
        assertEquals("You've started 1 new word today, more than a day usually needs. This adds 3 more.", pace(1, limit = 1).today(3).sheet)
        // It never asks without a stop, or before an easy read.
        assertNull(pace(18).today(2).sheet)
        assertNull(pace(20).today(0).sheet, "nothing new never goes over")
        assertNull(pace(19, shown = true).today(0).sheet, "an easy read is never held back")
        assertNull(pace(0, minutes = 20.0).today(0).sheet)
        assertNull(pace(0, minutes = 20.0, read = false).today(4).sheet, "no reading today, no full day")
        assertNull(pace(0, shown = true).today(4).sheet)
    }

    @Test
    fun `the over-limit sheet asks wherever the stop holds and gives the stop's own reason`() {
        // The stop that held from earlier (#1620): Next fits, so the sheet doesn't say it would pass the guide (#1626).
        assertEquals("19 new words is enough for one day. This one adds 1 more.", pace(19, shown = true).today(1).sheet)
        assertEquals(pace(19).today(3).sheet, pace(19, shown = true).today(3).sheet)
        // The day's time (#1611, #1655): the reviews' reason, as the finish page's line gives it, not the words'.
        assertEquals("You've done a full day's study. This one adds 4 new words and will keep for tomorrow.", pace(0, minutes = 20.0).today(4).sheet)
        assertEquals("You've done a full day's study. This one adds 1 new word and will keep for tomorrow.", pace(5, minutes = 20.0).today(1).sheet)
        assertEquals("You've done a full day's study. This one adds 2 new words and will keep for tomorrow.", pace(5, minutes = 20.0, shown = true).today(2).sheet)
        // Past the guide the words are the reason, even after a full day, as on the finish page (#1649).
        assertEquals(pace(18).today(5).sheet, pace(18, minutes = 20.0).today(5).sheet)
        // It asks exactly where the stop comes before a chapter with new words, and its reason is the stop's.
        for (case in cases.filter { !it.warmUps }) {
            val stop = case.pace.today(case.adding, hasNext = case.hasNext)
            assertEquals(stop.stopped && case.adding > 0, stop.sheet != null, case.name)
        }
        for (p in listOf(pace(19, shown = true), pace(0, minutes = 20.0), pace(20))) {
            val stop = p.today(3)
            assertEquals(stop.reason == StopReason.REVIEWS, stop.sheet!!.startsWith("You've done a full day's study"))
            if (stop.reason == StopReason.REVIEWS) assertEquals(stop.line!!.substringBefore(". "), stop.sheet!!.substringBefore(". "))
        }
    }

    @Test
    fun `the over-limit sheet's main button is never a dead end`() {
        // With nothing due and no easy read, "Review instead" led to a done screen with nothing to review (#1626).
        assertEquals(SheetLead.GOOD_FOR_TODAY, pace(20).today(5).sheetLead(easyRead = false))
        assertEquals(SheetLead.REVIEWS, pace(20, due = 12).today(5).sheetLead(easyRead = false))
        assertEquals(SheetLead.EASY_READ, pace(20, due = 12).today(5).sheetLead(easyRead = true))
        assertEquals(SheetLead.EASY_READ, pace(20).today(5).sheetLead(easyRead = true))
        // The reviews a sitting would show now count, not the day's earlier figure.
        assertEquals(SheetLead.GOOD_FOR_TODAY, pace(20, due = 12).today(5, due = 0).sheetLead(easyRead = false))
        assertEquals(SheetLead.GOOD_FOR_TODAY, pace(0, minutes = 20.0).today(4).sheetLead(easyRead = false))
    }

    @Test
    fun `past the limit a next chapter's label says how many new words it adds`() {
        assertEquals("Next: 10. Manga · 3 new words", pace(20).today(3).withNew("Next: 10. Manga"))
        assertEquals("Next: 10. Manga · 1 new word", pace(20).today(1).withNew("Next: 10. Manga"))
        assertEquals("Next: 10. Manga", pace(20).today(0).withNew("Next: 10. Manga"), "nothing new needs no count")
        assertEquals("Next: 10. Manga", pace(5).today(3).withNew("Next: 10. Manga"), "within the limit it's left alone")
    }

    @Test
    fun `Home and the end page stop for the day by one rule`() {
        // Home's card leaves the chapter you're on for tomorrow exactly when the end page's Good for today leads (#1529).
        // Today's reviews taking the day stop it by the same rule (#1611), and so does the stop held from earlier (#1620).
        for (newToday in 0..25) for (adding in 0..10) for (minutes in listOf(0.0, 19.9, 20.0, 30.0)) for (read in listOf(true, false)) for (shown in listOf(false, true)) {
            val pace = pace(newToday, minutes = minutes, shown = shown, read = read)
            val home = Suggest.next(pace, 0, Candidate("next", newWords = adding, teachesGrammar = false), null, anyRead = true)
            val stop = pace.today(adding)
            val label = "$newToday today, Next adds $adding, $minutes minutes, read $read, stop shown $shown"
            assertEquals(stop.stopped, home is NextUp.Done, label)
            assertEquals(stop.stopped, stop.lead == StopLead.GOOD_FOR_TODAY, label)
        }
    }

    @Test
    fun `Home's card carries the finish page's reason, where both reasons apply too (#1649)`() {
        val next = Candidate("Mountain Day 2", newWords = 3, teachesGrammar = false)
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        // Case 1: 19 of about 20 and a full day of reviews; Next adds 3, past the guide. The new words win, as the
        // finish page says.
        val passing = pace(19, minutes = 21.0, due = 3)
        assertEquals(StopReason.NEW_WORDS, passing.today(3).reason)
        // The day's time is used too, so Home is Good for today (#1412), its line from the same stop's reason, and no easy
        // read: there's no time left to fill (#1882).
        assertEquals(NextUp.Done(next, easy, StopButton.SHORT_READ), Suggest.next(passing, 3, next, easy, anyRead = true))
        assertEquals(StopReason.NEW_WORDS, (Suggest.next(passing.copy(keepReviewing = true), 3, next, easy, anyRead = true) as NextUp.Review).reason)
        // Case 2: at the limit after a full day of reviews, the stop held and Next an easy read: the finish page says
        // a full day of reviews, and so does Home's card.
        val held = pace(20, minutes = 21.0, shown = true, due = 3)
        val easyNext = Candidate("Mountain Day 3", newWords = 0, teachesGrammar = false)
        assertEquals(StopReason.REVIEWS, held.today(0).reason)
        assertEquals(NextUp.Done(easyNext, easyNext), Suggest.next(held, 3, easyNext, null, anyRead = true))
        assertEquals(StopReason.REVIEWS, (Suggest.next(held.copy(keepReviewing = true), 3, easyNext, null, anyRead = true) as NextUp.Review).reason)
        // With nothing due, Good for today offers that chapter to read now, not as an easy read: the day's time is used (#1882).
        assertEquals(NextUp.Done(easyNext, easyNext), Suggest.next(held.copy(reviewsDue = 0), 0, easyNext, null, anyRead = true))
        // Reviews with no chapter to stop before give no stop reason.
        assertNull((Suggest.next<String>(held, 3, null, null, anyRead = true) as NextUp.Review).reason)
    }

    @Test
    fun `Home's card and the finish page agree with reviews due and after a break`() {
        // #1666: the loop above runs with nothing due. With reviews due, a backlog or days away, Home's card is the
        // finish page's state as #1649 and #1852 say: a return leads with reviews whatever the stop says, and after a
        // chapter today any due short of the stop (#1714); at the stop its reviews are the stop's card, backlog or not, so it holds (#1655); else Read
        // within the day, reviews at the stop when any are due (naming the finish page's reason), else Good for today
        // with the easy read under it.
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        for (newToday in listOf(0, 5, 17, 19, 20, 23)) for (adding in listOf(0, 1, 3, 4, 25)) for (minutes in listOf(0.0, 21.0))
            for (shown in listOf(false, true)) for (due in listOf(0, 4, 60)) for (away in listOf(0, Suggest.AWAY_DAYS)) for (overdue in listOf(false, true))
            for (read in listOf(true, false)) {
                // A day with a chapter read isn't a return: [Suggest.daysAway] is 0 once anything's done today.
                if (read && away > 0) continue
                val pace = pace(newToday, minutes = minutes, shown = shown, due = due, read = read)
                val current = Candidate("Mountain Day 2", newWords = adding, teachesGrammar = false)
                val home = Suggest.next(pace, due, current, easy, anyRead = true, daysAway = away, overdue = overdue)
                val stop = pace.today(adding)
                val label = "$newToday today, Next adds $adding, $minutes minutes, stop shown $shown, $due due, $away days away, overdue $overdue, read $read"
                val back = away >= Suggest.AWAY_DAYS
                // Before the day's first chapter no backlog leads, and the kana card's sitting stops at the kana (#1412).
                if (!read) {
                    assertFalse(pace.backlog, label)
                    if (home is NextUp.Read) assertEquals(0, Suggest.kanaFirst(home, away, pace).reviews, label)
                }
                // Short of the stop, after a chapter, any reviews due lead both (#1714), Next under them on the finish page.
                if (stop.homeLead == StopLead.NEXT && !stop.stopped && read && due > 0 && minutes < 20) {
                    assertTrue(pace.reviewsLead(due), label)
                    assertEquals(listOf(StopLead.REVIEWS, NextAs.OUTLINED, ReviewsAs.MAIN), listOf(stop.lead, stop.next, stop.reviews), label)
                }
                when {
                    pace.reviewsLead(due) && stop.homeLead == StopLead.NEXT && due > 0 -> {
                        val r = assertIs<NextUp.Review<String>>(home, label)
                        assertEquals(listOf(true, false, overdue, null), listOf(r.backlog, r.welcomeBack, r.catchUp, r.reason), label)
                        // The "or" line keeps the chapter while it fits, else the easy read, never a chapter past the stop.
                        assertEquals(if (stop.homeLead == StopLead.NEXT) current else easy, r.orRead, label)
                    }
                    // Back after a break, the chapter still leads, welcomed back, the reviews after it (#1721).
                    stop.homeLead == StopLead.NEXT -> {
                        val r = assertIs<NextUp.Read<String>>(home, label)
                        assertEquals(listOf(current, back, due), listOf(r.chapter, r.welcomeBack, r.orReview), label)
                    }
                    stop.homeLead == StopLead.REVIEWS -> {
                        val r = assertIs<NextUp.Review<String>>(home, label)
                        assertEquals(listOf(false, stop.reason, stop.passes, easy), listOf(r.backlog, r.reason, r.nextWouldPass, r.orRead), label)
                        // The finish page leads with the same reviews, backlog or not (#1852).
                        assertEquals(listOf(StopLead.REVIEWS, ReviewsAs.MAIN), listOf(stop.lead, stop.reviews), label)
                    }
                    else -> {
                        assertEquals(StopLead.GOOD_FOR_TODAY, stop.homeLead, label)
                        // Its easy read only while the day has time left (#1882), as the finish page's (DayStop.easyRead).
                        val button = when {
                            stop.easyRead && easy.easy -> StopButton.EASY_READ
                            // Past the day's time a short easy read in another story leads Next (#1967).
                            stop.timeUsed && easy.easy && easy.item != current.item -> StopButton.SHORT_READ
                            else -> StopButton.NEXT
                        }
                        val expected = NextUp.Done(current, easy, button)
                        assertEquals(expected, home, label)
                        assertEquals(!pace.reviewsTookDay, stop.easyRead, label)
                    }
                }
            }
    }

    @Test
    fun `with reviews leading at the words' stop, the finish page says the reviews are next, not that the day is done (#1852)`() {
        assertEquals("17 new words is enough for one day. Your reviews are next.", pace(17, due = 8).today(4).endPageLine)
        assertEquals("20 new words is enough for one day. Your reviews are next.", pace(20, due = 8).today(4).endPageLine)
        assertEquals("The next chapter would take you past today's new words. Your reviews are next.", pace(0, due = 8).today(25).endPageLine)
        // Nothing due, or the day's time used: Good for today leads and the line is the stop's own.
        assertEquals(pace(17).today(4).line, pace(17).today(4).endPageLine)
        assertEquals(pace(17, due = 8, minutes = 21.0).today(4).line, pace(17, due = 8, minutes = 21.0).today(4).endPageLine)
        // Kept reviewing past the day's time, the reviews lead again, but the reason is the full day's, which says so already.
        val kept = pace(0, due = 8, minutes = 21.0).copy(keepReviewing = true).today(4)
        assertEquals(StopLead.REVIEWS, kept.lead)
        assertEquals("You've done a full day's study. The next chapter will keep for tomorrow.", kept.endPageLine)
        // Short of the stop nothing changes.
        assertNull(pace(5, due = 8).today(3).endPageLine)
    }

    @Test
    fun `the warm-ups' stop never shows the words' line, even on a day the words' stop held`() {
        assertNull(pace(19, shown = true).today(0, warmUps = true).line)
        assertNull(pace(0, minutes = 21.0, shown = true).today(0, warmUps = true).line)
    }

    @Test
    fun `a chapter with nothing new is never held back on Home`() {
        // Held (#1620): Home leads with Good for today and tomorrow's chapter, and the easy read stays the "or" line.
        val held = pace(19, shown = true)
        val next = Candidate("Mountain Day 2", newWords = 1, teachesGrammar = false)
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Done(next, easy, StopButton.EASY_READ), Suggest.next(held, 0, next, easy, anyRead = true))
        assertTrue(Suggest.next(held, 5, next, easy, anyRead = true) is NextUp.Review, "with reviews due, Home's card is them (#1542)")
        // A chapter you're on with nothing new: with no other easy read, it's the "or" line.
        val easyNext = Candidate("Mountain Day 3", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Done(easyNext, easyNext, StopButton.EASY_READ), Suggest.next(held, 0, easyNext, null, anyRead = true))
        assertEquals(NextUp.Done(easyNext, easy, StopButton.EASY_READ), Suggest.next(held, 0, easyNext, easy, anyRead = true))
    }

    @Test
    fun `after a full day Home says Good for today even when the next chapter is an easy read (#1905)`() {
        // JWJ Returning Student's day 45: 124 answers took 14.5 minutes and five easy reads 6.8, 21.3 by the app's own
        // count, every review done. Home led with "Ch. 16 · Everyone's faces · Easy read" and never said the day was done.
        val day45 = Pace(0, 20, 0, 20, minutesToday = 21.3, readToday = true)
        val faces = Candidate("Miho's Manga 16", newWords = 0, teachesGrammar = false)
        val done = assertIs<NextUp.Done<String>>(Suggest.next(day45, 0, faces, null, anyRead = true))
        assertEquals(faces, done.tomorrow)
        // It's still there to read, never locked: a plain "or" line when it's short (#1882), else "or read … now".
        assertNull(done.easyRead, "no \"Time left?\" after a full day")
        assertEquals(faces, done.shortRead)
        assertNull(assertIs<NextUp.Done<String>>(Suggest.next(day45, 0, faces.copy(short = false), null, anyRead = true)).shortRead)
        // The finish page before it says the same, Next outlined under Good for today, and no sheet asks before it.
        val stop = day45.today(0)
        assertEquals(StopLead.GOOD_FOR_TODAY, stop.lead)
        assertEquals(NextAs.OUTLINED, stop.next)
        assertEquals("You've done a full day's study. The next chapter will keep for tomorrow.", stop.line)
        assertNull(stop.sheet)
        // With no chapter with new words open, only the easy read, it's tomorrow's too.
        assertEquals(NextUp.Done(faces, faces), Suggest.next(day45, 0, null, faces, anyRead = true))
        // Short of the day's time, or with nothing read today, the easy read leads as before.
        val short = day45.copy(minutesToday = 19.9)
        assertEquals(NextUp.Read(faces, ReadKind.NOTHING_NEW, 0, afterKana = 0), Suggest.next(short, 0, null, faces, anyRead = true))
        assertIs<NextUp.Read<String>>(Suggest.next(short, 0, faces, null, anyRead = true))
        assertIs<NextUp.Read<String>>(Suggest.next(day45.copy(readToday = false), 0, faces, null, anyRead = true))
    }

    @Test
    fun `the day's stop is checked before the easy read when it's all that's open, for every surface (#1928)`() {
        val day45 = Pace(0, 20, 0, 20, minutesToday = 21.3, readToday = true)
        val faces = Candidate("Miho's Manga 16", newWords = 0, teachesGrammar = false)
        val next = Candidate("Miho's Manga 17", newWords = 3, teachesGrammar = false)
        // The finish page's Next and the stop's record read this, as Home does: with only an easy read open, it's the subject.
        val only = assertNotNull(Suggest.stopBefore(day45, 0, null, faces))
        assertEquals(faces, only.chapter)
        assertTrue(only.stop.stopped && only.stop.keep)
        assertEquals(only.chapter, assertIs<NextUp.Done<String>>(Suggest.next(day45, 0, null, faces, anyRead = true)).tomorrow)
        // The chapter you're on comes first, an easy read beside it or not.
        assertEquals(next, Suggest.stopBefore(day45, 0, next, faces)?.chapter)
        assertEquals(day45.today(3), Suggest.stopBefore(day45, 0, next, faces)?.stop)
        // Short of the day's time an easy read alone is never stopped before: the words' limit doesn't hold it back.
        val short = day45.copy(minutesToday = 19.9, newToday = 25)
        assertNull(Suggest.stopBefore(short, 0, null, faces))
        assertNull(Suggest.stopBefore<String>(day45, 0, null, null))
    }

    @Test
    fun `the day's time names the whole day's study, not its reviews`() {
        // Hiragana only, day 11 (#1680): three chapters read and 8 minutes of reviews made the day's 20.
        val day11 = Pace(9, 20, 6, 20, minutesToday = 26.6, readToday = true)
        val stop = day11.today(4)
        assertEquals(StopReason.REVIEWS, stop.reason)
        assertEquals("You've done a full day's study. The next chapter will keep for tomorrow.", stop.line)
        assertEquals("You've done a full day's study. This one adds 4 new words and will keep for tomorrow.", stop.sheet)
        // The new words' reasons are as they were.
        assertEquals("9 new words is enough for one day. The next chapter would take you past about 20 new words today. " +
            "They'll stick better after a night's sleep.", day11.today(12).line)
    }

    @Test
    fun `the Review button counts the cards the sitting takes, as its header does`() {
        // Day 11 (#1681): 6 due and 3 words just read coming due in the next few minutes. The sitting's header leads with
        // 9 learning and says "6 due now, plus 3 coming due", so the button says 9 too.
        val day11 = Pace(9, 20, 6, 20, reviewsAhead = 3)
        assertEquals("9 cards", day11.reviewsLabel)
        assertEquals("6 due now, plus 3 coming due in the next few minutes.", StudySession.comingDueLine(9, StudySession.ComingDue(3, 0)))
        // All due, it's the due count as before; with none due the sitting isn't offered, so the ones ahead don't count.
        assertEquals("6 due", day11.copy(reviewsAhead = 0).reviewsLabel)
        assertEquals("0 due", day11.copy(reviewsDue = 0).reviewsLabel)
        assertEquals("1 due", reviewCards(1, 0))
    }

    @Test
    fun `the Review tab and its badge count the cards the sitting takes, as Home's card does (#1696)`() {
        // 38 due (2 new, 5 learning, 31 due) and 3 words just read coming due: Home says "Review 41 cards", the sitting's
        // header 41, so Today and the badge say 41 too.
        assertEquals(41, sittingCards(38, 3))
        assertEquals("41 cards", reviewCards(38, 3))
        // All due, it's the due count; with none due there's no sitting, so the ones ahead alone count nothing.
        assertEquals(38, sittingCards(38, 0))
        assertEquals(0, sittingCards(0, 3))
    }

    @Test
    fun `a kana sitting's cards are the ones a review sitting would take, the cards coming due too (#1996)`() {
        val next = Candidate("Kenta's Village 6", newWords = 3, teachesGrammar = false)
        for (due in listOf(1, 22, 57)) for (ahead in listOf(0, 3)) for (read in listOf(false, true)) for (minutes in listOf(4.0, 30.0)) {
            val pace = pace(3, minutes = minutes, due = due, read = read).copy(reviewsAhead = ahead)
            val home = Suggest.next(pace, due, next, null, anyRead = true)
            val first = Suggest.kanaFirst(home, daysAway = 0, pace = pace)
            val label = "$due due, $ahead ahead, read $read, $minutes minutes"
            // Going on to cards at all, it's the count the Review tab and its badge give ([Pace.sittingCards]); else none.
            assertEquals(if (first.reviews > 0) pace.sittingCards else 0, first.cards, label)
            // The cards due alone time them, as SittingPace adds the ones ahead itself.
            assertEquals(if (first.reviews > 0) due else 0, first.reviews, label)
        }
    }

    @Test
    fun `before the day's first chapter, word reviews wait for it however many are due (#1412)`() {
        // JWJ Student's Hiragana-only learner on day 15: 57 due every morning took the 20 minutes before any reading.
        val next = Candidate("Kenta's Village 6", newWords = 3, teachesGrammar = false)
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        for (due in listOf(4, 57, 120, 300)) {
            val morning = pace(0, due = due, read = false)
            assertFalse(morning.backlog, "$due due")
            // The chapter leads, the reviews its quieter way in ("or review 57 due"), and kana practice leading stops at the kana.
            val home = Suggest.next(morning, due, next, easy, anyRead = true)
            assertEquals(NextUp.Read(next, ReadKind.NEXT, due, afterKana = 0), home, "$due due")
            assertEquals(KanaFirst(welcomeBack = false, then = home, reviews = 0), Suggest.kanaFirst(home, daysAway = 0, pace = morning))
            // A pile is said under the chapter in place of another story's chapter alongside it; a few due leave that line be.
            val other = Candidate("Rush Hour 1", newWords = 2, teachesGrammar = false)
            val aside = assertIs<NextUp.Read<String>>(Suggest.next(morning, due, next, easy, anyRead = true, alongside = other), "$due due")
            assertEquals(if (morning.pile) null else other, aside.orRead, "$due due")
            // So does an easy read, with no chapter you're on.
            val easyFirst = Suggest.next(morning, due, null, easy, anyRead = true)
            assertEquals(0, Suggest.kanaFirst(easyFirst, daysAway = 0, pace = morning).reviews, "$due due")
            // The over-limit sheet and the finish page aren't moved: neither comes before a chapter is read.
            assertEquals(StopLead.NEXT, morning.today(next.newWords, due = due).homeLead)

            // Once a chapter is read, the reviews lead however few (#1714), and kana go on to them in one sitting.
            val read = pace(3, minutes = 4.0, due = due)
            val after = Suggest.next(read, due, next, easy, anyRead = true)
            assertEquals(NextUp.Review(due, backlog = true, orRead = next), after, "$due due")
            assertEquals(due, Suggest.kanaFirst(after, daysAway = 0, pace = read).reviews)
        }
        // A return after days away reads first too (#1721): the chapter, welcomed back, the reviews after it.
        val back = Suggest.next(pace(0, due = 57, read = false), 57, next, easy, anyRead = true, daysAway = Suggest.AWAY_DAYS)
        assertEquals(NextUp.Read(next, ReadKind.NEXT, 57, afterKana = 0, welcomeBack = true), back)
        assertEquals(KanaFirst(welcomeBack = true, then = back, reviews = 0), Suggest.kanaFirst(back, daysAway = Suggest.AWAY_DAYS))
        // With nothing to read, the reviews are all there is, so they lead, welcomed back after a break.
        assertEquals(NextUp.Review<String>(57, backlog = false, orRead = null), Suggest.next(pace(0, due = 57, read = false), 57, null, null, anyRead = true))
        assertEquals(
            NextUp.Review<String>(57, backlog = true, orRead = null, welcomeBack = true),
            Suggest.next(pace(0, due = 57, read = false), 57, null, null, anyRead = true, daysAway = Suggest.AWAY_DAYS),
        )
    }

    @Test
    fun `the stop's title is its reason in Home's words, which the Read tab's nudge leads with (#1741)`() {
        val words = pace(17).today(5)
        assertEquals("17 new words is enough for one day", words.title)
        assertTrue(words.line!!.startsWith("${words.title}."))
        assertEquals("The next chapter would take you past about 20 new words today. They'll stick better after a night's sleep.", words.nudgeLine)
        val time = pace(4, minutes = 21.0).today(3)
        assertEquals(FULL_DAY_STUDY, time.title)
        assertEquals("The next chapter will keep for tomorrow.", time.nudgeLine)
        // Before any new word, the chapter is the reason, as Home and the finish page say, in one sentence.
        val big = pace(0).today(25)
        assertEquals("The next chapter would take you past today's new words", big.title)
        assertNull(big.nudgeLine)
        // No stop, no title; the warm-ups' stop gives the kana's reason, not this.
        assertNull(pace(5).today(3).title)
        assertNull(pace(0).today(0, warmUps = true).title)
    }

    @Test
    fun `the day's first chapter leads Home and stops the kana card at the kana, however many new words it brings (#1742)`() {
        // About 5 a day, a morning with nothing done, 12 reviews due and a 7-word chapter next: it leads, the reviews its
        // "or" line, and a kana card leading goes on to the chapter, not the cards (afterKana 0), as any morning does.
        val morning = pace(0, due = 12, limit = 5, read = false)
        val ch = Candidate("kenta/6", newWords = 7, teachesGrammar = false)
        val easy = Candidate("wait", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Read(ch, ReadKind.NEXT, 12, afterKana = 0), Suggest.next(morning, 12, ch, easy, anyRead = true))
        // No over-limit sheet before it, as nothing stops the day.
        assertNull(morning.today(7).sheet)
        // Read, the next one past the guide waits for tomorrow and the reviews lead, as before.
        val after = pace(7, due = 12, limit = 5)
        val next = Suggest.next(after, 12, Candidate("kenta/7", newWords = 3, teachesGrammar = false), easy, anyRead = true)
        assertIs<NextUp.Review<String>>(next)
        assertEquals(StopReason.NEW_WORDS, next.reason)
    }

    @Test
    fun `the finish page's button under Good for today is the easy read at the new-word stop, else Next, and Home's card follows it (#1967)`() {
        val next = Candidate("Mountain Day 2", newWords = 3, teachesGrammar = false)
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        // At the new-word stop with time left, the easy read, where one is open; with none, Next.
        val words = pace(19).today(3)
        assertEquals(StopButton.EASY_READ, words.stopButton(easyReadOpen = true))
        assertEquals(StopButton.NEXT, words.stopButton(easyReadOpen = false))
        // Once the day's time is used, Next, easy read or not (#1882).
        val time = pace(4, minutes = 21.0).today(3)
        assertEquals(StopButton.NEXT, time.stopButton(easyReadOpen = true))
        // Past the day's time a short easy read leads it, in this story or another; with none, Next stays (#1967).
        assertEquals(StopButton.SHORT_READ, time.stopButton(easyReadOpen = true, shortReadOpen = true))
        assertEquals(StopButton.NEXT, time.stopButton(easyReadOpen = true, shortReadOpen = false))
        // Short of the day's time a short read changes nothing: the new-word stop's button is as before.
        assertEquals(StopButton.EASY_READ, words.stopButton(easyReadOpen = true, shortReadOpen = true))
        assertEquals(StopButton.NEXT, words.stopButton(easyReadOpen = false, shortReadOpen = true))
        // Where Good for today doesn't lead, there's no such button: short of the stop, or with reviews leading.
        assertNull(pace(4).today(3).stopButton(easyReadOpen = true))
        assertNull(pace(19, due = 5).today(3).stopButton(easyReadOpen = true))
        // Home's Good for today carries the same button, so its lines follow the finish page's.
        assertEquals(StopButton.EASY_READ, (Suggest.next(pace(19), 0, next, easy, anyRead = true) as NextUp.Done).button)
        assertEquals(StopButton.NEXT, (Suggest.next(pace(19), 0, next, null, anyRead = true) as NextUp.Done).button)
        assertEquals(StopButton.SHORT_READ, (Suggest.next(pace(4, minutes = 21.0), 0, next, easy, anyRead = true) as NextUp.Done).button)
        // Not when the easy read is a long one, nor when it is tomorrow's chapter itself.
        assertEquals(StopButton.NEXT, (Suggest.next(pace(4, minutes = 21.0), 0, next, easy.copy(short = false), anyRead = true) as NextUp.Done).button)
        assertEquals(StopButton.NEXT, (Suggest.next(pace(4, minutes = 21.0), 0, easy, null, anyRead = true) as NextUp.Done).button)
    }
}
