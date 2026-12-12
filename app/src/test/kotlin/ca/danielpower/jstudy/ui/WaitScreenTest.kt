package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WaitScreenTest {
    @Test
    fun `the wait title says about how many minutes and never zero`() {
        assertEquals("Next card in about 1 minute", waitTitle(0))
        assertEquals("Next card in about 1 minute", waitTitle(-5_000))
        assertEquals("Next card in about 10 minutes", waitTitle(9 * 60_000L + 30_000))
    }

    @Test
    fun `the wait title switches to hours past an hour`() {
        assertEquals("Next card in about 1 hour", waitTitle(60 * 60_000L))
        assertEquals("Next card in about 3 hours", waitTitle(170 * 60_000L))
    }

    @Test
    fun `the wait line counts the cards waiting`() {
        assertEquals(
            "41 cards from this sitting come back for another look then. Everything else is done for now.",
            waitLine(41),
        )
        assertEquals(
            "1 card from this sitting comes back for another look then. Everything else is done for now.",
            waitLine(1),
        )
    }

    @Test
    fun `what leaving does goes under the button that leaves (#1950)`() {
        assertEquals("If you leave, they'll be waiting in Review.", waitLeaveLine(41))
        assertEquals("If you leave, it'll be waiting in Review.", waitLeaveLine(1))
    }
}
