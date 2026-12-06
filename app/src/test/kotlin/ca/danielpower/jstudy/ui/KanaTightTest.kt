package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KanaTightTest {
    private fun pulled(text: String) = tightKana(text).spanStyles.map { it.start to it.item.letterSpacing }

    @Test
    fun `the kana before a small one is pulled in`() {
        assertEquals(listOf(0 to SMALL_KANA_PULL), pulled("ファ"))
        assertEquals(listOf(0 to SMALL_KANA_PULL), pulled("きゃ"))
        assertEquals(listOf(1 to SMALL_KANA_PULL), pulled("ふジェ"))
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
}
