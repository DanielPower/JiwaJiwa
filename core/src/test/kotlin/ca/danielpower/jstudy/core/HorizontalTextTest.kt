package ca.danielpower.jstudy.core

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    fun `wraps a spoken line a character in from its quote mark`() {
        val words = "「あいうえおかき".map { FlowWord(it.toString(), 1f) }
        fun set(column: Float) = HorizontalText.scriptLines(words, 6f, column, 1f).map { r -> r.joinToString("") { words[it].text } }
        // The name takes 2, so the quote starts there and carries on at 3.
        assertEquals(listOf("「あいう", "えおか", "き"), set(2f))
        assertEquals(listOf("「あいうえお", "かき"), set(0f))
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
    fun `hangs a closing bracket past the end when no word can move down`() {
        // A speaker's line: the quote starts beside the name, and only 「 could start a line.
        val words = listOf(FlowWord("「", 1f), FlowWord("いらっしゃいませ", 8f), FlowWord("！", 1f), FlowWord("」", 1f))
        assertEquals(listOf(0..3), HorizontalText.lines(words, 12f, indent = 2f, wrapIndent = 3f, hang = 1f))
        // Without room to hang it, the bracket still wraps rather than overflow.
        assertEquals(listOf(0..2, 3..3), HorizontalText.lines(words, 12f, indent = 2f, wrapIndent = 3f))
    }

    @Test
    fun `carries a word over rather than hang a mark with no margin to hang in`() {
        val words = "あいう」".map { FlowWord(it.toString(), 1f) }
        assertEquals(listOf(0..1, 2..3), HorizontalText.lines(words, 3f, hang = 1f))
    }

    @Test
    fun `hangs a closing mark rather than carry the word before it down`() {
        // Alex's room at large text: 北海道 stays with its も、 (#1281).
        for (mark in listOf("、", "。", "」", "！", "？")) {
            val words = listOf(FlowWord("「", 1f), FlowWord("北海道", 3f), FlowWord("も", 1f), FlowWord(mark, 1f), FlowWord("雪", 1f))
            assertEquals(listOf(0..3, 4..4), HorizontalText.lines(words, 5f, hang = 1f, margin = 1f), mark)
        }
    }

    @Test
    fun `never hangs a mark's ink past the margin`() {
        fun set(mark: String, margin: Float) =
            HorizontalText.lines(listOf(FlowWord("あ", 1f), FlowWord("い", 1f), FlowWord(mark, 1f)), 2f, hang = 1f, margin = margin)
        // 、 has the right of its square blank, so three quarters of it is room enough; … fills its square.
        assertEquals(listOf(0..2), set("、", 0.75f))
        assertEquals(listOf(0..0, 1..2), set("、", 0.7f))
        assertEquals(listOf(0..0, 1..2), set("…", 0.75f))
        assertEquals(listOf(0..2), set("…", 1f))
    }

    @Test
    fun `keeps the kinsoku rules when only the first of two marks could hang`() {
        val words = "あいう？」".map { FlowWord(it.toString(), 1f) }
        // The 」 can't hang too and can't start a line, so the word still moves down with both.
        assertEquals(listOf(0..1, 2..4), HorizontalText.lines(words, 3f, hang = 1f, margin = 1f))
        // Nor can a line start with the small kana after a hung mark: 』って.
        val quoted = "あいう』っ".map { FlowWord(it.toString(), 1f) }
        assertEquals(listOf(0..1, 2..4), HorizontalText.lines(quoted, 3f, hang = 1f, margin = 1f))
    }

    @Test
    fun `lets a reading run on over a mark that hangs`() {
        // 卵 fits, and its reading runs over the 。 hanging after it.
        val words = listOf(FlowWord("あい", 2f), FlowWord("卵", 1f, overhang = 0.5f), FlowWord("。", 1f))
        assertEquals(listOf(0..2), HorizontalText.lines(words, 3f, hang = 1f, margin = 1f))
    }

    @Test
    fun `hangs marks beside and under a speaker's name`() {
        val words = quote("「", "ここ", "が", "部屋", "。")
        assertEquals(listOf(0..4), HorizontalText.spoken(words, 9f, 3f, em = 1f, margin = 1f).lines.takeLast(1))
        // A name column of 3 in a line of 13 leaves 10: 「ここがわたしの部屋 fills it, and 。 hangs.
        val beside = quote("「", "ここ", "が", "わたしの", "部屋", "。")
        assertEquals(listOf(0..5), HorizontalText.spoken(beside, 13f, 3f, em = 1f, margin = 1f).lines)
    }

    @Test
    fun `hangs only one character of punctuation, never a small kana`() {
        val words = listOf(FlowWord("「", 1f), FlowWord("あ", 1f), FlowWord("！", 1f), FlowWord("」", 1f))
        assertEquals(listOf(0..2, 3..3), HorizontalText.lines(words, 2f, hang = 1f))
        val kana = listOf(FlowWord("「", 1f), FlowWord("あ", 1f), FlowWord("っ", 1f))
        assertEquals(listOf(0..1, 2..2), HorizontalText.lines(kana, 2f, hang = 1f))
    }

    @Test
    fun `puts a word wider than the line on its own line`() {
        val words = listOf(FlowWord("あ", 1f), FlowWord("長い", 5f), FlowWord("い", 1f))
        assertEquals(listOf(0..0, 1..1, 2..2), HorizontalText.lines(words, 3f))
    }

    /** A quote as words, each character 1 wide but 「 kept with nothing (it's a word of its own). */
    private fun quote(vararg words: String) = words.map { FlowWord(it, it.length.toFloat()) }

    @Test
    fun `sets a quote beside its speaker's name when there's room`() {
        val words = quote("「", "ここ", "が", "部屋", "だよ", "。", "」")
        // A name column of 3 in a line of 12: wrapped lines still hold 8, so nothing changes.
        assertEquals(HorizontalText.lines(words, 12f, 3f, 4f, 1f), HorizontalText.spoken(words, 12f, 3f, em = 1f).lines)
    }

    /** [words] set under the speaker's name, as speech: its 「 a character in and its wrapped lines two (#1752). */
    private fun under(words: List<FlowWord>, width: Float) =
        SpokenLines(listOf(0 until 0) + HorizontalText.lines(words, width, indent = 1f, wrapIndent = 2f, hang = 1f), above = true)

    @Test
    fun `keeps a sliver of a quote beside its name, wrapped under its 「, when the name's line would make it no shorter`() {
        // Large text: a name column of 4 in a line of 9 leaves wrapped lines 4 characters, three lines beside
        // the name. Under it the quote takes two, three with the name's line: no shorter, so the name stays with its
        // quote, and the wrapped lines start a character past the 「, never at the margin (#1752).
        val words = quote("「", "ここ", "が", "部屋", "だよ", "。", "」")
        assertEquals(3, under(words, 9f).lines.size)
        val spoken = HorizontalText.spoken(words, 9f, 4f, em = 1f)
        assertEquals(SpokenLines(HorizontalText.scriptLines(words, 9f, 4f, em = 1f), above = false), spoken)
        assertEquals(5f, spoken.wrapStart(4f, 1f))
    }

    @Test
    fun `puts the name above a quote that would get six characters a line beside it, only when that's shorter`() {
        // Text at 2.0 (#1469): ケンタ's column of 3 in a line of 10 leaves wrapped lines 6: 「…いつも、/ユキがやる/から。」
        val words = quote("「", "…", "いつも", "、", "ユキ", "が", "やる", "から", "。", "」")
        assertEquals(listOf(0..3, 4..6, 7..9), HorizontalText.scriptLines(words, 10f, 3f, em = 1f))
        // Under the name it's two lines and the name's: no shorter, so the name stays with its quote (#1752).
        assertEquals(3, under(words, 10f).lines.size)
        assertFalse(HorizontalText.spoken(words, 10f, 3f, em = 1f).above)
        // A longer quote is a line shorter under the name, even with the name's own line, and still set as speech.
        val long = quote("「", *Array(19) { "ああ" }, "」")
        assertEquals(7, HorizontalText.scriptLines(long, 10f, 3f, em = 1f).size)
        assertEquals(under(long, 10f), HorizontalText.spoken(long, 10f, 3f, em = 1f))
        assertEquals(6, under(long, 10f).lines.size)
        // Two characters wider, wrapped lines hold 8 and the quote stays beside the name.
        assertEquals(HorizontalText.scriptLines(long, 12f, 3f, em = 1f), HorizontalText.spoken(long, 12f, 3f, em = 1f).lines)
    }

    @Test
    fun `keeps a narrow quote beside its name unless the name's own line makes it shorter`() {
        // Wrapped lines of 7 beside ケンタ's column of 3, but 「ソラ、洗濯？」 is one line there;
        // above it, it would take two with the name's.
        val short = quote("「", "ソラ", "、", "洗濯", "？", "」")
        assertEquals(listOf(0..5), HorizontalText.spoken(short, 11f, 3f, em = 1f).lines)
        assertFalse(HorizontalText.spoken(short, 11f, 3f, em = 1f).above)
        // Two lines beside the name and two under it with the name's: the name stays with its quote.
        val two = quote("「", "ソラ", "、", "洗濯", "して", "くれ", "？", "」")
        assertEquals(2, HorizontalText.scriptLines(two, 11f, 3f, em = 1f).size)
        assertFalse(HorizontalText.spoken(two, 11f, 3f, em = 1f).above)
    }

    @Test
    fun `puts the name above a narrow quote no longer under it where the name's line is shorter than the quote's`() {
        // A lesson's card (#1853): wrapped lines of 7 beside a column of 4 in a line of 12. Under the name the quote
        // takes two lines, beside it three: as many with the name's line, so the reader keeps it beside the name,
        // but in a card the name's row is only as tall as the name, so the quote goes under it.
        val words = quote("「", "うん", "、", "アレックス", "だ", "よ", "！", "」")
        assertEquals(3, HorizontalText.scriptLines(words, 12f, 4f, em = 1f).size)
        assertEquals(3, under(words, 12f).lines.size)
        assertFalse(HorizontalText.spoken(words, 12f, 4f, em = 1f).above)
        assertEquals(under(words, 12f), HorizontalText.spoken(words, 12f, 4f, em = 1f, nameLine = 0.75f))
        // With room for 8 a wrapped line, it stays beside the name in a card too.
        assertFalse(HorizontalText.spoken(words, 13f, 4f, em = 1f, nameLine = 0.75f).above)
    }

    @Test
    fun `counts a quote's characters as wide as romaji draw them`() {
        // Romaji wider than their kana widen the words: the column holds fewer characters than its width in ems.
        assertEquals(1f, HorizontalText.charWidth(quote("「", "ここ", "」"), 1f))
        assertEquals(1.25f, HorizontalText.charWidth(listOf(FlowWord("ちょっと", 5f)), 1f))
        assertEquals(1f, HorizontalText.charWidth(listOf(FlowWord("3", 0.55f)), 1f))
        // Wrapped lines 8 ems wide beside the name, but 6.4 characters of these: in a lesson's card the name goes
        // above; the reader counts ems and keeps it beside.
        val wide = listOf(FlowWord("「", 1f)) + List(9) { FlowWord("ちょっと", 5f) } + FlowWord("」", 1f)
        assertTrue(HorizontalText.spoken(wide, 12f, 3f, em = 1f, drawnChars = true).above)
        assertFalse(HorizontalText.spoken(wide, 12f, 3f, em = 1f).above)
    }

    @Test
    fun `keeps a quote beside a name of six characters at the default text size on a narrow phone`() {
        // The reader's default 22 on a 360 dp phone at system text 1.0 is about 14 characters a line
        // (360 less 24 each side and 2 spare). A name like おばあちゃん, 0.7 a character and 0.25 after
        // it, still leaves wrapped lines 8, so normal text is set as before #1469.
        val em = 22f
        val width = 360f - 2 * 24f - 2f
        val column = em * (6 * 0.7f + 0.25f)
        val words = quote("「", "ここ", "が", "部屋", "だよ", "。", "」").map { FlowWord(it.text, it.width * em) }
        assertFalse(HorizontalText.spoken(words, width, column, em = em).above)
        assertFalse(HorizontalText.spoken(words, width, em * (2 * 0.7f + 0.25f), em = em).above)
    }

    @Test
    fun `puts the name above rather than leave 「 at the end of a line`() {
        // A name column of 4.5 in a line of 12: beside it, only 「 fits before いらっしゃいませ,
        // which then runs past a wrapped line of 6. Under the name the whole quote fits, a character in.
        val words = quote("「", "いらっしゃいませ", "」")
        assertEquals(listOf(0..0, 1..1, 2..2), HorizontalText.lines(words, 12f, 4.5f, 5.5f, 1f))
        assertEquals(listOf(0 until 0, 0..2), HorizontalText.spoken(words, 12f, 4.5f, em = 1f).lines)
    }

    @Test
    fun `puts the name above rather than run a word past the margin or wrap the quote back to it`() {
        // As ソラ's 「ソラです！よろしくお願いします！」 in A call from Canada: beside the name,
        // いらっしゃいませ would run past a wrapped line of 6.5. The quote used to wrap back to the margin, where it
        // read as narration (#1752); now the name goes above and the whole quote is set as speech under it.
        val words = quote("「", "ここ", "は", "いらっしゃいませ", "」")
        assertEquals(under(words, 12f), HorizontalText.spoken(words, 12f, 4.5f, em = 1f))
        assertEquals(listOf(0 until 0, 0..2, 3..4), HorizontalText.spoken(words, 12f, 4.5f, em = 1f).lines)
    }

    @Test
    fun `puts the name above rather than leave a note's marker alone on a line`() {
        // Arrival 10's 「駅、わからなかった！」 beside アレックス: the 」 hangs, and the 注 after it
        // has nothing to carry down with it, so it would sit on a line of its own (#656).
        val words = quote("「", "駅", "、", "わからなかった", "！", "」") + FlowWord("注", 2f, glued = true)
        assertEquals(listOf(0..2, 3..5, 6..6), HorizontalText.scriptLines(words, 14f, 5f, em = 1f))
        assertEquals(under(words, 14f), HorizontalText.spoken(words, 14f, 5f, em = 1f))
    }

    @Test
    fun `puts the name above rather than start a line with a closing bracket`() {
        // Kenta's Team 10 beside ノゾミ (#972): 言ってほしかったです fills a wrapped line, its ！ hangs,
        // and the 」 after it can neither hang too nor carry anything down, so it would wrap alone.
        val words = quote("「", "…", "最初", "から", "、", "そう", "言ってほしかったです", "！", "」")
        assertEquals(listOf(0..5, 6..7, 8..8), HorizontalText.scriptLines(words, 14.5f, 3f, em = 1f))
        assertEquals(under(words, 14.5f), HorizontalText.spoken(words, 14.5f, 3f, em = 1f))
    }

    @Test
    fun `keeps a long name beside its quote unless the quote is shorter under it, set as speech`() {
        // モモのばあちゃん takes 6 of 14 (#1184). 「ここが部屋だよ。」 is as tall beside it as under it with the name's
        // line, so the name stays with it; a longer quote is shorter under the name, which goes above, and the quote
        // starts a character in under it rather than wrap back to the margin (#1752).
        val words = quote("「", "ここ", "が", "部屋", "だよ", "。", "」")
        assertEquals(SpokenLines(HorizontalText.scriptLines(words, 14f, 6f, em = 1f), above = false), HorizontalText.spoken(words, 14f, 6f, em = 1f))
        val long = quote("「", *Array(10) { "ああ" }, "」")
        assertEquals(4, HorizontalText.scriptLines(long, 14f, 6f, em = 1f).size)
        assertEquals(under(long, 14f), HorizontalText.spoken(long, 14f, 6f, em = 1f))
        assertEquals(3, under(long, 14f).lines.size)
    }

    @Test
    fun `wraps a quote under its name level with its 「 where a character further in would break badly`() {
        // At the largest text 「…に『歌おう！』って言った。」 under a long name: a character past the 「, って would
        // start a wrapped line; level with the 「, 『いい』って fits. Still a character in from the margin (#1752).
        val words = quote("「", "ああ", "『いい』", "って", "」")
        val spoken = HorizontalText.spoken(words, 7f, 3f, em = 1f)
        assertTrue(spoken.above)
        assertTrue(spoken.level)
        assertEquals(listOf(0 until 0) + HorizontalText.lines(words, 7f, indent = 1f, wrapIndent = 1f, hang = 1f), spoken.lines)
        assertEquals(1f, spoken.wrapStart(3f, 1f))
    }

    @Test
    fun `puts a name wider than the whole line above its quote, set as speech`() {
        // At the largest text a long name can be wider than the line (#1752 review): nothing fits beside it, so it
        // goes above, and the quote starts a character in and wraps a character further, never at the margin.
        val words = quote("「", "ここ", "が", "部屋", "だよ", "。", "」")
        val spoken = HorizontalText.spoken(words, 6f, 7f, em = 1f)
        assertEquals(under(words, 6f), spoken)
        assertEquals(1f, spoken.firstStart(7f, 1f))
        assertEquals(2f, spoken.wrapStart(7f, 1f))
    }

    @Test
    fun `never wraps a quote back to the margin`() {
        val cases = listOf(
            Triple(quote("「", "ここ", "が", "部屋", "だよ", "。", "」"), 12f, 3f),
            Triple(quote("「", "ここ", "が", "部屋", "だよ", "。", "」"), 9f, 4f),
            Triple(quote("「", "いらっしゃいませ", "」"), 12f, 4.5f),
            Triple(quote("「", "ここ", "は", "いらっしゃいませ", "」"), 12f, 4.5f),
            Triple(quote("「", "駅", "、", "わからなかった", "！", "」") + FlowWord("注", 2f, glued = true), 14f, 5f),
            Triple(quote("「", "…", "最初", "から", "、", "そう", "言ってほしかったです", "！", "」"), 14.5f, 3f),
            Triple(quote("「", "ここ", "が", "部屋", "だよ", "。", "」"), 14f, 6f),
            Triple(quote("「", "いらっしゃいませえええ", "」"), 9f, 3f),
            Triple(quote("「", "いらっしゃいませえええ", "」"), 9f, 3.25f),
        )
        for ((words, width, column) in cases) {
            val spoken = HorizontalText.spoken(words, width, column, em = 1f)
            // Under its name or beside it, the quote starts past the margin and wraps a character further in.
            assertTrue(spoken.firstStart(column, 1f) >= 1f)
            assertEquals(spoken.firstStart(column, 1f) + 1f, spoken.wrapStart(column, 1f))
        }
    }

    @Test
    fun `says the name is above exactly when its own empty line starts the quote`() {
        val cases = listOf(
            Triple(quote("「", "ここ", "が", "部屋", "だよ", "。", "」"), 12f, 3f),
            Triple(quote("「", "ここ", "が", "部屋", "だよ", "。", "」"), 9f, 4f),
            Triple(quote("「", "いらっしゃいませ", "」"), 12f, 4.5f),
            Triple(quote("「", "ここ", "は", "いらっしゃいませ", "」"), 12f, 4.5f),
            Triple(quote("「", "駅", "、", "わからなかった", "！", "」") + FlowWord("注", 2f, glued = true), 14f, 5f),
            Triple(quote("「", "…", "最初", "から", "、", "そう", "言ってほしかったです", "！", "」"), 14.5f, 3f),
            Triple(quote("「", "ここ", "が", "部屋", "だよ", "。", "」"), 14f, 6f),
            Triple(quote("「", "いらっしゃいませえええ", "」"), 9f, 3f),
            Triple(quote("ユキ", "は", "笑っ", "た", "。"), 4f, 0f),
        )
        val above = cases.map { (words, width, column) ->
            val spoken = HorizontalText.spoken(words, width, column, em = 1f)
            assertEquals(spoken.lines.first().isEmpty(), spoken.above)
            spoken.above
        }
        assertEquals(listOf(false, false, true, true, true, true, false, false, false), above)
    }

    @Test
    fun `keeps the name beside a word too wide for any line`() {
        val words = quote("「", "いらっしゃいませえええ", "」")
        assertEquals(HorizontalText.lines(words, 9f, 3f, 4f, 1f), HorizontalText.spoken(words, 9f, 3f, em = 1f).lines)
    }

    @Test
    fun `puts the name above a word too wide for any line when beside it is a sliver`() {
        // A column of 3.25 in a line of 9 leaves wrapped lines 4.75:
        // いらっしゃいませえええ runs past the margin beside the name and under it, and under it the
        // rest of the quote at least gets the width.
        val words = quote("「", "いらっしゃいませえええ", "」")
        val spoken = HorizontalText.spoken(words, 9f, 3.25f, em = 1f)
        assertEquals(under(words, 9f), spoken)
    }

    @Test
    fun `sets narration as plain lines`() {
        val words = quote("ユキ", "は", "笑っ", "た", "。")
        assertEquals(HorizontalText.lines(words, 4f), HorizontalText.spoken(words, 4f, 0f, em = 1f).lines)
    }

    @Test
    fun `keeps a name set above its quote on the quote's page`() {
        // A paragraph taller than a page: its name line never ends a page by itself.
        val words = quote("「", "あいうえ", "かきくけ", "さしすせ", "たちつて", "」")
        val lines = listOf(0 until 0) + HorizontalText.lines(words, 5f, wrapIndent = 1f, hang = 1f)
        val pages = HorizontalText.pages(listOf(words), listOf(lines), 10f, 0f, 20f)
        assertEquals(0 until 0, pages[0][0].words)
        assertEquals(2, pages[0].size)
        assertEquals(lines, pages.flatten().map { it.words })
    }

    /** Paragraphs of one-word lines, each word's text given. */
    private fun pages(paragraphs: List<List<String>>, lineHeight: Float, gap: Float, pageHeight: Float) =
        HorizontalText.pages(paragraphs.map { it.map { w -> FlowWord(w, 1f) } }, paragraphs.map { it.indices.map { j -> j..j } }, lineHeight, gap, pageHeight)

    @Test
    fun `puts one blank line above a new scene in the middle of a page, and none at its head`() {
        val words = listOf(listOf("あいう", "えお"), listOf("かき", "くけ"), listOf("さし", "すせ")).map { p -> p.map { FlowWord(it, 1f) } }
        val lines = words.map { listOf(0..0, 1..1) }
        fun pages(height: Float, scenes: Set<Int>) = HorizontalText.pages(words, lines, 10f, 0f, height, scenes)
        fun tall(page: List<TextLine>, scenes: Set<Int>) = HorizontalText.tall(page, 10f, scenes) { 10f }
        // Mid-page: the same lines, one line taller.
        val mid = pages(70f, setOf(1)).single()
        assertEquals(pages(70f, emptySet()).single(), mid)
        assertEquals(tall(mid, emptySet()) + 10f, tall(mid, setOf(1)))
        // It's counted: six lines fit a page of six, but not with the blank.
        assertEquals(listOf(6), pages(60f, emptySet()).map { it.size })
        assertEquals(listOf(4, 2), pages(60f, setOf(1)).map { it.size })
        // At a page's head, or the head of the page it moves to, there's no blank: the pages are as without it.
        assertEquals(pages(40f, emptySet()), pages(40f, setOf(2)))
        assertEquals(40f, tall(pages(40f, setOf(2))[0], setOf(2)))
        assertEquals(20f, tall(pages(40f, setOf(2))[1], setOf(2)))
    }

    @Test
    fun `counts a new scene's blank line between a warm-up's sentences`() {
        val lines = listOf(listOf(2), listOf(2))
        val english = listOf(listOf(0f), listOf(0f))
        fun pages(height: Float, scenes: Set<Int>) = HorizontalText.blockPages(lines, english, 10f, 0f, height, scenes).map { it.size }
        assertEquals(listOf(2), pages(40f, emptySet()))
        assertEquals(listOf(1, 1), pages(40f, setOf(1)))
        assertEquals(listOf(2), pages(50f, setOf(1)))
    }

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
    fun `moves a quote on rather than end a page on its name and one line`() {
        // Pages of four lines: after two, there's room for the name and a single line of the quote.
        val words = listOf(listOf("あいうえおか", "かきくけこ"), listOf("きくけこさし", "すせそたちつ", "てとなにぬね")).map { p -> p.map { FlowWord(it, 1f) } }
        val lines = listOf(listOf(0..0, 1..1), listOf(0 until 0, 0..0, 1..1, 2..2))
        val pages = HorizontalText.pages(words, lines, 10f, 5f, 40f)
        assertEquals(listOf(2, 4), pages.map { it.size })
    }

    @Test
    fun `closes the gap between paragraphs at large text when that fits their lines`() {
        // Pages of five lines with no room for a gap (#1532): two lines and a quote of three share one,
        // its short last line being too little to carry over.
        val paragraphs = listOf(listOf("あいうえおか", "きくけこ。"), listOf("「さしすせそた", "ちつてとなに", "ね。」"))
        val pages = pages(paragraphs, 10f, 5f, 52f)
        assertEquals(listOf(5), pages.map { it.size })
        assertEquals(2f, HorizontalText.pageGap(pages[0], 10f, 5f, 52f))
    }

    @Test
    fun `closes the gap to start a quote with its name and two lines at a page's foot`() {
        // Pages of four lines: after one, the name and two lines of the quote fit only without the gap.
        // (A last paragraph follows, so the quote's last line isn't the chapter's last page alone, #1758.)
        val words = listOf(listOf("あいうえおか"), listOf("きくけこさし", "すせそたちつ", "てとなにぬね"), listOf("まみむめもや", "ゆよらりるれ")).map { p -> p.map { FlowWord(it, 1f) } }
        val lines = listOf(listOf(0..0), listOf(0 until 0, 0..0, 1..1, 2..2), listOf(0..0, 1..1))
        val pages = HorizontalText.pages(words, lines, 10f, 5f, 40f)
        assertEquals(listOf(4, 3), pages.map { it.size })
        assertEquals(0f, HorizontalText.pageGap(pages[0], 10f, 5f, 40f))
    }

    @Test
    fun `keeps the whole gap between paragraphs at normal text`() {
        // Pages of ten lines, more than large text's: five lines and five more don't fit with their gap.
        val five = listOf("あいうえおか", "きくけこさし", "すせそたちつ", "てとなにぬね", "のはひふへほ")
        val pages = pages(listOf(five, five), 10f, 5f, 100f)
        assertEquals(listOf(5, 5), pages.map { it.size })
        assertEquals(5f, HorizontalText.pageGap(pages[0], 10f, 5f, 100f))
    }

    @Test
    fun `draws the whole gap on a page with room for it`() {
        val pages = pages(listOf(listOf("あいうえおか"), listOf("きくけこさし"), listOf("すせそたちつ")), 10f, 5f, 52f)
        assertEquals(listOf(3), pages.map { it.size })
        assertEquals(5f, HorizontalText.pageGap(pages[0], 10f, 5f, 52f))
    }

    @Test
    fun `moves a whole paragraph to the next page rather than split it`() {
        // Room for three lines: the second paragraph's two lines don't fit after the first's two.
        val pages = pages(listOf(listOf("あいうえお", "かき"), listOf("「ラーメン、食べたい", "ね。」")), 10f, 0f, 30f)
        assertEquals(listOf(listOf(TextLine(0, 0..0), TextLine(0, 1..1)), listOf(TextLine(1, 0..0), TextLine(1, 1..1))), pages)
    }

    @Test
    fun `starts a paragraph on a page with room for some of its lines and carries the rest on`() {
        // Pages of four lines: after one line, room for three, so the four-line paragraph's first three stay.
        // (A last paragraph follows, so the carried line isn't the chapter's last page alone, #1758.)
        val pages = pages(listOf(listOf("あいうえおか"), listOf("きくけこさし", "すせそたちつ", "てとなにぬね", "のはひふへほ"), listOf("まみむめもや", "ゆよらりるれ")), 10f, 0f, 40f)
        assertEquals(
            listOf(
                listOf(TextLine(0, 0..0), TextLine(1, 0..0), TextLine(1, 1..1), TextLine(1, 2..2)),
                listOf(TextLine(1, 3..3), TextLine(2, 0..0), TextLine(2, 1..1)),
            ).map { it.size },
            pages.map { it.size },
        )
    }

    @Test
    fun `moves a paragraph on when what would carry over is too short`() {
        // Room for one more line, but the paragraph's last line is under the tail minimum.
        val pages = pages(listOf(listOf("あいうえおか", "きくけこさし"), listOf("すせそたちつ", "ね。」")), 10f, 0f, 30f)
        assertEquals(listOf(2, 2), pages.map { it.size })
    }

    @Test
    fun `ends a page after a sentence rather than a later comma`() {
        // Three lines a page: the comma would keep three, the full stop two (#1073).
        val pages = pages(listOf(listOf("あいうえおか", "きくけこさ。", "しすせそた、", "ちつてとなに", "ぬねのはひふ")), 10f, 0f, 30f)
        assertEquals(listOf(2, 3), pages.map { it.size })
    }

    @Test
    fun `ends a page after a comma when no sentence end fills half of it`() {
        val pages = pages(listOf(listOf("あいう。", "えおかきく", "けこさし、", "すせそたち", "つてとなに", "ぬねのはひ")), 10f, 0f, 40f)
        assertEquals(listOf(3, 3), pages.map { it.size })
    }

    @Test
    fun `starts a paragraph at a page's foot up to a sentence end`() {
        // Room for three of its lines after one: the full stop keeps two there, not the comma's three.
        val pages = pages(listOf(listOf("あいうえおか"), listOf("きくけこさし", "すせそた。", "ちつてと、", "なにぬねのは", "ひふへほまみ")), 10f, 0f, 40f)
        assertEquals(listOf(3, 3), pages.map { it.size })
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
    fun `folds a last line back onto the page before when its gaps close up to half for it`() {
        // Pages of ten lines with gaps of 10: five one-line paragraphs fill one, and a sixth would turn a page
        // for one line (#1758). With the gaps at 5 all six fit.
        val six = List(6) { listOf("あいうえおか") }
        val pages = pages(six, 10f, 10f, 100f)
        assertEquals(listOf(6), pages.map { it.size })
        assertEquals(8f, HorizontalText.pageGap(pages[0], 10f, 10f, 100f))
    }

    @Test
    fun `gives a last line the page before's last paragraph when it can't fold back`() {
        // Five lines and four fill a page with their gap; the last paragraph's one line takes the four with it.
        val five = List(5) { "あいうえおか" }
        val pages = pages(listOf(five, five.take(4), listOf("きくけこさし")), 10f, 10f, 100f)
        assertEquals(listOf(listOf(0, 0, 0, 0, 0), listOf(1, 1, 1, 1, 2)), pages.map { page -> page.map { it.paragraph } })
    }

    @Test
    fun `gives a last line the end of a paragraph that fills the page before`() {
        // One paragraph fills a page of ten lines; it breaks two lines early so the last page holds three, as two
        // read as a leftover (#2067).
        val pages = pages(listOf(List(10) { "あいうえおか" }, listOf("きくけこさし")), 10f, 10f, 100f)
        assertEquals(listOf(8, 3), pages.map { it.size })
        assertEquals(TextLine(0, 8..8), pages[1][0])
    }

    @Test
    fun `gives a last page of two lines a third`() {
        // Two full lines on a page of their own were a leftover, though longer together than a line (#2067, The
        // White Car 10). The page before gives its last paragraph.
        val pages = pages(listOf(List(4) { "あいうえおか" }, List(4) { "かきくけこさ" }, listOf("きくけこさし"), List(2) { "さしすせそた" }), 10f, 10f, 100f)
        assertEquals(listOf(listOf(0, 0, 0, 0, 1, 1, 1, 1), listOf(2, 3, 3)), pages.map { page -> page.map { it.paragraph } })
    }

    @Test
    fun `at five lines a page, keeps two and gives three rather than end on one`() {
        // The default size with the system's text at 2.0 holds five lines a page (#2067): two quotes of two lines, a
        // name over the second, then the last quote's one line. The page before keeps the first quote, half a page.
        val words = listOf(listOf("「明日、", "大丈夫？」"), listOf("「私は、大丈夫", "じゃありません。」"), listOf("「僕も…。」")).map { p -> p.map { FlowWord(it, 1f) } }
        val lines = listOf(listOf(0..0, 1..1), listOf(0 until 0, 0..0, 1..1), listOf(0..0))
        val pages = HorizontalText.pages(words, lines, 83.36f, 16f, 434f)
        assertEquals(listOf(listOf(0, 0), listOf(1, 1, 1, 2)), pages.map { page -> page.map { it.paragraph } })
    }

    @Test
    fun `leaves a last line alone rather than leave the page before almost empty`() {
        // Two lines and seven fill the page; giving the last line the seven would leave two behind, a short page one
        // turn earlier. The lines end in 「, so nothing breaks inside the seven either.
        val pages = pages(listOf(List(2) { "あいうえお「" }, List(7) { "かきくけこ「" }, listOf("きくけこさし")), 10f, 10f, 100f)
        assertEquals(listOf(9, 1), pages.map { it.size })
    }

    @Test
    fun `breaks a paragraph for a last line after a sentence end where one will do`() {
        // The paragraph filling the page before may break after its fifth line, which ends a sentence, or later.
        val lines = List(10) { if (it == 4) "あいうえお。" else "あいうえおか" }
        val pages = pages(listOf(lines, listOf("きくけこさし")), 10f, 10f, 100f)
        assertEquals(listOf(5, 6), pages.map { it.size })
    }

    @Test
    fun `leaves a last line alone when the page before can't break for it`() {
        // Every line of the paragraph before ends in 「, which never ends a line, so nothing may move.
        val pages = pages(listOf(List(10) { "あいうえお「" }, listOf("きくけこさし")), 10f, 10f, 100f)
        assertEquals(listOf(10, 1), pages.map { it.size })
    }

    @Test
    fun `at four lines a page, gives a last line a paragraph and keeps two`() {
        // The largest text with the system's at 2.0 holds four lines a page (#1812). Keeping three of them blocked
        // every move, so two quotes and a last line ended on the line alone.
        val pages = pages(listOf(List(2) { "あいうえおか" }, List(2) { "かきくけこさ" }, listOf("きくけこさし")), 10f, 10f, 40f)
        assertEquals(listOf(listOf(0, 0), listOf(1, 1, 2)), pages.map { page -> page.map { it.paragraph } })
    }

    @Test
    fun `counts a speaker's name over its quote as a line the page before keeps`() {
        // A name set above its quote is a line on screen (#1812): the name and its two lines keep three of the page's
        // five, and the narration after them goes on to the last page with its last line.
        val quote = listOf("あいうえおか", "かきくけこさ")
        val narration = List(3) { "きくけこさし" }
        val pages = HorizontalText.pages(
            listOf(quote, narration).map { it.map { w -> FlowWord(w, 1f) } },
            listOf(listOf(0 until 0, 0..0, 1..1), listOf(0..0, 1..1, 2..2)),
            10f, 10f, 50f,
        )
        assertEquals(listOf(listOf(0, 0, 0), listOf(1, 1, 1)), pages.map { page -> page.map { it.paragraph } })
    }

    @Test
    fun `breaks a quote after its first sentence for a last line, its name and that sentence staying behind`() {
        // The group chat's pages 53 to 55 as the emulator set them (#1812): Largest, the system's text at 2.0, lines
        // 95 dp on a 434 dp page, four a page, for a learner fresh from the warm-ups. Narration filled page 53, its last
        // line, アレックス's name and two lines of his quote page 54, and だったから。」 was alone on page 55. The quote
        // breaks after 「言わないよ。 instead: a name and a whole sentence end page 54.
        val narration = listOf("アレックスは、", "窓の外の、海を", "見た。カナダの朝", "の空は、", "明るくて、広い。")
        val quote = listOf("「言わないよ。", "俺も、同じ", "だったから。」")
        val words = listOf(narration, quote).map { p -> p.map { FlowWord(it, it.length.toFloat()) } }
        val lines = listOf(narration.indices.map { it..it }, listOf(0 until 0) + quote.indices.map { it..it })
        val pages = HorizontalText.pages(words, lines, 95.26f, 16f, 434f)
        assertEquals(listOf(4, 3, 2), pages.map { it.size })
        assertEquals(listOf(TextLine(1, 1..1), TextLine(1, 2..2)), pages.last())
    }

    @Test
    fun `keeps a name and half a sentence together with the rest of the quote`() {
        // As above, but 「言わないよ、 doesn't end a sentence: a page ending on a name and half of one reads worse
        // than the last line alone, so the tail stays.
        val narration = listOf("アレックスは、", "窓の外の、海を", "見た。カナダの朝", "の空は、", "明るくて、広い。")
        val quote = listOf("「言わないよ、", "俺も、同じ", "だったから。」")
        val words = listOf(narration, quote).map { p -> p.map { FlowWord(it, it.length.toFloat()) } }
        val lines = listOf(narration.indices.map { it..it }, listOf(0 until 0) + quote.indices.map { it..it })
        assertEquals(listOf(4, 4, 1), HorizontalText.pages(words, lines, 95.26f, 16f, 434f).map { it.size })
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

    /** Each piece's width, with text a character 1 wide. */
    private fun widths(pieces: List<RubyBox>, after: Float = 0f) = RubyFit.places(pieces, em = 1f, after = after).map { it.width }

    @Test
    fun `lets a wide reading overhang the kana after it by half a character`() {
        // たまご (1.5) over 卵 (1), then が: centred, a quarter over が, nothing spare.
        val egg = listOf(RubyBox(1f, 1.5f, bare = false))
        assertEquals(listOf(RubyPlace(1.25f, 0.25f)), RubyFit.places(egg, em = 1f, after = 1f))
        assertEquals(0.25f, RubyFit.overhang(egg, em = 1f, after = 1f))
        // A reading 3 wide over one kanji overhangs が by half a character at most; the rest is space.
        val wide = listOf(RubyBox(1f, 3f, bare = false))
        assertEquals(listOf(2.5f), widths(wide, after = 1f))
        assertEquals(0.5f, RubyFit.overhang(wide, em = 1f, after = 1f))
    }

    @Test
    fun `lets a wide reading overhang its own kana on each side`() {
        // き, then 大 with a reading 2 wide, then い: half a character over each.
        val pieces = listOf(RubyBox(1f, 0f, bare = true), RubyBox(1f, 2f, bare = false), RubyBox(1f, 0f, bare = true))
        assertEquals(listOf(1f, 1f, 1f), widths(pieces))
        assertEquals(RubyPlace(1f, 0f), RubyFit.places(pieces, em = 1f)[1])
    }

    @Test
    fun `keeps a wide reading centred when only one side has kana`() {
        // 大 (reading 2 wide) then き: half over き, and half a character of space before 大.
        val places = RubyFit.places(listOf(RubyBox(1f, 2f, bare = false), RubyBox(1f, 0f, bare = true)), em = 1f)
        assertEquals(RubyPlace(1.5f, 0.5f), places[0])
    }

    @Test
    fun `never overhangs a kanji, a reading or more than half a kana`() {
        // Before another kanji (its furigana shown or not), the reading keeps its own room.
        assertEquals(listOf(1.5f, 1f), widths(listOf(RubyBox(1f, 1.5f, bare = false), RubyBox(1f, 0f, bare = false))))
        // Over a narrow kana, only half of it.
        assertEquals(listOf(1.75f), widths(listOf(RubyBox(1f, 2f, bare = false)), after = 0.5f))
        // Nothing overhangs romaji.
        assertEquals(listOf(1.5f, 1f), widths(listOf(RubyBox(1f, 1.5f, bare = false), RubyBox(1f, 1f, bare = false, romaji = true))))
    }

    @Test
    fun `lets a word's first reading overhang the word before it when that draws no reading`() {
        // じゅう (1.5) over 中 after 一日 with its reading hidden, then 、: a quarter over 日 and over 、, no space (#1170).
        val middle = listOf(RubyBox(1f, 1.5f, bare = false))
        assertEquals(listOf(RubyPlace(1f, 0f)), RubyFit.places(middle, em = 1f, after = 1f, before = 1f))
        // Without it the quarter on the left is space before 中, as before.
        assertEquals(listOf(RubyPlace(1.25f, 0.25f)), RubyFit.places(middle, em = 1f, after = 1f))
        // Only the word's first piece looks back past the word, and never by more than half a character.
        assertEquals(listOf(1f, 1.5f), RubyFit.places(listOf(RubyBox(1f, 0f, bare = false), RubyBox(1f, 1.5f, bare = false)), em = 1f, before = 1f).map { it.width })
        assertEquals(listOf(RubyPlace(2f, 0.5f)), RubyFit.places(listOf(RubyBox(1f, 3f, bare = false)), em = 1f, after = 1f, before = 1f))
        // Romaji too, keeping clear of half the kana (#1301).
        assertEquals(listOf(1.25f), RubyFit.places(listOf(RubyBox(1f, 1.5f, bare = false, romaji = true)), em = 1f, before = 1f).map { it.width })
    }

    // "tamago" over 卵, with text a character 1 wide: half a character past it on each side.
    private val egg = RubyBox(1f, 2f, bare = false, romaji = true)

    @Test
    fun `lets romaji overhang the kana either side instead of opening space round its kanji`() {
        // Between two kana, all of it over them: 卵 is as wide as any character, so no gap reads as a word space (#1301).
        val wide = RubyBox(1f, 1.5f, bare = false, romaji = true)
        assertEquals(listOf(RubyPlace(1f, 0f)), RubyFit.places(listOf(wide), em = 1f, after = 1f, before = 1f))
        // Its own okurigana, too.
        assertEquals(listOf(1f, 1f, 1f), widths(listOf(RubyBox(1f, 0f, bare = true), wide, RubyBox(1f, 0f, bare = true))))
        // At a line's start, nothing before it: the space is on that side only.
        assertEquals(listOf(RubyPlace(1.25f, 0.25f)), RubyFit.places(listOf(wide), em = 1f, after = 1f))
        assertEquals(0.25f, RubyFit.overhang(listOf(wide), em = 1f, after = 1f))
    }

    @Test
    fun `romaji overhangs a kana by half of it less a gap, so a reading over its far side never touches it`() {
        // Over が, at most 0.5 - 0.125: the rest is space beside 卵.
        assertEquals(listOf(RubyPlace(1.25f, 0.125f)), RubyFit.places(listOf(egg), em = 1f, after = 1f, before = 1f))
        assertEquals(0.375f, RubyFit.overhang(listOf(egg), em = 1f, after = 1f))
        // A narrow kana gives less, and a hidden kanji before it a quarter less the gap.
        assertEquals(listOf(RubyPlace(1.75f, 0.375f)), RubyFit.places(listOf(egg), em = 1f, after = 0.5f, before = 0.5f))
        // Never more than half a character, however wide the punctuation.
        assertEquals(listOf(RubyPlace(1f, 0f)), RubyFit.places(listOf(egg), em = 1f, after = 3f, before = 3f))
    }

    @Test
    fun `romaji overhangs a reading's kanji or kana only where that reading leaves room, keeping the gap`() {
        val furigana = RubyBox(1f, 0.5f, bare = false)
        // Its own kanji's furigana after it, or more romaji: all its room is its own.
        assertEquals(listOf(1.5f, 1f), widths(listOf(RubyBox(1f, 1.5f, bare = false, romaji = true), furigana)))
        assertEquals(listOf(1.5f, 1.5f), widths(listOf(RubyBox(1f, 1.5f, bare = false, romaji = true), RubyBox(1f, 1.5f, bare = false, romaji = true))))
        // A word before it ending in a kanji whose furigana leaves 0.25 free: 0.125 of it, keeping the gap.
        val sides = RubyFit.line(listOf(listOf(furigana), listOf(egg), listOf(RubyBox(1f, 0f, bare = true))), em = 1f, end = 0f)
        assertEquals(0.5f, sides[1].before)
        assertEquals(listOf(RubyPlace(1.5f, 0.375f)), RubyFit.places(listOf(egg), em = 1f, before = sides[1].before, after = sides[1].after))
        // One whose reading is as wide as it, none.
        assertEquals(0f, RubyFit.line(listOf(listOf(RubyBox(1f, 1f, bare = false)), listOf(egg)), em = 1f, end = 0f)[1].before)
        // Starting a line, it may hang into the margin, as over a kana, but furigana doesn't.
        assertEquals(1f, RubyFit.line(listOf(listOf(egg)), em = 1f, end = 0f, lead = 1f)[0].before)
        assertEquals(0f, RubyFit.line(listOf(listOf(furigana)), em = 1f, end = 0f, lead = 1f)[0].before)
        // Nor a hidden reading after it, which lines aren't broken with.
        assertEquals(0f, RubyFit.line(listOf(listOf(egg), listOf(RubyBox(1f, 0f, bare = false))), em = 1f, end = 0f)[0].after)
    }

    @Test
    fun `a word's romaji keeps a gap from the next word's reading`() {
        val furigana = RubyBox(1f, 1.5f, bare = false)
        val ga = RubyBox(1f, 0.6f, bare = false, romaji = true)
        // Romaji before romaji, furigana before romaji, romaji before furigana: the gap, less what's free over the next.
        assertEquals(0.125f, RubyFit.clear(egg, egg, em = 1f))
        assertEquals(0.125f, RubyFit.clear(furigana, egg, em = 1f))
        assertEquals(0.125f, RubyFit.clear(egg, furigana, em = 1f))
        assertEquals(0.075f, RubyFit.clear(egg, RubyBox(1f, 0.9f, bare = false, romaji = true), em = 1f), 1e-6f)
        // "ga" leaves 0.2 free over が: romaji before it may run 0.075 into that, furigana nothing.
        assertEquals(-0.075f, RubyFit.clear(egg, ga, em = 1f), 1e-6f)
        assertEquals(0f, RubyFit.clear(furigana, ga, em = 1f))
        assertEquals(listOf(RubyPlace(1.925f, 0.5f)), RubyFit.places(listOf(egg), em = 1f, clear = RubyFit.clear(egg, ga, em = 1f)).map { it.copy(width = Math.round(it.width * 1000) / 1000f) })
        // A quarter of a character at most, however much is free.
        assertEquals(-0.25f, RubyFit.clear(egg, RubyBox(2f, 0.5f, bare = false, romaji = true), em = 1f))
        // A kana, a hidden reading or furigana beside furigana keep nothing.
        assertEquals(0f, RubyFit.clear(egg, RubyBox(1f, 0f, bare = true), em = 1f))
        assertEquals(0f, RubyFit.clear(egg, RubyBox(1f, 0f, bare = false), em = 1f))
        assertEquals(0f, RubyFit.clear(furigana, furigana, em = 1f))
        // 卵 卵: the first's box takes the gap after its reading, and line breaking measures it so.
        val fits = RubyFit.flow(listOf(listOf(egg), listOf(egg)), em = 1f)
        assertEquals(listOf(RubyPlace(2.125f, 0.5f)), fits[0].places)
        assertEquals(listOf(RubyPlace(2f, 0.5f)), fits[1].places)
        // Furigana before romaji keeps it too, even when it's narrower than its kanji but leaves too little free.
        assertEquals(listOf(RubyPlace(1.075f, 0f)), RubyFit.places(listOf(RubyBox(1f, 0.9f, bare = false)), em = 1f, clear = 0.125f))
    }

    @Test
    fun `romaji ending a line closes the space before its kanji, staying where it was`() {
        // Kept clear of the next line's romaji, it was 2.125 wide, 卵 half a character in.
        assertEquals(0f, RubyFit.line(listOf(listOf(egg)), em = 1f, end = 0f)[0].clear)
        val alone = RubyFit.line(listOf(listOf(egg)), em = 1f, end = 0f, limit = 2f)[0]
        val fit = RubyFit.word(listOf(egg), em = 1f, after = alone.after, before = alone.before, clear = alone.clear, limit = alone.limit)
        // 卵 moves a quarter left, and "tamago" sits that far right of its centre: where it was, starting at 0.
        assertEquals(listOf(RubyPlace(1.25f, 0.25f, 0.25f)), fit.places)
        assertEquals(0.75f, fit.overhang)
        // After と, whose "to" leaves room: the space closes all the way.
        val to = RubyBox(1f, 0.5f, bare = false, romaji = true)
        val tamago = RubyBox(1f, 1.6f, bare = false, romaji = true)
        val sides = RubyFit.line(listOf(listOf(to), listOf(tamago)), em = 1f, end = 0f, limit = 2f)
        val drawn = RubyFit.word(listOf(tamago), em = 1f, before = sides[1].before, limit = sides[1].limit)
        assertEquals(1f, drawn.places.single().width, 1e-6f)
        assertEquals(0f, drawn.places.single().baseAt, 1e-6f)
        // Not with something after it on the line.
        assertEquals(null, RubyFit.line(listOf(listOf(egg), listOf(to)), em = 1f, end = 0f, limit = 2f)[0].limit)
        // Loose where that closes the space and the line has room for it; else tight.
        val wide = RubyBox(1f, 1.5f, bare = false, romaji = true, tight = 1.4f)
        assertEquals(listOf(RubyPlace(1f, 0f, 0.25f)), RubyFit.places(listOf(wide), em = 1f, limit = 1.5f))
        assertEquals(listOf(RubyPlace(1f, 0f, 0.2f, tight = true)), RubyFit.places(listOf(wide), em = 1f, limit = 1.45f).map { it.copy(shift = Math.round(it.shift * 1000) / 1000f) })
        // Furigana ending a line is set as it was.
        val furigana = RubyBox(1f, 2f, bare = false)
        assertEquals(RubyFit.places(listOf(furigana), em = 1f), RubyFit.places(listOf(furigana), em = 1f, limit = 2f))
    }

    @Test
    fun `tightens romaji only where overhanging can't cover it`() {
        // Wide enough to open space: set tight, 1.75 not 2, it fits over the kana either side after all.
        val tight = egg.copy(tight = 1.75f)
        assertEquals(listOf(RubyPlace(1f, 0f, tight = true)), RubyFit.places(listOf(tight), em = 1f, after = 1f, before = 1f))
        assertEquals(0.375f, RubyFit.overhang(listOf(tight), em = 1f, after = 1f))
        // Tighter still is too tight: what's left is space.
        assertEquals(listOf(RubyPlace(1.125f, 0.0625f, tight = true)), RubyFit.places(listOf(egg.copy(tight = 1.875f)), em = 1f, after = 1f, before = 1f))
        // Covered by the kana either side: its own spacing.
        val fits = RubyBox(1f, 1.5f, bare = false, romaji = true, tight = 1.4f)
        assertEquals(listOf(RubyPlace(1f, 0f)), RubyFit.places(listOf(fits), em = 1f, after = 1f, before = 1f))
        // Not measured tight, or furigana: never tightened.
        assertEquals(listOf(RubyPlace(1.25f, 0.125f)), RubyFit.places(listOf(egg), em = 1f, after = 1f, before = 1f))
        assertEquals(false, RubyFit.places(listOf(RubyBox(1f, 3f, bare = false, tight = 2f)), em = 1f).single().tight)
        // Decided where it's drawn: 1.625 fits between two kana, but at a line's start it's set tight, and lines are
        // broken for its reading running on past the word as far as it would drawn loose.
        val start = RubyBox(1f, 1.625f, bare = false, romaji = true, tight = 1.375f)
        assertEquals(listOf(RubyPlace(1f, 0f)), RubyFit.places(listOf(start), em = 1f, after = 1f, before = 1f))
        val alone = RubyFit.word(listOf(start), em = 1f, after = 1f)
        assertEquals(listOf(RubyPlace(1.1875f, 0.1875f, tight = true)), alone.places)
        assertEquals(0.3125f, alone.overhang)
    }

    @Test
    fun `gives a hidden reading no room`() {
        assertEquals(listOf(1f), widths(listOf(RubyBox(1f, 0f, bare = false)), after = 1f))
        assertEquals(0f, RubyFit.overhang(listOf(RubyBox(1f, 0f, bare = false)), em = 1f, after = 1f))
    }

    @Test
    fun `rounds a word's width a piece at a time, as it's drawn`() {
        // Two kana 10.5 pixels wide each draw 11 wide: the word is 22, not a rounded 21.
        val kana = RubyFit.word(listOf(RubyBox(10.5f, 0f, bare = true), RubyBox(10.5f, 0f, bare = true)), em = 21f)
        assertEquals(listOf(11, 11), kana.widths)
        assertEquals(22, kana.width)
        // たまご (31.5) over 卵 (21), then が: 26.25 wide, drawn 26, with its reading 5.25 over が.
        val egg = RubyFit.word(listOf(RubyBox(21f, 31.5f, bare = false)), em = 21f, after = 21f)
        assertEquals(egg.places.sumOf { it.width.roundToInt() }, egg.width)
        assertEquals(26, egg.width)
        assertEquals(RubyFit.overhang(listOf(RubyBox(21f, 31.5f, bare = false)), em = 21f, after = 21f), egg.overhang)
        assertEquals(5.25f, egg.overhang)
        // A word drawn with room before it is placed as places() says.
        val middle = listOf(RubyBox(21f, 31.5f, bare = false))
        assertEquals(RubyFit.places(middle, em = 21f, after = 21f, before = 21f), RubyFit.word(middle, em = 21f, after = 21f, before = 21f).places)
        assertEquals(WordFit(emptyList(), 0f), RubyFit.word(emptyList(), em = 21f))
    }

    @Test
    fun `a reading may overhang the bare kana a word starts with, and nothing else`() {
        assertEquals(0.5f, RubyFit.after(RubyBox(0.5f, 0f, bare = true)))
        // A kanji, its reading shown or hidden, or romaji.
        assertEquals(0f, RubyFit.after(RubyBox(1f, 1.5f, bare = false)))
        assertEquals(0f, RubyFit.after(RubyBox(1f, 0f, bare = false)))
        assertEquals(0f, RubyFit.after(RubyBox(1f, 1.5f, bare = false, romaji = true)))
        assertEquals(0f, RubyFit.after(null))
    }

    @Test
    fun `a reading may overhang a bare kana before it whole, and a hidden kanji by at most half a character`() {
        assertEquals(0.75f, RubyFit.before(RubyBox(0.75f, 0f, bare = true), em = 1f))
        // 日 with its reading hidden counts as half a character, so じゅう runs at most a quarter over it (#1170).
        assertEquals(0.5f, RubyFit.before(RubyBox(1f, 0f, bare = false), em = 1f))
        assertEquals(0.25f, RubyFit.before(RubyBox(0.25f, 0f, bare = false), em = 1f))
        // A kanji showing a narrower reading, by the room that leaves, at most a quarter (#1217): はつか over 二十日.
        assertEquals(0.5f, RubyFit.before(RubyBox(3f, 1.5f, bare = false), em = 1f))
        assertEquals(0.25f, RubyFit.before(RubyBox(1f, 0.75f, bare = false), em = 1f))
        // One showing a reading as wide as it or wider, or romaji, is never overhung.
        assertEquals(0f, RubyFit.before(RubyBox(1f, 1f, bare = false), em = 1f))
        assertEquals(0f, RubyFit.before(RubyBox(1f, 1.5f, bare = false), em = 1f))
        assertEquals(0f, RubyFit.before(RubyBox(1f, 0.5f, bare = false, romaji = true), em = 1f))
        assertEquals(0f, RubyFit.before(null, em = 1f))
    }

    // The reader's proportions: a character 22 wide, a reading's kana 10.
    private val hidden = RubyBox(22f, 0f, bare = false)
    private val kana = RubyBox(22f, 0f, bare = true)

    private val ten = RubyBox(22f, 30f, bare = false)
    private val minute = RubyBox(22f, 20f, bare = false)

    private fun drawn(line: List<List<RubyBox>>, sides: List<RubySides>) =
        line.zip(sides) { pieces, s -> RubyFit.word(pieces, em = 22f, after = s.after, before = s.before, push = s.push, pull = s.pull) }

    @Test
    fun `a reading in a number read a piece at a time runs on into the next one's instead of leaving a gap`() {
        // 五十分の with 五's reading hidden: じゅっ over 十 has a quarter over 五, and ぷん over 分 moves right, over の, to make room.
        val line = listOf(listOf(hidden), listOf(ten), listOf(minute), listOf(kana))
        val sides = RubyFit.line(line, em = 22f, end = 0f)
        assertEquals(listOf(RubySides(0f, 0f, null, 0f), RubySides(11f, 11f, null, 0f), RubySides(22f, 0f, 4f, 0f), RubySides(0f, 2f, null, 0f)), sides)
        val fits = drawn(line, sides)
        // Every kanji 22 wide, nothing between them; じゅっ ends 4 past 十, where ぷん, moved 3, starts.
        assertEquals(listOf(22, 22, 22, 22), fits.map { it.width })
        assertEquals(RubyPlace(22f, 0f, 3f), fits[2].places.single())
        // Without RubyFit.line, じゅっ left 4 of space before 分.
        assertEquals(26, RubyFit.word(listOf(ten), em = 22f, before = 22f).width)
    }

    @Test
    fun `two readings both wider than their kanji move apart, the second first`() {
        // 五十分の at a large font scale, where ぷん is wider than 分 too: ぷん moves its quarter right, over の,
        // じゅっ the half a unit it has left over 五 to the left, and only the last half a unit is space.
        val wideTen = RubyBox(22f, 32f, bare = false)
        val wideMinute = RubyBox(22f, 25f, bare = false)
        val line = listOf(listOf(hidden), listOf(wideTen), listOf(wideMinute), listOf(kana))
        val sides = RubyFit.line(line, em = 22f, end = 0f)
        assertEquals(RubySides(8f, 11f, null, 0.5f), sides[1])
        assertEquals(4f, sides[2].push)
        val fits = drawn(line, sides)
        assertEquals(listOf(22, 23, 22, 22), fits.map { it.width })
        assertEquals(-0.5f, fits[1].places.single().shift)
        assertEquals(5.5f, fits[2].places.single().shift)
        // On their own they'd be 5 and 1.5 apart, 6.5 of space between 十 and 分.
        assertEquals(27 + 24, RubyFit.word(listOf(wideTen), em = 22f, before = 22f).width + RubyFit.word(listOf(wideMinute), em = 22f, after = 22f).width)
    }

    @Test
    fun `a reading overhangs the room a narrower reading leaves over the next word, a quarter at most`() {
        // 『十月二十日。: じゅうがつ runs 3 over 二, where はつか leaves 18 free, and はつか stays where it was.
        val month = RubyBox(44f, 50f, bare = false)
        val twentieth = RubyBox(66f, 30f, bare = false)
        val line = listOf(listOf(kana), listOf(month), listOf(twentieth), listOf(kana))
        val sides = RubyFit.line(line, em = 22f, end = 0f)
        assertEquals(RubySides(11f, 22f, null, 0f), sides[1])
        assertEquals(listOf(22, 44, 66, 22), drawn(line, sides).map { it.width })
        assertEquals(0f, drawn(line, sides)[2].places.single().shift)
        // A reading 20 past its kanji runs only a quarter over 二, the rest is space.
        assertEquals(RubySides(11f, 22f, null, 0f), RubyFit.line(listOf(listOf(kana), listOf(RubyBox(44f, 84f, bare = false)), listOf(twentieth)), em = 22f, end = 0f)[1])
        // And a hidden kanji after it, as one before it (#1170).
        assertEquals(11f, RubyFit.line(listOf(listOf(ten), listOf(hidden)), em = 22f, end = 0f)[0].after)
    }

    @Test
    fun `a reading never moves at a line's end or under a word with readings after it`() {
        // 十分 ending the line: ぷん has nowhere to go, so じゅっ takes only the 1 ぷん leaves, and ぷん stays put.
        val end = RubyFit.line(listOf(listOf(ten), listOf(minute)), em = 22f, end = 0f)
        assertEquals(listOf(RubySides(2f, 0f, null, 0f), RubySides(0f, 0f, 1f, 0f)), end)
        assertEquals(0f, drawn(listOf(listOf(ten), listOf(minute)), end)[1].places.single().shift)
        // Unless the line leaves room past it: then ぷん moves into that, as over a kana after it.
        val roomy = RubyFit.line(listOf(listOf(ten), listOf(minute)), em = 22f, end = 0f, room = 10f)
        assertEquals(listOf(RubySides(11f, 0f, null, 0f), RubySides(20f, 0f, 4f, 0f)), roomy)
        // Nor before a kanji showing its reading.
        val three = listOf(listOf(ten), listOf(minute), listOf(minute))
        val sides = RubyFit.line(three, em = 22f, end = 0f)
        assertEquals(2f, sides[0].after)
        assertEquals(listOf(0f, 0f, 0f), drawn(three, sides).map { it.places.single().shift })
    }

    @Test
    fun `a line is never drawn wider than it was broken, nor its last reading further than its room`() {
        val random = kotlin.random.Random(1217)
        val pieces = listOf(hidden, kana, RubyBox(22f, 30f, bare = false), RubyBox(22f, 20f, bare = false), RubyBox(44f, 50f, bare = false),
            RubyBox(66f, 30f, bare = false), RubyBox(22f, 40f, bare = false), RubyBox(22f, 15f, bare = false, romaji = true), RubyBox(11f, 0f, bare = true),
            RubyBox(22f, 32f, bare = false), RubyBox(22f, 25f, bare = false),
            RubyBox(22f, 36f, bare = false, romaji = true, tight = 33f), RubyBox(22f, 60f, bare = false, romaji = true, tight = 54f),
            RubyBox(22f, 26f, bare = false, romaji = true), RubyBox(44f, 70f, bare = false, romaji = true, tight = 64f))
        repeat(4000) {
            val words = List(random.nextInt(1, 7)) { List(random.nextInt(1, 4)) { pieces.random(random) } }
            val end = random.nextInt(0, 2) * 22f
            // As the next line's first word would have it kept clear.
            val endClear = random.nextInt(0, 2) * 2.75f
            val room = random.nextInt(0, 3) * 5f
            val tail = random.nextInt(0, 3) * 3f
            val brokens = words.mapIndexed { i, word ->
                val after = words.getOrNull(i + 1)?.let { RubyFit.after(it.first()) } ?: end
                val clear = words.getOrNull(i + 1)?.let { RubyFit.clear(word.last(), it.first(), em = 22f) } ?: endClear
                RubyFit.word(word, em = 22f, after = after, clear = clear)
            }
            val limit = brokens.last().let { it.width + it.overhang + room + tail }
            val sides = RubyFit.line(words, em = 22f, end = end, room = room, limit = limit)
            var brokenAt = 0f
            var drawnAt = 0f
            words.forEachIndexed { i, word ->
                val broken = brokens[i]
                if (i < words.lastIndex) assertEquals(broken, RubyFit.flow(words, em = 22f)[i])
                val drawn = RubyFit.word(word, em = 22f, after = sides[i].after, before = sides[i].before, push = sides[i].push, pull = sides[i].pull, clear = sides[i].clear, limit = sides[i].limit)
                assertTrue(drawn.width <= broken.width, "$words: word $i drawn ${drawn.width}, broken ${broken.width}")
                // Past the line's end only into the room it leaves, and romaji ending it into the margin too.
                if (i == words.lastIndex) {
                    val reach = drawnAt + drawn.width + drawn.overhang
                    val most = brokenAt + broken.width + broken.overhang + room + if (word.last().romaji) tail else 0f
                    // Within a pixel: a word is drawn a whole pixel at a time.
                    assertTrue(reach <= most + 1f, "$words: last reading reaches $reach, room to $most")
                }
                brokenAt += broken.width
                drawnAt += drawn.width
            }
            // Romaji never touches another reading: a gap from the next word's, and from one across a kana.
            val readings = ArrayList<Triple<Pair<Int, Int>, ClosedFloatingPointRange<Float>, Boolean>>()
            var x = 0f
            words.forEachIndexed { i, word ->
                val fit = RubyFit.word(word, em = 22f, after = sides[i].after, before = sides[i].before, push = sides[i].push, pull = sides[i].pull, clear = sides[i].clear, limit = sides[i].limit)
                word.forEachIndexed { n, piece ->
                    val place = fit.places[n]
                    val ruby = if (place.tight) piece.tight else piece.ruby
                    val left = x + place.baseAt + (piece.base - ruby) / 2 + place.shift
                    if (ruby > 0f) readings += Triple(i to n, left..left + ruby, piece.romaji)
                    x += place.width
                }
            }
            readings.zipWithNext { (a, ra, romajiA), (b, rb, romajiB) ->
                if (!romajiA && !romajiB) return@zipWithNext
                val touching = a.first == b.first && a.second + 1 == b.second
                val least = if (touching) 0f else 22f * RubyFit.GAP
                assertTrue(rb.start - ra.endInclusive >= least - 1e-3f, "$words: readings $a and $b ${rb.start - ra.endInclusive} apart")
            }
        }
    }

    @Test
    fun `sets a label as a word, its first reading hanging into the margin`() {
        // 女の人, each character 10 wide: おんな (24) runs half the の over it, and ひと (16) a little from the other side.
        val woman = RubyFit.label(listOf(RubyBox(10f, 24f, bare = false), RubyBox(10f, 0f, bare = true), RubyBox(10f, 16f, bare = false)), em = 10f)
        assertEquals(listOf(19f, 10f, 13f), woman.places.map { it.width })
        assertEquals(7, woman.lead)
        assertEquals(19 + 10 + 13 - 7, woman.width)
        // 店長 under てんちょう: the reading hangs both ways, the lead taken off.
        assertEquals(LabelFit(listOf(RubyPlace(30f, 5f)), 5, 25), RubyFit.label(listOf(RubyBox(20f, 30f, bare = false)), em = 10f))
    }

    @Test
    fun `measures a piece with its reading only when it shows`() {
        assertTrue(RubyPiece("猫", "ねこ").drawsRuby(showRuby = true))
        assertFalse(RubyPiece("猫", "ねこ").drawsRuby(showRuby = false))
        assertFalse(RubyPiece("の", null).drawsRuby(showRuby = true))
        assertTrue(RubyPiece("ね", "ne", romaji = true).drawsRuby(showRuby = false))
        assertEquals(RubyBox(10f, 0f, bare = false, kanji = true), RubyPiece("猫", "ねこ").box(10, 20, showRuby = false))
        assertEquals(RubyBox(10f, 20f, bare = false, kanji = true), RubyPiece("猫", "ねこ").box(10, 20, showRuby = true))
        assertEquals(RubyBox(10f, 0f, bare = true), RubyPiece("の", null).box(10, 5, showRuby = true))
        assertEquals(RubyBox(10f, 12f, bare = false, romaji = true), RubyPiece("ね", "ne", romaji = true).box(10, 12, showRuby = false))
    }

    @Test
    fun `starts each sentence on a line of its own, for English under each`() {
        // なに？ねこ？いぬ？ fits one line 9 wide, but each sentence gets its own; a note's marker ends the last.
        val words = "なに？ねこ？いぬ？注".map { FlowWord(it.toString(), 1f, glued = it == '注') }
        val sentences = listOf(0..2, 3..5, 6..8)
        assertEquals(
            listOf(listOf(0..2), listOf(3..5), listOf(6..9)),
            HorizontalText.sentenceLines(words, sentences, 12f, em = 1f, named = false, quote = false).sentences,
        )
    }

    @Test
    fun `a quote's later sentences start where its wrapped lines do`() {
        val words = "ねこ？いぬ？".map { FlowWord(it.toString(), 1f) }
        // Under a name's own row, the first sentence starts at the margin and the second a character in.
        val named = HorizontalText.sentenceLines(words, listOf(0..2, 3..5), 12f, em = 1f, named = true, quote = true)
        assertEquals(listOf(listOf(0 until 0, 0..2), listOf(3..5)), named.sentences)
        assertEquals(1f, named.wrap)
        // A nameless quote has no row, and wraps the same.
        val nameless = HorizontalText.sentenceLines(words, listOf(0..2, 3..5), 12f, em = 1f, named = false, quote = true)
        assertEquals(listOf(listOf(0..2), listOf(3..5)), nameless.sentences)
        assertEquals(1f, nameless.wrap)
    }

    @Test
    fun `never parts a speaker's name from its first line, on a page too short for both`() {
        val words = listOf(quote("「", "ねこ", "」"))
        val pages = HorizontalText.pages(words, listOf(listOf(0 until 0, 0..2)), 1f, gap = 0f, pageHeight = 1.2f) { 0.5f }
        assertEquals(listOf(listOf(0 until 0, 0..2)), pages.map { page -> page.map { it.words } })
        // With English under its sentences too: the name (half a line) and its sentence's one line are one part.
        val blocks = HorizontalText.blockPages(listOf(listOf(2)), listOf(listOf(1f)), 1f, gap = 0f, pageHeight = 1.2f) { 0.5f }
        assertEquals(listOf(listOf(SentencePart(0, 0, 0..1))), blocks)
    }

    @Test
    fun `gives a speaker's name a row of its own and hangs a quote's later lines a character in`() {
        val words = quote("「", "ねこが", "いるよ", "ねこが", "いるよ", "」")
        // Named: the name's row, then the quote from the margin.
        val named = HorizontalText.story(words, 7f, em = 1f, named = true, quote = true, margin = 1f)
        assertEquals(listOf(0 until 0, 0..2, 3..5), named.lines)
        assertEquals(0f, named.start(named.lines[1]))
        assertEquals(1f, named.start(named.lines[2]))
        // Nameless speech wraps the same, without the row; narration wraps at the margin.
        assertEquals(listOf(0..2, 3..5), HorizontalText.story(words, 7f, em = 1f, named = false, quote = true, margin = 1f).lines)
        assertEquals(0f, HorizontalText.story(words, 7f, em = 1f, named = false, quote = false).wrap)
    }

    @Test
    fun `counts a speaker's name row as shorter than a line when filling pages`() {
        val words = List(3) { quote("「", "ねこ", "」") }
        val paragraphs = words.map { listOf(0 until 0, 0..2) }
        // Names half a line tall: three of them and their quotes fit a page 4.5 lines tall, where full lines wouldn't.
        assertEquals(1, HorizontalText.pages(words, paragraphs, 1f, gap = 0f, pageHeight = 4.5f) { 0.5f }.size)
        assertEquals(2, HorizontalText.pages(words, paragraphs, 1f, gap = 0f, pageHeight = 4.5f).size)
    }

    @Test
    fun `a name's row makes room for a reading only where one shows under the name`() {
        // ユキ is 1.4 wide over 「大きくないよ」: おお over 大, from 1 to 2, is under it (#2165, The room).
        val open = 1f to listOf(RubyBox(1f, 0f, bare = true))
        val big = 1f to listOf(RubyBox(1f, 1f, bare = false))
        val kana = 1f to listOf(RubyBox(1f, 0f, bare = true))
        assertTrue(HorizontalText.readsUnderName(1.4f, 0f, listOf(open, big, kana), slack = 0.25f))
        // With 大's reading hidden, nothing is under it, and the row stays short.
        val known = 1f to listOf(RubyBox(1f, 0f, bare = false))
        assertFalse(HorizontalText.readsUnderName(1.4f, 0f, listOf(open, known, kana), slack = 0.25f))
        // A reading that starts well past the name's end isn't under it: 「ここが部屋 has へや from 4.
        assertFalse(HorizontalText.readsUnderName(1.4f, 0f, listOf(open, kana, kana, kana, big), slack = 0.25f))
        // A reading wider than its text reaches back towards the name: たまご over 卵 at 2 starts at 1.5.
        assertTrue(HorizontalText.readsUnderName(1.4f, 0f, listOf(open, kana, 1f to listOf(RubyBox(1f, 2f, bare = false))), slack = 0.25f))
        // The room it takes is the line's room for readings and what the name's own line would reach into it.
        assertEquals(10f + 0.7f * (Speech.NAME_LINE - Speech.NAME_ROW), HorizontalText.nameClearance(0.7f, 10f), 0.0001f)
    }

    @Test
    fun `breaks pages only between sentences, keeping each with its English`() {
        // Two paragraphs: sentences of 1 line and 2 lines, then one of 3, lines 1 tall, each with English 2 tall, and a gap of 1 between paragraphs.
        val lines = listOf(listOf(1, 2), listOf(3))
        val english = listOf(listOf(2f, 2f), listOf(2f))
        fun pages(height: Float) = HorizontalText.blockPages(lines, english, 1f, gap = 1f, pageHeight = height)
        assertEquals(
            listOf(listOf(SentencePart(0, 0, 0..0), SentencePart(0, 1, 0..1)), listOf(SentencePart(1, 0, 0..2))),
            pages(10f),
        )
        assertEquals(listOf(listOf(SentencePart(0, 0, 0..0), SentencePart(0, 1, 0..1), SentencePart(1, 0, 0..2))), pages(13f))
    }

    @Test
    fun `breaks a sentence taller than a page between its lines, its English with the last`() {
        // At text 2.0 on a 640 dp phone, warm-up 1's first sentence is two lines with its English under them, and a page
        // holds a line and the English but not both lines: it ran off the page with its English (#1572).
        val pages = HorizontalText.blockPages(listOf(listOf(2), listOf(1)), listOf(listOf(118f), listOf(118f)), 236f, gap = 42f, pageHeight = 416f)
        assertEquals(
            listOf(listOf(SentencePart(0, 0, 0..0)), listOf(SentencePart(0, 0, 1..1)), listOf(SentencePart(1, 0, 0..0))),
            pages,
        )
        // It starts a page of its own rather than the foot of one with something on it.
        assertEquals(
            listOf(listOf(SentencePart(0, 0, 0..0)), listOf(SentencePart(1, 0, 0..1)), listOf(SentencePart(1, 0, 2..2))),
            HorizontalText.blockPages(listOf(listOf(1), listOf(3)), listOf(listOf(1f), listOf(1f)), 2f, gap = 1f, pageHeight = 5f),
        )
        // Every page's lines and English fit it.
        val tall = HorizontalText.blockPages(listOf(listOf(4, 1, 3)), listOf(listOf(1f, 1f, 1f)), 2f, gap = 1f, pageHeight = 5f)
        tall.forEach { page -> assertTrue(page.sumOf { it.lines.count() * 2.0 + (if (it.lines.last == lineCount(it)) 1.0 else 0.0) } <= 5.0, "$page") }
        assertEquals(8, tall.flatten().sumOf { it.lines.count() })
    }

    private fun lineCount(part: SentencePart) = listOf(4, 1, 3)[part.sentence] - 1

    @Test
    fun `sets a warm-up's text at the largest size that keeps its sentences whole, shrinking only so far`() {
        // A sentence is whole from size 18 down, and everything fits its page from 20 down.
        fun fit(size: Float, shrink: Float) = HorizontalText.fitGlossed(size, 12f, shrink, { it }, whole = { it <= 18f }, fits = { it <= 20f })
        assertEquals(18f, fit(22f, shrink = 16.5f))
        // Text that fits keeps its size.
        assertEquals(16f, fit(16f, shrink = 12f))
        // Not that far: the largest size where everything fits, sentences breaking between lines.
        assertEquals(20f, fit(22f, shrink = 19f))
        // Nothing fits: the smallest.
        assertEquals(12f, HorizontalText.fitGlossed(22f, 12f, 16.5f, { it }, whole = { false }, fits = { false }))
        // It lays out each size once at most, largest first.
        val tried = ArrayList<Float>()
        HorizontalText.fitGlossed(22f, 12f, 16.5f, { tried += it; it }, whole = { it <= 18f }, fits = { true })
        assertEquals(listOf(22f, 21f, 20f, 19f, 18f), tried)
    }

    @Test
    fun `a word-final small tsu's romaji runs on over the kana it doubles`() {
        // "ccha", 2.5 characters wide, over 言っ's っ before a bare ちゃ (2 wide): centred over っちゃ, it runs on.
        val tsu = RubyBox(1f, 2.5f, bare = false, romaji = true, runsOn = true)
        assertEquals(RubyPlace(1f, 0f, 1f), RubyFit.places(listOf(tsu), em = 1f, after = 2f)[0])
        assertEquals(1.75f, RubyFit.word(listOf(tsu), em = 1f, after = 2f).overhang)
        // With too little after it to centre on, it starts over the っ and the っ widens for the rest.
        assertEquals(RubyPlace(1.5f, 0f, 0.75f), RubyFit.places(listOf(RubyBox(1f, 0f, bare = true), tsu), em = 1f, after = 1f)[1])
        // Narrower than the っ, it's still centred over the pair: "tta" over だっ's っ before た.
        assertEquals(RubyPlace(1f, 0f, 0.5f), RubyFit.places(listOf(RubyBox(1f, 1f, bare = false, romaji = true, runsOn = true)), em = 1f, after = 1f)[0])
        // With nothing bare after it, it's set as any romaji: centred, the っ widened to hold it.
        assertEquals(RubyPlace(2.5f, 0.75f), RubyFit.places(listOf(tsu), em = 1f)[0])
        // Other romaji overhangs the kana after it only as any romaji does: half a character at most (#1301).
        assertEquals(RubyPlace(2f, 0.75f), RubyFit.places(listOf(tsu.copy(runsOn = false)), em = 1f, after = 2f)[0])
    }

    @Test
    fun `leaves a word that fits a line alone`() {
        val words = listOf(FlowWord("あの", 2f), FlowWord("ね", 1f))
        assertEquals(listOf(1f, 1f), HorizontalText.shrink(words, 3f))
    }

    @Test
    fun `shrinks a word wider than a line to fit one`() {
        val words = listOf(FlowWord("あ", 1f), FlowWord("いらっしゃいませ", 8f))
        val scales = HorizontalText.shrink(words, 4f)
        assertEquals(listOf(1f, 0.5f), scales)
        val shrunk = words.mapIndexed { i, w -> FlowWord(w.text, w.width * scales[i]) }
        assertEquals(listOf(0..0, 1..1), HorizontalText.lines(shrunk, 4f))
    }

    @Test
    fun `shrinks a long word with its brackets alike, to fit a line whole`() {
        // 「 can't end a line and ！」 can't start one, so all of it fits the line, 」 too, with nothing hanging.
        val words = listOf(FlowWord("「", 1f), FlowWord("いらっしゃいませ", 8f), FlowWord("！", 1f), FlowWord("」", 1f))
        val scales = HorizontalText.shrink(words, 5.5f)
        scales.forEach { assertEquals(0.5f, it, 0.001f) }
        val shrunk = words.mapIndexed { i, w -> FlowWord(w.text, w.width * scales[i]) }
        assertEquals(listOf(0..3), HorizontalText.lines(shrunk, 5.5f))
    }

    @Test
    fun `given room to hang, shrinks a long word but not the closing marks after it`() {
        // A lesson's card has room for 。」 past the line (#1798): the word alone shrinks, to fit with the marks a
        // character past the end and their ink, all but 」's blank quarter, within the card's side.
        val words = listOf(FlowWord("いらっしゃいませ", 8f), FlowWord("。", 1f), FlowWord("」", 1f))
        val scales = HorizontalText.shrink(words, 6f, hang = 1f, margin = 1f)
        assertEquals(5f / 8f, scales[0], 0.001f)
        assertEquals(listOf(1f, 1f), scales.drop(1))
        val shrunk = words.mapIndexed { i, w -> FlowWord(w.text, w.width * scales[i]) }
        assertEquals(listOf(0..2), HorizontalText.lines(shrunk, 6f, hang = 1f, margin = 1f))
        // With less of the card's side to draw into, it would shrink further than with its marks shrunk alike, so
        // they are, as in the reader, which never hangs them.
        HorizontalText.shrink(words, 6f, hang = 1f, margin = 0.25f).forEach { assertEquals(0.6f, it, 0.001f) }
        HorizontalText.shrink(words, 6f).forEach { assertEquals(0.6f, it, 0.001f) }
    }

    @Test
    fun `a word that fits once its marks hang isn't shrunk`() {
        val words = listOf(FlowWord("ください", 5.5f), FlowWord("。", 1f))
        assertEquals(listOf(1f, 1f), HorizontalText.shrink(words, 6f, hang = 1f, margin = 1f))
    }

    @Test
    fun `shrinks a line whose hung marks would draw past the margin`() {
        // A mark no word can go down with hangs a character past the end whatever the margin; the rest of its line
        // shrinks until the mark's ink is within it (#1798).
        val words = listOf(FlowWord("はい", 2f), FlowWord("ちょっと", 4f), FlowWord("！", 1f), FlowWord("」", 1f))
        val lines = listOf(0..0, 1..3)
        val scales = HorizontalText.keepHung(words, lines, starts = listOf(0f, 1f), maxWidth = 6f, margin = 0.25f)
        // Line two: 1 in, 4 of word, then ！」 whose ink ends 1.75 on: 6.75, half a character past 6.25.
        assertEquals(1f, scales[0])
        assertEquals(3.5f / 4f, scales[1], 0.001f)
        assertEquals(listOf(1f, 1f), scales.drop(2))
        // A line whose mark's ink fits is left alone.
        assertEquals(List(4) { 1f }, HorizontalText.keepHung(words, lines, listOf(0f, 1f), 6f, margin = 1f))
        // Never past the least scale, with what the word was shrunk already.
        val least = HorizontalText.keepHung(words, lines, listOf(0f, 1f), 6f, margin = 0.25f, shrunk = listOf(1f, 0.42f, 1f, 1f))
        assertEquals(HorizontalText.MIN_SCALE, 0.42f * least[1], 0.001f)
    }

    @Test
    fun `shrinks only the run that doesn't fit, and never a note's marker`() {
        val words = listOf(FlowWord("はい", 2f), FlowWord("よろしくおねがいします", 10f), FlowWord("注", 1f, glued = true))
        val scales = HorizontalText.shrink(words, 6f)
        assertEquals(1f, scales[0])
        assertEquals(0.5f, scales[1], 0.001f)
        assertEquals(1f, scales[2])
    }

    @Test
    fun `counts a word's overhanging reading when shrinking it`() {
        val words = listOf(FlowWord("卵", 4f, overhang = 1f))
        assertEquals(0.8f, HorizontalText.shrink(words, 4f).single(), 0.001f)
    }

    @Test
    fun `gives a quote's words a character less room than narration`() {
        assertEquals(10f, HorizontalText.wordRoom(10f, 0f, 1f))
        assertEquals(8f, HorizontalText.wordRoom(10f, 3f, 1f))
    }

    @Test
    fun `never shrinks a word past the least scale`() {
        assertEquals(HorizontalText.MIN_SCALE, HorizontalText.shrink(listOf(FlowWord("あ", 100f)), 1f).single())
    }

    /** Each word of [run] placed as [RubyFit.run] sets it, with [before] and [after] of English either side. */
    private fun runPlaces(run: List<List<RubyBox>>, before: Float = 0f, after: Float = 0f): List<List<RubyPlace>> =
        RubyFit.run(run, em = 1f, before, after).mapIndexed { i, s ->
            // Among English, at twice the size, as a lesson's summary or a note places it.
            val em = if (before > 0f || after > 0f) 2f else 1f
            s.places ?: RubyFit.places(run[i], em, after = s.after, before = s.before, push = s.push, pull = s.pull, clear = s.clear)
        }

    @Test
    fun `ちゅう over 中 in a lesson's English moves right rather than spread 仕事中 or 練習中 apart`() {
        // The ～中 lesson's summary, "…: 仕事中, at work; 練習中, practicing.", as measured in the app's gothic: furigana
        // over a lesson's prose is the reader's size, so ちゅう is 1.68 characters over 中, しごと 1.68 over 仕事's
        // 1.96, and れんしゅう 2.79, wider than 練習.
        val chuu = RubyBox(1f, 1.68f, bare = false)
        // Placed a word at a time, as lessons were, ちゅう pushed 中 0.34 of a character away from the word before (#1511).
        assertEquals(0.34f, RubyFit.places(listOf(chuu), em = 2f, after = 2f, before = 0f)[0].baseAt, 1e-6f)
        for (word in listOf(RubyBox(1.96f, 1.68f, bare = false), RubyBox(1.96f, 2.79f, bare = false))) {
            val places = runPlaces(listOf(listOf(word), listOf(chuu)), before = 2f, after = 2f)
            // Each word as wide as its kanji: no gap between them, and none before the English either side.
            assertEquals(1.96f, places[0][0].width, 1e-4f, "$word")
            assertEquals(0f, places[0][0].baseAt, 1e-4f, "$word")
            assertEquals(1f, places[1][0].width, 1e-4f, "$word")
            assertEquals(0f, places[1][0].baseAt, 1e-4f, "$word")
            // ちゅう moves right, by at most half a character, and runs at most a whole character past 中.
            assertTrue(places[1][0].shift in 0f..0.5f, "ちゅう moves ${places[1][0].shift}")
            assertTrue(places[1][0].shift + (chuu.ruby - chuu.base) / 2 <= 1f)
        }
    }

    @Test
    fun `ちゅう after a known 仕事, its reading hidden, moves right into the English rather than push 中 away`() {
        // The learner in #1511's screenshot knows 仕事: ちゅう may run a quarter over 仕事, as in a story, which leaves
        // 0.09 of a character; the English after it takes that.
        val chuu = RubyBox(1f, 1.68f, bare = false)
        val places = runPlaces(listOf(listOf(RubyBox(1.96f, 0f, bare = false)), listOf(chuu)), before = 2f, after = 2f)
        assertEquals(1f, places[1][0].width, 1e-4f)
        assertEquals(0f, places[1][0].baseAt, 1e-4f)
        assertEquals(0.09f, places[1][0].shift, 1e-4f)
        // A story's line is as it was: a quarter over the hidden reading, and at these sizes 0.09 left before 中.
        val story = runPlaces(listOf(listOf(RubyBox(1.96f, 0f, bare = false)), listOf(chuu)))
        assertEquals(0.09f, story[1][0].baseAt, 1e-4f)
        assertEquals(0f, story[1][0].shift)
    }

    @Test
    fun `a story's line of 今、練習中！ at a story's furigana closes up as it did`() {
        // Ruby at a story's ratio: れんしゅう 2.39 over 練習's 2, ちゅう 1.43 over 中. The 、 and ！ give room either side.
        val line = listOf(
            listOf(RubyBox(1f, 0.95f, bare = false)), listOf(RubyBox(1f, 0f, bare = true)), listOf(RubyBox(2f, 2.39f, bare = false)),
            listOf(RubyBox(1f, 1.43f, bare = false)), listOf(RubyBox(1f, 0f, bare = true)),
        )
        val drawn = runPlaces(line)
        assertEquals(2f, drawn[2][0].width, 1e-4f)
        assertEquals(1f, drawn[3][0].width, 1e-4f)
        assertEquals(0f, drawn[3][0].baseAt, 1e-4f)
        // With nothing either side, the run is a story's line.
        assertEquals(RubyFit.line(line, em = 1f, end = 0f), RubyFit.run(line, em = 1f))
    }

    @Test
    fun `a run's ends overhang the English either side of it, as a note's always did`() {
        // お客様 in "It's in お客様, a guest" (#1170): 客様's reading runs over the comma.
        val guest = RubyBox(2f, 2.5f, bare = false)
        val sides = RubyFit.run(listOf(listOf(RubyBox(1f, 0f, bare = true), guest)), em = 1f, before = 2f, after = 2f)
        assertEquals(2f, sides[0].before)
        assertEquals(2f, sides[0].after)
        assertEquals(listOf(RubyPlace(1f, 0f), RubyPlace(2f, 0f)), RubyFit.places(listOf(RubyBox(1f, 0f, bare = true), guest), em = 2f, after = sides[0].after, before = sides[0].before))
        // With nothing either side, nothing to overhang.
        assertEquals(RubySides(0f, 0f, null, 0f), RubyFit.run(listOf(listOf(guest)), em = 1f)[0])
    }

    @Test
    fun `placing a run among English is setting it and then placing each word at twice the size`() {
        val wide = RubyBox(1f, 2.5f, bare = false)
        val kana = RubyBox(1f, 0f, bare = true)
        val romaji = RubyBox(1f, 1.8f, bare = false, romaji = true, tight = 1.5f)
        val runs = listOf(
            // A wide reading at either end.
            listOf(listOf(wide), listOf(wide)),
            // Bare kana beside it.
            listOf(listOf(kana, wide), listOf(kana)),
            listOf(listOf(wide, kana), listOf(romaji), listOf(romaji)),
        )
        // English both sides, on one side only, and none.
        for ((before, after) in listOf(2f to 2f, 2f to 0f, 0f to 2f, 0f to 0f)) {
            for (run in runs) {
                val byHand = RubyFit.run(run, em = 1f, before = before, after = after).mapIndexed { i, s ->
                    RubyFit.word(run[i], em = 2f, after = s.after, before = s.before, push = s.push, pull = s.pull, clear = s.clear, limit = s.limit)
                }
                assertEquals(byHand, RubyFit.amongEnglish(run, em = 1f, before = before, after = after), "$before $after $run")
            }
        }
    }

    @Test
    fun `a word split in two keeps its kanji together among English however wide its readings are`() {
        // The ～中 summary at the reader's default size, as measured in the app's gothic (#1692): れんしゅう is 2.94
        // characters over 練習's 2.07, ちゅう 1.78 over 中's 1.06, more than a quarter or half a character can make room for.
        val practice = RubyBox(2.07f, 2.94f, bare = false, kanji = true)
        val chuu = RubyBox(1.06f, 1.78f, bare = false, kanji = true)
        // Mid-line, with English either side; starting a line, with none before it; and with only a little after it.
        for ((before, after) in listOf(1.5f to 2f, 0f to 2f, 2f to 0.4f)) {
            val run = listOf(listOf(practice), listOf(chuu))
            val places = runPlaces(run, before, after)
            // Nothing between 練習 and 中: any room left over goes before 練習 or after 中.
            assertEquals(0f, places[0][0].width - places[0][0].baseAt - practice.base, 1e-4f, "$before $after")
            assertEquals(0f, places[1][0].baseAt, 1e-4f, "$before $after")
            // The readings meet, running at most a quarter over each other as in a story's line, inside the English they may run over.
            val start = places[0][0].baseAt + (practice.base - practice.ruby) / 2 + places[0][0].shift
            val at = places[0][0].width + places[1][0].baseAt
            val chuuStart = at + (chuu.base - chuu.ruby) / 2 + places[1][0].shift
            assertTrue(start + practice.ruby <= chuuStart + 0.25f + 1e-4f, "$before $after: れんしゅう ends at ${start + practice.ruby}, ちゅう starts at $chuuStart")
            assertTrue(start >= -before / 2 - 1e-4f, "$before $after: れんしゅう starts at $start")
            val width = places[0][0].width + places[1][0].width
            assertTrue(chuuStart + chuu.ruby <= width + after / 2 + 1e-4f, "$before $after")
            // Never wider than line breaking measured it: each word as wide as its reading.
            assertTrue(width <= practice.ruby + chuu.ruby + 1e-4f, "$before $after: $width")
        }
    }

    @Test
    fun `beside a hidden reading the room a word needs goes after it, not between the kanji`() {
        // 仕事 known, its reading hidden, and ちゅう at the reader's largest size over the summary's 中, with a comma after.
        val chuu = RubyBox(1f, 2.4f, bare = false, kanji = true)
        val places = runPlaces(listOf(listOf(RubyBox(1.96f, 0f, bare = false, kanji = true)), listOf(chuu)), before = 2f, after = 0.5f)
        assertEquals(RubyPlace(1.96f, 0f), places[0][0])
        // As it was placed before, 中 stood 0.2 of a character off 仕事.
        val before = RubyFit.run(listOf(listOf(RubyBox(1.96f, 0f, bare = false)), listOf(chuu)), em = 1f, before = 2f, after = 0.5f)
        assertTrue(RubyFit.amongEnglish(listOf(chuu), em = 1f, before[1]).places[0].baseAt > 0.1f)
        assertEquals(0f, places[1][0].baseAt, 1e-4f)
        // ちゅう runs a quarter of a character over 仕事 and a quarter over the comma; 中's box takes the rest after it.
        assertEquals(1f + 2.4f - 1f - 0.25f - 0.25f, places[1][0].width, 1e-4f)
        assertEquals(-0.25f, (chuu.base - chuu.ruby) / 2 + places[1][0].shift, 1e-4f)
    }
}
