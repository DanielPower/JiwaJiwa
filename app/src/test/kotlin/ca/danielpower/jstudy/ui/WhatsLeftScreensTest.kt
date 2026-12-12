package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Candidate
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StopReason
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.Suggest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home's Good for today and the Review tab say what's left with one count and one line (#1887, #1888). */
class WhatsLeftScreensTest {
    private val arrival9: Candidate<ChapterEntry> = run {
        val stories = (1..12).map { PathStory("Arrival/$it", "Part $it", "", emptyList()) }
        val path = PathSeries("Arrival", "Arrival", "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) })
        val c = path.chapters[8]
        Candidate(ChapterEntry(path, c, StoryRow(9L, c.story.id), StepGap(emptyList(), emptyList(), 0), null), 3, false)
    }

    // Past the day's time with a chapter read: what's left keeps for tomorrow.
    private val full = Pace(newToday = 4, limit = 20, reviewsDue = 0, dayMinutes = 20, minutesToday = 21.0, readToday = true)
    private val check = "A quick kana check at 6:05 PM"

    private fun done(pace: Pace) = Suggest.next(pace, pace.reviewsDue, arrival9, null, anyRead = true) as NextUp.Done

    @Test
    fun `Home and the Review tab say the same of the same cards, due or learning, over the limit or under`() {
        val states = listOf(
            full.copy(reviewsDue = 25, reviewsAhead = 3),
            // None due: the Review tab had said "3 cards you're learning keep for tomorrow." here.
            full.copy(reviewsAhead = 3),
            full.copy(reviewsDue = 85, reviewsOverLimit = 24),
            full.copy(reviewsOverLimit = 24),
        )
        for (pace in states) {
            val tab = reviewTabLeftLine(pace)!!
            assertEquals(doneLine(pace, StopReason.REVIEWS), "A full day's study. $tab")
            assertEquals(doneSub(done(pace), pace, null), "A full day's study. $tab")
            // A sitting's done screen reads the same line.
            assertEquals(tab, "${pace.leftLine}.")
        }
        assertEquals("3 cards keep for tomorrow.", reviewTabLeftLine(full.copy(reviewsAhead = 3)))
    }

    @Test
    fun `with a kana check to come, Good for today still names what's left, the reviews past the limit too (#1888)`() {
        val over = full.copy(reviewsOverLimit = 24)
        assertEquals("A full day's study. 24 more past today's limit.", doneSub(done(over), over, null))
        assertEquals("A full day's study. 24 more past today's limit.\n$check.", doneSub(done(over), over, check))
        val both = full.copy(reviewsDue = 85, reviewsOverLimit = 24)
        assertEquals("A full day's study. 85 cards keep for tomorrow, with 24 more past today's limit.\n$check.", doneSub(done(both), both, check))
        // Under the limit, as before: the cards that keep, or the reason alone with nothing left.
        val under = full.copy(reviewsDue = 85)
        assertEquals("A full day's study. 85 cards keep for tomorrow.\n$check.", doneSub(done(under), under, check))
        assertEquals("A full day's study.\n$check.", doneSub(done(full), full, check))
        assertTrue("every review done" in doneSub(done(full), full, null))
    }

    @Test
    fun `with today's share done, Home offers the reviews past the limit as the Review tab and done screen do (#1896)`() {
        val over = full.copy(reviewsOverLimit = 24, overLimitMinutes = 3)
        assertEquals("keep reviewing · 24 past today's limit · About 3 minutes", doneKeepLine(over))
        assertEquals("keep reviewing · 24 past today's limit · About 3 minutes", orPastLimitLine(over))
        assertTrue(doneLineUnder(done(over), over)!!.contains("or keep reviewing · 24 past today's limit · About 3 minutes"))
        // Cards of the day's own still due come first, as Keep reviewing past the day's time; none past the limit, nothing.
        assertEquals("keep reviewing · 85 cards", doneKeepLine(over.copy(reviewsDue = 85)))
        assertEquals(null, doneKeepLine(full))
    }
}
