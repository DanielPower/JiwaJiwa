package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KinsokuTest {
    @Test
    fun `won't break before closing punctuation, small kana or a long vowel mark`() {
        for (after in listOf("。", "、", "」", "）", "！", "？", "ゃ", "ゅ", "ょ", "っ", "ャ", "ュ", "ョ", "ッ", "ー", "・", ". After", ", ")) {
            assertFalse(Kinsoku.mayBreak("春から", after), after)
        }
    }

    @Test
    fun `won't break after an opening bracket`() {
        assertFalse(Kinsoku.mayBreak("「", "朝"))
        assertFalse(Kinsoku.mayBreak("(", "朝"))
    }

    @Test
    fun `breaks between ordinary words`() {
        assertTrue(Kinsoku.mayBreak("春から", "After"))
        assertTrue(Kinsoku.mayBreak("寒い", "から"))
        assertTrue(Kinsoku.mayBreak("", "from"))
    }
}
