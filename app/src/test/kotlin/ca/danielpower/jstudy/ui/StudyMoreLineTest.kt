package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyMoreLineTest {
    @Test
    fun `english to japanese cards go unmentioned while none are waiting`() {
        assertEquals("Optional. Brings tomorrow's reviews forward.", studyAheadLine(production = false, daysAhead = 0))
    }

    @Test
    fun `waiting english to japanese cards are mentioned`() {
        assertEquals(
            "Optional. Brings tomorrow's reviews forward, with any English → Japanese cards waiting.",
            studyAheadLine(production = true, daysAhead = 0),
        )
    }

    @Test
    fun `studying ahead is sized in tomorrow's cards (#1851)`() {
        assertEquals("Study ahead · 22 of tomorrow's cards", studyAheadLabel(22, daysAhead = 0))
        assertEquals("Study ahead · 1 of tomorrow's cards", studyAheadLabel(1, daysAhead = 0))
    }

    @Test
    fun `once a day ahead, it pulls in later cards and says how far ahead you are (#1851)`() {
        assertEquals("Study ahead · 18 more cards", studyAheadLabel(18, daysAhead = 1))
        assertEquals("Study ahead · 1 more card", studyAheadLabel(1, daysAhead = 2))
        assertEquals("Optional. Brings later reviews forward. You're 1 day ahead.", studyAheadLine(production = false, daysAhead = 1))
        assertEquals("Optional. Brings later reviews forward. You're 2 days ahead.", studyAheadLine(production = false, daysAhead = 2))
    }

    @Test
    fun `the done tab's main button finishes a chapter left part way, else reads on, else goes Home (#1851)`() {
        assertEquals("Finish Alpha 2", reviewTabDoneButton("Alpha 2", "Beta 1"))
        assertEquals("Read Beta 1", reviewTabDoneButton(null, "Beta 1"))
        assertEquals("Home", reviewTabDoneButton(null, null))
    }
}
