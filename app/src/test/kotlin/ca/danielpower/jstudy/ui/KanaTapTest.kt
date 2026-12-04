package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class KanaTapTest {
    @Test
    fun `a tap on an open question answers it`() {
        assertEquals(KanaTap.ANSWER, kanaTap(shownAt = 1_000, answeredAt = null, at = 3_000))
    }

    @Test
    fun `a tap on a right answer goes on`() {
        assertEquals(KanaTap.GO_ON, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 3_400))
    }

    @Test
    fun `the second tap of a double tap on an answer does nothing`() {
        assertEquals(KanaTap.NONE, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 3_150))
    }

    @Test
    fun `the second tap of a double tap that goes on doesn't answer the next question`() {
        assertEquals(KanaTap.NONE, kanaTap(shownAt = 5_000, answeredAt = null, at = 5_150))
    }

    @Test
    fun `a wrong answer waits a second before going on`() {
        assertEquals(KanaTap.NONE, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 3_900, wrong = true))
        assertEquals(KanaTap.GO_ON, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 4_000, wrong = true))
    }

    @Test
    fun `a wrong answer waits while the right kana's sound plays`() {
        assertEquals(KanaTap.NONE, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 4_500, wrong = true, playing = true))
    }

    @Test
    fun `a sound that never ends holds a wrong answer for at most 2·5 seconds`() {
        assertEquals(KanaTap.GO_ON, kanaTap(shownAt = 1_000, answeredAt = 3_000, at = 5_500, wrong = true, playing = true))
    }
}
