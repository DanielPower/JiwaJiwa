package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class KanaTapTest {
    @Test
    fun `a tap on an open question answers it`() {
        assertEquals(KanaTap.ANSWER, kanaTap(shownAt = 1_000, answeredAt = null, at = 3_000))
    }

    @Test
    fun `a tap on an answered question goes on`() {
        assertEquals(KanaTap.GO_ON, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 4_000))
    }

    @Test
    fun `the second tap of a double tap on an answer does nothing`() {
        assertEquals(KanaTap.NONE, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 3_150))
    }

    @Test
    fun `the second tap of a double tap that goes on doesn't answer the next question`() {
        assertEquals(KanaTap.NONE, kanaTap(shownAt = 5_000, answeredAt = null, at = 5_150))
    }
}
