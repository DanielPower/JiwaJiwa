package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyMoreLineTest {
    @Test
    fun `english to japanese cards go unmentioned while none are waiting`() {
        assertEquals("Study more brings tomorrow's reviews forward.", studyMoreLine(production = false))
    }

    @Test
    fun `waiting english to japanese cards are mentioned`() {
        assertEquals(
            "Study more brings tomorrow's reviews forward, with any English → Japanese cards waiting.",
            studyMoreLine(production = true),
        )
    }
}
