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

    /** Never end a line. */
    internal val OPENING = setOf("「", "『", "（", "【", "〔", "(")

    /** Whether a line may break between [before] and [after]. */
    fun mayBreak(before: String, after: String): Boolean =
        after.take(1) !in CLOSING && before.takeLast(1) !in OPENING

    /** Fewer characters than this never have a page to themselves at the end of a paragraph. */
    const val MIN_PAGE_TAIL = 6

    /** Ends of a clause or sentence: a page reads best when it stops after one. */
    private val PAUSES = setOf("、", "。", "！", "？", "」", "』")

    /**
     * Where to start each page of a paragraph too long for one page of
     * [perPage] lines (or columns), given each line's text. Pages break
     * between lines, so never inside a word. A page never opens with closing
     * punctuation, nor leaves the paragraph's last page fewer than
     * [MIN_PAGE_TAIL] characters, nor ends after an empty line (a speaker's
     * name set above their quote). Of the breaks that keep a page at least
     * half full, the latest after 、 or 。 wins, else simply the latest.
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
            starts += ok.firstOrNull { b -> b - s >= (perPage + 1) / 2 && lines[b - 1].takeLast(1) in PAUSES }
                ?: ok.firstOrNull() ?: (s + perPage)
        }
        return starts
    }

    /** The fewest lines of a paragraph that start a page already holding other text. */
    const val MIN_HEAD = 1

    /**
     * Where a paragraph of [lines] may break to start on a page with room for
     * [room] more lines, or null when it can't: at least [MIN_HEAD] lines stay
     * on that page, the rest carry on to the next. The same rules as
     * [pageStarts] (never before closing punctuation, never after an empty
     * line, a tail of at least [MIN_PAGE_TAIL] characters), preferring the
     * latest break after 、 or 。 that fills at least half the room, else the latest.
     */
    fun headBreak(lines: List<String>, room: Int): Int? {
        val size = lines.map { it.codePointCount(0, it.length) }
        val ok = (minOf(room, lines.size - 1) downTo MIN_HEAD).filter { b ->
            lines[b - 1].isNotEmpty() && mayBreak(lines[b - 1], lines[b]) && size.subList(b, lines.size).sum() >= MIN_PAGE_TAIL
        }
        return ok.firstOrNull { b -> b >= (room + 1) / 2 && lines[b - 1].takeLast(1) in PAUSES } ?: ok.firstOrNull()
    }
}
