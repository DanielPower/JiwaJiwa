package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.StudySession
import ca.danielpower.jstudy.data.Summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewTabTest {
    private val waiting = KanaCounts(new = 5, check = 0, clear = 0, total = 105)

    private val dayOne = Summary(
        newCards = 0, learning = 0, reviews = 0, streak = 0, activeToday = false, daysAhead = 0,
        reviewedToday = 0, correctToday = 0, today = 100, answersPerDay = emptyMap(), readDays = emptySet(),
        comingUp = List(7) { 0 }, started = false, kana = waiting,
    )

    @Test
    fun `with kana waiting and no word started, kana are the one thing to do`() {
        assertTrue(dayOne.kanaBeforeWords)
        assertFalse(dayOne.studyDaysShown)
        assertEquals("Practice kana", kanaButton(dayOne.kanaBeforeWords))
        assertEquals("Word reviews start after your first story", beforeFirstLine(null, dayOne.learnsKana))
    }

    @Test
    fun `the next kana check is given with its time at the top of the tab too (#1776)`() {
        val later = KanaCounts(new = 0, check = 0, clear = 0, total = 105, later = 5, laterAt = 20_000 * 86_400_000L)
        assertEquals(kanaCheckLine(later), kanaTodayLine(later))
        assertTrue(kanaTodayLine(later).startsWith("A quick kana check at "))
    }

    @Test
    fun `the next kana check is given once, in the Kana section, not again under Done for now (#1856)`() {
        // Day 3: kana checked, 3 learning cards coming back in minutes, and the quick check this afternoon.
        val kana = KanaCounts(new = 0, check = 0, clear = 0, total = 105, later = 15, laterAt = 20_000 * 86_400_000L)
        val tab = dayOne.copy(started = true, kana = kana, reviewedToday = 10, correctToday = 8, learningAhead = StudySession.ComingDue(3, 0))
        val pace = Pace(newToday = 12, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 5.0, readToday = true, reviewsAhead = 3)
        assertEquals("Done for now", reviewDoneTitle(tab))
        assertEquals(kanaCheckLine(kana), kanaTodayLine(kana))
        assertEquals(listOf("3 cards you're learning come back in the next few minutes.", "10 answered so far"), reviewTabDoneLines(tab, pace, "10 answered so far", null))
    }

    @Test
    fun `past the day's time, with checks due now and a later one, the later check's time is kept under Done for today`() {
        val kana = KanaCounts(new = 0, check = 15, clear = 0, total = 105, later = 5, laterAt = 20_000 * 86_400_000L)
        val tab = dayOne.copy(started = true, kana = kana, reviewedToday = 10, correctToday = 8)
        val pace = Pace(newToday = 12, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 25.0, readToday = true)
        assertEquals("15 kana to check", kanaTodayLine(kana))
        assertEquals(listOf("10 answered so far", kanaCheckLine(kana)), reviewTabDoneLines(tab, pace, "10 answered so far", null).filterNot { it.contains("keep for tomorrow") })
    }

    @Test
    fun `with only learning cards coming due today, the tab says they come back, not done for today (#1717)`() {
        // Left a sitting with 29 learning cards due in 4 to 9 minutes and none due now.
        val left = dayOne.copy(started = true, kana = null, reviewedToday = 40, correctToday = 30, learningAhead = StudySession.ComingDue(29, 0))
        assertEquals("Done for now", reviewDoneTitle(left))
        val pace = Pace(newToday = 12, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 5.0, readToday = true, reviewsAhead = 29)
        assertEquals("29 cards you're learning come back in the next few minutes.", reviewTabLeftLine(pace))
        assertEquals("1 card you're learning comes back later today.", reviewTabLeftLine(pace.copy(reviewsAhead = 1, aheadLater = 1)))
        // With none to come, the day's done.
        assertEquals("Done for today", reviewDoneTitle(left.copy(learningAhead = StudySession.ComingDue(0, 0))))
    }

    @Test
    fun `past the day's time, the tab says the learning cards keep for tomorrow, as Home does (#1720)`() {
        // Day 53: the day's 20 minutes used with a chapter read, 6 learning cards not due yet and none due now.
        val pace = Pace(newToday = 12, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 24.0, readToday = true, reviewsAhead = 6, aheadLater = 0)
        assertTrue(pace.sittingEnds)
        val left = dayOne.copy(started = true, kana = null, reviewedToday = 40, correctToday = 30, learningAhead = StudySession.ComingDue(6, 0))
        val carriedOver = pace.keepReviewingLabel != null
        assertEquals("6 cards keep for tomorrow", pace.leftLine)
        // One line for both (#1887): the Review tab says what Home says, in Home's words.
        assertEquals("6 cards keep for tomorrow.", reviewTabLeftLine(pace))
        assertEquals("1 card keeps for tomorrow.", reviewTabLeftLine(pace.copy(reviewsAhead = 1, aheadLater = 1)))
        assertEquals("Done for today", reviewDoneTitle(left, carriedOver = carriedOver))
        // A kana check still to come keeps the day open, as it does short of the day's time.
        assertEquals("Done for now", reviewDoneTitle(left.copy(kana = waiting.copy(new = 0, later = 5)), carriedOver = carriedOver))
        // Kept reviewing, the day's time no longer carries them over: they come back in minutes on both screens.
        val kept = pace.copy(keepReviewing = true)
        assertEquals("6 cards you're learning come back in the next few minutes", kept.leftLine)
        assertEquals("6 cards you're learning come back in the next few minutes.", reviewTabLeftLine(kept))
    }

    @Test
    fun `past the day's time with cards due, the tab says they keep for tomorrow, as Home and the sitting's end do (#1761)`() {
        // The day's 20 minutes used with a chapter read: 25 due now and 3 words just read in their learning steps.
        val pace = Pace(newToday = 12, limit = 20, reviewsDue = 25, dayMinutes = 20, minutesToday = 24.0, readToday = true, reviewsAhead = 3)
        assertTrue(pace.sittingEnds)
        val tab = dayOne.copy(started = true, kana = null, reviews = 25, learningAhead = StudySession.ComingDue(3, 0))
        // Done, with a 済, though nothing was answered today: the day's full with the chapter read.
        assertEquals("Done for today", reviewDoneTitle(tab, carriedOver = true))
        assertEquals("28 cards keep for tomorrow.", reviewTabLeftLine(pace))
        // Keep reviewing counts the same cards, and the sitting's end says the same of them.
        assertEquals("Keep reviewing · 28 cards", pace.keepReviewingLabel)
        assertEquals("You've done a full day's study. 28 cards keep for tomorrow.", pace.sittingEndLine(answered = false))
        assertEquals("1 card keeps for tomorrow.", reviewTabLeftLine(pace.copy(reviewsDue = 1, reviewsAhead = 0)))
        // Kept reviewing, they're today's again: the tab counts them as before, with Start studying.
        assertEquals(null, pace.copy(keepReviewing = true).keepReviewingLabel)
        // With none due, past the day's time, the learning cards keep for tomorrow in Home's words (#1720, #1887).
        assertEquals("3 cards keep for tomorrow.", reviewTabLeftLine(pace.copy(reviewsDue = 0)))
        assertEquals("Nothing due yet", reviewDoneTitle(tab.copy(reviews = 0, learningAhead = StudySession.ComingDue(0, 0))))
    }

    @Test
    fun `before the first word, with no kana waiting and no stop, when word reviews start heads the tab (#1857)`() {
        val quiet = dayOne.copy(kana = null)
        assertEquals("Reviews start after your first story", beforeFirstHeading(quiet))
        // With kana waiting, the Kana section above is the day's state.
        assertEquals(null, beforeFirstHeading(dayOne))
    }

    @Test
    fun `a kana check counts as kana waiting`() {
        assertTrue(dayOne.copy(kana = waiting.copy(new = 0, check = 3)).kanaBeforeWords)
    }

    @Test
    fun `a second study day puts the study days back, one alone stays hidden`() {
        val read = dayOne.copy(readDays = setOf(100L))
        assertTrue(read.kanaBeforeWords)
        assertFalse(read.studyDaysShown)
        assertTrue(read.copy(kanaDays = setOf(99L)).studyDaysShown)
        assertTrue(read.copy(answersPerDay = mapOf(99L to 4)).studyDaysShown)
        // The same day counted three ways is still one day.
        assertFalse(read.copy(kanaDays = setOf(100L), answersPerDay = mapOf(100L to 4)).studyDaysShown)
    }

    @Test
    fun `the forecast waits for a started word, whatever the kana state`() {
        assertFalse(dayOne.comingUpShown)
        assertFalse(dayOne.copy(kana = null).comingUpShown)
        assertFalse(dayOne.copy(kana = waiting.copy(new = 0, later = 5)).comingUpShown)
        assertTrue(dayOne.copy(started = true).comingUpShown)
    }

    @Test
    fun `done for today waits until something has been answered`() {
        val quiet = dayOne.copy(started = true, kana = null)
        assertEquals("Nothing due yet", reviewDoneTitle(quiet))
        assertEquals("Done for today", reviewDoneTitle(quiet.copy(reviewedToday = 3)))
        assertEquals("Done for today", reviewDoneTitle(quiet.copy(kanaDays = setOf(100L))))
        assertEquals("Done for now", reviewDoneTitle(quiet.copy(kana = waiting.copy(new = 0, later = 5), kanaDays = setOf(100L))))
    }

    @Test
    fun `a sitting that left its last learning card for later is done for now and says when it comes back`() {
        val answered = dayOne.copy(started = true, kana = null, reviewedToday = 3)
        val one = answered.copy(learningAhead = StudySession.ComingDue(1, 0))
        assertEquals("Done for now", reviewDoneTitle(one))
        val pace = Pace(newToday = 12, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 5.0, readToday = true, reviewsAhead = 1)
        assertEquals("1 card you're learning comes back in the next few minutes.", reviewTabLeftLine(pace))
        // One due past the next few minutes isn't promised in minutes.
        assertEquals("2 cards you're learning come back later today.", reviewTabLeftLine(pace.copy(reviewsAhead = 2, aheadLater = 1)))
        assertEquals(null, reviewTabLeftLine(pace.copy(reviewsAhead = 0)))
    }

    @Test
    fun `every screen says when a learning card comes back in the same words (#1725)`() {
        for ((coming, phrase) in listOf(StudySession.ComingDue(2, 0) to "in the next few minutes", StudySession.ComingDue(1, 1) to "later today")) {
            val pace = Pace(newToday = 12, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 5.0, readToday = true, reviewsAhead = coming.total, aheadLater = coming.later)
            assertEquals("2 cards you're learning come back $phrase", pace.leftLine)
            assertEquals("These 2 come due $phrase.", StudySession.comingDueLine(2, coming))
        }
    }

    @Test
    fun `the wait screen tallies the day as the done screen does`() {
        val answered = dayOne.copy(started = true, kana = null, reviewedToday = 3, correctToday = 2)
        assertEquals(listOf("3 answers today, 66% right"), waitTally(answered))
        val check = answered.copy(kana = waiting.copy(new = 0, later = 5, laterAt = 0))
        assertEquals(listOf(kanaCheckLine(check.kana), "3 answers today, 66% right"), waitTally(check))
        assertEquals(emptyList<String>(), waitTally(dayOne.copy(kana = null)))
    }

    @Test
    fun `the done screen counts one answer in the singular`() {
        assertEquals("1 answer today, 100% right", doneAnswersLine(1, 1))
        assertEquals("3 answers today, 66% right", doneAnswersLine(3, 2))
    }

    @Test
    fun `a chapter left part way is still named`() {
        assertEquals("Finish Ch. 1 to start reviewing its words", beforeFirstLine("Ch. 1", learnsKana = true))
    }

    @Test
    fun `once a word is started the tab is as usual`() {
        val started = dayOne.copy(started = true)
        assertFalse(started.kanaBeforeWords)
        assertEquals("Start studying", kanaButton(started.kanaBeforeWords))
    }

    @Test
    fun `with warm-ups, the lines name the chapter after them, as they add no words`() {
        assertEquals("Word reviews start after Arrival 1", beforeFirstLine(null, learnsKana = true, "Arrival 1"))
        assertEquals("Reviews start after Arrival 1", beforeFirstLine(null, learnsKana = false, "Arrival 1"))
        assertEquals("Read Arrival 1", beforeFirstButton(null, "Arrival 1"))
        assertEquals("Your words will show here once you've read Arrival 1.", noWordsLine("Arrival 1"))
        // Under "15 kana so far" once kana are practised (#1447).
        assertEquals("Words start with Arrival 1.", kanaWordsLine("Arrival 1"))
    }

    @Test
    fun `once a warm-up is read, the button names the next`() {
        assertEquals("Read Warm-up 2", beforeFirstButton(null, "Warm-up 2"))
    }

    @Test
    fun `without warm-ups, they speak of your first story`() {
        assertEquals("Read your first story", beforeFirstButton(null, null))
        assertEquals("Finish Ch. 1", beforeFirstButton("Ch. 1", "Arrival 1"))
        assertEquals("Your words will show here once you've read your first story.", noWordsLine(null))
        assertEquals("Words start with your first story.", kanaWordsLine(null))
        // Someone with a level who has read a story with nothing new has read one already (#1187).
        assertEquals("Words you learn or review will show here.", noWordsLine(null, levelOnly = true))
    }

    @Test
    fun `with no kana waiting, reviews still start after your first story`() {
        val summary = dayOne.copy(kana = null)
        assertTrue(summary.beforeFirstWord)
        assertFalse(summary.kanaBeforeWords)
        assertEquals("Reviews start after your first story", beforeFirstLine(null, summary.learnsKana))
    }

    @Test
    fun `once you've practised kana, only the word reviews haven't started`() {
        val doneForNow = dayOne.copy(kana = waiting.copy(new = 0, later = 5), kanaDays = setOf(100L))
        val tomorrow = dayOne.copy(kana = waiting.copy(new = 0, learning = 5))
        val allClear = dayOne.copy(kana = null, kanaLearned = 105)
        for (summary in listOf(doneForNow, tomorrow, allClear)) {
            assertFalse(summary.kanaBeforeWords)
            assertEquals("Word reviews start after Arrival 1", beforeFirstLine(null, summary.learnsKana, "Arrival 1"))
        }
    }
}
