package ca.danielpower.jstudy.core

/** The usual Japanese line-breaking rules (kinsoku shori), shared by both writing directions. */
object Kinsoku {
    /** May hang past the end of a full vertical column (burasage). */
    internal val HANGING = setOf("、", "。", "，", "．")

    /**
     * Never start a line: closing brackets and punctuation (・ too, as in ダイチ・バンド) belong with the word before them,
     * small kana and ー with the sound they're part of. The ASCII ones are for a lesson's
     * English, where a full stop or comma can follow a Japanese word.
     */
    internal val CLOSING = setOf(
        "、", "。", "，", "．", "」", "』", "）", "】", "〕", "！", "？", "!", "?", "…", "‥", "・",
        "ぁ", "ぃ", "ぅ", "ぇ", "ぉ", "っ", "ゃ", "ゅ", "ょ", "ゎ",
        "ァ", "ィ", "ゥ", "ェ", "ォ", "ッ", "ャ", "ュ", "ョ", "ヮ", "ヵ", "ヶ", "ー",
        ".", ",", ")", ":", ";",
    )

    /** Whether [text] is only closing punctuation, which may hang past the end of a line rather than start the next. Small kana and ー never hang. */
    fun mayHang(text: String): Boolean =
        text.isNotEmpty() && text.all { it.toString() in CLOSING && it !in '\u3040'..'\u30ff' }

    /** Marks whose ink sits in the left of a Japanese font's square, leaving its right quarter or more blank. */
    private const val BLANK_RIGHT = "、。，．」』）】〕！？"

    /** How much of a hanging mark's width its ink can fill, from the left: all of it for … and any mark not in [BLANK_RIGHT]. */
    fun inkShare(text: String): Float = if (text.last() in BLANK_RIGHT) 0.75f else 1f

    /**
     * Marks whose vertical forms keep their ink in the top half of the cell: brackets turned (」 as ﹂) and 、 and
     * 。 in its top right, so one hung a cell below a vertical column's foot stays in the page's bottom padding. In
     * the reader's fonts it reaches 0.38 to 0.46 of the cell; ！, ？ and … stand upright and fill it.
     */
    private const val INK_AT_TOP = "、。，．」』）】〕"

    /** Whether all of [text] draws in the top of its cell set vertically ([INK_AT_TOP]). */
    fun inkAtTop(text: String): Boolean = text.isNotEmpty() && text.all { it in INK_AT_TOP }

    /**
     * How far down its cell the ink of [mark]'s vertical form reaches, as a share of the cell: the deepest of the
     * reader's three fonts, a glyph of the text's size centred in a cell 1.15 times it, as `VerticalStory` sets it.
     * With the system's text at 2.0 the text grows more than its cell, so the ink sits a little higher. 1 for a mark
     * not in [INK_AT_TOP].
     */
    fun inkDepth(mark: Char): Float = INK_DEPTH[mark] ?: 1f

    /** [inkDepth]'s shares, measured from the fonts' outlines and rounded up (#1847). 』 in Zen Old Mincho is the deepest. */
    private val INK_DEPTH = mapOf(
        '、' to 0.38f, '。' to 0.43f, '，' to 0.43f, '．' to 0.43f,
        '」' to 0.45f, '』' to 0.46f, '）' to 0.41f, '】' to 0.40f, '〕' to 0.42f,
    )

    /** Never end a line. */
    internal val OPENING = setOf("「", "『", "（", "【", "〔", "(")

    /** Whether a line may break between [before] and [after]. */
    fun mayBreak(before: String, after: String): Boolean =
        after.take(1) !in CLOSING && before.takeLast(1) !in OPENING

    /** Fewer characters than this never have a page to themselves at the end of a paragraph. */
    const val MIN_PAGE_TAIL = 6

    /** Ends of a clause or sentence: a page reads better when it stops after one. */
    private val PAUSES = setOf("、", "。", "！", "？", "」", "』")

    /** Ends of a sentence: a page reads best when it stops after one (#1073). */
    private val STOPS = setOf("。", "！", "？")

    /** Whether [line] ends a sentence: after 。！？, or a closing 」 or 』 right after one. */
    internal fun endsSentence(line: String): Boolean {
        val last = line.takeLast(1)
        if (last in STOPS) return true
        return (last == "」" || last == "』") && line.dropLast(1).takeLast(1) in STOPS
    }

    /**
     * Of the legal breaks [ok] (latest first), the latest after a sentence end
     * that leaves at least [half] lines before it, else the latest such after
     * a pause, else simply the latest.
     */
    internal fun best(lines: List<String>, ok: List<Int>, half: (Int) -> Boolean): Int? =
        ok.firstOrNull { b -> half(b) && endsSentence(lines[b - 1]) }
            ?: ok.firstOrNull { b -> half(b) && lines[b - 1].takeLast(1) in PAUSES }
            ?: ok.firstOrNull()

    /**
     * Where to start each page of a paragraph too long for one page of
     * [perPage] lines (or columns), given each line's text. Pages break
     * between lines, so never inside a word. A page never opens with closing
     * punctuation, nor leaves the paragraph's last page fewer than
     * [MIN_PAGE_TAIL] characters, nor ends after an empty line (a speaker's
     * name set above their quote). Of the breaks that keep a page at least
     * half full, the latest after a sentence end wins ([endsSentence]), else
     * the latest after 、 or another pause, else simply the latest.
     * When no break follows the rules, the page is simply full.
     */
    fun pageStarts(lines: List<String>, perPage: Int): List<Int> {
        val starts = mutableListOf(0)
        val size = lines.map { it.codePointCount(0, it.length) }
        while (lines.size - starts.last() > perPage) {
            val s = starts.last()
            val ok = (s + perPage downTo s + 1).filter { b ->
                lines[b - 1].isNotEmpty() && mayBreak(lines[b - 1], lines[b]) && size.subList(b, lines.size).sum() >= MIN_PAGE_TAIL
            }
            starts += best(lines, ok) { b -> b - s >= (perPage + 1) / 2 } ?: (s + perPage)
        }
        return starts
    }

    /** The fewest lines of a paragraph that start a page already holding other text. */
    const val MIN_HEAD = 2

    /**
     * Where a paragraph of [lines] may break to start on a page with room for
     * [room] more lines, or null when it can't: at least [MIN_HEAD] lines of
     * text stay on that page (a speaker's empty name line isn't one, #1282),
     * the rest carry on to the next. The same rules as
     * [pageStarts] (never before closing punctuation, never after an empty
     * line, a tail of at least [MIN_PAGE_TAIL] characters), preferring the
     * latest break after a sentence end that fills at least half the room,
     * then after 、 or another pause, else the latest.
     */
    fun headBreak(lines: List<String>, room: Int): Int? {
        val size = lines.map { it.codePointCount(0, it.length) }
        val ok = (minOf(room, lines.size - 1) downTo MIN_HEAD).filter { b ->
            lines.subList(0, b).count { it.isNotEmpty() } >= MIN_HEAD &&
                lines[b - 1].isNotEmpty() && mayBreak(lines[b - 1], lines[b]) && size.subList(b, lines.size).sum() >= MIN_PAGE_TAIL
        }
        return best(lines, ok) { b -> b >= (room + 1) / 2 }
    }
}
