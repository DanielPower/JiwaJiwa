package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KanaTightTest {
    private fun pulled(text: String) = tightKana(text).spanStyles.map { it.start to it.item.letterSpacing }

    @Test
    fun `a small kana after a kana is pulled in itself`() {
        assertEquals(listOf(1 to SMALL_KANA_PULL), pulled("ファ"))
        assertEquals(listOf(1 to SMALL_KANA_PULL), pulled("きゃ"))
        assertEquals(listOf(2 to SMALL_KANA_PULL), pulled("ふジェ"))
        assertEquals(listOf(2 to SMALL_KANA_PULL), pulled("チケット"))
        assertEquals(listOf(1 to SMALL_KANA_PULL, 2 to SMALL_KANA_PULL), pulled("ちょっと"))
    }

    @Test
    fun `every small kana is covered, hiragana and katakana`() {
        for (small in "ぁぃぅぇぉっゃゅょァィゥェォッャュョ") assertEquals("$small", 1, pulled("あ$small").size)
    }

    @Test
    fun `normal kana and a lone small kana are left as they are`() {
        assertTrue(pulled("あ").isEmpty())
        assertTrue(pulled("ッ").isEmpty())
        assertTrue(pulled("かた").isEmpty())
    }

    @Test
    fun `the text itself never changes`() {
        assertEquals("ティ", tightKana("ティ").text)
    }

    @Test
    fun `a small kana standing alone is pulled in with its space, one in a word is not (#1827)`() {
        val line = "small ャ ュ and small ッ work"
        assertEquals(ALONE_SPACE_PULL, aloneSpacing(line, 5))
        assertEquals(ALONE_PULL, aloneSpacing(line, 6))
        assertEquals(ALONE_SPACE_PULL, aloneSpacing(line, 7))
        assertEquals(ALONE_PULL, aloneSpacing(line, 8))
        assertEquals(ALONE_SPACE_PULL, aloneSpacing(line, 19))
        assertEquals(ALONE_PULL, aloneSpacing(line, 20))
        assertEquals(null, aloneSpacing(line, 0))
        assertEquals(null, aloneSpacing(line, 9))
        assertEquals(null, aloneSpacing("ファ", 1))
        assertEquals(null, aloneSpacing("きゃ", 1))
    }

    @Test
    fun `small ャ ュ ョ and small ッ never break inside (#1827)`() {
        assertEquals("small\u00a0ャ\u00a0ュ\u00a0ョ and small\u00a0ッ work", keepSmallKana("small ャ ュ ョ and small ッ work"))
        assertEquals("no small kana here", keepSmallKana("no small kana here"))
        assertEquals("ファ is fa", keepSmallKana("ファ is fa"))
    }
}
