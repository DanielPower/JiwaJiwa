package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WarmUpStopLineTest {
    @Test
    fun saysHowManyNewKanaTodayBrought() {
        assertEquals("15 new kana is enough for one day. They'll stick better after a night's sleep.", warmUpStopLine(15))
        assertEquals("10 new kana is enough for one day. They'll stick better after a night's sleep.", warmUpStopLine(10))
    }

    @Test
    fun saysNothingWhenTodayBroughtNoNewKana() = assertNull(warmUpStopLine(0))
}
