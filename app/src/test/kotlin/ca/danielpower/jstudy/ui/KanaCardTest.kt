package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import ca.danielpower.jstudy.core.CardsDue
import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.StopButton
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.KanaOffer
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.ReadKind
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.core.kanaThenCards
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.data.WarmUpsDone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home's card while kana lead (#842): one sitting, one time, and the chapter named with its story. */
class KanaCardTest {
    private fun chapter(series: String, number: Int, chapters: Int = 12, prologue: Boolean = false): Candidate<ChapterEntry> {
        val stories = (1..chapters).map { PathStory("$series/$it", "Part $it", "", emptyList()) }
        val path = PathSeries(series, series, "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) }, prologue = prologue)
        val c = path.chapters[number - 1]
        return Candidate(ChapterEntry(path, c, StoryRow(number.toLong(), c.story.id), StepGap(emptyList(), emptyList(), 0), null), 3, false)
    }

    private val arrival9 = chapter("Arrival", 9)
    private val checks = KanaCounts(new = 0, check = 20, clear = 31, total = 105, learning = 40)
    /** A day with no learning cards ahead of their time, so the card counts only the cards due. */
    private val noAhead = Pace(newToday = 0, limit = 20, reviewsDue = 0, dayMinutes = 20)

    private fun card(next: NextUp<ChapterEntry>, daysAway: Int = 1, kana: KanaCounts = checks) =
        kanaCard(kana, Suggest.kanaFirst(next, daysAway, noAhead))

    @Test
    fun `the cards the sitting takes ahead are counted as the Review tab counts them, and timed once (#1996)`() {
        // The newcomer pass's day 22: 22 due and 3 learning cards coming due in the next few minutes. The Review tab, its
        // badge and the sitting's header say 25 ([Pace.sittingCards]); Home's card said 22.
        val pace = Pace(newToday = 3, limit = 20, reviewsDue = 22, dayMinutes = 20, readToday = true, reviewsAhead = 3)
        val next = NextUp.Read(arrival9, ReadKind.NEXT, orReview = 22)
        val due = CardsDue(settled = 22, ahead = CardsDue(stepped = 3))
        val c = kanaCard(checks, Suggest.kanaFirst(next, 0, pace), due = due)
        assertEquals(pace.sittingCards, c.cards)
        assertEquals(kanaThenCards(pace.sittingCards), c.title)
        assertEquals("Kana, then 25 word cards", c.title)
        // The time is the sitting's, the 3 ahead counted once: as for 22 due with the same 3 ahead.
        val timed = Suggest.sittingMinutes(checks, 22, SittingPace.DEFAULT, due)
        assertEquals("20 kana to check · About\u00A0$timed\u00A0minutes", c.sub)
        // Before the day's first chapter the sitting stops at the kana, ahead or not.
        val morning = pace.copy(readToday = false, newToday = 0)
        val first = Suggest.next(morning, 22, arrival9, null, anyRead = true)
        assertEquals(0, kanaCard(checks, Suggest.kanaFirst(first, 0, morning), due = due).cards)
    }

    @Test
    fun `with reviews due, the card is one sitting of kana then the words, and the time counts both`() {
        val c = card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 34))
        assertEquals("Today's practice", c.tag)
        assertEquals("Kana, then 34 word cards", c.title)
        // 20 checks at 4 s and 34 reviews at 10 s, 1 in 8 of each missed, read for 5 s more and asked again (#1114,
        // #1321): 519 s, about 9 minutes, where the kana alone were 2.
        assertEquals("20 kana to check · About\u00A09\u00A0minutes", c.sub)
        assertEquals(34, c.cards)
        assertEquals("read Arrival: Part 9 first", c.alt)
        assertEquals(arrival9.item, c.read)
        // At your own measured pace: quicker answers, fewer misses.
        assertEquals("About\u00A05\u00A0minutes", kanaCard(checks, Suggest.kanaFirst(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 34), 1, noAhead), SittingPace(3.0, 6.0, 0.05, 0.05)).sub.substringAfter(" · "))
        // Words started yesterday come back at each learning step, so 34 of them take longer (#1114).
        val fresh = kanaCard(checks, Suggest.kanaFirst(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 34), 1, noAhead), due = CardsDue(fresh = 34))
        assertEquals("Kana, then 34 word cards", fresh.title)
        assertEquals("20 kana to check · About\u00A017\u00A0minutes", fresh.sub)
    }

    @Test
    fun `a set held back for the checks still counts in the time, and the Review tab says it comes after them`() {
        val held = checks.copy(held = 5)
        // 20 checks and 5 new kana asked 3 times at 4 s, with 1 in 8 missed and asked again, plus the set's pages: 249 s.
        // The title says what follows the checks, so the line counts them alone (W3).
        assertEquals("Kana check, then 5 new", card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0), kana = held).title)
        assertEquals("20 kana · About\u00A05\u00A0minutes", card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0), kana = held).sub)
        assertEquals("20 kana to check, then 5\u00A0new", kanaTodayLine(held))
    }

    @Test
    fun `a warm-up is named as one beside its story, never as a chapter (#1327)`() {
        val warmUp = chapter("kana-prologue", 4, chapters = 5, prologue = true).item
        assertEquals("Warm-up 4", warmUp.tag)
        assertEquals("Part 9", arrival9.item.tag)
        assertEquals("Warm-up 4", shortName(warmUp))
    }

    @Test
    fun `under reviews, a story not yet begun is one to start, named with its story (#1485)`() {
        val letter1 = chapter("The Letter", 1)
        assertEquals("start The Letter: Part 1", orKeepReadingLine(letter1))
        assertEquals("start the story “Ramen\u00a0Night”", orKeepReadingLine(chapter("Ramen Night", 1, chapters = 1)))
        // A chapter of it read, or this one left part way: it's begun.
        assertEquals("keep reading Arrival: Part 9", orKeepReadingLine(arrival9.copy(storyRead = true)))
        assertEquals("keep reading The Letter: Part 1", orKeepReadingLine(letter1.copy(opened = true)))
    }

    @Test
    fun `the done card names tomorrow's chapter with its story (#1401)`() {
        assertEquals("Arrival: Part 9 tomorrow", doneTomorrow(NextUp.Done(arrival9, arrival9)))
        // A one-chapter story starts the title, so its "the" is capital.
        val dayOff = chapter("Day Off", 1, chapters = 1)
        assertEquals("The story “Day\u00a0Off” tomorrow", doneTomorrow(NextUp.Done(dayOff, dayOff)))
        assertEquals("Warm-up 4 tomorrow", doneTomorrow(chapter("kana-prologue", 4, chapters = 5, prologue = true).let { NextUp.Done(it, it) }))
    }

    @Test
    fun `under Good for today an easy read is said to have no new words (#1634)`() {
        val wait = chapter("The Wait", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        // Tomorrow's chapter is offered under it too, never locked, as the finish page's Next is (#1661).
        assertEquals("Time left? The story “The\u00a0Wait” has no new words.\nor read Arrival: Part 9 now", doneLineUnder(NextUp.Done(arrival9, wait, StopButton.EASY_READ)))
        val easyNext = arrival9.copy(newWords = 0, teachesGrammar = false)
        assertEquals("Time left? Arrival: Part 9 has no new words.", doneLineUnder(NextUp.Done(easyNext, easyNext, StopButton.EASY_READ)))
        // With a new word or a lesson it isn't an easy read: the chapter is only offered to read now.
        assertEquals("or read Arrival: Part 9 now", doneLineUnder(NextUp.Done(arrival9, arrival9.copy(newWords = 3))))
        val lesson = arrival9.copy(newWords = 0, teachesGrammar = true)
        assertEquals("or read Arrival: Part 9 now", doneLineUnder(NextUp.Done(lesson, lesson)))
    }

    @Test
    fun `once the day's time is used Good for today never asks about time left (#1882)`() {
        // JWJ Student's Dec 21: a sitting ended at the day's time, then Home said "A full day's study. 5 cards keep for
        // tomorrow." over "Time left? Day Off has no new words.". The easy read stays, the lightest way on, as a plain
        // "or" line with no question (Lesson Planner's review).
        val dayOff = chapter("Day Off", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        val used = Pace(12, 20, 5, 20, minutesToday = 21.0, readToday = true)
        val done = Suggest.next(used, 5, arrival9, dayOff, anyRead = true) as NextUp.Done
        assertEquals("A full day's study. 5 cards keep for tomorrow.", doneSub(done, used, null))
        assertEquals("or read the story “Day\u00a0Off” · no new words\nor keep reviewing · 5 cards\nor read Arrival: Part 9 now", doneLineUnder(done, used))
        // Only a short one: one longer than a short read is left out.
        val long = Suggest.next(used, 5, arrival9, dayOff.copy(short = false), anyRead = true) as NextUp.Done
        assertEquals("or keep reviewing · 5 cards\nor read Arrival: Part 9 now", doneLineUnder(long, used))
        // Short of the day's time, the words' stop still offers the easy read (#1634).
        val words = Pace(19, 20, 0, 20, minutesToday = 10.0, readToday = true)
        assertEquals("Time left? The story “Day\u00a0Off” has no new words.\nor read Arrival: Part 9 now", doneLineUnder(Suggest.next(words, 0, arrival9, dayOff, anyRead = true) as NextUp.Done, words))
    }

    @Test
    fun `at the day's stop Good for today shows one way on and folds the rest under one line (#2035, #2068)`() {
        val dayOff = chapter("Day Off", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        // #2035: the day's time used with a short easy read and cards left. Three "or" lines were drawn; now the easy read,
        // which the finish page gives its button, shows, and keeping on and tomorrow's chapter fold, in that order.
        val used = Pace(12, 20, 5, 20, minutesToday = 21.0, readToday = true)
        val done = Suggest.next(used, 5, arrival9, dayOff, anyRead = true) as NextUp.Done
        assertEquals(StopButton.SHORT_READ, done.button)
        assertEquals(DoneChoices(DoneOr.SHORT_READ, listOf(DoneOr.KEEP, DoneOr.ALT)), doneChoices(done, used))
        // A long easy read isn't offered: the finish page's button is Next, so tomorrow's chapter shows, keeping on folds.
        val long = Suggest.next(used, 5, arrival9, dayOff.copy(short = false), anyRead = true) as NextUp.Done
        assertEquals(DoneChoices(DoneOr.ALT, listOf(DoneOr.KEEP)), doneChoices(long, used))
        // #2068's d204: past the day's time with nothing left to review, the short read shows and tomorrow's chapter folds.
        val clear = used.copy(reviewsDue = 0)
        assertEquals(DoneChoices(DoneOr.SHORT_READ, listOf(DoneOr.ALT)), doneChoices(Suggest.next(clear, 0, arrival9, dayOff, anyRead = true) as NextUp.Done, clear))
        // At the words' stop with time left, "Time left?" shows, tomorrow's chapter folds.
        val words = Pace(19, 20, 0, 20, minutesToday = 10.0, readToday = true)
        assertEquals(DoneChoices(DoneOr.TIME_LEFT, listOf(DoneOr.ALT)), doneChoices(Suggest.next(words, 0, arrival9, dayOff, anyRead = true) as NextUp.Done, words))
        // A day with only tomorrow's chapter to offer has nothing to fold.
        assertEquals(DoneChoices(DoneOr.ALT, emptyList()), doneChoices(NextUp.Done(arrival9, arrival9), words))
        // The finish page keeps Next where Home has no line for its button: the first line shows, never none.
        assertEquals(DoneChoices(DoneOr.KEEP, listOf(DoneOr.ALT)), doneChoices(listOf(DoneOr.KEEP, DoneOr.ALT), null))
        assertEquals(DoneChoices(null, emptyList()), doneChoices(emptyList(), DoneOr.ALT))
        // Never more than one way shown, whichever lines are there.
        for (way in DoneOr.entries) assertEquals(way, doneChoices(DoneOr.entries, way).shown)
    }

    @Test
    fun `Home names the stop's reason as the finish page does (#1649)`() {
        // Case 1: 19 of about 20 and the day's 20 minutes used, and Arrival 9 adds 3, past the guide. The finish page blames
        // the new words, and so does Home: under Good for today with an easy read, and on the reviews card.
        val wait = chapter("The Wait", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        val passing = Pace(19, 20, 0, 20, minutesToday = 21.0, readToday = true)
        assertEquals("19 new words, every review done.", doneSub(Suggest.next(passing, 0, arrival9, wait, anyRead = true) as NextUp.Done, passing, null))
        val due = passing.copy(reviewsDue = 3)
        // With the day's time used the reviews keep for tomorrow (#1412), and Good for today says so with the same reason.
        assertEquals("19 new words. 3 cards keep for tomorrow.", doneSub(Suggest.next(due, 3, arrival9, wait, anyRead = true) as NextUp.Done, due, null))
        val kept = due.copy(keepReviewing = true)
        assertEquals("The next chapter would take you past today's new words", reviewCardWhy(Suggest.next(kept, 3, arrival9, wait, anyRead = true), kept))
        // Case 2: at the limit after the day's minutes, the stop held, and Next an easy read. The finish page says a full day of
        // reviews, and so does Home, with or without reviews due; its "or" line is that chapter, a plain line, not "Time
        // left?", as the day's time is used (#1882).
        val easy9 = arrival9.copy(newWords = 0, teachesGrammar = false)
        val held = Pace(20, 20, 0, 20, minutesToday = 21.0, readToday = true, stopShown = true)
        val done = Suggest.next(held, 0, easy9, null, anyRead = true) as NextUp.Done
        assertEquals("A full day's study, every review done.", doneSub(done, held, null))
        assertEquals("or read Arrival: Part 9 · no new words", doneLineUnder(done))
        val heldDue = held.copy(reviewsDue = 3)
        assertEquals("A full day's study. 3 cards keep for tomorrow.", doneSub(Suggest.next(heldDue, 3, easy9, null, anyRead = true) as NextUp.Done, heldDue, null))
        val heldKept = heldDue.copy(keepReviewing = true)
        assertEquals("A full day's study", reviewCardWhy(Suggest.next(heldKept, 3, easy9, null, anyRead = true), heldKept))
    }

    @Test
    fun `learning cards coming due in a few minutes come back today, they don't keep for tomorrow (#1717)`() {
        // Day 43: 17 of about 20, the sitting left with 29 learning cards due in 4 to 9 minutes and none due now, and the
        // day's time not used. Home said "29 cards keep for tomorrow", then asked for them 12 minutes on.
        val wait = chapter("The Wait", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        val left = Pace(17, 20, 0, 20, minutesToday = 12.0, readToday = true, reviewsAhead = 29, aheadLater = 0, reviewedSinceRead = true)
        val done = Suggest.next(left, 0, arrival9.copy(newWords = 5), wait, anyRead = true) as NextUp.Done
        assertEquals("17 new words. 29 cards you're learning come back in the next few minutes.", doneSub(done, left, null))
        assertEquals("17 new words. 29 cards you're learning come back later today.", doneSub(done, left.copy(aheadLater = 3), null))
        // Once due they're offered: the stop's reviews card, not Good for today.
        assertTrue(Suggest.next(left.copy(reviewsDue = 29, reviewsAhead = 0), 29, arrival9.copy(newWords = 5), wait, anyRead = true) is NextUp.Review)
        // Only the day's time carries cards over: then, and only then, they keep for tomorrow.
        val full = left.copy(minutesToday = 21.0)
        assertEquals("17 new words. 29 cards keep for tomorrow.", doneSub(Suggest.next(full, 0, arrival9.copy(newWords = 5), wait, anyRead = true) as NextUp.Done, full, null))
    }

    @Test
    fun `stopped by the day's time with cards left, Good for today says they keep and offers keeping on (#1802)`() {
        // JWJ Student's day 90: 2 new words, a chapter read, the day's 20 minutes used, 58 cards left, the next chapter 3 words.
        val pace = Pace(2, 20, 58, 20, minutesToday = 20.1, readToday = true)
        val done = Suggest.next(pace, 58, arrival9, null, anyRead = true) as NextUp.Done
        assertEquals("A full day's study. 58 cards keep for tomorrow.", doneSub(done, pace, null))
        // Reviewing more is the quieter choice, over reading on, which brings new words.
        assertEquals("or keep reviewing · 58 cards\nor read Arrival: Part 9 now", doneLineUnder(done, pace))
        assertEquals("keep reviewing · 58 cards", doneKeepLine(pace))
        // Every review done, or kept on with, there's nothing to keep on with from here.
        assertNull(doneKeepLine(pace.copy(reviewsDue = 0)))
        assertNull(doneKeepLine(pace.copy(keepReviewing = true)))
        // At the new-word stop with the day's time used too, the card still says what keeps, after the stop's reason.
        val words = pace.copy(newToday = 19, reviewsDue = 4)
        val wordStop = Suggest.next(words, 4, arrival9, null, anyRead = true) as NextUp.Done
        assertEquals("19 new words is enough for one day. 4 cards keep for tomorrow.", doneSub(wordStop, words, null))
        // The Read tab's meter, from the same stop, says what the day gave (#1753).
        assertEquals("2 new words today", pace.todayLine)
        // The finish page says it as one label (W3).
        assertEquals("Today: 2 new words", todayCountLine(pace))
        assertEquals("Today: no new words", todayCountLine(pace.copy(newToday = 0)))
    }

    private fun reviewCardWhy(next: NextUp<ChapterEntry>, pace: Pace) =
        (next as NextUp.Review).let { reviewsLine(pace, it.nextWouldPass, it.reason) }

    @Test
    fun `at the word stop with no easy read, the card gives the reason before the check time (#1639)`() {
        val stop = NextUp.Done(arrival9, orRead = arrival9)
        val check = "A quick kana check at 12:02 PM"
        assertEquals("22 new words is enough for one day.\n$check.", doneSub(stop, Pace(22, 20, 0, 20), check))
        assertEquals("17 new words is enough for one day.", doneSub(stop, Pace(17, 20, 0, 20), null))
        assertEquals("or read Arrival: Part 9 now", doneLineUnder(stop))
        // With no check, a day its reviews filled is as it was (#1611).
        assertEquals("A full day's study, every review done.", doneSub(stop, Pace(4, 20, 0, 20, minutesToday = 20.0, readToday = true), null))
    }

    @Test
    fun `at the word stop with an easy read, the card still gives the reason before the check time (#1731)`() {
        val wait = chapter("The Wait", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        val stop = NextUp.Done(arrival9, wait, StopButton.EASY_READ)
        val check = "A quick kana check at 12:02 PM"
        val pace = Pace(19, 20, 0, 20)
        assertEquals("19 new words is enough for one day.\n$check.", doneSub(stop, pace, check))
        // The easy read keeps its line under it.
        assertEquals("Time left? The story “The\u00a0Wait” has no new words.\nor read Arrival: Part 9 now", doneLineUnder(stop))
        // With no check the line already names the words.
        assertEquals("19 new words, every review done.", doneSub(stop, pace, null))
    }

    @Test
    fun `a stop before any new word today gives the finish page's reason, not 0 new words, with an easy read too`() {
        // About 5 a day, an easy read read today and nothing started yet, and the chapter you're on adds 7: the day stops
        // before it. Never before the day's first chapter, which is always offered (#1742).
        val wait = chapter("The Wait", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        val morning = Pace(0, 5, 0, 20, readToday = true)
        val done = Suggest.next(morning, 0, arrival9.copy(newWords = 7), wait, anyRead = true) as NextUp.Done
        val reason = "The next chapter would take you past today's new words."
        assertEquals(reason, doneSub(done, morning, null))
        // As the finish page before it says, and as Home already said with no easy read.
        assertEquals(reason, morning.today(7).line)
        assertEquals(reason, doneSub(NextUp.Done(arrival9.copy(newWords = 7), arrival9.copy(newWords = 7)), morning, null))
        // Learning cards to come back don't bring "0 new words" back either.
        assertEquals(reason, doneSub(done, morning.copy(reviewsAhead = 3), null))
    }

    @Test
    fun `a full day gives its reason, then the kana check's time (#1698)`() {
        val full = Pace(4, 20, 0, 20, minutesToday = 20.0, readToday = true)
        val check = "A quick kana check at 12:05 PM"
        val wait = chapter("The Wait", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        // With or without an easy read.
        for (stop in listOf(NextUp.Done(arrival9, orRead = arrival9), NextUp.Done(arrival9, wait))) {
            assertEquals("A full day's study.\n$check.", doneSub(stop, full, check))
            assertEquals("A full day's study, every review done.", doneSub(stop, full, null))
            assertEquals("A full day's study. 3 cards keep for tomorrow.\n$check.", doneSub(stop, full.copy(reviewsDue = 3), check))
        }
    }

    @Test
    fun `at the day's stop the easy read is the or line, on Home's card and under kana (#1528)`() {
        val easy = chapter("The Wait", 1, chapters = 1)
        assertEquals("read the story “The\u00a0Wait” · Easy read", easyReadLine(easy))
        assertEquals("read the story “The\u00a0Wait” first", card(NextUp.Done(arrival9, orRead = easy)).alt)
        assertEquals(easy.item, offered(NextUp.Done(arrival9, orRead = easy)))
    }

    @Test
    fun `at the day's stop with no easy read, the kana card doesn't offer tomorrow's chapter first (#1863)`() {
        // Good for today offers it to read now (#1802), but the noon check leading over it would undo the stop.
        val c = card(NextUp.Done(arrival9, orRead = arrival9))
        assertNull(c.alt)
        assertNull(c.read)
    }

    @Test
    fun `at the day's stop with reviews due and no easy read, the next chapter is the or line (#1700)`() {
        // Reviews still lead, as the stop names them; the chapter is a quiet link, never locked (#1661).
        val pace = Pace(22, 20, 40, 20, readToday = true)
        val next = Suggest.next(pace, 40, arrival9, null, anyRead = true) as NextUp.Review
        assertEquals("read Arrival: Part 9 now", reviewsOrLine(next))
        assertEquals(arrival9.item, offered(next))
        // Under kana leading at the stop, none: Home has just said the chapter is for tomorrow, so the stop holds (#1863).
        assertNull(card(next).alt)
        assertNull(card(next).read)
        // With an easy read, it's that, as before (#1634).
        val easy = chapter("The Wait", 1, chapters = 1).copy(newWords = 0, teachesGrammar = false)
        assertEquals("read the story “The\u00a0Wait” · Easy read", reviewsOrLine(Suggest.next(pace, 40, arrival9, easy, anyRead = true) as NextUp.Review))
        // Reviews with nothing to read have no line.
        assertNull(reviewsOrLine(NextUp.Review(40, backlog = false, orRead = null)))
    }

    @Test
    fun `a card that only brings in one new set is titled with the set's name (#1327)`() {
        val fresh = KanaCounts(new = 5, check = 0, clear = 0, total = 105, sets = 1, setName = "Katakana · the vowels")
        val next = NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0)
        assertEquals("Katakana · the vowels", card(next, kana = fresh).title)
        assertEquals("Kana", card(next, kana = fresh.copy(setName = null)).title)
        // With checks to do first, or reviews after, the title says what the sitting is.
        assertEquals("Kana check, then 5 new", card(next, kana = fresh.copy(check = 3)).title)
        assertEquals("Kana, then 34 word cards", card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 34), kana = fresh).title)
    }

    @Test
    fun `the card counts the kana beside the time, so a big day of checks is no surprise (#1198)`() {
        val c = card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 34), kana = checks.copy(new = 5))
        assertEquals("Kana, then 34 word cards", c.title)
        assertTrue(c.sub, c.sub.startsWith("20 kana to check, 5\u00A0new · About\u00A0"))
        // The first count says what it counts, whichever it is, so none reads as words (#1219).
        assertEquals("5 new kana", kanaCardCount(checks.copy(check = 0, new = 5)))
        assertEquals("1 new kana", kanaCardCount(checks.copy(check = 0, new = 1)))
        assertEquals("1 kana to check", kanaCardCount(checks.copy(check = 1)))
        assertEquals("1 kana to check, 1\u00A0new", kanaCardCount(checks.copy(check = 1, new = 1)))
        assertNull(kanaCardCount(checks.copy(check = 0)))
        // The day after taking every kana: 217 checks, each missed 1 in 8 and asked again, at 4 s and 5 s more to read
        // a miss (#1123): about 20 minutes.
        val keen = card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0), kana = checks.copy(check = 217))
        assertEquals("217 kana · About\u00A020\u00A0minutes", keen.sub)
    }

    @Test
    fun `with only a pile of kana checks due, the title is Kana check and the tag stays Kana practice (#1863)`() {
        val c = card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0))
        assertEquals("Kana practice", c.tag)
        assertEquals("Kana check", c.title)
        assertEquals("20 kana · About\u00A02\u00A0minutes", c.sub)
        assertEquals(0, c.cards)
        assertEquals("read Arrival: Part 9 first", c.alt)
        // Nothing at all after the kana: no "or" line.
        val done = card(NextUp.AllRead)
        assertEquals("Kana check", done.title)
        assertNull(done.alt)
    }

    @Test
    fun `sixteen checks or fewer are a quick kana check, more are a kana check without the second to check`() {
        val few = card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0), kana = checks.copy(check = QUICK_CHECK_MAX))
        assertEquals("Quick kana check", few.title)
        assertTrue(few.sub, few.sub.startsWith("16 kana to check · "))
        val many = card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0), kana = checks.copy(check = QUICK_CHECK_MAX + 1))
        assertEquals("Kana check", many.title)
        assertTrue(many.sub, many.sub.startsWith("17 kana · About"))
    }

    @Test
    fun `one word is a word`() {
        assertEquals("Kana, then 1 word card", card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 1)).title)
        assertEquals("3 kana to check · About\u00A01\u00A0minute", card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 1), kana = checks.copy(check = 3)).sub)
    }

    @Test
    fun `reviews piled up go in the sitting, and the or line names the chapter to read instead`() {
        val c = card(NextUp.Review(73, backlog = true, orRead = arrival9))
        assertEquals("Kana, then 73 word cards", c.title)
        assertEquals(73, c.cards)
        assertEquals("read Arrival: Part 9 first", c.alt)
        assertNull(card(NextUp.Review(73, backlog = false, orRead = null)).alt)
    }

    @Test
    fun `back after a break it says welcome back, the chapter after the kana and the reviews after that (#1721)`() {
        val back = NextUp.Read(arrival9, ReadKind.NEXT, orReview = 41, afterKana = 0, welcomeBack = true)
        val line = Suggest.welcomeBackLine(Pace(0, 20, 41, 20, dueMinutes = 10.0))
        val c = kanaCard(checks, Suggest.kanaFirst(back, 4, noAhead), welcomeLine = line)
        assertEquals("Welcome back", c.tag)
        assertEquals("Kana check", c.title)
        assertEquals(0, c.cards)
        assertEquals("read Arrival: Part 9 first", c.alt)
        assertEquals("About 41 reviews come after, later today.", c.sub.lines().last())
        // With nothing to read, the kana go on to the reviews, as before.
        val nothing = kanaCard(checks, Suggest.kanaFirst(NextUp.Review(41, backlog = true, orRead = null, welcomeBack = true), 4, noAhead), welcomeLine = line)
        assertEquals("Welcome back", nothing.tag)
        assertEquals("Kana, then 41 word cards", nothing.title)
        assertEquals(1, nothing.sub.lines().size)
    }

    @Test
    fun `the welcome-back chapter card is headed welcome back and keeps what the chapter is (#1721)`() {
        fun content(tag: String) = NextContent(tag, Color.Unspecified, "Ch. 9 · The bath", "Arrival · 3 new words", {}, "review 207 due · About 29\u00A0minutes")
        val next = content("Next").welcomedBack("About 207 reviews come after, spread over the next few days.")
        assertEquals("Welcome back", next.tag)
        assertEquals("Arrival · 3 new words\nAbout 207 reviews come after, spread over the next few days.", next.sub)
        // The reviews stay the "or" line, so both stay a tap away.
        assertEquals("review 207 due · About 29\u00A0minutes", next.alt)
        assertEquals("Welcome back · grammar lesson", content("Next · grammar lesson").welcomedBack(null).tag)
        assertEquals("Welcome back · Easy read", content("Next · Easy read").welcomedBack(null).tag)
        assertEquals("Welcome back · Continue · page 3 of 8", content("Continue · page 3 of 8").welcomedBack(null).tag)
        assertEquals("Arrival · 3 new words", content("Next").welcomedBack(null).sub)
    }

    @Test
    fun `a chapter left part way is one to finish, and a one-chapter story goes by its title`() {
        assertEquals("finish Arrival: Part 9 first", card(NextUp.Read(arrival9, ReadKind.CONTINUE, 0)).alt)
        assertEquals("read the story “Ramen\u00a0Night” first", card(NextUp.Read(chapter("Ramen Night", 1, chapters = 1), ReadKind.NEXT, 0)).alt)
    }

    @Test
    fun `on day two the warm-up's own sitting checks yesterday's kana first, so the card names both in that order (#1171)`() {
        val warm4 = chapter("Kana Prologue", 4, chapters = 5, prologue = true)
        val next = NextUp.Read(warm4, ReadKind.NEXT, orReview = 0)
        val yesterday = KanaCounts(new = 5, check = 15, clear = 0, total = 105, learning = 15)
        // Opening it runs the checks, then its row: one tap, so no kana card leads in its place.
        assertNull(kanaLeading(next, yesterday, warmUpsDone = false, warmUpPractice = true))
        assertEquals("Kana check, then Warm-up 4", checksThenWarmUp(warm4.item, yesterday, warmUpPractice = true))
        // Nothing to check: just the warm-up.
        assertNull(checksThenWarmUp(warm4.item, yesterday.copy(check = 0), warmUpPractice = true))
        assertNull(kanaLeading(next, yesterday.copy(check = 0), warmUpsDone = false, warmUpPractice = true))
        // A chapter is never titled so.
        assertNull(checksThenWarmUp(arrival9.item, yesterday, warmUpPractice = true))
    }

    @Test
    fun `the checks-then-warm-up card counts the kana and the time as the other kana cards do (#1226)`() {
        val yesterday = KanaCounts(new = 5, check = 15, clear = 0, total = 105, learning = 15, sets = 1)
        assertEquals("15 kana, 5\u00A0new · About\u00A04\u00A0minutes", checksThenWarmUpLine(yesterday, row = 5))
        // The plain card for the same kana is titled "Kana check, then 5 new", so its line counts the checks alone (W3).
        // The warm-up card counts the same kana and time, but its title doesn't name the new ones, so its line does.
        val plain = card(NextUp.Read(arrival9, ReadKind.NEXT, orReview = 0), kana = yesterday).sub
        assertEquals("15 kana · About\u00A04\u00A0minutes", plain)
        assertEquals(plain.replaceFirst("15 kana", "15 kana, 5\u00A0new"), checksThenWarmUpLine(yesterday, row = 5))
        // The sitting brings in the warm-up's own row and no other: not today's other sets, held or not.
        assertEquals(checksThenWarmUpLine(yesterday, row = 5), checksThenWarmUpLine(yesterday.copy(new = 0, held = 8, sets = 2), row = 5))
    }

    @Test
    fun `back after a break, the time counts the set the checks are likely to open, and the card names it (#1251, #2088)`() {
        // JWJ Student's day 9: 30 checks after six days away, then 5 words started before it and 12 reviews; the
        // m and y rows wait until 23 of the 30 are right first time.
        val back = KanaCounts(new = 0, check = 30, clear = 0, total = 105, learning = 30, awayHeld = 8, awaySets = 2, awayChecks = 30, awaySlack = 7)
        val due = CardsDue(fresh = 5, settled = 12)
        val first = Suggest.kanaFirst(NextUp.Review<ChapterEntry>(17, backlog = true, orRead = null, welcomeBack = true), 6, noAhead)
        val c = kanaCard(back, first, due = due)
        assertEquals("Welcome back", c.tag)
        // Named, as the sitting may teach it: unnamed, it came as a surprise inside "Kana, then 47 word cards" (#2088).
        assertEquals("30 kana to check, then 8\u00A0new · About\u00A012\u00A0minutes", c.sub)
        // The checks alone were 8, four short of the sitting the tap runs.
        assertEquals("30 kana to check · About\u00A08\u00A0minutes", kanaCard(back.copy(awayHeld = 0, awaySets = 0), first, due = due).sub)
        // Too many already missed for the set to open today: nothing added, and nothing named.
        assertEquals("30 kana to check · About\u00A08\u00A0minutes", kanaCard(back.copy(awaySlack = -1), first, due = due).sub)
        // A warm-up's checks never go on to the day's set.
        assertEquals(checksThenWarmUpLine(back.copy(awayHeld = 0, awaySets = 0), row = 5), checksThenWarmUpLine(back, row = 5))
    }

    @Test
    fun `once today's warm-ups are done, the check card offers one more, not the next one first (#1225)`() {
        val warm4 = chapter("Kana Prologue", 4, chapters = 5, prologue = true)
        val next = NextUp.Read(warm4, ReadKind.NEXT, orReview = 0)
        val evening = KanaCounts(new = 0, check = 15, clear = 0, total = 105, learning = 15)
        fun card(kind: KanaOffer.Kind, learned: Int = 15) =
            kanaCard(evening, Suggest.kanaFirst(next, 0, noAhead), done = WarmUpsDone(warm4.item, learned, KanaOffer(learned, kind)))

        val open = card(KanaOffer.Kind.OPEN)
        assertEquals("or one more warm-up", "or ${open.alt}")
        assertEquals(warm4.item, open.read)
        assertEquals(kanaCard(evening, Suggest.kanaFirst(next, 0, noAhead)).sub, open.sub)
        // Past the day's allowance it carries the extra-checks line, as "Learn 5 more" does (#1198).
        val caution = card(KanaOffer.Kind.CAUTION)
        assertEquals("one more warm-up", caution.alt)
        assertEquals("You've learned 15 new kana today. Each one adds checks over the next few days.", caution.sub.substringAfter('\n'))
        // Past twice it, nothing more is offered, and the card says when more come.
        val stopped = card(KanaOffer.Kind.STOPPED, learned = 30)
        assertNull(stopped.alt)
        assertEquals("You've learned 30 new kana today. More come tomorrow.", stopped.sub.substringAfter('\n'))
    }

    @Test
    fun `a warm-up that opens straight on its lines lets due checks lead, but not new kana alone`() {
        val warm4 = chapter("Kana Prologue", 4, chapters = 5, prologue = true)
        val next = NextUp.Read(warm4, ReadKind.NEXT, orReview = 0)
        val yesterday = KanaCounts(new = 5, check = 15, clear = 0, total = 105, learning = 15)
        assertEquals(yesterday, kanaLeading(next, yesterday, warmUpsDone = false, warmUpPractice = false))
        assertNull(checksThenWarmUp(warm4.item, yesterday, warmUpPractice = false))
        assertNull(kanaLeading(next, yesterday.copy(check = 0), warmUpsDone = false, warmUpPractice = false))
        // Once the day's warm-ups are done, kana due lead (#1147); before a chapter, as ever (#842).
        assertEquals(yesterday, kanaLeading(next, yesterday, warmUpsDone = true, warmUpPractice = true))
        assertEquals(checks, kanaLeading(NextUp.Read(arrival9, ReadKind.NEXT, 0), checks, warmUpsDone = false, warmUpPractice = false))
    }

    @Test
    fun `past the last warm-up the stop names the chapter after them for tomorrow and offers it now (#1597)`() {
        val arrival1 = chapter("Arrival", 1)
        val done = WarmUpsDone(arrival1.item, newKana = 25)
        val home = warmUpsDoneContent(done, null, Color.Black) {}
        assertEquals(GOOD_FOR_TODAY, home.tag)
        assertEquals("Arrival: Part 1 tomorrow", home.title)
        assertTrue(home.sub.startsWith("25 new kana is enough for one day."))
        assertNull(home.onClick)
        assertEquals("read Arrival: Part 1 now", home.alt)
        // A warm-up's stop still offers one more, and none past twice the allowance.
        val warm5 = chapter("Kana Prologue", 5, chapters = 5, prologue = true)
        assertEquals("Warm-up 5 tomorrow", warmUpsDoneContent(WarmUpsDone(warm5.item, 20), null, Color.Black) {}.title)
        assertEquals("one more warm-up", warmUpsDoneContent(WarmUpsDone(warm5.item, 20), null, Color.Black) {}.alt)
        assertNull(stopWayOn(WarmUpsDone(warm5.item, 30, KanaOffer(30, KanaOffer.Kind.STOPPED))))
        // An evening's check leads the card then, its "or" line the same as the stop's (#1225).
        val c = kanaCard(checks, Suggest.kanaFirst(NextUp.Read(arrival1, ReadKind.NEXT, orReview = 0), 0, noAhead), done = done)
        assertEquals("read Arrival: Part 1 now", c.alt)
    }
}
