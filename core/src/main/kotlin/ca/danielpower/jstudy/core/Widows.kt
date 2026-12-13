package ca.danielpower.jstudy.core

/**
 * How a chapter's last page stops being a short tail, the same rule for lines and for vertical columns (#1758,
 * #1769): a page turn for one line or column felt like a glitch.
 */
internal object Widows {
    /** The fewest lines or columns of text the page before a chapter's last keeps when it gives the last page some. */
    const val MIN_KEPT = 3

    /**
     * The fewest lines or columns of text a chapter's last page holds where the page before can spare them (#2067).
     * Two lines of a nine-line page still read as a leftover (The White Car 10 ended on 「マルは、大事だから / ね。」),
     * and three is where a page reads as a scene's last beat rather than a spill.
     */
    const val MIN_LAST = 3

    /**
     * The fewest lines or columns of text a chapter's last page holds on a page of [perPage]: [MIN_LAST], but under
     * half a page where a page holds fewer than six, as at large text two of five lines read as a page of its own, as
     * [kept] has it, and asking for three there would only take them from the page before.
     */
    fun least(perPage: Int) = maxOf(1, minOf(MIN_LAST, perPage / 2))

    /**
     * Whether a last page of [units] lines or columns of text, [length] long together, is a short tail on a page of
     * [perPage] where the chapter's [longest] is that long: fewer than [least], or two shorter together than the
     * longest (#1758, #1769).
     */
    fun tail(units: Int, length: Double, longest: Double, perPage: Int) = units < least(perPage) || (units == 2 && length < longest)

    /**
     * The fewest lines or columns of text the page before a chapter's last keeps on a page of [perPage]: [MIN_KEPT],
     * but 2 at 3 or 4 a page, where 3 blocked almost every move (#1769, UX Enthusiast; lines too since #1812, as the
     * largest text with the system's at 2.0 holds 4 lines a page). Two half pages read as a scene ending, one line or
     * column after a full page as a glitch. Never 1, which would only move the short page back.
     */
    fun kept(perPage: Int) = maxOf(2, minOf(MIN_KEPT, perPage - 2))

    /**
     * Where the page before the last ([before], its lines or columns in order) breaks so that the last ([last]) is
     * more than a short [tail]: 0 folds the tail back, the two pages one; `i` moves [before]'s units from `i` on to
     * the last page; null leaves the tail. A unit's [text] is empty for a speaker's name set apart, a line or
     * column of its own that never ends a page. The tail folds back when [folds] lets the two pages be one. Else
     * the page before gives it its last paragraphs, as few as make it more than a tail and still [fits] one page,
     * and failing that its last units, where a paragraph too long to give up whole may break ([Kinsoku.mayBreak],
     * never after a name, keeping [Kinsoku.MIN_HEAD] units of it behind and leaving at least [tailChars] characters
     * of it for the last page, after a sentence end where one will do). Either way the page before keeps [kept]
     * units of text, and never fewer than it gives up, so the short page doesn't just move back one. Where that leaves
     * a last page of one unit of text, the page before may keep just [half] a page of text, and at least 2, giving
     * more (#2067: at five lines a page, two lines, then a quote's name and its three, rather than its last line
     * alone). With [namesKept], a name on a line of its own over its quote counts as one it keeps, as it's a line on
     * screen (#1812: the largest text's pages at 2.0 hold 4 lines, a name and its quote half of one), and towards the
     * paragraph's [Kinsoku.MIN_HEAD] where the break comes after a sentence end.
     */
    fun <T> breakAt(
        before: List<T>,
        last: List<T>,
        text: (T) -> String,
        paragraph: (T) -> Int,
        tail: (List<T>) -> Boolean,
        folds: (List<T>) -> Boolean,
        fits: (List<T>) -> Boolean,
        kept: Int = MIN_KEPT,
        tailChars: Int = 0,
        namesKept: Boolean = false,
        half: Int = Int.MAX_VALUE,
    ): Int? {
        if (before.isEmpty() || !tail(last)) return null
        if (folds(before + last)) return 0
        val texts = before.map(text)
        // With [relaxed], the page before keeps [half] a page of text, at least 2, though it gives more (a last line alone).
        fun ok(i: Int, relaxed: Boolean): Boolean {
            val moved = before.subList(i, before.size) + last
            val keeps = if (namesKept) i else texts.subList(0, i).count { it.isNotEmpty() }
            val enough = if (relaxed) texts.subList(0, i).count { it.isNotEmpty() } >= maxOf(2, half) else keeps >= kept && keeps >= before.size - i
            return fits(moved) && !tail(moved) && enough
        }
        // How many units of paragraph [p] stay before [i], and how many characters of it go on to the last page. With
        // [namesKept], a name over its quote counts when what stays ends a sentence: a page ending on a name and a whole
        // sentence reads better than a last page of one line, where a name and half a sentence doesn't (#1812).
        fun head(i: Int, p: Int): Int {
            val names = namesKept && Kinsoku.endsSentence(texts[i - 1])
            return (0 until i).count { paragraph(before[it]) == p && (names || texts[it].isNotEmpty()) }
        }
        fun tailLength(i: Int, p: Int) = (before.subList(i, before.size) + last).filter { paragraph(it) == p }.sumOf { text(it).let { t -> t.codePointCount(0, t.length) } }
        fun search(relaxed: Boolean): Int? {
            val paragraphs = (before.lastIndex downTo 1).filter { paragraph(before[it]) != paragraph(before[it - 1]) && ok(it, relaxed) }
            return paragraphs.firstOrNull() ?: run {
                // Inside a paragraph too long to give up whole, as a page may break a long one.
                val inside = (before.lastIndex downTo 1).filter { i ->
                    val p = paragraph(before[i])
                    p == paragraph(before[i - 1]) && texts[i - 1].isNotEmpty() && Kinsoku.mayBreak(texts[i - 1], texts[i]) &&
                        head(i, p) >= Kinsoku.MIN_HEAD && tailLength(i, p) >= tailChars && ok(i, relaxed)
                }
                Kinsoku.best(texts, inside) { true }
            }
        }
        // Only where nothing else will do, and only for a last page of one unit of text.
        return search(relaxed = false) ?: if (last.count { text(it).isNotEmpty() } <= 1) search(relaxed = true) else null
    }
}
