package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class VerticalTextTest {
    /** Sets [text] one character per run and reads it back column by column. */
    private fun columns(text: String, rows: Int, runs: List<VerticalRun> = text.map { VerticalRun(listOf(it.toString())) }): List<String> {
        val spots = VerticalText.place(runs, rows)
        return spots.indices.groupBy { spots[it].col }.toSortedMap().values.map { ks -> ks.joinToString("") { runs[it].chars.joinToString("") } }
    }

    @Test
    fun `starts a paragraph and its wrapped columns where it says`() {
        val runs = "あいうえおか".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 3, wrapIndent = 4) }
        val spots = VerticalText.place(runs, 6)
        assertEquals(listOf(VerticalSpot(0, 3), VerticalSpot(0, 4), VerticalSpot(0, 5), VerticalSpot(1, 4), VerticalSpot(1, 5), VerticalSpot(2, 4)), spots)
    }

    @Test
    fun `fills each column before starting the next`() {
        assertEquals(listOf("あいう", "えお"), columns("あいうえお", 3))
    }

    @Test
    fun `lets a comma or full stop hang below a full column`() {
        assertEquals(listOf("あいう。", "えお"), columns("あいう。えお", 3))
    }

    @Test
    fun `carries the last character over rather than start a column with a closing bracket`() {
        assertEquals(listOf("あい", "う」え"), columns("あいう」え", 3))
    }

    @Test
    fun `keeps a closing bracket with the punctuation hanging before it`() {
        assertEquals(listOf("あい", "う。」"), columns("あいう。」", 3))
        assertEquals(listOf("あい", "う！」"), columns("あいう！」", 3))
    }

    @Test
    fun `carries the last character over rather than start a column with a glued run`() {
        val runs = "あいう".map { VerticalRun(listOf(it.toString())) } + VerticalRun(listOf("注"), glued = true)
        assertEquals(listOf("あい", "う注"), columns("", 3, runs))
    }

    @Test
    fun `never ends a column with an opening bracket`() {
        assertEquals(listOf("あい", "「う"), columns("あい「う", 3))
    }

    @Test
    fun `keeps an opening bracket behind rather than overflow the next column`() {
        val runs = listOf(VerticalRun(listOf("あ")), VerticalRun(listOf("「")), VerticalRun(listOf("か", "き", "く")))
        assertEquals(listOf("あ「", "かきく"), columns("", 3, runs))
        // With room for both in the next column, the bracket moves down as usual.
        assertEquals(listOf("あい", "「かきく"), columns("", 4, runs.take(1) + VerticalRun(listOf("い")) + runs.drop(1)))
    }

    @Test
    fun `keeps a kanji run with its furigana in one column`() {
        val runs = listOf(VerticalRun(listOf("あ")), VerticalRun(listOf("あ")), VerticalRun(listOf("靴", "下")))
        assertEquals(listOf(VerticalSpot(0, 0), VerticalSpot(0, 1), VerticalSpot(1, 0)), VerticalText.place(runs, 3))
    }

    @Test
    fun `starts paragraphs in a new column one cell down`() {
        val runs = listOf(VerticalRun(listOf("あ"), paragraphStart = true), VerticalRun(listOf("い"), paragraphStart = true))
        assertEquals(listOf(VerticalSpot(0, 1), VerticalSpot(1, 1)), VerticalText.place(runs, 3))
    }

    @Test
    fun `leaves a column whole when there is nothing to carry over`() {
        // One hangs in the spare cell and one in the cell below it (#1818); past that, the rule gives way.
        assertEquals(listOf("」」」」」", "」"), columns("」」」」」」", 3))
    }

    /** Runs of one character each, the first starting a paragraph [indent] cells down and wrapping [wrapIndent] down. */
    private fun paragraph(vararg pieces: String, indent: Int = 1, wrapIndent: Int = 0) = pieces.mapIndexed { i, piece ->
        VerticalRun(piece.map { it.toString() }, paragraphStart = i == 0, indent = indent, wrapIndent = wrapIndent)
    }

    @Test
    fun `hangs a closing bracket a cell below the spare one where nothing can go on with it`() {
        // A run with its furigana fills the column, its ！ hangs in the spare cell, and 」 hangs below that, its ink in
        // the top of the cell, within the page's bottom padding (#1818). It started the next column.
        val runs = paragraph("東京都庁前駅", "！", "」")
        assertEquals(listOf(VerticalSpot(0, 1), VerticalSpot(0, 7), VerticalSpot(0, 8)), VerticalText.place(runs, 7))
    }

    @Test
    fun `hangs a closing bracket below the spare cell under a speaker's name`() {
        // ソラ「大丈夫？」 at the largest text: the quote starts three cells down, its ？ fills the spare cell.
        val runs = paragraph("「", "大丈夫", "？", "」", indent = 3, wrapIndent = 4)
        assertEquals(listOf(VerticalSpot(0, 3), VerticalSpot(0, 4), VerticalSpot(0, 7), VerticalSpot(0, 8)), VerticalText.place(runs, 7))
    }

    @Test
    fun `carries a question mark on with what's before it when it can't hang`() {
        // ？ stands upright, filling its cell, so it doesn't hang below the spare one: 東京都庁前駅』 goes on with it,
        // though only the 『 stays behind. It started the column after.
        val runs = paragraph("あいうえおか", "『", "東京都庁前駅", "』", "？")
        assertEquals(listOf("あいうえおか", "『", "東京都庁前駅』？"), columns("", 7, runs))
    }

    @Test
    fun `carries a small tsu on with what's before it, under a speaker's name`() {
        // 「『飛行機』って beside a name: the 』 fills the spare cell, and a small kana never hangs, so 飛行機』 goes on with
        // the っ, leaving 「『 beside the name (Sora's Secret at 34 × 2.0). っ started the column after.
        val runs = paragraph("「", "『", "飛行機", "』", "っ", "て", indent = 2, wrapIndent = 3)
        assertEquals(listOf("「『", "飛行機』っ", "て"), columns("", 7, runs))
    }

    @Test
    fun `hangs a closing bracket below the spare cell only where the page's bottom padding takes its ink`() {
        // ソラ「大丈夫？」 at the largest text: a 」's ink reaches 0.45 of its cell in the deepest font. Where less of a cell
        // is left below the spare one, at some page heights, it reached into the page number's row (#1847).
        val runs = paragraph("「", "大丈夫", "？", "」", indent = 3, wrapIndent = 4)
        assertEquals(listOf(VerticalSpot(0, 3), VerticalSpot(0, 4), VerticalSpot(0, 7), VerticalSpot(0, 8)), VerticalText.place(runs, 7, foot = 0.45f))
        // There it starts the next column instead, with what's before it.
        assertEquals(1, VerticalText.place(runs, 7, foot = 0.44f).last().col)
        // A 、 reaches less far down, so it hangs where a 」 can't.
        val comma = paragraph("「", "大丈夫", "？", "、", indent = 3, wrapIndent = 4)
        assertEquals(VerticalSpot(0, 8), VerticalText.place(comma, 7, foot = 0.4f).last())
    }

    @Test
    fun `starts a named quote at the top, a nameless one and narration a cell down, and hangs a quote's later columns a cell lower`() {
        fun run(named: Boolean, quote: Boolean) = VerticalText.storyRun(listOf("「"), paragraphStart = true, named = named, quote = quote)
        assertEquals(0 to 1, run(named = true, quote = true).let { it.indent to it.wrapIndent })
        assertEquals(1 to 2, run(named = false, quote = true).let { it.indent to it.wrapIndent })
        assertEquals(1 to 0, run(named = false, quote = false).let { it.indent to it.wrapIndent })
    }

    @Test
    fun `hangs a closing bracket below a column when carrying would overflow the next`() {
        // A speaker's line in a short column: the next column has room for one, so い」 can't move down.
        fun runs(text: String) = text.mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 2, wrapIndent = 4) }
        assertEquals(listOf("「あい」"), columns("", 5, runs("「あい」")))
        // A small kana carries the character before it down and hangs below it there (#369).
        assertEquals(listOf("「あ", "いっ"), columns("", 5, runs("「あいっ")))
    }

    @Test
    fun `hangs a closing bracket below the next column after the stop it carries over`() {
        // The 。 already fills the spare cell, so お。 moves down and 」 hangs below them there.
        fun runs(text: String) = text.mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 2, wrapIndent = 2) }
        assertEquals(listOf("「あ", "いう", "え", "お。」"), columns("", 4, runs("「あいうえお。」")))
    }

    @Test
    fun `carries a word with its furigana down whole`() {
        // 飛行機 is one run under one furigana: っ takes all of it to the next column, never 機 alone.
        val runs = listOf("あ", "い", "う").map { VerticalRun(listOf(it)) } + VerticalRun(listOf("飛", "行", "機")) + VerticalRun(listOf("っ"))
        assertEquals(listOf(VerticalSpot(0, 0), VerticalSpot(0, 1), VerticalSpot(0, 2), VerticalSpot(1, 0), VerticalSpot(1, 3)), VerticalText.place(runs, 5))
    }

    @Test
    fun `hangs a small kana below a column a bracketed word fills`() {
        // 『飛行機』 is one run with its furigana, so nothing can move down: っ hangs rather than start a column.
        val runs = listOf(VerticalRun(listOf("『")), VerticalRun(listOf("飛", "行", "機")), VerticalRun(listOf("』")), VerticalRun(listOf("っ")), VerticalRun(listOf("て")))
        assertEquals(listOf("『飛行機』っ", "て"), columns("", 5, runs))
    }

    /** Places paragraphs one character per run, paginates them and reads back each column, by column number. */
    private fun paged(paragraphs: List<String>, rows: Int, perPage: Int): Map<Int, String> {
        val runs = paragraphs.flatMap { text -> text.mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) } }
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, rows), perPage.toFloat())
        return spots.indices.groupBy { spots[it].col }.mapValues { (_, ks) -> ks.joinToString("") { runs[it].chars[0] } }
    }

    @Test
    fun `moves a whole paragraph to the next page rather than split it`() {
        // Three columns a page: the second paragraph's two columns start page two, at column 3.
        assertEquals(mapOf(0 to "あいう", 1 to "えお", 3 to "「ラー", 4 to "メン」"), paged(listOf("あいうえお", "「ラーメン」"), 3, 3))
    }

    @Test
    fun `runs a paragraph longer than a page on, never leaving a few characters alone`() {
        // Two columns a page and three columns of text: the last page gets two columns, not just ね。」.
        assertEquals(mapOf(0 to "らーめん", 2 to "食べたい", 3 to "ね。」"), paged(listOf("らーめん食べたいね。」"), 4, 2))
    }

    @Test
    fun `keeps a note's marker on its paragraph's page`() {
        val runs = "あいうえお".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) } +
            "かきくけこ".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) } +
            VerticalRun(listOf("注"), glued = true)
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, 3), 3f)
        // The second paragraph would straddle the page, so it starts page two with its marker.
        assertEquals(listOf(3, 3, 3, 4, 4, 4), spots.drop(5).map { it.col })
    }

    @Test
    fun `puts one blank column before a new scene in the middle of a page, and none at its head`() {
        fun runs(scene: Int?) = List(3) { p ->
            "あい".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0, scene = i == 0 && p == scene) }
        }.flatten()
        fun cols(scene: Int?, perPage: Float) =
            VerticalText.paginate(runs(scene), VerticalText.place(runs(scene), 3), perPage).filterIndexed { k, _ -> k % 2 == 0 }.map { it.col }
        // Mid-page: one column is left blank before the second paragraph.
        assertEquals(listOf(0, 1, 2), cols(null, 5f))
        assertEquals(listOf(0, 2, 3), cols(1, 5f))
        // The blank is counted: three paragraphs fit three columns, but not with it.
        assertEquals(listOf(0, 1, 2), cols(null, 3f))
        assertEquals(listOf(0, 2, 3), cols(1, 3f))
        // At a page's head there's none, nor where the blank is what moves the paragraph on.
        assertEquals(listOf(0, 1, 2), cols(2, 2f))
        assertEquals(listOf(0, 1, 2), cols(1, 1f))
    }

    @Test
    fun `gives a speaker's name a column of its own, its quote starting at the top of the next`() {
        val runs = "「あいうえ」".mapIndexed { i, c -> VerticalText.storyRun(listOf(c.toString()), i == 0, named = true, quote = true) }
        val spots = VerticalText.place(runs, 4)
        assertEquals(listOf(VerticalSpot(1, 0), VerticalSpot(1, 1), VerticalSpot(1, 2), VerticalSpot(1, 3), VerticalSpot(2, 1), VerticalSpot(2, 2)), spots)
    }

    @Test
    fun `fits more columns on a page where a name's column is narrow`() {
        // Three lines of one column each, named: at full width two names fill the page, at 0.4 of a column two lines do
        // with room to spare, so five columns hold all three.
        val runs = List(3) { "「あ」".mapIndexed { i, c -> VerticalText.storyRun(listOf(c.toString()), i == 0, named = true, quote = true) } }.flatten()
        val placed = VerticalText.place(runs, 4)
        assertEquals(listOf(0, 0, 1), VerticalText.paginate(runs, placed, 5f).filterIndexed { k, _ -> k % 3 == 0 }.map { it.col / 5 })
        val narrow = VerticalText.paginate(runs, placed, 5f) { 0.4f }.filterIndexed { k, _ -> k % 3 == 0 }
        assertEquals(listOf(0, 0, 0), narrow.map { it.col / 5 })
        assertEquals(listOf(0.4f, 1.8f, 3.2f), narrow.map { it.at })
    }

    @Test
    fun `uses the part of a column a page has over its whole ones for a narrow name`() {
        // Four named lines of 1.4 columns each: a page 5.8 wide holds all four, one 5 wide only three, and the last
        // page rule then gives the fourth a second.
        val runs = List(4) { "「あ」".mapIndexed { i, c -> VerticalText.storyRun(listOf(c.toString()), i == 0, named = true, quote = true) } }.flatten()
        val placed = VerticalText.place(runs, 4)
        val pages = { capacity: Float -> VerticalText.paginate(runs, placed, capacity) { 0.4f }.filterIndexed { k, _ -> k % 3 == 0 }.map { it.page } }
        assertEquals(listOf(0, 0, 1, 1), pages(5f))
        assertEquals(listOf(0, 0, 0, 0), pages(5.8f))
    }

    @Test
    fun `keeps a named quote on its quote's page`() {
        // Three columns a page: narration fills two, and the name's column and the quote's would straddle the page,
        // so both start page two.
        val narration = "あいうえお".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) }
        val quote = "「かき」".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 1, wrapIndent = 2, named = true) }
        val runs = narration + quote
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, 3), 3f)
        // The quote's first column is the page's second, the name's the first.
        assertEquals(listOf(4, 4, 5, 5), spots.drop(5).map { it.col })
    }

    @Test
    fun `gives a chapter's one-column tail the paragraph before it`() {
        // Five columns a page: the last paragraph's one column would be a page of its own, so the one before it
        // goes with it, and the page before keeps its first three.
        assertEquals(
            mapOf(0 to "あいう", 1 to "えおか", 2 to "きくけ", 5 to "こさし", 6 to "すせ", 7 to "なにぬ"),
            paged(listOf("あいうえおかきくけ", "こさしすせ", "なにぬ"), 3, 5),
        )
    }

    @Test
    fun `breaks a paragraph for the tail after a sentence end`() {
        // One paragraph fills the page before: it gives the tail its last columns, breaking after 。 rather than at
        // the latest break, which would give only one.
        assertEquals(
            mapOf(0 to "あいうえおか", 1 to "きくけこさし", 2 to "すせそたち。", 5 to "つてとなにぬ", 6 to "ねのはひふへ", 7 to "まみむめもや"),
            paged(listOf("あいうえおかきくけこさしすせそたち。つてとなにぬねのはひふへ", "まみむめもや"), 6, 5),
        )
        // With no sentence end, the latest break that leaves both pages real ones.
        assertEquals(
            mapOf(0 to "あいうえおか", 1 to "きくけこさし", 2 to "すせそたちつ", 3 to "てとなにぬね", 5 to "のはひふへほ", 6 to "まみむめもや"),
            paged(listOf("あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほ", "まみむめもや"), 6, 5),
        )
    }

    @Test
    fun `never breaks a paragraph for the tail leaving fewer than six of its characters`() {
        // Five columns a page, so two make a last page (#2067), but giving the tail the second paragraph's last column
        // would start the page with そたち, three characters of it, the end of a word as often as not (お願いしま /
        // す。」): it gives two, six characters. Giving the whole paragraph would leave the page before one column.
        assertEquals(
            mapOf(0 to "あいう", 1 to "かきく", 2 to "けこさ", 5 to "しすせ", 6 to "そたち", 7 to "なにぬ"),
            paged(listOf("あいう", "かきくけこさしすせそたち", "なにぬ"), 3, 5),
        )
    }

    /** Places [paragraphs] one character per run, then [quote] as a named quote's, paginates them and reads each run's column. */
    private fun pagedQuote(paragraphs: List<String>, quote: String, perPage: Int): List<Int> {
        val runs = paragraphs.flatMap { text -> text.mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) } } +
            quote.mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 1, wrapIndent = 2, named = true) }
        return VerticalText.paginate(runs, VerticalText.place(runs, 3), perPage.toFloat()).map { it.col }
    }

    @Test
    fun `keeps three columns on the page before, or two at four columns a page or for a one-column tail`() {
        // Two paragraphs of two columns, then a named quote and its quote's one column on a page of their own.
        // At four columns a page, two is half a page: the second paragraph goes with the quote. At five too, as the
        // tail is a single column, and two kept is two fifths of a page (#2067).
        assertEquals(listOf(0, 0, 0, 1, 1, 4, 4, 4, 5, 5, 7, 7, 7), pagedQuote(listOf("あいうえお", "かきくけこ"), "「さ」", 4))
        assertEquals(listOf(0, 0, 0, 1, 1, 5, 5, 5, 6, 6, 8, 8, 8), pagedQuote(listOf("あいうえお", "かきくけこ"), "「さ」", 5))
        // Never fewer than two, even at three columns a page.
        assertEquals(listOf(2, 2, 2, 3, 3), listOf(1, 3, 4, 5, 8).map { VerticalText.kept(it) })
    }

    @Test
    fun `moves a named quote with its quote to the last page`() {
        // Five columns a page: narration, then a name's column and its quote's fill page one, and the last
        // paragraph's column would be a page alone. The name goes with its quote, never left ending the page.
        val narration = "あいうえおかきくけ".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) }
        val quote = "「こ」".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 1, wrapIndent = 2, named = true) }
        val last = "さしす".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) }
        val runs = narration + quote + last
        // Placed, the name has column 3 and the quote column 4, filling page one.
        assertEquals(listOf(4, 4, 4, 5, 5, 5), VerticalText.place(runs, 3).drop(9).map { it.col })
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, 3), 5f)
        // The quote's column is page two's second, the name's its first, and the narration stays on page one.
        assertEquals(listOf(0, 0, 0, 1, 1, 1, 2, 2, 2), spots.take(9).map { it.col })
        assertEquals(listOf(6, 6, 6, 7, 7, 7), spots.drop(9).map { it.col })
    }

    @Test
    fun `folds a one-column tail back where the page before has room`() {
        // Two columns of four on page one and a tail alone on page two: it goes back on after them. [paginate]
        // moves a paragraph on only when it doesn't fit, so this is the shared rule's fold, set by hand.
        val runs = listOf("あいう", "えおか", "きく").flatMap { text -> text.mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) } }
        val spots = listOf(0, 0, 0, 1, 1, 1, 4, 4).mapIndexed { k, col -> VerticalSpot(col, listOf(0, 1, 2, 0, 1, 2, 0, 1)[k]) }
        assertEquals(listOf(0, 0, 0, 1, 1, 1, 2, 2), VerticalText.widowless(runs, spots, 4f).map { it.col })
    }
}
