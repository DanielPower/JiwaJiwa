package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HorizontalTextTest {
    /** One word per character, each 1 wide; lines read back as text. */
    private fun lines(text: String, width: Int): List<String> {
        val words = text.map { FlowWord(it.toString(), 1f) }
        return HorizontalText.lines(words, width.toFloat()).map { r -> r.joinToString("") { words[it].text } }
    }

    @Test
    fun `fills each line before starting the next`() {
        assertEquals(listOf("あいう", "えお"), lines("あいうえお", 3))
    }

    @Test
    fun `carries a word over rather than start a line with punctuation`() {
        assertEquals(listOf("あい", "う。え"), lines("あいう。え", 3))
        assertEquals(listOf("あい", "う。」"), lines("あいう。」", 3))
    }

    @Test
    fun `never starts a line with a small kana or a long vowel mark`() {
        assertEquals(listOf("あい", "うっ"), lines("あいうっ", 3))
        assertEquals(listOf("あい", "ラー"), lines("あいラー", 3))
        assertEquals(listOf("あい", "きょ"), lines("あいきょ", 3))
    }

    @Test
    fun `keeps a middle dot with the name before it`() {
        val words = listOf(FlowWord("あ", 1f), FlowWord("ダイチ", 3f), FlowWord("・", 1f), FlowWord("バンド", 3f))
        assertEquals(listOf(0..0, 1..2, 3..3), HorizontalText.lines(words, 4f))
    }

    @Test
    fun `keeps a lesson's English full stop with the Japanese before it`() {
        // "春から. After": the full stop is a word of the English that follows.
        val words = listOf(FlowWord("朝から, ", 4f), FlowWord("春から", 3f), FlowWord(". ", 1f), FlowWord("After ", 3f))
        assertEquals(listOf(0..0, 1..3), HorizontalText.lines(words, 7f))
    }

    @Test
    fun `never ends a line with an opening bracket`() {
        assertEquals(listOf("あい", "「う"), lines("あい「う", 3))
    }

    @Test
    fun `keeps an opening bracket behind rather than overflow the next line`() {
        val words = listOf(FlowWord("あ", 1f), FlowWord("「", 1f), FlowWord("長い言葉", 4f))
        // The bracket and the word together fit a line of 5, so the bracket moves down with it.
        assertEquals(listOf(0..0, 1..2), HorizontalText.lines(words, 5f))
        // In a line of 4 they don't, so the bracket stays rather than push the word past the edge.
        assertEquals(listOf(0..1, 2..2), HorizontalText.lines(words, 4f))
    }

    @Test
    fun `leaves room for a first line's indent and the wrapped lines' own`() {
        val words = "あいうえおかき".map { FlowWord(it.toString(), 1f) }
        val lines = HorizontalText.lines(words, 5f, indent = 2f, wrapIndent = 3f)
        assertEquals(listOf("あいう", "えお", "かき"), lines.map { r -> r.joinToString("") { words[it].text } })
    }

    @Test
    fun `carries a word over rather than start a line with a glued one`() {
        val words = "あいう".map { FlowWord(it.toString(), 1f) } + FlowWord("注", 1f, glued = true)
        assertEquals(listOf(0..1, 2..3), HorizontalText.lines(words, 3f))
    }

    @Test
    fun `gives up on the rule rather than empty a line`() {
        assertEquals(listOf("あ", "。", "。"), lines("あ。。", 1))
    }

    @Test
    fun `puts a word wider than the line on its own line`() {
        val words = listOf(FlowWord("あ", 1f), FlowWord("長い", 5f), FlowWord("い", 1f))
        assertEquals(listOf(0..0, 1..1, 2..2), HorizontalText.lines(words, 3f))
    }

    /** Paragraphs of one-word lines, each word's text given. */
    private fun pages(paragraphs: List<List<String>>, lineHeight: Float, gap: Float, pageHeight: Float) =
        HorizontalText.pages(paragraphs.map { it.map { w -> FlowWord(w, 1f) } }, paragraphs.map { it.indices.map { j -> j..j } }, lineHeight, gap, pageHeight)

    @Test
    fun `fills pages with whole lines and gaps between paragraphs`() {
        // Lines 10 tall, gaps 5, pages 30: two paragraphs of two lines need 45.
        val pages = pages(listOf(listOf("あいう", "えお"), listOf("かき", "くけ")), 10f, 5f, 30f)
        assertEquals(
            listOf(
                listOf(TextLine(0, 0..0), TextLine(0, 1..1)),
                listOf(TextLine(1, 0..0), TextLine(1, 1..1)),
            ),
            pages,
        )
    }

    @Test
    fun `moves a whole paragraph to the next page rather than split it`() {
        // Room for three lines: the second paragraph's two lines don't fit after the first's two.
        val pages = pages(listOf(listOf("あいうえお", "かき"), listOf("「ラーメン、食べたい", "ね。」")), 10f, 0f, 30f)
        assertEquals(listOf(listOf(TextLine(0, 0..0), TextLine(0, 1..1)), listOf(TextLine(1, 0..0), TextLine(1, 1..1))), pages)
    }

    @Test
    fun `runs a paragraph taller than a page on to the next`() {
        val pages = pages(listOf(listOf("あいうえおか", "きくけこさし", "すせそたちつ")), 10f, 5f, 25f)
        assertEquals(listOf(listOf(TextLine(0, 0..0), TextLine(0, 1..1)), listOf(TextLine(0, 2..2))), pages)
    }

    @Test
    fun `never leaves a long paragraph's last few characters a page of their own`() {
        val pages = pages(listOf(listOf("あいうえおか", "きくけこさし", "ね。」"), listOf("次")), 10f, 0f, 20f)
        assertEquals(
            listOf(listOf(TextLine(0, 0..0)), listOf(TextLine(0, 1..1), TextLine(0, 2..2)), listOf(TextLine(1, 0..0))),
            pages,
        )
    }

    @Test
    fun `puts a line on every page even when it doesn't fit`() {
        assertEquals(listOf(listOf(TextLine(0, 0..0)), listOf(TextLine(0, 1..1))), pages(listOf(listOf("あいうえおか", "きくけこさし")), 10f, 0f, 5f))
    }

    @Test
    fun `splits a paragraph taller than a page between whole words`() {
        // Words two wide on lines five wide: the split falls between lines, so between words.
        val words = listOf("食券", "を", "買っ", "た", "。", "ユキ", "は", "、", "食券", "を", "買っ", "た", "。").map { FlowWord(it, 2f) }
        val lines = HorizontalText.lines(words, 5f)
        val pages = HorizontalText.pages(listOf(words), listOf(lines), 10f, 0f, 30f)
        assertTrue(pages.size > 1)
        // Page two starts on one of the paragraph's own lines, never part way through a word or on 。.
        val next = pages[1].first().words
        assertTrue(next in lines)
        assertTrue(Kinsoku.mayBreak(words[next.first - 1].text, words[next.first].text))
        assertEquals(words.indices.toList(), pages.flatten().flatMap { it.words })
    }

    @Test
    fun `keeps a note's marker on its paragraph's page`() {
        val first = listOf(FlowWord("あいうえ", 4f), FlowWord("おかき", 3f))
        val noted = listOf(FlowWord("くけこさ", 4f), FlowWord("しすせ", 3f), FlowWord("注", 1f, glued = true))
        val flows = listOf(first, noted)
        val pages = HorizontalText.pages(flows, flows.map { HorizontalText.lines(it, 5f) }, 10f, 0f, 30f)
        // The noted paragraph's two lines don't fit after the first's two, so both move, marker and all.
        assertEquals(listOf(listOf(TextLine(0, 0..0), TextLine(0, 1..1)), listOf(TextLine(1, 0..0), TextLine(1, 1..2))), pages)
    }

    @Test
    fun `breaks before a word whose reading would run on past the line's end`() {
        // 卵 is 1 wide with its reading running 0.5 on over the を after it.
        val words = listOf(FlowWord("あい", 2f), FlowWord("卵", 1f, overhang = 0.5f), FlowWord("を", 1f))
        assertEquals(listOf(0..0, 1..2), HorizontalText.lines(words, 3f))
        assertEquals(listOf(0..1, 2..2), HorizontalText.lines(words, 3.5f))
    }

    @Test
    fun `lets a wide reading run on over the kana after it instead of spreading its kanji`() {
        // たまご (1.5) over 卵 (1), then を.
        val egg = listOf(RubyBox(1f, 1.5f, bare = false))
        assertEquals(listOf(1f), RubyFit.widths(egg, after = 1f))
        assertEquals(0.5f, RubyFit.overhang(egg, after = 1f))
        // Within a word: 大 with a reading 2 wide, then き.
        assertEquals(listOf(1f, 1f), RubyFit.widths(listOf(RubyBox(1f, 2f, bare = false), RubyBox(1f, 0f, bare = true))))
    }

    @Test
    fun `never runs a reading on over a kanji, romaji or past what the kana covers`() {
        // Before another kanji (its furigana shown or not), the reading keeps its own room.
        assertEquals(listOf(1.5f, 1f), RubyFit.widths(listOf(RubyBox(1f, 1.5f, bare = false), RubyBox(1f, 0f, bare = false))))
        // Over a kana narrower than the overhang, it takes only that kana's width.
        assertEquals(listOf(1.5f), RubyFit.widths(listOf(RubyBox(1f, 2f, bare = false)), after = 0.5f))
        // Romaji keeps its own room, and nothing runs on over it.
        assertEquals(listOf(1.5f), RubyFit.widths(listOf(RubyBox(1f, 1.5f, bare = false, romaji = true)), after = 1f))
        assertEquals(listOf(1.5f, 1f), RubyFit.widths(listOf(RubyBox(1f, 1.5f, bare = false), RubyBox(1f, 1f, bare = false, romaji = true))))
    }

    @Test
    fun `gives a hidden reading no room`() {
        assertEquals(listOf(1f), RubyFit.widths(listOf(RubyBox(1f, 0f, bare = false))))
        assertEquals(0f, RubyFit.overhang(listOf(RubyBox(1f, 0f, bare = false)), after = 1f))
    }
}
