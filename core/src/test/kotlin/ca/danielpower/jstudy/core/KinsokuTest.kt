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

    @Test
    fun `prefers to end a page after a sentence over a later comma`() {
        // The comma would keep three lines; the sentence end keeps two, still half the page (#1073).
        val lines = listOf("あいうえおか", "きくけこさ。", "しすせそた、", "ちつてとな", "にぬねのは")
        assertEquals(listOf(0, 2), Kinsoku.pageStarts(lines, 3))
    }

    @Test
    fun `counts a closing quote after a full stop as a sentence end`() {
        val lines = listOf("あいうえおか", "「きくけこ。」", "しすせそた、", "ちつてとな", "にぬねのは")
        assertEquals(listOf(0, 2), Kinsoku.pageStarts(lines, 3))
        assertTrue(Kinsoku.endsSentence("「寒い。」"))
        assertTrue(Kinsoku.endsSentence("でしょ？"))
        assertFalse(Kinsoku.endsSentence("「ごめんね」"))
        assertFalse(Kinsoku.endsSentence("おじいさんは、"))
    }

    @Test
    fun `falls back to a comma when no sentence end fills half the page`() {
        // The full stop would leave the page a quarter full.
        val lines = listOf("あいうえ。", "かきくけこ", "さしすせ、", "たちつてと", "なにぬねの", "はひふへほ")
        assertEquals(listOf(0, 3), Kinsoku.pageStarts(lines, 4))
    }

    @Test
    fun `starts a paragraph at a page's foot up to a sentence end over a comma`() {
        val lines = listOf("あいうえお", "かきくけ。", "さしすせ、", "たちつてと", "なにぬねの")
        assertEquals(2, Kinsoku.headBreak(lines, 3))
        assertEquals(3, Kinsoku.headBreak(lines.mapIndexed { i, l -> if (i == 1) "かきくけこ" else l }, 3))
    }

    @Test
    fun `doesn't count a speaker's empty name line as a line of their quote at a page's foot`() {
        // The name above the quote and one line of it would be left behind (#1282).
        val lines = listOf("", "あいうえおか", "きくけこさし", "すせそたちつ")
        assertEquals(null, Kinsoku.headBreak(lines, 2))
        assertEquals(3, Kinsoku.headBreak(lines, 3))
    }
}
