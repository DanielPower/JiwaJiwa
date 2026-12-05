package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.KanaCounts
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
        assertEquals("Word reviews start after your first story", beforeFirstLine(null, dayOne.kanaBeforeWords))
    }

    @Test
    fun `a kana check counts as kana waiting`() {
        assertTrue(dayOne.copy(kana = waiting.copy(new = 0, check = 3)).kanaBeforeWords)
    }

    @Test
    fun `a warm-up read puts the study days back`() {
        val read = dayOne.copy(readDays = setOf(100L))
        assertTrue(read.kanaBeforeWords)
        assertTrue(read.studyDaysShown)
    }

    @Test
    fun `a chapter left part way is still named`() {
        assertEquals("Finish Ch. 1 to start reviewing its words", beforeFirstLine("Ch. 1", kanaWaiting = true))
    }

    @Test
    fun `once a word is started the tab is as usual`() {
        val started = dayOne.copy(started = true)
        assertFalse(started.kanaBeforeWords)
        assertTrue(started.studyDaysShown)
        assertEquals("Start studying", kanaButton(started.kanaBeforeWords))
    }

    @Test
    fun `with no kana waiting, reviews still start after your first story`() {
        for (kana in listOf(null, waiting.copy(new = 0, later = 5))) {
            val summary = dayOne.copy(kana = kana)
            assertTrue(summary.beforeFirstWord)
            assertFalse(summary.kanaBeforeWords)
            assertTrue(summary.studyDaysShown)
            assertEquals("Reviews start after your first story", beforeFirstLine(null, summary.kanaBeforeWords))
        }
    }
}
