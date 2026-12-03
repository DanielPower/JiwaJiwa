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

    /** Never end a line. */
    internal val OPENING = setOf("「", "『", "（", "【", "〔", "(")

    /** Whether a line may break between [before] and [after]. */
    fun mayBreak(before: String, after: String): Boolean =
        after.take(1) !in CLOSING && before.takeLast(1) !in OPENING

    /** Fewer characters than this never have a page to themselves at the end of a paragraph. */
    const val MIN_PAGE_TAIL = 6

    /**
     * Where to start each page of a paragraph too long for one page of
     * [perPage] lines (or columns), given each line's text: as late as a
     * line may start (a page never opens with closing punctuation), and never
     * leaving its last page fewer than [MIN_PAGE_TAIL] characters. When no
     * break follows the rules, the page is simply full.
     */
    fun pageStarts(lines: List<String>, perPage: Int): List<Int> {
        val starts = mutableListOf(0)
        val size = lines.map { it.codePointCount(0, it.length) }
        while (lines.size - starts.last() > perPage) {
            val s = starts.last()
            starts += (s + perPage downTo s + 1).firstOrNull { b ->
                mayBreak(lines[b - 1], lines[b]) && size.subList(b, lines.size).sum() >= MIN_PAGE_TAIL
            } ?: (s + perPage)
        }
        return starts
    }
}
