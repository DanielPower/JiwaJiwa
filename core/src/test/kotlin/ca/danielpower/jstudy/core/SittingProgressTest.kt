package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SittingProgressTest {
    @Test
    fun `the cue counts answers of about the answers given and still to give`() {
        val p = SittingProgress()
        assertEquals("0 of about 50", p.at(50).line)
        repeat(12) { p.answer() }
        val cue = p.at(38)
        assertEquals("12 of about 50", cue.line)
        assertEquals(12f / 50, cue.fraction)
    }

    @Test
    fun `a miss makes the total grow but never moves the line back`() {
        val p = SittingProgress()
        repeat(10) { p.answer() }
        val before = p.at(10).fraction
        // A miss: one more answer, and two more to give than before.
        p.answer()
        val after = p.at(12)
        assertEquals("11 of about 23", after.line)
        assertEquals(before, after.fraction)
    }

    @Test
    fun `an undone answer takes the count back one, not the line`() {
        val p = SittingProgress()
        repeat(4) { p.answer() }
        val line = p.at(4).fraction
        p.unanswer()
        val cue = p.at(5)
        assertEquals(3, cue.done)
        assertEquals(line, cue.fraction)
    }

    @Test
    fun `with nothing left the count is exact`() {
        val p = SittingProgress()
        repeat(7) { p.answer() }
        assertEquals("7 of 7", p.at(0).line)
    }

    @Test
    fun `TalkBack hears each quarter once, not every answer`() {
        assertNull(SittingCue(1, 10, 0.1f).milestone)
        assertEquals("A quarter done", SittingCue(3, 10, 0.3f).milestone)
        assertEquals("Halfway", SittingCue(5, 10, 0.5f).milestone)
        assertEquals(SittingCue(5, 10, 0.5f).quarter, SittingCue(6, 10, 0.6f).quarter)
        assertEquals("Three quarters done", SittingCue(8, 10, 0.8f).milestone)
    }

    @Test
    fun `a new sitting starts from nothing`() {
        val p = SittingProgress()
        repeat(5) { p.answer() }
        p.at(0)
        p.start()
        assertEquals(SittingCue(0, 20, 0f), p.at(20))
    }

    @Test
    fun `each quarter is said on the one cue that passes it`() {
        val p = SittingProgress()
        repeat(2) { p.answer() }
        assertNull(p.at(8).say)
        p.answer()
        assertEquals("A quarter done", p.at(7).say)
        // Shown again, as the next question opens: not said again.
        assertNull(p.at(7).say)
        repeat(2) { p.answer() }
        assertEquals("Halfway", p.at(5).say)
    }
}
