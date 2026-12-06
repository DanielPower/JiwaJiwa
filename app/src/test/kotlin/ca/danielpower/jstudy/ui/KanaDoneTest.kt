package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The end of kana practice and the Review badge (#927): one next step, and counts that don't mix units. */
class KanaDoneTest {
    @Test
    fun `the done page's one button goes on to the cards, else it's Done`() {
        assertEquals("Now 34 cards", kanaDoneMain(34))
        assertEquals("Now 1 card", kanaDoneMain(1))
        assertEquals("Done", kanaDoneMain(0))
    }

    @Test
    fun `the next set is a quiet extra, and there's none without one`() {
        assertEquals("Learn 5 more kana", kanaDoneMore(5))
        assertNull(kanaDoneMore(0))
    }

    @Test
    fun `the Review badge counts cards only and says kana in words`() {
        assertEquals("50 cards due, kana to practice", TabBadge(50, kana = true).said)
        assertEquals("1 card due", TabBadge(1).said)
        assertEquals("kana to practice", TabBadge(0, kana = true).said)
        assertNull(TabBadge(0).said)
    }
}
