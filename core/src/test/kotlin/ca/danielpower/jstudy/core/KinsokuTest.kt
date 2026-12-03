package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun `fills each page of a long paragraph`() {
        assertEquals(listOf(0, 2, 4), Kinsoku.pageStarts(listOf("あいうえおか", "きくけこさし", "すせそたちつ", "てとなにぬね", "のはひふへほ"), 2))
    }

    @Test
    fun `never starts a page with closing punctuation`() {
        assertEquals(listOf(0, 1), Kinsoku.pageStarts(listOf("あいうえおか", "きくけこさし", "。すせそたちつ"), 2))
    }

    @Test
    fun `never leaves a page holding just a few characters`() {
        assertEquals(listOf(0, 1), Kinsoku.pageStarts(listOf("あいうえおか", "「ラーメン、食べたい", "ね。」"), 2))
    }

    @Test
    fun `fills the page when no break follows the rules`() {
        assertEquals(listOf(0, 2), Kinsoku.pageStarts(listOf("あ", "。", "」"), 2))
    }

    @Test
    fun `prefers to end a page after a comma or full stop`() {
        val lines = listOf("あいうえおか", "きくけこさ、", "しすせそた", "ちつてとな", "にぬねのは")
        assertEquals(listOf(0, 2), Kinsoku.pageStarts(lines, 3))
    }

    @Test
    fun `won't leave a page under half full for a comma`() {
        val lines = listOf("あいうえお、", "かきくけこ", "さしすせそ", "たちつてと", "なにぬねの")
        assertEquals(listOf(0, 3), Kinsoku.pageStarts(lines, 3))
    }
}
