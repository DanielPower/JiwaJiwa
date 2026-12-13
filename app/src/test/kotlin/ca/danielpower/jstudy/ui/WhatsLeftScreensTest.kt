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
import ca.danielpower.jstudy.core.WayOn
import ca.danielpower.jstudy.data.StudyAheadOffer
import ca.danielpower.jstudy.data.Summary
import java.io.File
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
        assertEquals("A full day's study. 24 reviews are past today's limit.", doneSub(done(over), over, null))
        assertEquals("A full day's study. 24 reviews are past today's limit.\n$check.", doneSub(done(over), over, check))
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

    @Test
    fun `the Review tab, the done screen, Home and the finish page take the way on from one place (#1926)`() {
        fun summary(ahead: Int) = Summary(
            newCards = 0, learning = 0, reviews = 0, streak = 1, activeToday = true, daysAhead = 0,
            reviewedToday = 10, correctToday = 9, today = 100, answersPerDay = emptyMap(), readDays = emptySet(),
            comingUp = List(7) { 0 }, studyAhead = StudyAheadOffer(ahead, false),
        )
        val over = full.copy(reviewsOverLimit = 24, overLimitMinutes = 3)
        val label = "Keep reviewing · 24 past today's limit · About 3 minutes"
        // Reviews past the limit: every screen offers them, and the Review tab and done screen not Study ahead (#1897).
        assertEquals(WayOn.PastLimit(label), reviewTabWayOn(over, summary(39)))
        assertEquals(label, endPastLimit(over, reviewing = false))
        assertEquals(label.replaceFirstChar { it.lowercase() }, orPastLimitLine(over))
        // None past it: Study ahead on the Review tab and done screen only; Home and the finish page offer nothing.
        assertEquals(WayOn.StudyAhead, reviewTabWayOn(full, summary(39)))
        assertEquals(WayOn.None, reviewTabWayOn(full, summary(0)))
        // Under 3 of tomorrow's cards isn't worth a button and a line (#2036); 3 is.
        assertEquals(WayOn.None, reviewTabWayOn(full, summary(1)))
        assertEquals(WayOn.None, reviewTabWayOn(full, summary(2)))
        assertEquals(WayOn.StudyAhead, reviewTabWayOn(full, summary(3)))
        assertEquals(null, endPastLimit(full, reviewing = false))
        assertEquals(null, orPastLimitLine(full))
    }

    /**
     * No screen picks between the reviews past the limit and Study ahead itself (#1926): the UI reads [Pace.wayOn], never
     * [Pace.pastLimitLabel], and draws Study ahead in one place, [Pace.wayOn]'s branch, so a new screen can't offer it
     * over them. Comments are left out; a call split over lines still counts, as the files are read whole.
     */
    @Test
    fun `no screen reads the reviews past the limit or Study ahead around Pace's way on`() {
        val ui = File("src/main/kotlin/ca/danielpower/jstudy/ui").listFiles()!!.filter { it.extension == "kt" }
        assertTrue("no UI sources found", ui.size > 10)
        val comment = Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
        val calls = mutableListOf<String>()
        for (f in ui) {
            val code = f.readText().replace(comment, "")
            assertTrue("${f.name} reads pastLimitLabel, not Pace.wayOn", "pastLimitLabel" !in code)
            for (m in Regex("""(?<!fun )\bStudyAhead\s*\(""").findAll(code)) {
                val before = code.substring(maxOf(0, m.range.first - 120), m.range.first)
                assertTrue("${f.name} draws Study ahead outside Pace.wayOn's branch: ${code.substring(m.range.first).take(80)}", Regex("""WayOn\.StudyAhead\s*->""").containsMatchIn(before))
                calls += f.name
            }
        }
        // Drawn in one place, so the check above has something to check.
        assertEquals(listOf("Screens.kt"), calls)
    }
}
