package ca.danielpower.jstudy.core

import kotlin.math.roundToInt

/**
 * Characters set together in vertical text, such as a kanji run with its
 * furigana, which shouldn't break across columns. A paragraph's first run
 * says where the paragraph starts: [indent] cells down its first column, and
 * [wrapIndent] cells down the columns it runs on to. A [glued] run never
 * starts a column, like closing punctuation (a note's marker). A paragraph
 * whose first run is [named] leaves its first column empty for its speaker's
 * name, a narrow one beside the quote, which starts in the next (#2146). A paragraph whose first run starts a
 * [scene] has a blank column before it, except at the head of a page (#2162). One whose first run is [staged] has its
 * stage lines (#2194) in a column of their own before it all, before its name's too, as wide as they need.
 */
class VerticalRun(
    val chars: List<String>,
    val paragraphStart: Boolean = false,
    val indent: Int = 1,
    val wrapIndent: Int = 0,
    val glued: Boolean = false,
    val named: Boolean = false,
    val scene: Boolean = false,
    val staged: Boolean = false,
)

/**
 * A run's column (0 is the first, rightmost one) and the row its first character sits in. [VerticalText.paginate]
 * also gives how far along the pages the column is ([at], in columns: not a whole number past a speaker's name column,
 * which is narrower), its [page], and how far [along] that page it is; [col] is then [at] rounded down.
 */
data class VerticalSpot(val col: Int, val row: Int, val at: Float = col.toFloat(), val page: Int = 0, val along: Float = at)

/** Line breaking for vertical text, following the usual Japanese rules (kinsoku shori). */
object VerticalText {
    /**
     * A run of a story's paragraph as the reader sets it (#2146). A [named] line has its speaker's name in a narrow
     * column of its own, and its quote starts at the top of the next. A nameless 「」 [quote] starts a cell down, as
     * paragraphs do. Both carry on [Speech.QUOTE_HANG] cells lower than they started; narration carries on at the top.
     */
    fun storyRun(
        chars: List<String>, paragraphStart: Boolean, named: Boolean, quote: Boolean, glued: Boolean = false, scene: Boolean = false,
        staged: Boolean = false,
    ): VerticalRun {
        val indent = if (named) 0 else 1
        val wrap = if (named || quote) indent + Speech.QUOTE_HANG.roundToInt() else 0
        return VerticalRun(chars, paragraphStart, indent = indent, wrapIndent = wrap, glued = glued, named = named, scene = scene, staged = paragraphStart && staged)
    }

    /**
     * Where each run goes, given how many cells fit down a column. One more
     * cell below that is kept for a hanging 、 or 。, a closing mark carried
     * over with the characters before it, or any mark that can't start a
     * column with nothing before it to carry over. No column starts with a
     * mark that can't ([Kinsoku.mayBreak]) where that cell is taken (#1818):
     * a mark that may hang ([Kinsoku.mayHang]) hangs a cell lower, in the
     * page's bottom padding, as horizontal text hangs one past the line's end
     * when nothing can move down; else the characters before it move on with
     * it. It hangs only where [foot], the share of a cell the page has below
     * the spare cell, its bottom padding included, takes the mark's ink
     * ([Kinsoku.inkDepth]), so it never reaches the page number's row at any
     * page height (#1847). Left out, the page has a whole cell there.
     */
    fun place(runs: List<VerticalRun>, rows: Int, foot: Float = 1f): List<VerticalSpot> {
        val spots = ArrayList<VerticalSpot>(runs.size)
        var col = 0
        var row = 0
        var wrapRow = 0
        runs.forEachIndexed { k, run ->
            if (run.paragraphStart) {
                if (k > 0) col++
                // Stage lines have a column before the paragraph, and a speaker's name the paragraph's first one.
                if (run.staged) col++
                if (run.named) col++
                // Paragraphs start one cell down, as in print, unless they say otherwise.
                row = run.indent
                wrapRow = run.wrapIndent
            }
            val n = run.chars.size
            val hangs = n == 1 && run.chars[0] in Kinsoku.HANGING && row == rows
            if (row + n > rows && !hangs && row > wrapRow) {
                // Rather than start a column with closing punctuation or end
                // one with an opening bracket, carry the runs before the break
                // over too (oidashi), as long as some of the column stays behind.
                var start = k
                while (
                    start > 0 && spots[start - 1].col == col &&
                    (runs[start].glued || !Kinsoku.mayBreak(runs[start - 1].chars.last(), runs[start].chars.first()))
                ) {
                    start--
                }
                if (start < k && (start == 0 || spots[start - 1].col != col)) start = k
                // Nor overflow the next column with what it carries.
                val carried = (start until k).sumOf { runs[it].chars.size }
                val end = wrapRow + carried
                // The mark may hang in the next column's spare cell when it can't hang in this one (。」 with the 。
                // already there), or is a small kana, which moves down with what's before it where it can.
                val hangsHere = row + n <= rows + 1 && Kinsoku.mayHang(run.chars.joinToString(""))
                if (start < k && end + n > rows && !(end + n <= rows + 1 && closing(run) && !hangsHere)) start = k
                // With nothing to carry, a mark that can't start a column hangs in the spare cell instead, even a
                // small kana after a closing bracket (『飛行機』っ in a column the bracket fills), as vertical books do.
                if (start == k && row + n <= rows + 1 && closing(run)) {
                    spots.add(VerticalSpot(col, row))
                    row += n
                    return@forEachIndexed
                }
                if (start == k && closing(run)) {
                    // That cell is taken, by the ！ of 大丈夫！？」 or the 』 of 『飛行機』って, in a column too short for
                    // all it can't part. A 」 or 。 hangs a cell lower where the page's bottom
                    // padding takes its ink, which is in the top of its cell: at 34 × 2.0 a 418 dp page has 19.5 dp
                    // there, a dp short of a 」's in the deepest font, so it moves on there.
                    val text = run.chars.joinToString("")
                    if (row + n <= rows + 2 && Kinsoku.mayHang(text) && Kinsoku.inkAtTop(text) && Kinsoku.inkDepth(text.last()) <= foot) {
                        spots.add(VerticalSpot(col, row))
                        row += n
                        return@forEachIndexed
                    }
                    // Else the characters before it go on with it, back to one that may start a column, even where
                    // only an opening bracket stays behind, as long as they all fit the next column.
                    start = moveOn(runs, spots, k, col, rows - wrapRow + 1) ?: k
                }
                col++
                row = wrapRow
                for (j in start until k) {
                    spots[j] = VerticalSpot(col, row)
                    row += runs[j].chars.size
                }
            }
            spots.add(VerticalSpot(col, row))
            row += n
        }
        return spots
    }

    /**
     * The latest run of column [col] before run [k] that may start a column and leaves some of it behind, with
     * runs from it to [k] that fit in [room] cells (the next column's, its spare cell too), or null.
     */
    private fun moveOn(runs: List<VerticalRun>, spots: List<VerticalSpot>, k: Int, col: Int, room: Int): Int? {
        var cells = runs[k].chars.size
        for (j in k - 1 downTo 1) {
            if (spots[j].col != col) return null
            cells += runs[j].chars.size
            if (cells > room) return null
            if (spots[j - 1].col == col && !runs[j].glued && !closing(runs[j])) return j
        }
        return null
    }

    /** A run that can't start a column: every character closing punctuation or a small kana (#369). */
    private fun closing(run: VerticalRun) = run.chars.all { it in Kinsoku.CLOSING }

    /**
     * Moves [place]'s columns on to pages [capacity] columns wide. A speaker's name column is [name] of a column wide,
     * for the paragraph starting at that run, so a page holds more columns where it has names; a [VerticalRun.staged]
     * paragraph's stage lines take [stage] columns before it. A page is [capacity]
     * columns wide, part columns included. Pages break between
     * paragraphs: one that doesn't fit what's left of a page starts the next, leaving the rest of that page empty.
     * Only a paragraph longer than a page runs on, and it breaks where [Kinsoku.pageStarts] says. A new scene's
     * paragraph has a blank column before it where it's on the same page. Nor does a chapter
     * end on a short tail of a column or two ([widowless]). Stage lines after the text, [after] columns wide, follow its
     * last column on its page: where they don't fit there, that column moves on with them (its paragraph's name and
     * stage lines too, when it's the paragraph's first), so no page holds them alone ([trail]).
     */
    fun paginate(
        runs: List<VerticalRun>, spots: List<VerticalSpot>, capacity: Float, stage: (Int) -> Float = { 0f }, after: Float = 0f,
        name: (Int) -> Float = { 1f },
    ): List<VerticalSpot> {
        val moved = spots.toMutableList()
        val page = pageUnits(capacity)
        val perPage = page / UNIT
        var cursor = 0
        var k = 0
        while (k < runs.size) {
            var end = k + 1
            while (end < runs.size && !runs[end].paragraphStart) end++
            // A speaker's name is an empty column before the quote's, which no page may end on; stage lines a column before that.
            val staged = if (runs[k].staged) 1 else 0
            val named = staged + if (runs[k].named) 1 else 0
            val first = spots[k].col - named
            val texts = List(named) { "" } + (k until end).groupBy { spots[it].col - first }.toSortedMap().values
                .map { ks -> ks.joinToString("") { runs[it].chars.joinToString("") } }
            val widths = texts.indices.map { if (it < staged) units(stage(k)) else if (it < named) units(name(k)) else UNIT }
            var start = cursor
            if (start % page > 0) {
                // A scene's blank column, which a paragraph at the head of a page goes without.
                val blank = if (runs[k].scene) UNIT else 0
                start = if (start % page + blank + widths.sum() > page) (start / page + 1) * page else start + blank
            }
            // A name's column is never parted from its quote's first, on a page too narrow for both.
            val starts = if (widths.sum() <= page) listOf(0) else Kinsoku.pageStarts(texts, perPage).filter { it == 0 || it > named }
            // Each column's new place, by its place in the paragraph.
            val places = texts.indices.map { j ->
                val piece = starts.indexOfLast { it <= j }
                start + piece * page + widths.subList(starts[piece], j).sum()
            }
            for (i in k until end) moved[i] = at(spots[i], places[spots[i].col - first], page)
            // The closing stage lines' room: the last column goes on with them where they'd be left alone.
            val trail = units(after)
            val last = texts.lastIndex
            if (end == runs.size && trail > 0 && places[last] % page + UNIT + trail > page) {
                // A column too short to turn a page before (お願いしま / す。」) takes the one before along, as [widowless] does.
                val short = texts[last].codePointCount(0, texts[last].length) < Kinsoku.MIN_PAGE_TAIL && last - 1 > named
                val from = if (last == named) 0 else if (short) last - 1 else last
                val wide = widths.subList(from, texts.size).sum()
                if (wide + trail <= page) {
                    val shift = (places[from] / page + 1) * page - places[from]
                    for (i in k until end) if (spots[i].col - first >= from) moved[i] = at(spots[i], places[spots[i].col - first] + shift, page)
                }
            }
            cursor = places.last() + widths.last()
            k = end
        }
        return widowless(runs, moved, capacity, stage, after, name)
    }

    /**
     * Where the stage lines after the text go, [after] columns wide, as page and columns along it: after the text's last
     * column on its page, which [paginate] leaves room for, else at the head of a page of their own (only where one page
     * can't hold that column and them).
     */
    fun trail(spots: List<VerticalSpot>, capacity: Float, after: Float): Pair<Int, Float> {
        val page = pageUnits(capacity)
        val end = units(spots.maxOfOrNull { it.at } ?: return 0 to 0f) + UNIT
        val start = end - UNIT
        return if (start % page + UNIT + units(after) <= page) start / page to (start % page + UNIT) / UNIT.toFloat()
        else start / page + 1 to 0f
    }

    /** Positions along the pages are counted in thousandths of a column, so they add up exactly. */
    private const val UNIT = 1000

    private fun units(columns: Float) = (columns * UNIT).roundToInt()

    /** A page's width, rounded down so its columns never add up to more than it, and never under one column. */
    private fun pageUnits(capacity: Float) = (capacity * UNIT).toInt().coerceAtLeast(UNIT)

    private fun at(spot: VerticalSpot, units: Int, page: Int) =
        VerticalSpot(units / UNIT, spot.row, units / UNIT.toFloat(), units / page, units % page / UNIT.toFloat())

    /** The fewest columns of text the page before a chapter's last keeps when it gives the last some: [Widows.kept]. */
    internal fun kept(perPage: Int) = Widows.kept(perPage)

    /**
     * A column, [start] units along the pages and [width] wide: its [paragraph] and [text], empty for a speaker's name.
     * The first of a new [scene] has a blank column before it where it isn't at the head of a page.
     */
    private class Column(val start: Int, val width: Int, val paragraph: Int, val scene: Boolean, val text: StringBuilder = StringBuilder())

    /**
     * [spots] with a last page that isn't a short tail (#1769): one column, or two shorter together than the
     * chapter's longest. [Widows.breakAt] decides, in columns, as horizontal pages do in lines: the tail folds back
     * where the page before has the room for it, else that page gives it paragraphs or columns. Vertical
     * pages have no paragraph gaps to close, and [paginate] moves a paragraph on only when it doesn't fit, so in
     * practice the page before gives. A speaker's name, [name] of a column wide, moves with its quote, as no break
     * comes after it.
     */
    internal fun widowless(
        runs: List<VerticalRun>, spots: List<VerticalSpot>, capacity: Float, stage: (Int) -> Float = { 0f }, after: Float = 0f,
        name: (Int) -> Float = { 1f },
    ): List<VerticalSpot> {
        val pageUnits = pageUnits(capacity)
        val perPage = pageUnits / UNIT
        val page = units(spots.maxOfOrNull { it.at } ?: return spots) / pageUnits
        if (page == 0) return spots
        val from = (page - 1) * pageUnits
        val columns = sortedMapOf<Int, Column>()
        val chars = HashMap<Int, Int>()
        var paragraph = -1
        var width = UNIT
        var staged = 0
        runs.forEachIndexed { k, run ->
            if (run.paragraphStart || k == 0) {
                paragraph++
                width = if (run.named) units(name(k)) else 0
                staged = if (run.staged) units(stage(k)) else 0
            }
            val start = units(spots[k].at)
            chars.merge(start, run.chars.size, Int::plus)
            if (start < from) return@forEachIndexed
            val scene = run.paragraphStart && run.scene
            if (run.paragraphStart && run.staged) columns.getOrPut(start - width - staged) { Column(start - width - staged, staged, paragraph, scene) }
            if (run.paragraphStart && run.named) columns.getOrPut(start - width) { Column(start - width, width, paragraph, scene && !run.staged) }
            columns.getOrPut(start) { Column(start, UNIT, paragraph, scene && !run.named && !run.staged) }.text.append(run.chars.joinToString(""))
        }
        // The stage lines after the text, which go where its last column goes: a column with no text, as a name's is.
        if (after > 0f) columns.lastKey().let { end -> columns[end + UNIT] = Column(end + UNIT, units(after), paragraph, false) }
        val longest = chars.values.max()
        fun tail(cols: List<Column>): Boolean {
            val text = cols.filter { it.text.isNotEmpty() }
            return Widows.tail(text.size, text.sumOf { chars.getValue(it.start) }.toDouble(), longest.toDouble(), perPage)
        }
        val before = columns.values.filter { it.start / pageUnits == page - 1 }
        val last = columns.values.filter { it.start / pageUnits == page }
        // How wide columns are together on one page, with the blank columns between scenes.
        fun wide(cols: List<Column>) = cols.sumOf { it.width } + cols.drop(1).count { it.scene } * UNIT
        val take = Widows.breakAt(
            before, last,
            text = { it.text.toString() },
            paragraph = { it.paragraph },
            tail = ::tail,
            folds = { before.last().let { b -> b.start + b.width } + wide(last) + (if (last.first().scene) UNIT else 0) <= page * pageUnits },
            fits = { cols -> wide(cols) <= pageUnits },
            kept = kept(perPage),
            // Columns break between characters, not words, so a column given alone could turn the page inside one
            // (お願いしま / す。」): at least what [Kinsoku.pageStarts] carries on.
            tailChars = Kinsoku.MIN_PAGE_TAIL,
            half = perPage / 2,
        ) ?: return spots
        // The columns that move, each to its new place: on after the page before's last, or from the last page's start.
        var cursor = if (take == 0) before.last().let { it.start + it.width } else page * pageUnits
        val moved = HashMap<Int, Int>()
        for (column in if (take == 0) last else before.subList(take, before.size) + last) {
            if (column.scene && cursor % pageUnits > 0) cursor += UNIT
            moved[column.start] = cursor
            cursor += column.width
        }
        return spots.map { spot -> moved[units(spot.at)]?.let { at(spot, it, pageUnits) } ?: spot }
    }
}
