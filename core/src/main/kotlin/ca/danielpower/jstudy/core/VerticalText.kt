package ca.danielpower.jstudy.core

/**
 * Characters set together in vertical text, such as a kanji run with its
 * furigana, which shouldn't break across columns. A paragraph's first run
 * says where the paragraph starts: [indent] cells down its first column, and
 * [wrapIndent] cells down the columns it runs on to. A [glued] run never
 * starts a column, like closing punctuation (a note's marker). A paragraph
 * whose first run is [apart] leaves its first column empty for its speaker's
 * name, too long to sit at the top of the quote's own column ([Speech.nameAbove]), and
 * the quote starts in the next (#1752).
 */
class VerticalRun(
    val chars: List<String>,
    val paragraphStart: Boolean = false,
    val indent: Int = 1,
    val wrapIndent: Int = 0,
    val glued: Boolean = false,
    val apart: Boolean = false,
)

/** A run's column (0 is the first, rightmost one) and the row its first character sits in. */
data class VerticalSpot(val col: Int, val row: Int)

/** Line breaking for vertical text, following the usual Japanese rules (kinsoku shori). */
object VerticalText {
    /**
     * Where each run goes, given how many cells fit down a column. One more
     * cell below that is kept for a hanging 、 or 。, a closing mark carried
     * over with the characters before it, or any mark that can't start a
     * column with nothing before it to carry over.
     */
    fun place(runs: List<VerticalRun>, rows: Int): List<VerticalSpot> {
        val spots = ArrayList<VerticalSpot>(runs.size)
        var col = 0
        var row = 0
        var wrapRow = 0
        runs.forEachIndexed { k, run ->
            if (run.paragraphStart) {
                if (k > 0) col++
                // A name set apart has the paragraph's first column to itself.
                if (run.apart) col++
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

    /** A run that can't start a column: every character closing punctuation or a small kana (#369). */
    private fun closing(run: VerticalRun) = run.chars.all { it in Kinsoku.CLOSING }

    /**
     * Moves [place]'s columns on to pages of [perPage] columns: column `c`
     * goes on page `c / perPage`. Pages break between paragraphs: one that
     * doesn't fit what's left of a page starts the next, leaving the rest of
     * that page empty. Only a paragraph longer than a page runs on, and it
     * breaks where [Kinsoku.pageStarts] says. Nor does a chapter end on a
     * short tail of a column or two ([widowless]).
     */
    fun paginate(runs: List<VerticalRun>, spots: List<VerticalSpot>, perPage: Int): List<VerticalSpot> {
        val moved = spots.toMutableList()
        var shift = 0
        var k = 0
        while (k < runs.size) {
            var end = k + 1
            while (end < runs.size && !runs[end].paragraphStart) end++
            // A name set apart is an empty column before the quote's, which no page may end on.
            val name = if (runs[k].apart) 1 else 0
            val first = spots[k].col - name
            val texts = List(name) { "" } + (k until end).groupBy { spots[it].col - first }.toSortedMap().values
                .map { ks -> ks.joinToString("") { runs[it].chars.joinToString("") } }
            var start = first + shift
            if (start % perPage + texts.size > perPage && start % perPage > 0) start = (start / perPage + 1) * perPage
            val starts = if (texts.size <= perPage) listOf(0) else Kinsoku.pageStarts(texts, perPage)
            // Each column's new place, by its place in the paragraph.
            val cols = texts.indices.map { j ->
                val piece = starts.indexOfLast { it <= j }
                start + piece * perPage + j - starts[piece]
            }
            for (i in k until end) moved[i] = VerticalSpot(cols[spots[i].col - first], spots[i].row)
            shift = cols.last() - (first + texts.size - 1)
            k = end
        }
        return widowless(runs, moved, perPage)
    }

    /**
     * The fewest columns of text the page before a chapter's last keeps when it gives the last some: [Widows.MIN_KEPT],
     * but 2 at 3 or 4 columns a page, where 3 blocked almost every move (#1769, UX Enthusiast). Two half pages read
     * as a scene ending, one column after a full page as a glitch. Never 1, which would only move the short page back.
     */
    internal fun kept(perPage: Int) = maxOf(2, minOf(Widows.MIN_KEPT, perPage - 2))

    /** A column of a page, by its [col]: its [paragraph] and [text], empty for a name set apart. */
    private class Column(val col: Int, val paragraph: Int, val text: StringBuilder = StringBuilder())

    /**
     * [spots] with a last page that isn't a short tail (#1769): one column, or two shorter together than the
     * chapter's longest. [Widows.breakAt] decides, in columns, as horizontal pages do in lines: the tail folds back
     * where the page before has the empty columns for it, else that page gives it paragraphs or columns. Vertical
     * pages have no paragraph gaps to close, and [paginate] moves a paragraph on only when it doesn't fit, so in
     * practice the page before gives. A name set apart moves with its quote, as no break comes after it.
     */
    internal fun widowless(runs: List<VerticalRun>, spots: List<VerticalSpot>, perPage: Int): List<VerticalSpot> {
        val page = (spots.maxOfOrNull { it.col } ?: return spots) / perPage
        if (page == 0) return spots
        val from = (page - 1) * perPage
        val columns = sortedMapOf<Int, Column>()
        val chars = HashMap<Int, Int>()
        var paragraph = -1
        runs.forEachIndexed { k, run ->
            if (run.paragraphStart || k == 0) paragraph++
            val col = spots[k].col
            chars.merge(col, run.chars.size, Int::plus)
            if (col < from) return@forEachIndexed
            if (run.paragraphStart && run.apart) columns.getOrPut(col - 1) { Column(col - 1, paragraph) }
            columns.getOrPut(col) { Column(col, paragraph) }.text.append(run.chars.joinToString(""))
        }
        val longest = chars.values.max()
        fun tail(cols: List<Column>): Boolean {
            val text = cols.filter { it.text.isNotEmpty() }
            return text.size <= 1 || (text.size == 2 && text.sumOf { chars.getValue(it.col) } < longest)
        }
        val before = columns.values.filter { it.col / perPage == page - 1 }
        val last = columns.values.filter { it.col / perPage == page }
        val take = Widows.breakAt(
            before, last,
            text = { it.text.toString() },
            paragraph = { it.paragraph },
            tail = ::tail,
            folds = { before.last().col + last.size < page * perPage },
            fits = { it.size <= perPage },
            kept = kept(perPage),
            // Columns break between characters, not words, so a column given alone could turn the page inside one
            // (お願いしま / す。」): at least what [Kinsoku.pageStarts] carries on.
            tailChars = Kinsoku.MIN_PAGE_TAIL,
        ) ?: return spots
        // The columns that move, each to its new place: on after the page before's last, or from the last page's start.
        val moved = if (take == 0) last.withIndex().associate { (j, c) -> c.col to before.last().col + 1 + j }
        else (before.subList(take, before.size) + last).withIndex().associate { (j, c) -> c.col to page * perPage + j }
        return spots.map { spot -> moved[spot.col]?.let { spot.copy(col = it) } ?: spot }
    }
}
