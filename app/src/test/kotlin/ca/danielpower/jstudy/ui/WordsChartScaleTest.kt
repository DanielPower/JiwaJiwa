package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordsChartScaleTest {
    @Test
    fun `the words graph's top is close above the count, not the next 1, 2 or 5`() {
        // 204 words drew on a scale of 500, leaving most of the graph empty (newcomer pass 4).
        assertEquals(300, niceCeiling(204))
        assertEquals(200, niceCeiling(169))
        assertEquals(400, niceCeiling(310))
        assertEquals(1000, niceCeiling(850))
    }

    @Test
    fun `the top is even, so its half is a whole number`() {
        for (n in 0..2000) {
            val top = niceCeiling(n)
            assertTrue("$n: $top", top >= n && top % 2 == 0)
        }
    }
}
