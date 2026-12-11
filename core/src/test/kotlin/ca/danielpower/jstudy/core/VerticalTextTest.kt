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
        // One hangs in the spare cell; past that, the rule gives way.
        assertEquals(listOf("」」」」", "」"), columns("」」」」」", 3))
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
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, rows), perPage)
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
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, 3), 3)
        // The second paragraph would straddle the page, so it starts page two with its marker.
        assertEquals(listOf(3, 3, 3, 4, 4, 4), spots.drop(5).map { it.col })
    }

    @Test
    fun `gives a name set apart a column of its own, its quote set as speech in the next`() {
        // A long name's quote starts a cell down the column after the name's and wraps two cells down, never at the
        // top where it would read as narration (#1752).
        val runs = "「あいうえ」".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 1, wrapIndent = 2, apart = true) }
        val spots = VerticalText.place(runs, 5)
        assertEquals(listOf(VerticalSpot(1, 1), VerticalSpot(1, 2), VerticalSpot(1, 3), VerticalSpot(1, 4), VerticalSpot(2, 2), VerticalSpot(2, 3)), spots)
    }

    @Test
    fun `keeps a name set apart on its quote's page`() {
        // Three columns a page: narration fills two, and the name's column and the quote's would straddle the page,
        // so both start page two.
        val narration = "あいうえお".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 0) }
        val quote = "「かき」".mapIndexed { i, c -> VerticalRun(listOf(c.toString()), paragraphStart = i == 0, indent = 1, wrapIndent = 2, apart = true) }
        val runs = narration + quote
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, 3), 3)
        // The quote's first column is the page's second, the name's the first.
        assertEquals(listOf(4, 4, 5, 5), spots.drop(5).map { it.col })
    }
}
