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
            "41 cards are waiting for their next step. You've done every other card for now. This page carries on by itself when one is ready.",
            waitLine(41),
        )
        assertEquals(true, waitLine(1).startsWith("1 card is waiting for its next step."))
    }
}
