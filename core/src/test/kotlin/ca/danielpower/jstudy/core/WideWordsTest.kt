package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WideWordsTest {
    /** Each character one wide, a word a string. */
    private fun flow(vararg words: String) = words.map { FlowWord(it, it.length.toFloat()) }

    /** Word i's pieces: a character each, as [RubyPiece.parts] cuts kana. */
    private fun chars(words: List<FlowWord>) = { i: Int -> words[i].text.map { FlowWord(it.toString(), 1f) } }

    private fun texts(split: SplitFlow, lines: List<IntRange>) = lines.filter { !it.isEmpty() }.map { line -> line.joinToString("") { split.words[it].text } }

    @Test
    fun `a word wider than the line breaks inside it at full size, and no line starts with a small kana or closing mark`() {
        // Sora's line on a narrow page: no name, ten characters a line.
        val words = flow("「", "あけましておめでとうございます", "！", "」")
        val (split, set) = WideWords.spoken(words, 10f, 0f, 1f, 0f, chars(words))
        assertTrue(split.split)
        assertEquals(listOf("「あけましておめでと", "うございます！」"), texts(split, set.lines))
        // Every piece is drawn at its own width: nothing is shrunk.
        assertEquals(words.sumOf { it.width.toDouble() }, split.words.sumOf { it.width.toDouble() })
        for (line in set.lines.drop(1)) assertTrue(Kinsoku.mayBreak("", split.words[line.first].text))
    }

    @Test
    fun `a word that fits its line stays whole`() {
        val words = flow("「", "あけましておめでとう", "！", "」")
        val (split, set) = WideWords.spoken(words, 12f, 0f, 1f, 0f, chars(words))
        assertFalse(split.split)
        assertEquals(listOf("「あけましておめでとう！」"), texts(split, set.lines))
    }

    @Test
    fun `a quote that fits whole under its speaker's name stays whole there`() {
        // Daichi's: too wide beside his name, but whole under it, the marks hanging a character.
        val words = flow("「", "あけましておめでとう", "！", "」")
        val (split, set) = WideWords.spoken(words, 13f, 3f, 1f, 1f, chars(words))
        assertFalse(split.split)
        assertTrue(set.above)
    }

    @Test
    fun `a word too wide beside the name but whole under it stays whole, the name going above`() {
        // Sora's introduction: よろしくお願いします。」 would break beside her name, but fits whole on the line under it.
        val words = flow("「", "はい", "。", "ソラ", "です", "。", "よろしくお願いします", "。", "」")
        val (split, set) = WideWords.spoken(words, 13f, 3f, 1f, 1f, chars(words))
        assertFalse(split.split)
        assertTrue(set.above)
        assertEquals(listOf("「はい。ソラです。", "よろしくお願いします。」"), texts(split, set.lines))
    }

    @Test
    fun `a word broken inside never leaves one of its kana alone at the break`() {
        val words = flow("あいうえおかきくけこさ", "。")
        val parts = { i: Int -> wordParts(listOf(RubyPiece(words[i].text, null)), showRuby = true).map { FlowWord(it.base, it.base.length.toFloat()) } }
        val (split, set) = WideWords.spoken(words, 10f, 0f, 1f, 0f, parts)
        assertEquals(listOf("あいうえおかきくけ", "こさ。"), texts(split, set.lines))
        assertEquals(listOf("よろ", "し", "く", "お", "願", "い", "しま"), wordParts(listOf(RubyPiece("よろしくお", null), RubyPiece("願", "ねが"), RubyPiece("いしま", null)), showRuby = false).map { it.base })
        // A kanji with its furigana can't take a kana into it; a short word keeps every break.
        assertEquals(listOf("お", "願", "い", "し", "ます"), wordParts(listOf(RubyPiece("お", null), RubyPiece("願", "ねが"), RubyPiece("いします", null)), showRuby = true).map { it.base })
        assertEquals(listOf("あ", "い", "う"), wordParts(listOf(RubyPiece("あいう", null)), showRuby = true).map { it.base })
    }

    @Test
    fun `only the word too wide is broken, not the words beside it`() {
        val words = flow("ええと", "あけましておめでとうございます", "。")
        val (split, set) = WideWords.spoken(words, 10f, 0f, 1f, 0f, chars(words))
        assertEquals(listOf(FlowPart(0)), split.parts.filter { it.word == 0 })
        assertEquals(listOf("ええとあけましておめ", "でとうございます。"), texts(split, set.lines))
        // Each line draws the words on it, a broken one a piece at a time.
        assertEquals(listOf(0 to null, 1 to 0..6), split.segments(set.lines[0]))
        assertEquals(listOf(1 to 7..14, 2 to null), split.segments(set.lines[1]))
    }

    @Test
    fun `a kanji run keeps its furigana whole, and an unread small っ keeps only its doubling`() {
        assertEquals(listOf(RubyPiece("大丈夫", "だいじょうぶ")), RubyPiece("大丈夫", "だいじょうぶ").parts(showRuby = true))
        assertEquals(listOf("大", "丈", "夫"), RubyPiece("大丈夫", "だいじょうぶ").parts(showRuby = false).map { it.base })
        assertEquals(listOf("あ", "け"), RubyPiece("あけ", null).parts(showRuby = true).map { it.base })
        assertEquals(
            listOf(RubyPiece("っ", "c", romaji = true), RubyPiece("ちゃ", "cha", romaji = true)),
            RubyPiece("っちゃ", "ccha", romaji = true).parts(showRuby = true),
        )
        assertEquals(listOf(RubyPiece("ちゃ", "cha", romaji = true)), RubyPiece("ちゃ", "cha", romaji = true).parts(showRuby = true))
    }

    @Test
    fun `sentences are set as the reader sets a warm-up's, with a wide word broken`() {
        val words = flow("あけましておめでとうございます", "。", "はい", "。")
        val (split, set) = WideWords.sentences(words, listOf(0..1, 2..3), 10f, 0f, 1f, 0f, chars(words))
        assertTrue(split.split)
        assertEquals(listOf(listOf("あけましておめでとう", "ございます。"), listOf("はい。")), set.sentences.map { texts(split, it) })
    }
}
