package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WholeWordsTest {
    @Test
    fun japaneseWordsHoldTogetherAndSpacesStillBreak() {
        assertEquals("だ / で⁠す (is)", wholeWords("だ / です (is)"))
        assertEquals("3 new words", wholeWords("3 new words"))
    }
}
