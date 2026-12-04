package ca.danielpower.jstudy.core

/**
 * A word to set in horizontal text: its text, and how wide it is drawn.
 * A [glued] word never starts a line, like closing punctuation (a note's marker).
 * Its last reading may run on [overhang] past it, over the kana starting the
 * next word ([RubyFit]), so a line it ends must have room for that too.
 */
class FlowWord(val text: String, val width: Float, val glued: Boolean = false, val overhang: Float = 0f)

/**
 * A piece of a word as drawn: its text's width and its reading's (0 when the
 * reading is hidden or it has none). A [bare] piece has no reading at all
 * (kana, punctuation), so a reading before it may run on over it; [romaji]
 * is read sound by sound, so it never runs on.
 */
data class RubyBox(val base: Float, val ruby: Float, val bare: Boolean, val romaji: Boolean = false)

/**
 * How wide a word's pieces are drawn. A reading wider than its kanji (たまご
 * over 卵) starts at the kanji and runs on over the bare kana after it, as
 * printed furigana does, rather than open a gap after the word; only as far
 * as that kana reaches, so it never touches a kanji or another reading. A
 * hidden reading takes no room.
 */
object RubyFit {
    /** Each piece's width; [after] is the bare kana starting the next word, which the last piece's reading may run on over. */
    fun widths(pieces: List<RubyBox>, after: Float = 0f): List<Float> = pieces.mapIndexed { n, piece ->
        if (piece.romaji) maxOf(piece.base, piece.ruby)
        else maxOf(piece.base, piece.ruby - room(pieces, n, after))
    }

    /** How far the word's last reading runs on past its end. */
    fun overhang(pieces: List<RubyBox>, after: Float = 0f): Float {
        val last = pieces.lastOrNull()?.takeIf { !it.romaji } ?: return 0f
        return (last.ruby - widths(pieces, after).last()).coerceAtLeast(0f)
    }

    private fun room(pieces: List<RubyBox>, n: Int, after: Float): Float {
        val next = pieces.getOrNull(n + 1) ?: return after
        return if (next.bare) next.base else 0f
    }
}

/** The words of paragraph [paragraph] that make up one line. */
data class TextLine(val paragraph: Int, val words: IntRange)

/** Line and page breaking for horizontal text, with the same rules as [VerticalText]. */
object HorizontalText {
    /**
     * Breaks a paragraph's [words] into lines no wider than [maxWidth]. Rather
     * than start a line with closing punctuation or end one with an opening
     * bracket, the words before the break move down too, as long as some of
     * the line stays behind and the next one still fits. A word wider than a
     * line gets a line of its own.
     * The first line starts [indent] in, and the rest [wrapIndent] in.
     */
    fun lines(words: List<FlowWord>, maxWidth: Float, indent: Float = 0f, wrapIndent: Float = 0f): List<IntRange> {
        val starts = ArrayList<Int>()
        var x = 0f
        words.forEachIndexed { k, word ->
            val width = maxWidth - if (starts.size <= 1) indent else wrapIndent
            if (k == 0) {
                starts += 0
            } else if (x + word.width + word.overhang > width) {
                fun bad(i: Int) = words[i].glued || !Kinsoku.mayBreak(words[i - 1].text, words[i].text)
                val lineStart = starts.last()
                var start = k
                while (start > lineStart + 1 && bad(start)) start--
                if (bad(start)) start = k
                // Carrying words down mustn't overflow the next line either.
                fun carried() = (start until k).sumOf { words[it].width.toDouble() }.toFloat()
                if (carried() + word.width + word.overhang > maxWidth - wrapIndent) start = k
                starts += start
                x = carried()
            }
            x += word.width
        }
        return starts.mapIndexed { i, s -> s until (starts.getOrNull(i + 1) ?: words.size) }
    }

    /**
     * Fills pages [pageHeight] tall with the [paragraphs]' lines, each
     * [lineHeight] tall, with [gap] between paragraphs on the same page.
     * Pages break between paragraphs: one that doesn't fit what's left of a
     * page starts the next. Only a paragraph taller than a page runs on, and
     * it breaks where [Kinsoku.pageStarts] says, from the lines' text in
     * [words]. Every page holds at least one line.
     */
    fun pages(words: List<List<FlowWord>>, paragraphs: List<List<IntRange>>, lineHeight: Float, gap: Float, pageHeight: Float): List<List<TextLine>> {
        val perPage = (pageHeight / lineHeight).toInt().coerceAtLeast(1)
        val pages = ArrayList<List<TextLine>>()
        var page = ArrayList<TextLine>()
        var y = 0f
        fun turn() {
            pages += page
            page = ArrayList()
            y = 0f
        }
        paragraphs.forEachIndexed { p, lines ->
            if (lines.isEmpty()) return@forEachIndexed
            if (page.isNotEmpty()) {
                if (y + gap + lines.size * lineHeight > pageHeight) turn() else y += gap
            }
            val starts = if (lines.size <= perPage) listOf(0)
            else Kinsoku.pageStarts(lines.map { r -> r.joinToString("") { words[p][it].text } }, perPage)
            starts.forEachIndexed { k, start ->
                if (k > 0) turn()
                for (j in start until (starts.getOrNull(k + 1) ?: lines.size)) {
                    page += TextLine(p, lines[j])
                    y += lineHeight
                }
            }
        }
        if (page.isNotEmpty()) pages += page
        return pages
    }
}
