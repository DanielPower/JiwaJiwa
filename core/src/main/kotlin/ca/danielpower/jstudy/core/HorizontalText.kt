package ca.danielpower.jstudy.core

import kotlin.math.roundToInt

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
 * is read sound by sound, so it never overhangs, except a [runsOn] っ's
 * over the kana it doubles ([RubyPiece.runsOn]).
 */
data class RubyBox(val base: Float, val ruby: Float, val bare: Boolean, val romaji: Boolean = false, val runsOn: Boolean = false)

/**
 * Where a piece sits in its word: how wide it is, and how far in its text starts. Its reading is centred on its
 * text, or [shift] to the right of that (left where it's negative), to make room for a reading beside it ([RubyFit.line]).
 */
data class RubyPlace(val width: Float, val baseAt: Float, val shift: Float = 0f)

/**
 * A word's pieces placed ([RubyFit.word]), drawn a whole pixel at a time:
 * [widths] are the places' widths rounded one by one, as the word is
 * drawn, and [width] their sum, so a line broken by [width] holds the
 * word as drawn. [overhang] is how far its last reading runs on past it.
 */
data class WordFit(val places: List<RubyPlace>, val overhang: Float) {
    val widths: List<Int> = places.map { it.width.roundToInt() }
    val width: Int = widths.sum()
}

/**
 * A speaker's label placed ([RubyFit.label]): its pieces' [places], how far
 * its first reading hangs into the margin ([lead]), and its [width] less that.
 */
data class LabelFit(val places: List<RubyPlace>, val lead: Int, val width: Int)

/** Whether a piece's furigana or romaji shows, given whether its word's furigana does. */
fun RubyPiece.drawsRuby(showRuby: Boolean) = romaji || (showRuby && ruby != null)

/** A piece measured for [RubyFit], its text [base] and its reading [ruby] wide: a hidden reading takes no room. */
fun RubyPiece.box(base: Int, ruby: Int, showRuby: Boolean) =
    RubyBox(base.toFloat(), if (drawsRuby(showRuby)) ruby.toFloat() else 0f, bare = this.ruby == null && !romaji, romaji = romaji, runsOn = runsOn)

/**
 * How a word's pieces are set. A reading wider than its kanji (たまご over 卵)
 * stays centred on them and, as in print, may overhang a bare kana beside it
 * by up to half a character, or half that kana, whichever is less: the
 * word's own okurigana on either side, or on the right the kana starting the
 * next word, so たまご over 卵が never reads as a reading for が. Whatever is
 * left over becomes space beside the kanji. A hidden reading takes no room.
 * On the left it may also overhang the word before it, by [before] (#1170):
 * じゅう over 中 in 一日中 sits partly over 日, whose reading is hidden,
 * rather than push 中 away from it.
 */
object RubyFit {
    /**
     * The letter spacing the reader sets a story's words, their readings and a speaker's reading in, in sp: Material's
     * body text's, which they were always drawn with. Words are measured with it too, so lines and pages are broken by
     * the width a word is drawn (#1263); measured without it, a full line was drawn up to about 9 dp wider than
     * it was broken for.
     */
    const val LETTER_SPACING = 0.5f

    /**
     * Each piece's place, with text [em] wide a character; [after] is the bare kana starting the next word,
     * and [before] the end of the word before that draws no reading (kana, or a kanji whose reading is hidden).
     * Where the reading before runs [push] over the first kanji, its reading moves right to clear it; [pull] moves
     * the last kanji's reading left ([line], #1217).
     */
    fun places(pieces: List<RubyBox>, em: Float, after: Float = 0f, before: Float = 0f, push: Float? = null, pull: Float = 0f): List<RubyPlace> =
        pieces.mapIndexed { n, piece ->
            if (piece.romaji) {
                val extra = piece.ruby - piece.base
                if (piece.runsOn && n == pieces.lastIndex && after > 0f) {
                    // A word-final っ's romaji says the kana after it too ("ccha" before ちゃ), so it's centred over the
                    // pair, never starting before the っ, and runs on over that kana (#1289).
                    val start = maxOf(0f, (piece.base + after - piece.ruby) / 2)
                    return@mapIndexed RubyPlace(maxOf(piece.base, piece.ruby - after), 0f, start + extra / 2)
                }
                val width = maxOf(piece.base, piece.ruby)
                return@mapIndexed RubyPlace(width, (width - piece.base) / 2)
            }
            // How far the reading runs past its kanji on each side, centred and then moved.
            val half = (piece.ruby - piece.base) / 2
            val shift = when {
                piece.ruby == 0f -> 0f
                n == 0 && push != null && push + half > 0f -> push + half
                n == pieces.lastIndex && pull > 0f -> -pull
                else -> 0f
            }
            val prev = if (n == 0) before else pieces[n - 1].takeIf { it.bare }?.base ?: 0f
            val next = pieces.getOrNull(n + 1)?.let { if (it.bare) it.base else 0f } ?: after
            if (shift == 0f) {
                // As line breaking sets it, to the last bit, so a word drawn as broken is exactly as wide.
                val extra = piece.ruby - piece.base
                if (extra <= 0f) return@mapIndexed RubyPlace(piece.base, 0f)
                val left = minOf(extra / 2, em / 2, prev / 2)
                val right = minOf(extra / 2, em / 2, next / 2)
                return@mapIndexed RubyPlace(piece.base + extra - left - right, extra / 2 - left)
            }
            val out = maxOf(half - shift, 0f)
            val on = maxOf(half + shift, 0f)
            val left = minOf(out, em / 2, prev / 2)
            val right = minOf(on, em / 2, next / 2)
            RubyPlace(piece.base + out - left + on - right, out - left, shift)
        }

    /**
     * A word's [places], with its width rounded a piece at a time as it's drawn.
     * Lines are broken with no [before], so a word drawn with one never moves a line or page.
     */
    fun word(pieces: List<RubyBox>, em: Float, after: Float = 0f, before: Float = 0f, push: Float? = null, pull: Float = 0f): WordFit {
        val places = places(pieces, em, after, before, push, pull)
        val last = pieces.lastOrNull() ?: return WordFit(places, 0f)
        val place = places.last()
        return WordFit(places, (place.baseAt + (last.base + last.ruby) / 2 + place.shift - place.width).coerceAtLeast(0f))
    }

    /** How far the word's last reading runs on past its end. */
    fun overhang(pieces: List<RubyBox>, em: Float, after: Float = 0f): Float = word(pieces, em, after).overhang

    /** What a reading at the end of the word before may overhang of a word starting with [first]: the width of a bare kana (0 for a kanji or romaji). */
    fun after(first: RubyBox?): Float = first?.takeIf { it.bare }?.base ?: 0f

    /**
     * What a reading at the start of the next word may overhang of a word ending with [last], by half (#1170): kana
     * or punctuation whole; a kanji at most half a character, so a reading runs at most a quarter over it and never
     * looks like that kanji's, and only the room its own reading leaves free (#1217: がつ over the end of 二, beside
     * はつか over 二十日); 0 for romaji or a reading as wide as its kanji.
     */
    fun before(last: RubyBox?, em: Float): Float = when {
        last == null || last.romaji -> 0f
        last.bare -> last.base
        else -> minOf(last.base - last.ruby, em / 2).coerceAtLeast(0f)
    }

    /**
     * How each word of a line is drawn ([word]'s `after`, `before`, `push` and `pull`), from its pieces, with [end]
     * the `after` its last word was broken with. Only the drawing changes: a word comes out as wide as the line
     * breaking took it or narrower, and its last reading runs no further, so no line or page moves.
     *
     * On top of what [word] does alone, a reading may overhang a kanji with its reading hidden after it, as it does
     * one before it ([before]: a quarter of a character at most). Where two words' readings meet, as a number read a
     * piece at a time (#1217), they make room for each other rather than push the kanji apart: the second moves right,
     * then the first left, each a quarter of a character at most, into room nothing else uses (kana, a hidden reading,
     * the room a narrower reading leaves, or the [room] the line leaves free past its end), and the first may run a
     * quarter over the second's kanji. So じゅっぷん sits over 十分 in 五十分の, and がつ over the end of 二 in 十月二十日.
     */
    fun line(words: List<List<RubyBox>>, em: Float, end: Float, room: Float = 0f): List<RubySides> {
        fun reads(piece: RubyBox?) = piece != null && !piece.romaji && piece.ruby > 0f
        var push: Float? = null
        return words.mapIndexed { i, pieces ->
            val before = if (i == 0) 0f else before(words[i - 1].lastOrNull(), em)
            val next = words.getOrNull(i + 1)
            val first = next?.firstOrNull()
            val last = pieces.lastOrNull()
            var pull = 0f
            var pushes: Float? = null
            val after = when {
                // Moved by the reading before, the last word's may run into the room past the line's end.
                next == null -> if (push != null) maxOf(end, 2 * room.coerceAtLeast(0f)) else end
                first == null -> 0f
                first.bare || first.romaji -> after(first)
                !reads(first) -> before(first, em)
                !reads(last) -> 0f
                else -> {
                    // How far each reading runs past its kanji, and what each may move: the next one right, this one left.
                    val ours = (last!!.ruby - last.base) / 2
                    val theirs = (first.ruby - first.base) / 2
                    val beyond = when {
                        next.size > 1 -> after(next[1])
                        i + 2 == words.size -> 2 * room.coerceAtLeast(0f)
                        else -> words[i + 2].firstOrNull()?.takeIf { it.ruby == 0f }?.let { before(it, em) } ?: 0f
                    }
                    val right = (minOf(em / 2, beyond / 2) - maxOf(theirs, 0f)).coerceIn(0f, em / 4)
                    val behind = if (pieces.size > 1) pieces[pieces.size - 2].takeIf { it.bare }?.base ?: 0f else before
                    val moved = pieces.size == 1 && push != null && push!! + ours > 0f
                    val left = if (moved) 0f else (minOf(em / 2, behind / 2) - maxOf(ours, 0f)).coerceIn(0f, em / 4)
                    val need = maxOf(ours + theirs, 0f)
                    val theyMove = minOf(right, need)
                    pull = minOf(left, need - theyMove)
                    // What's left over is space between the kanji, and this reading runs at most a quarter over the next one's.
                    val over = minOf(if (need > 0f) theyMove - theirs else ours, em / 4)
                    pushes = over
                    // Where they meet, the whole quarter, so a reading drawn a pixel wider than measured still fits.
                    2 * (if (need - theyMove - pull > 0f) over else em / 4).coerceAtLeast(0f)
                }
            }
            val sides = RubySides(after, before, push, pull)
            push = pushes
            sides
        }
    }

    /**
     * A speaker's label set as a word is ([places]: おんな over 女 runs over the の), but its first reading may hang
     * before it, into the margin, so names start level whatever is over them (店長 under てんちょう isn't pushed in).
     */
    fun label(pieces: List<RubyBox>, em: Float): LabelFit {
        val fit = word(pieces, em)
        val lead = fit.places.firstOrNull()?.baseAt?.roundToInt() ?: 0
        return LabelFit(fit.places, lead, fit.width - lead)
    }
}

/**
 * How a word is drawn on its line ([RubyFit.line]): what its readings may overhang of the words either side, how far
 * the reading before runs over its first kanji ([push], null where no reading meets it), which moves that kanji's
 * reading right to clear it, and how far its last reading moves left ([pull]).
 */
data class RubySides(val after: Float, val before: Float, val push: Float?, val pull: Float)

/** The words of paragraph [paragraph] that make up one line. */
data class TextLine(val paragraph: Int, val words: IntRange)

/**
 * A paragraph's lines, by word index, as [HorizontalText.spoken] breaks it.
 * With its speaker's name [above] the quote, [lines] starts with an empty
 * line, the name's own, so pages count it.
 */
data class SpokenLines(val lines: List<IntRange>, val above: Boolean)

/** A paragraph's lines a sentence at a time, as [HorizontalText.sentenceLines] breaks it; the first sentence's start with the name's empty line when it's [above]. */
data class SentenceLines(val sentences: List<List<IntRange>>, val above: Boolean)

/** Line and page breaking for horizontal text, with the same rules as [VerticalText]. */
object HorizontalText {
    /**
     * Breaks a paragraph's [words] into lines no wider than [maxWidth]. Closing
     * punctuation that doesn't fit hangs past the end (as in print), by up to
     * [hang], while its ink stays within the [margin] there is beyond
     * [maxWidth] ([Kinsoku.inkShare]), so it never leaves the screen and no
     * word moves down for it (#1281); not where the next word can't start a
     * line either, as 」 after 。. Where it can't, rather
     * than start a line with closing punctuation or end one with an opening
     * bracket, the words before the break move down too, as long as some of
     * the line stays behind and the next one still fits. A word wider than a
     * line gets a line of its own.
     * When no word can move down, closing punctuation hangs up to [hang]
     * past the end even beyond the margin, so 「いらっしゃいませ！」 never
     * leaves its 」 alone on the next line.
     * The first line starts [indent] in, and the rest [wrapIndent] in.
     */
    fun lines(words: List<FlowWord>, maxWidth: Float, indent: Float = 0f, wrapIndent: Float = 0f, hang: Float = 0f, margin: Float = 0f): List<IntRange> {
        val starts = ArrayList<Int>()
        var x = 0f
        words.forEachIndexed { k, word ->
            val width = maxWidth - if (starts.size <= 1) indent else wrapIndent
            // A reading running on past a word before a closing mark runs over the mark, wherever that is set.
            val overhang = if (words.getOrNull(k + 1)?.let { Kinsoku.mayHang(it.text) } == true) 0f else word.overhang
            if (k == 0) {
                starts += 0
            } else if (x + word.width + overhang > width) {
                val hangs = Kinsoku.mayHang(word.text) && x + word.width <= width + hang
                // Only where the line may end after it: a 」 or っ that follows would pull it down again, or be left alone.
                val ends = words.getOrNull(k + 1)?.let { !it.glued && Kinsoku.mayBreak(word.text, it.text) } != false
                if (hangs && ends && x + word.width * Kinsoku.inkShare(word.text) <= width + margin) {
                    x += word.width
                    return@forEachIndexed
                }
                fun bad(i: Int) = words[i].glued || !Kinsoku.mayBreak(words[i - 1].text, words[i].text)
                val lineStart = starts.last()
                var start = k
                while (start > lineStart + 1 && bad(start)) start--
                if (bad(start)) start = k
                // Carrying words down mustn't overflow the next line either.
                fun carried() = (start until k).sumOf { words[it].width.toDouble() }.toFloat()
                if (carried() + word.width + overhang > maxWidth - wrapIndent) start = k
                if (start == k && hangs) {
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

    /** Pages of this many lines or fewer are large text's, where a page's leftover room is worth filling (#955); normal pages break between paragraphs only. */
    const val LARGE_TEXT_LINES = 8

    /** The fewest characters a wrapped line of a quote holds beside its speaker's name, else the name goes above it. */
    const val MIN_QUOTE = 5

    /**
     * Breaks a line of dialogue whose speaker's name takes [column] of the
     * first line, in text [em] wide a character. As a script prints it, the
     * quote starts beside the name and wrapped lines carry on a character
     * further in. When that leaves a wrapped line under [MIN_QUOTE]
     * characters (large text on a narrow phone), or breaks badly (a line
     * ending in 「, a word past the margin, a note's marker alone on a
     * line, #656, or a wrapped line starting with closing punctuation, a small
     * kana or ー, as 」 does when it can't hang after a hanging ！, #972)
     * where the full width wouldn't, the name goes on a line of
     * its own above the quote instead ([SpokenLines.above]), and the quote
     * starts at the margin. So does a name [Speech.nameAbove] puts there,
     * however much room is left (#1184). Narration (a [column] of 0) is simply
     * [scriptLines]. [margin] is [lines]'.
     */
    fun spoken(words: List<FlowWord>, maxWidth: Float, column: Float, em: Float, margin: Float = 0f): SpokenLines {
        if (column <= 0f || words.isEmpty()) return SpokenLines(scriptLines(words, maxWidth, 0f, em, margin), above = false)
        val hang = em
        val room = !Speech.nameAbove(column, maxWidth) && maxWidth - column - em >= MIN_QUOTE * em
        val beside = if (room) scriptLines(words, maxWidth, column, em, margin) else null
        if (beside != null && !breaksBadly(words, beside, maxWidth, column, column + em, hang)) return SpokenLines(beside, above = false)
        val above = lines(words, maxWidth, wrapIndent = em, hang = hang, margin = margin)
        return if (beside == null || !breaksBadly(words, above, maxWidth, 0f, em, hang)) SpokenLines(listOf(0 until 0) + above, above = true)
        else SpokenLines(beside, above = false)
    }

    /**
     * Whether [lines] end one with an opening bracket, run a word past the margin (beyond what
     * closing punctuation may [hang]), or start one with a glued word (a note's marker on its own)
     * or with closing punctuation.
     */
    private fun breaksBadly(words: List<FlowWord>, lines: List<IntRange>, maxWidth: Float, indent: Float, wrapIndent: Float, hang: Float): Boolean =
        lines.withIndex().any { (n, line) ->
            val last = words[line.last]
            val width = line.sumOf { words[it].width.toDouble() }.toFloat() + last.overhang
            val room = maxWidth - (if (n == 0) indent else wrapIndent) + if (Kinsoku.mayHang(last.text)) hang else 0f
            (n < lines.size - 1 && last.text.takeLast(1) in Kinsoku.OPENING) || width > room + 0.5f ||
                (n > 0 && (words[line.first].glued || !Kinsoku.mayBreak("", words[line.first].text)))
        }

    /**
     * [lines] as a script prints a paragraph: a spoken one starts [column]
     * in, past its speaker's name, and its quote wraps a character ([em])
     * further in; narration has no column. Closing punctuation hangs up to a
     * character past the end, as [lines] says.
     */
    fun scriptLines(words: List<FlowWord>, maxWidth: Float, column: Float, em: Float, margin: Float = 0f): List<IntRange> =
        lines(words, maxWidth, indent = column, wrapIndent = if (column > 0f) column + em else 0f, hang = em, margin = margin)

    /**
     * [spoken], with each of the paragraph's [sentences] (ranges of [words])
     * starting a line of its own, for a page with its English under each
     * sentence (#843). A word past the sentences (a note's marker) ends the
     * last one. The first sentence is set as [spoken] sets it; the rest
     * start where its wrapped lines do, so a quote's later sentences stay in
     * line after its speaker's name. Each sentence's lines, by word index
     * in [words], and whether the name is set above them.
     */
    fun sentenceLines(words: List<FlowWord>, sentences: List<IntRange>, maxWidth: Float, column: Float, em: Float, margin: Float = 0f): SentenceLines {
        if (sentences.isEmpty()) return spoken(words, maxWidth, column, em, margin).let { SentenceLines(listOf(it.lines), it.above) }
        val ranges = sentences.mapIndexed { k, s -> if (k == sentences.size - 1) s.first until words.size else s }
        var indent = 0f
        var above = false
        val all = ranges.mapIndexed { k, range ->
            val part = words.subList(range.first, range.last + 1)
            val lines = if (k == 0) {
                spoken(part, maxWidth, column, em, margin).let { first ->
                    above = first.above
                    indent = if (column <= 0f) 0f else (if (above) 0f else column) + em
                    first.lines
                }
            } else {
                lines(part, maxWidth, indent = indent, wrapIndent = indent, hang = em, margin = margin)
            }
            lines.map { r -> if (r.isEmpty()) r else (r.first + range.first)..(r.last + range.first) }
        }
        return SentenceLines(all, above)
    }

    /**
     * Fills pages [pageHeight] tall with blocks: each paragraph's sentences,
     * each [heights] tall (its lines and the English under it), with [gap]
     * between paragraphs on the same page. Pages break only between blocks,
     * so a sentence never leaves its English behind; a block taller than a
     * page has a page of its own. Each page lists its blocks as (paragraph,
     * sentence).
     */
    fun blockPages(heights: List<List<Float>>, gap: Float, pageHeight: Float): List<List<Pair<Int, Int>>> {
        val pages = ArrayList<List<Pair<Int, Int>>>()
        var page = ArrayList<Pair<Int, Int>>()
        var y = 0f
        heights.forEachIndexed { p, blocks ->
            blocks.forEachIndexed { s, h ->
                val space = if (page.isEmpty()) 0f else if (s == 0) gap else 0f
                if (page.isNotEmpty() && y + space + h > pageHeight) {
                    pages += page
                    page = ArrayList()
                    y = 0f
                } else {
                    y += space
                }
                page += p to s
                y += h
            }
        }
        if (page.isNotEmpty()) pages += page
        return pages
    }

    /**
     * Fills pages [pageHeight] tall with the [paragraphs]' lines, each
     * [lineHeight] tall, with [gap] between paragraphs on the same page.
     * Pages break between paragraphs: one that doesn't fit what's left of a
     * page starts the next, unless at least [Kinsoku.MIN_HEAD] of its lines
     * fit there, on a page of at most [LARGE_TEXT_LINES] lines, and what carries over isn't a stub, when it runs on (#955: at large text a page holds few
     * lines, and leaving the rest empty doubled the page turns). A paragraph
     * taller than a page runs on too, and breaks where [Kinsoku.pageStarts]
     * says, from the lines' text in [words]. Every page holds at least one line. A paragraph's empty first
     * line is its speaker's name above the quote ([spoken]), and stays with it.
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
            val texts = { lines.map { r -> r.joinToString("") { words[p][it].text } } }
            var starts = if (lines.size <= perPage) listOf(0) else Kinsoku.pageStarts(texts(), perPage)
            if (page.isNotEmpty()) {
                if (y + gap + lines.size * lineHeight <= pageHeight) {
                    y += gap
                } else {
                    // What's left of the page takes the paragraph's first lines when enough fit (large text, #955),
                    // else it starts the next page.
                    val room = ((pageHeight - y - gap) / lineHeight).toInt()
                    val head = if (perPage <= LARGE_TEXT_LINES && room >= Kinsoku.MIN_HEAD) Kinsoku.headBreak(texts(), room) else null
                    if (head != null) {
                        y += gap
                        starts = listOf(0, head) + (if (lines.size - head <= perPage) emptyList() else Kinsoku.pageStarts(texts().drop(head), perPage).drop(1).map { it + head })
                    } else {
                        turn()
                    }
                }
            }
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
