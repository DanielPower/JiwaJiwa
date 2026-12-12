package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What lights the Review tab's dot: a kana check due now, never new kana or a check still to come (#1859). */
class KanaCheckDueTest {
    private val day = 20_000L
    private val noon = day * 86_400_000L + 12 * 3_600_000L
    private val vowels = "あ い う え お".split(' ')

    @Test
    fun `on day 1 before any kana is learned, today's new set isn't something to review`() {
        val counts = KanaState(KanaKnown.NONE, emptyMap()).counts(day, noon)
        assertEquals(5, counts.new)
        assertFalse(counts.checkDue)
    }

    @Test
    fun `kana met today wait for their quick check's time, and are due once it comes`() {
        val check = noon + 3 * 3_600_000L
        val met = KanaState(KanaKnown.NONE, vowels.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = day, lateCheckAt = check) })
        assertFalse(met.counts(day, noon).checkDue)
        assertEquals(5, met.counts(day, noon).later)
        assertTrue(met.counts(day, check).checkDue)
    }

    @Test
    fun `the next morning, yesterday's kana are due`() {
        val met = KanaState(KanaKnown.NONE, vowels.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 1, lastDay = day - 1) })
        assertTrue(met.counts(day, noon).checkDue)
    }
}
