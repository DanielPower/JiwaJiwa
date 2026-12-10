package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Disabled

/**
 * The day's stop ([Pace.today]): every rule that decides whether Good for today shows, what leads on the finish page
 * and Home, how Next and the reviews are offered and whether the over-limit sheet asks, in one place (#1487, #1528,
 * #1529, #1597, #1611, #1620). Each surface's own tests only check that it draws what this says.
 */
class DayStopTest {
    private fun pace(newToday: Int, reviewed: Int = 0, shown: Boolean = false, due: Int = 0, nudge: Int = 50, limit: Int = 20) =
        Pace(newToday, limit, due, nudge, reviewedToday = reviewed, stopShown = shown)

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
        val held: Boolean = false,
        val passes: Boolean = false,
        // At the words' or the reviews' stop with Good for today leading, an easy read takes the button under it (#1634).
        val easyRead: Boolean = stopped && reason != StopReason.WARM_UPS && lead == StopLead.GOOD_FOR_TODAY,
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
        // An easy read adds nothing, so it's never a reason to stop.
        Case("a 0-new-word chapter at the limit", pace(20), adding = 0, stopped = false),
        Case("a 0-new-word chapter after a day of reviews", pace(0, reviewed = 75), adding = 0, stopped = false),
        // Once the stop has come it holds until tomorrow whatever Next adds (#1620), and it's kept only the first time.
        Case("held, Next fits", pace(19, shown = true), adding = 1, stopped = true, reason = StopReason.NEW_WORDS, held = true),
        Case("held, Next is an easy read", pace(19, shown = true), adding = 0, stopped = true, reason = StopReason.NEW_WORDS, held = true),
        Case("held, Next would pass", pace(19, shown = true), adding = 3, stopped = true, reason = StopReason.NEW_WORDS, held = true, passes = true),
        Case("the next study day starts afresh", pace(19), adding = 1, stopped = false),
        // Only a chapter bigger than the whole limit stops a day with none started; once it isn't Next, nothing holds.
        Case("shown with no new words today", pace(0, shown = true), adding = 4, stopped = false),
        Case("shown with no new words today, the big chapter still Next", pace(0, shown = true), adding = 25, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        // A day of reviews half again the review nudge stops it before a chapter with new words (#1611).
        Case("reviews took the day", pace(0, reviewed = 75), adding = 4, stopped = true, reason = StopReason.REVIEWS),
        Case("reviews one short", pace(0, reviewed = 74), adding = 4, stopped = false),
        Case("the review nudge off", pace(0, reviewed = 500, nudge = 0), adding = 4, stopped = false),
        // Past the day's new words too, the new words are the reason given.
        Case("reviews took the day and Next would pass", pace(20, reviewed = 75), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true),
        Case("reviews took the day, held before an easy read", pace(0, reviewed = 75, shown = true), adding = 0, stopped = true, reason = StopReason.REVIEWS, held = true),
        Case("reviews took the day, held", pace(0, reviewed = 75, shown = true), adding = 4, stopped = true, reason = StopReason.REVIEWS, held = true),
        // Today's warm-ups done stop the day on their own (#1147), Next's words not counted, so it's kept by no rule here;
        // Home's card shows them from Suggest.warmUpsDone, not as the words' stop.
        Case("warm-ups done", pace(0), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true),
        Case("warm-ups done, Arrival 1 next", pace(0), adding = 15, stopped = true, reason = StopReason.WARM_UPS, warmUps = true),
        // On a day the words' stop already holds (#1620), the warm-ups' stop is still the reason, and neither keeps it
        // again nor offers the words' easy read (#1666).
        Case("warm-ups done, the words' stop held", pace(19, shown = true), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true, held = true, homeLead = StopLead.GOOD_FOR_TODAY),
        // Reviews due at the stop: a quiet link under Good for today on the finish page (#1531), Home's card itself (#1542).
        Case("at the stop with reviews due", pace(20, due = 10), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true, reviews = ReviewsAs.LINK, homeLead = StopLead.REVIEWS),
        // With a backlog they lead both, Next outlined under them.
        Case("at the stop with a backlog", pace(20, due = 50), adding = 4, stopped = true, reason = StopReason.NEW_WORDS, passes = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN, homeLead = StopLead.REVIEWS),
        Case("a backlog within the limit", pace(5, due = 50), adding = 3, stopped = false, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN),
        // Reviews lead the finish page only with a backlog, not for the new-word limit alone (#282), nor with the nudge off.
        Case("past the limit, one short of a backlog", pace(25, due = 49), adding = 3, stopped = true, reason = StopReason.NEW_WORDS, passes = true, reviews = ReviewsAs.LINK, homeLead = StopLead.REVIEWS),
        Case("past the limit, the nudge off", pace(25, due = 500, nudge = 0), adding = 3, stopped = true, reason = StopReason.NEW_WORDS, passes = true, reviews = ReviewsAs.LINK, homeLead = StopLead.REVIEWS),
        // At the limit with an easy read Next, reviews are offered under it, outlined.
        Case("at the limit, an easy read Next and reviews due", pace(20, due = 10), adding = 0, stopped = false, reviews = ReviewsAs.OUTLINED),
        // Short of the nudge and the stop, reviews due aren't offered on the finish page.
        Case("reviews due within the limit", pace(17, due = 10), adding = 3, stopped = false),
        // No Next: reviews lead when any are due, else nothing does.
        Case("no Next, reviews due", pace(20, due = 10), adding = 0, stopped = false, lead = StopLead.REVIEWS, next = NextAs.NONE, reviews = ReviewsAs.MAIN, hasNext = false),
        // Held with no Next: nothing to put under Good for today, and Home still holds it.
        Case("held, no Next", pace(19, shown = true), adding = 0, stopped = true, reason = StopReason.NEW_WORDS, held = true, lead = StopLead.NONE, next = NextAs.NONE, easyRead = true, hasNext = false),
        // The warm-ups' stop with reviews due: only a backlog leads over Good for today.
        Case("warm-ups done, a few reviews due", pace(0, due = 10), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true),
        Case("warm-ups done, a backlog", pace(0, due = 50), adding = 0, stopped = true, reason = StopReason.WARM_UPS, warmUps = true, lead = StopLead.REVIEWS, reviews = ReviewsAs.MAIN),
        Case("no Next, nothing due", pace(20), adding = 0, stopped = false, lead = StopLead.NONE, next = NextAs.NONE, hasNext = false),
    )

    @Test
    fun `every surface's stop comes from one state`() {
        for (c in cases) {
            val s = c.pace.today(c.adding, hasNext = c.hasNext, warmUps = c.warmUps)
            val expected = listOf(c.stopped, c.reason, c.held, c.passes, c.lead, c.next, c.reviews, c.homeLead, c.easyRead, c.keep)
            val actual = listOf(s.stopped, s.reason, s.held, s.passes, s.lead, s.next, s.reviews, s.homeLead, s.easyRead, s.keep)
            assertEquals(expected, actual, "${c.name}: stopped, reason, held, passes, lead, next, reviews, homeLead, easyRead, keep")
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
        assertEquals("You've done a full day of reviews (75 answers). The next chapter will keep for tomorrow.", pace(0, reviewed = 75).today(4).line)
        assertEquals("You've done a full day of reviews (2 answers). The next chapter will keep for tomorrow.", pace(0, reviewed = 2, nudge = 1).today(1).line)
        assertEquals("20 new words is enough for one day. They'll stick better after a night's sleep.", pace(20, reviewed = 75).today(4).line)
        assertNull(pace(0, reviewed = 75).today(0).line)
        // Held (#1620): Next fits within the guide, so the line doesn't say it would pass it; past the guide it says so.
        val held = pace(19, shown = true)
        assertEquals("19 new words is enough for one day. They'll stick better after a night's sleep.", held.today(1).line)
        assertEquals("19 new words is enough for one day. They'll stick better after a night's sleep.", held.today(0).line)
        assertEquals(pace(19).today(3).line, held.today(3).line)
        assertNull(pace(0, shown = true).today(4).line)
        assertEquals("You've done a full day of reviews (75 answers). The next chapter will keep for tomorrow.", pace(0, reviewed = 75, shown = true).today(0).line)
        // The warm-ups' stop has a line of its own (the kana's), so none from the words.
        assertNull(pace(0).today(15, warmUps = true).line)
    }

    @Test
    fun `the over-limit sheet asks only before a chapter that would pass the limit, saying the meter's count until the limit`() {
        // 18 of about 20 and a chapter with 5: it would pass the limit, but 18 isn't more than a day needs (#1527).
        assertEquals("You've started 18 of about 20 new words today. This one adds 5, past today's new words.", pace(18).today(5).sheet)
        assertEquals("You've started 19 of about 20 new words today. This one adds 2, past today's new words.", pace(19).today(2).sheet)
        assertEquals("You've started 20 new words today, more than a day usually needs. This adds 5 more.", pace(20).today(5).sheet)
        assertEquals("You've started 23 new words today, more than a day usually needs. This adds 5 more.", pace(23).today(5).sheet)
        // Nothing started yet, and a chapter bigger than the whole day's limit: no "You've started 0".
        assertEquals("This one adds 27 new words, more than the usual 20 or so a day.", pace(0).today(27).sheet)
        assertEquals("You've started 1 new word today, more than a day usually needs. This adds 3 more.", pace(1, limit = 1).today(3).sheet)
        // It never asks within the limit, before an easy read, or for a stop that only holds or that reviews brought.
        assertNull(pace(18).today(2).sheet)
        assertNull(pace(20).today(0).sheet, "nothing new never goes over")
        assertNull(pace(19, shown = true).today(1).sheet)
        assertNull(pace(0, reviewed = 75).today(4).sheet)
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
        for (newToday in 0..25) for (adding in 0..10) for (reviewed in listOf(0, 74, 75, 112)) for (shown in listOf(false, true)) {
            val pace = pace(newToday, reviewed = reviewed, shown = shown)
            val home = Suggest.next(pace, 0, Candidate("next", newWords = adding, teachesGrammar = false), null, anyRead = true)
            val stop = pace.today(adding)
            val label = "$newToday today, Next adds $adding, $reviewed answers, stop shown $shown"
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
        val passing = pace(19, reviewed = 75, due = 3)
        assertEquals(StopReason.NEW_WORDS, passing.today(3).reason)
        assertEquals(StopReason.NEW_WORDS, (Suggest.next(passing, 3, next, easy, anyRead = true) as NextUp.Review).reason)
        // Case 2: at the limit after a full day of reviews, the stop held and Next an easy read: the finish page says
        // a full day of reviews, and so does Home's card.
        val held = pace(20, reviewed = 75, shown = true, due = 3)
        val easyNext = Candidate("Mountain Day 3", newWords = 0, teachesGrammar = false)
        assertEquals(StopReason.REVIEWS, held.today(0).reason)
        assertEquals(StopReason.REVIEWS, (Suggest.next(held, 3, easyNext, null, anyRead = true) as NextUp.Review).reason)
        // With nothing due, Good for today offers that chapter as the easy read, as the finish page's button does (#1634).
        assertEquals(NextUp.Done(easyNext, easyNext), Suggest.next(held.copy(reviewsDue = 0), 0, easyNext, null, anyRead = true))
        // Reviews with no chapter to stop before give no stop reason.
        assertNull((Suggest.next<String>(held, 3, null, null, anyRead = true) as NextUp.Review).reason)
    }

    @Test
    fun `Home's card and the finish page agree with reviews due and after a break`() {
        // #1666: the loop above runs with nothing due. With reviews due, a backlog or days away, Home's card is the
        // finish page's state as #1542 and #1649 say: a backlog or a return leads with reviews whatever the stop says;
        // else Read within the day, reviews at the stop when any are due (naming the finish page's reason), else Good
        // for today with the easy read under it.
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        for (newToday in listOf(0, 5, 17, 19, 20, 23)) for (adding in listOf(0, 1, 3, 4, 25)) for (reviewed in listOf(0, 75))
            for (shown in listOf(false, true)) for (due in listOf(0, 4, 60)) for (away in listOf(0, Suggest.AWAY_DAYS)) for (overdue in listOf(false, true)) {
                val pace = pace(newToday, reviewed = reviewed, shown = shown, due = due)
                val current = Candidate("Mountain Day 2", newWords = adding, teachesGrammar = false)
                val home = Suggest.next(pace, due, current, easy, anyRead = true, daysAway = away, overdue = overdue)
                val stop = pace.today(adding)
                val label = "$newToday today, Next adds $adding, $reviewed answers, stop shown $shown, $due due, $away days away, overdue $overdue"
                val back = away >= Suggest.AWAY_DAYS
                when {
                    (pace.backlog || back) && due > 0 -> {
                        val r = assertIs<NextUp.Review<String>>(home, label)
                        assertEquals(listOf(true, back, overdue && !back, null), listOf(r.backlog, r.welcomeBack, r.catchUp, r.reason), label)
                        // The "or" line keeps the chapter while it fits, else the easy read, never a chapter past the stop.
                        assertEquals(if (stop.homeLead == StopLead.NEXT) current else easy, r.orRead, label)
                    }
                    stop.homeLead == StopLead.NEXT -> assertEquals(current, assertIs<NextUp.Read<String>>(home, label).chapter, label)
                    stop.homeLead == StopLead.REVIEWS -> {
                        val r = assertIs<NextUp.Review<String>>(home, label)
                        assertEquals(listOf(false, stop.reason, stop.passes, easy), listOf(r.backlog, r.reason, r.nextWouldPass, r.orRead), label)
                        // The finish page has Good for today over a quiet reviews link there (#1531); only a backlog leads it with them.
                        assertEquals(StopLead.GOOD_FOR_TODAY, stop.lead, label)
                        assertEquals(ReviewsAs.LINK, stop.reviews, label)
                    }
                    else -> {
                        assertEquals(StopLead.GOOD_FOR_TODAY, stop.homeLead, label)
                        assertEquals(NextUp.Done(current, easy), home, label)
                    }
                }
            }
    }

    @Disabled("#1667: a warm-up's end page on a day the words' stop held shows the words' line beside the kana's")
    @Test
    fun `the warm-ups' stop never shows the words' line, even on a day the words' stop held`() {
        assertNull(pace(19, shown = true).today(0, warmUps = true).line)
        assertNull(pace(0, reviewed = 75, shown = true).today(0, warmUps = true).line)
    }

    @Test
    fun `a chapter with nothing new is never held back on Home`() {
        // Held (#1620): Home leads with Good for today and tomorrow's chapter, and the easy read stays the "or" line.
        val held = pace(19, shown = true)
        val next = Candidate("Mountain Day 2", newWords = 1, teachesGrammar = false)
        val easy = Candidate("Late Practice", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Done(next, easy), Suggest.next(held, 0, next, easy, anyRead = true))
        assertTrue(Suggest.next(held, 5, next, easy, anyRead = true) is NextUp.Review, "with reviews due, Home's card is them (#1542)")
        // A chapter you're on with nothing new: with no other easy read, it's the "or" line.
        val easyNext = Candidate("Mountain Day 3", newWords = 0, teachesGrammar = false)
        assertEquals(NextUp.Done(easyNext, easyNext), Suggest.next(held, 0, easyNext, null, anyRead = true))
        assertEquals(NextUp.Done(easyNext, easy), Suggest.next(held, 0, easyNext, easy, anyRead = true))
        // Before the stop, never: an easy read leads after a day of reviews.
        assertFalse(pace(0, reviewed = 75).today(0).stopped)
    }
}
