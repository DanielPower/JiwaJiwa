package ca.danielpower.jstudy.core

/**
 * A word to set in horizontal text: its text, and how wide it is drawn.
 * A [glued] word never starts a line, like closing punctuation (a note's marker).
 * Its last reading may overhang the kana starting the next word by
 * [overhang] ([RubyFit]), so a line it ends must have room for that too.
 */
class FlowWord(val text: String, val width: Float, val glued: Boolean = false, val overhang: Float = 0f)

/**
 * A piece of a word as drawn: its text's width and its reading's (0 when the
 * reading is hidden or it has none). A [bare] piece has no reading at all
 * (kana, punctuation), so a reading beside it may overhang it; [romaji]
 * is read sound by sound, so it never overhangs.
 */
data class RubyBox(val base: Float, val ruby: Float, val bare: Boolean, val romaji: Boolean = false)

/** Where a piece sits in its word: how wide it is, and how far in its text starts. Its reading is centred on its text. */
data class RubyPlace(val width: Float, val baseAt: Float)

/**
 * How a word's pieces are set. A reading wider than its kanji (たまご over 卵)
 * stays centred on them and, as in print, may overhang a bare kana beside it
 * by up to half a character, or half that kana, whichever is less: the
 * word's own okurigana on either side, or on the right the kana starting the
 * next word, so たまご over 卵が never reads as a reading for が. Whatever is
 * left over becomes space beside the kanji. A hidden reading takes no room.
 */
object RubyFit {
    /** Each piece's place, with text [em] wide a character; [after] is the bare kana starting the next word. */
    fun places(pieces: List<RubyBox>, em: Float, after: Float = 0f): List<RubyPlace> = pieces.mapIndexed { n, piece ->
        val extra = piece.ruby - piece.base
        if (piece.romaji || extra <= 0f) {
            val width = maxOf(piece.base, piece.ruby)
            RubyPlace(width, (width - piece.base) / 2)
        } else {
            val prev = pieces.getOrNull(n - 1)?.takeIf { it.bare }?.base ?: 0f
            val next = pieces.getOrNull(n + 1)?.let { if (it.bare) it.base else 0f } ?: after
            val left = minOf(extra / 2, em / 2, prev / 2)
            val right = minOf(extra / 2, em / 2, next / 2)
            RubyPlace(piece.base + extra - left - right, extra / 2 - left)
        }
    }

    /** How far the word's last reading runs on past its end. */
    fun overhang(pieces: List<RubyBox>, em: Float, after: Float = 0f): Float {
        val last = pieces.lastOrNull() ?: return 0f
        val place = places(pieces, em, after).last()
        return (place.baseAt + (last.base + last.ruby) / 2 - place.width).coerceAtLeast(0f)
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
     * When no word can move down, closing punctuation hangs up to [hang]
     * past the end instead (as in print), so 「いらっしゃいませ！」 never
     * leaves its 」 alone on the next line.
     * The first line starts [indent] in, and the rest [wrapIndent] in.
     */
    fun lines(words: List<FlowWord>, maxWidth: Float, indent: Float = 0f, wrapIndent: Float = 0f, hang: Float = 0f): List<IntRange> {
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
                if (start == k && Kinsoku.mayHang(word.text) && x + word.width <= width + hang) {
                    x += word.width
                    return@forEachIndexed
                }
                starts += start
                x = carried()
            }
            x += word.width
        }
        return starts.mapIndexed { i, s -> s until (starts.getOrNull(i + 1) ?: words.size) }
    }

    /**
     * [lines] as a script prints a paragraph: a spoken one starts [column]
     * in, past its speaker's name, and its quote wraps a character ([em])
     * further in; narration has no column. Closing punctuation with nowhere
     * to break before it hangs up to a character past the end.
     */
    fun scriptLines(words: List<FlowWord>, maxWidth: Float, column: Float, em: Float): List<IntRange> =
        lines(words, maxWidth, indent = column, wrapIndent = if (column > 0f) column + em else 0f, hang = em)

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
