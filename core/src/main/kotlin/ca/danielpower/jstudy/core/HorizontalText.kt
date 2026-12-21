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
 * (kana, punctuation), so a reading beside it may overhang it. [romaji] may
 * overhang only what draws no reading, and keeps clear of any reading beside
 * it ([RubyFit.GAP]); [tight] is its width set with [RubyFit.TIGHT_SPACING],
 * or 0 where it isn't measured that way, so it's never tightened. A [runsOn]
 * っ's romaji runs on over the kana it doubles ([RubyPiece.runsOn]). A [kanji] piece's text is kanji, whatever is
 * drawn over it.
 */
data class RubyBox(
    val base: Float, val ruby: Float, val bare: Boolean, val romaji: Boolean = false, val runsOn: Boolean = false, val tight: Float = 0f,
    val kanji: Boolean = false,
)

/**
 * Where a piece sits in its word: how wide it is, and how far in its text starts. Its reading is centred on its
 * text, or [shift] to the right of that (left where it's negative), to make room for a reading beside it ([RubyFit.line]).
 * A [tight] reading is romaji drawn with [RubyFit.TIGHT_SPACING], [RubyBox.tight] wide.
 */
data class RubyPlace(val width: Float, val baseAt: Float, val shift: Float = 0f, val tight: Boolean = false)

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
fun RubyPiece.box(base: Int, ruby: Int, showRuby: Boolean, tight: Int = 0) =
    RubyBox(
        base.toFloat(), if (drawsRuby(showRuby)) ruby.toFloat() else 0f, bare = this.ruby == null && !romaji, romaji = romaji, runsOn = runsOn,
        tight = if (romaji) tight.toFloat() else 0f, kanji = this.base.any(Kanjis::isKanji),
    )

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
 *
 * Romaji does the same (#1301): "tamago" over 卵 overhangs the kana either
 * side rather than open space round 卵 that reads as a word space. It
 * overhangs only what draws no reading (kana, punctuation, a kanji whose
 * reading is hidden), never a kanji's furigana or another romaji, and keeps
 * [GAP] clear of any reading beside it, so a reading never runs into the next
 * word's. Only where that can't cover it is it set [TIGHT_SPACING], and only
 * then does the space beside the kanji open.
 */
object RubyFit {
    /**
     * The letter spacing the reader sets a story's words, their readings and a speaker's reading in, in sp: Material's
     * body text's, which they were always drawn with. Words are measured with it too, so lines and pages are broken by
     * the width a word is drawn (#1263); measured without it, a full line was drawn up to about 9 dp wider than
     * it was broken for.
     */
    const val LETTER_SPACING = 0.5f

    /** The letter spacing, in sp, of romaji too wide for its text to fit by overhanging alone: a little tighter than [LETTER_SPACING]. */
    const val TIGHT_SPACING = -0.25f

    /** The least room romaji keeps from a reading beside it, in ems of the text: about a word space in the romaji. */
    const val GAP = 0.125f

    /**
     * Each piece's place, with text [em] wide a character; [after] is the bare kana starting the next word,
     * and [before] the end of the word before that draws no reading (kana, or a kanji whose reading is hidden).
     * Where the reading before runs [push] over the first kanji, its reading moves right to clear it; [pull] moves
     * the last kanji's reading left ([line], #1217). The last reading keeps [clear] from the next word's reading.
     * A word ending its line has a [limit], how far from its start its last reading may reach: romaji there may sit
     * off its text's centre to close the space before it ([lean]).
     */
    fun places(
        pieces: List<RubyBox>, em: Float, after: Float = 0f, before: Float = 0f, push: Float? = null, pull: Float = 0f, clear: Float = 0f,
        limit: Float? = null,
    ): List<RubyPlace> {
        var x = 0f
        return pieces.mapIndexed { n, piece ->
            val prev = if (n == 0) before else pieces[n - 1].takeIf { it.bare }?.base ?: 0f
            val keep = if (n == pieces.lastIndex) clear else 0f
            // A reading kept clear of the next word's overhangs nothing of it.
            val next = pieces.getOrNull(n + 1)?.let { if (it.bare) it.base else 0f } ?: if (keep > 0f) 0f else after
            if (piece.romaji) {
                val extra = piece.ruby - piece.base
                if (piece.runsOn && n == pieces.lastIndex && after > 0f) {
                    // A word-final っ's romaji says the kana after it too ("ccha" before ちゃ), so it's centred over the
                    // pair, never starting before the っ, and runs on over that kana (#1289): that kana's own sound, so
                    // it takes all of it, not half less the gap.
                    val start = maxOf(0f, (piece.base + after - piece.ruby) / 2)
                    return@mapIndexed RubyPlace(maxOf(piece.base, piece.ruby - after), 0f, start + extra / 2)
                }
                if (n == pieces.lastIndex && limit != null) {
                    // Ending its line, as wide as it is (loose) where that closes the space before it and reaches no
                    // further than the line has room for, else tight.
                    val loose = lean(piece.base, piece.ruby, em, prev)
                    val fits = loose.baseAt <= 0f && x + loose.baseAt + (piece.base + piece.ruby) / 2 + loose.shift <= limit
                    val tight = piece.tight > 0f && piece.tight < piece.ruby && !fits
                    return@mapIndexed (if (tight) lean(piece.base, piece.tight, em, prev).copy(tight = true) else loose).also { x += it.width }
                }
                val loose = romaji(piece.base, piece.ruby, em, prev, next, keep)
                val tight = piece.tight > 0f && piece.tight < piece.ruby && loose.width > piece.base
                return@mapIndexed romaji(piece.base, if (tight) piece.tight else piece.ruby, em, prev, next, keep).copy(tight = tight).also { x += it.width }
            }
            // How far the reading runs past its kanji on each side, centred and then moved.
            val half = (piece.ruby - piece.base) / 2
            val shift = when {
                piece.ruby == 0f -> 0f
                n == 0 && push != null && push + half > 0f -> push + half
                n == pieces.lastIndex && pull > 0f -> -pull
                else -> 0f
            }
            val place = if (shift == 0f) {
                // As line breaking sets it, to the last bit, so a word drawn as broken is exactly as wide.
                val extra = piece.ruby - piece.base
                if (extra <= 0f) RubyPlace(piece.base, 0f) else {
                    val left = minOf(extra / 2, em / 2, prev / 2)
                    val right = minOf(extra / 2, em / 2, next / 2)
                    RubyPlace(piece.base + extra - left - right, extra / 2 - left)
                }
            } else {
                val out = maxOf(half - shift, 0f)
                val on = maxOf(half + shift, 0f)
                val left = minOf(out, em / 2, prev / 2)
                val right = minOf(on, em / 2, next / 2)
                RubyPlace(piece.base + out - left + on - right, out - left, shift)
            }
            if (keep <= 0f || piece.ruby == 0f) return@mapIndexed place.also { x += it.width }
            // Room to keep before romaji starting the next word.
            val spare = place.width - (place.baseAt + (piece.base + piece.ruby) / 2 + place.shift)
            (if (spare >= keep) place else place.copy(width = place.width + keep - spare)).also { x += it.width }
        }
    }

    /**
     * Romaji [ruby] wide over text [base] wide, centred on it: it may overhang [prev] and [next], the bare text either
     * side, by up to half of each less [GAP] (a reading from the far side may take the other half) and at most half a
     * character, and keeps [keep] clear past its end. Whatever's left over is space beside the text.
     */
    private fun romaji(base: Float, ruby: Float, em: Float, prev: Float, next: Float, keep: Float): RubyPlace {
        val half = (ruby - base) / 2
        val left = minOf(0f, -half + reach(prev, em))
        val right = maxOf(base, base + half - reach(next, em) + keep)
        return RubyPlace(right - left, 0f - left)
    }

    /**
     * Romaji [ruby] wide over text [base] wide at the end of a line, with nothing after it on the line: it overhangs
     * [prev] as [romaji] does, then any space still left before the text closes up, the romaji staying where it was
     * and the text moving left under it, a quarter of a character at most (#1310). The word ends with its text, and
     * the romaji runs on past it, into the room the line was broken with for it.
     */
    private fun lean(base: Float, ruby: Float, em: Float, prev: Float): RubyPlace {
        val space = maxOf((ruby - base) / 2 - reach(prev, em), 0f)
        val shift = minOf(space, em / 4)
        return RubyPlace(base + space - shift, space - shift, shift)
    }

    /** How far romaji may overhang bare text [room] wide beside it. */
    private fun reach(room: Float, em: Float) = if (room <= 0f) 0f else minOf(em / 2, room / 2 - em * GAP).coerceAtLeast(0f)

    /**
     * A word's [places], with its width rounded a piece at a time as it's drawn.
     * Lines are broken with no [before], so a word drawn with one never moves a line or page.
     */
    fun word(
        pieces: List<RubyBox>, em: Float, after: Float = 0f, before: Float = 0f, push: Float? = null, pull: Float = 0f, clear: Float = 0f,
        limit: Float? = null,
    ): WordFit {
        val places = places(pieces, em, after, before, push, pull, clear, limit)
        val last = pieces.lastOrNull() ?: return WordFit(places, 0f)
        val place = places.last()
        val ruby = if (place.tight) last.tight else last.ruby
        val overhang = (place.baseAt + (last.base + ruby) / 2 + place.shift - place.width).coerceAtLeast(0f)
        // Romaji set tight here may be drawn loose, with more room before it on its line, running on as far as that
        // reaches: lines are broken for it.
        val loose = (last.ruby - last.base) / 2
        val reserve = if (place.tight && clear <= 0f && loose <= reach(after, em) - clear) loose else 0f
        return WordFit(places, maxOf(overhang, reserve))
    }

    /**
     * Each of a paragraph's [words] as line breaking measures it: its last reading may overhang the bare kana
     * starting the next word ([after]) and keeps clear of the next word's reading ([clear]).
     */
    fun flow(words: List<List<RubyBox>>, em: Float): List<WordFit> = words.mapIndexed { i, pieces ->
        val first = words.getOrNull(i + 1)?.firstOrNull()
        word(pieces, em, after(first), clear = clear(pieces.lastOrNull(), first, em))
    }

    /**
     * How far a word ending with [last] keeps its reading from the reading of a word starting with [first], where
     * either is romaji (#1301): [GAP], less the room [first]'s reading leaves free before it, so two words' romaji
     * never touch and read as one. Where that's negative and [last] is romaji, it's how far that romaji may run
     * into the room: "tamago" over 卵 runs a little over だ, whose "da" is narrower, as furigana runs over a kanji
     * whose reading is narrower ([before]), a quarter of a character at most. Furigana beside furigana is [line]'s
     * to space, as it was.
     */
    fun clear(last: RubyBox?, first: RubyBox?, em: Float): Float {
        if (last == null || first == null || !(last.romaji || first.romaji) || last.ruby <= 0f || first.ruby <= 0f) return 0f
        val keep = em * GAP - maxOf(first.base - first.ruby, 0f) / 2
        return if (last.romaji && !last.runsOn) maxOf(keep, -em / 4) else keep.coerceAtLeast(0f)
    }

    /** How far the word's last reading runs on past its end. */
    fun overhang(pieces: List<RubyBox>, em: Float, after: Float = 0f, clear: Float = 0f): Float = word(pieces, em, after, clear = clear).overhang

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
     * Romaji keeps [clear] from the reading of the next word, as it was broken, and overhangs the word before only
     * where that draws no reading (#1301). Starting the line, it may overhang the [lead] before it, the page's margin,
     * as it would a kana that wide, so it doesn't indent its kanji. The line's last word keeps nothing from the next
     * line's reading, and its romaji may sit off its kanji's centre to close the space before it, reaching no further
     * from the word's start than [limit] (#1310): null where something follows it on the line, a note's marker.
     * An [open] line's first and last words are the English around a run of Japanese ([run]): with nothing drawn over
     * it, a reading may run a whole character over it and move half of one into it, rather than a quarter.
     */
    fun line(
        words: List<List<RubyBox>>, em: Float, end: Float, room: Float = 0f, lead: Float = 0f, limit: Float? = null, open: Boolean = false,
    ): List<RubySides> {
        fun reads(piece: RubyBox?) = piece != null && !piece.romaji && piece.ruby > 0f
        var push: Float? = null
        return words.mapIndexed { i, pieces ->
            val prior = words.getOrNull(i - 1)?.lastOrNull()
            val romaji = pieces.firstOrNull()?.romaji == true
            val before = when {
                prior == null -> if (romaji) lead else 0f
                // Romaji may run into the room a narrower reading before it leaves, keeping the gap from it (clear).
                romaji && prior.ruby > 0f -> 2 * minOf(maxOf(prior.base - prior.ruby, 0f) / 2, em / 4 + em * GAP)
                else -> before(prior, em)
            }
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
                // Romaji isn't drawn over a hidden reading it wasn't broken with, so it's never set looser than measured.
                !reads(first) -> if (last?.romaji == true) 0f else before(first, em)
                !reads(last) -> {
                    // Among English, the next reading moves right into it where what it may overhang of this word
                    // ([before]) isn't room enough: a lesson's readings are wider beside their text than a story's.
                    if (open && last != null && !last.romaji) {
                        val theirs = (first.ruby - first.base) / 2
                        val need = theirs - minOf(theirs, em / 2, before(last, em) / 2)
                        val moves = minOf(right(next, i, first, em, room, open, words), need)
                        if (moves > 0f) pushes = moves - theirs
                    }
                    0f
                }
                else -> {
                    // How far each reading runs past its kanji, and what each may move: the next one right, this one left.
                    val ours = (last!!.ruby - last.base) / 2
                    val theirs = (first.ruby - first.base) / 2
                    val right = right(next, i, first, em, room, open, words)
                    val behind = if (pieces.size > 1) pieces[pieces.size - 2].takeIf { it.bare }?.base ?: 0f else before
                    val moved = pieces.size == 1 && push != null && push!! + ours > 0f
                    val near = if (open && pieces.size == 1 && i == 1) em else em / 2
                    val left = if (moved) 0f else (minOf(near, behind / 2) - maxOf(ours, 0f)).coerceIn(0f, near / 2)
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
            val clear = if (next == null) 0f else clear(last, first, em)
            val sides = RubySides(after, before, push, pull, clear, if (next == null) limit else null)
            push = pushes
            sides
        }
    }

    /**
     * How far word [i]'s [next] word, starting with [first], may move its reading right ([line]), so that it runs at most
     * half of the room after it, and half a character, past its kanji, moving a quarter of a character at most. Into the
     * English after an [open] line's run, it may run a whole character past and move half of one.
     */
    private fun right(next: List<RubyBox>, i: Int, first: RubyBox, em: Float, room: Float, open: Boolean, words: List<List<RubyBox>>): Float {
        val beyond = when {
            next.size > 1 -> after(next[1])
            i + 2 == words.size -> 2 * room.coerceAtLeast(0f)
            else -> words[i + 2].firstOrNull()?.takeIf { it.ruby == 0f }?.let { before(it, em) } ?: 0f
        }
        val far = if (open && next.size == 1 && i + 2 == words.lastIndex) em else em / 2
        return (minOf(far, beyond / 2) - maxOf((first.ruby - first.base) / 2, 0f)).coerceIn(0f, far / 2)
    }

    /**
     * Each of [words] as [line] sets them, for a run of Japanese among English, as in a lesson's summary or a note
     * (#1511): where two words' readings meet, they make room for each other as in a story, so ちゅう over 中 moves
     * right rather than spread 仕事中 apart. The English either side counts as a kana [before] or [after] wide (0
     * where there's none), which the run's readings may overhang (#1170) and, as nothing is drawn over it, run a
     * whole character over: lessons and notes set their readings larger beside their text than a story does, so
     * れんしゅう and ちゅう need more room past 練習中 than a story's quarter of a character. Its words are then placed
     * with [amongEnglish], at twice [em], which lets the run's ends overhang the English that far.
     */
    fun run(words: List<List<RubyBox>>, em: Float, before: Float = 0f, after: Float = 0f): List<RubySides> {
        val english = before > 0f || after > 0f
        val sides = line(listOf(listOf(RubyBox(before, 0f, bare = true))) + words + listOf(listOf(RubyBox(after, 0f, bare = true))), em, end = 0f, open = english)
            .subList(1, words.size + 1)
        if (!english || !parts(words, em, sides)) return sides
        val joined = joined(words, em, before, after)
        return sides.mapIndexed { i, s -> s.copy(places = joined[i]) }
    }

    /**
     * Whether [sides], as [amongEnglish] places [words], leave space between two words' kanji where they meet: a
     * word split in two, as 練習 and 中 (#1692). A lesson sets its readings at the reader's size over smaller prose,
     * so れんしゅうちゅう can be twice as wide as 練習中, more than [line]'s quarter and half characters can make room for.
     */
    private fun parts(words: List<List<RubyBox>>, em: Float, sides: List<RubySides>): Boolean {
        val places = words.zip(sides) { pieces, s -> amongEnglish(pieces, em, s).places }
        return words.indices.drop(1).any { i ->
            val last = words[i - 1].lastOrNull()
            val first = words[i].firstOrNull()
            val left = places[i - 1].lastOrNull()
            val right = places[i].firstOrNull()
            last != null && first != null && left != null && right != null && last.kanji && first.kanji &&
                (last.ruby > 0f || first.ruby > 0f) && left.width - left.baseAt - last.base + right.baseAt > em * 0.01f
        }
    }

    /**
     * Each of [words]' pieces placed so no two words' kanji part (#1692), for a run among English that [line] would
     * split. Readings side by side (a cluster: no bare kana or hidden reading between them) are set as one row, each as
     * near the middle of its kanji as the others let it, never over each other, with romaji [GAP] clear of any reading
     * beside it. The row may run over the English either side by half of [before] or [after], as [run]'s readings may,
     * over a bare kana by half of it, and over a kanji whose reading is hidden by a quarter of a character, as in a
     * story ([RubyFit.before]). Where it's still wider, the space goes at the cluster's ends, never between its kanji,
     * and not beside a hidden reading where the other end can take it, so 仕事中 stays whole, nor before English
     * where the run starts or ends a line and the margin can take it: the run is never wider
     * than line breaking measured it, each reading at most as wide as its word.
     */
    private fun joined(words: List<List<RubyBox>>, em: Float, before: Float, after: Float): List<List<RubyPlace>> {
        val pieces = words.flatten()
        val reads = pieces.map { it.ruby > 0f }
        fun gap(a: RubyBox, b: RubyBox) = if (a.romaji || b.romaji) em * GAP else 0f
        // How far a reading may run over what's beside it, outside its cluster: [k] is that piece, or -1 and
        // pieces.size for the English.
        fun room(k: Int, reading: RubyBox, english: Float): Float {
            val beside = pieces.getOrNull(k) ?: return english / 2
            val half = if (beside.bare) beside.base / 2 else minOf(beside.base, em / 2) / 2
            return (if (reading.romaji) half - em * GAP else half).coerceAtLeast(0f)
        }
        val clusters = buildList {
            var k = 0
            while (k < pieces.size) {
                if (!reads[k]) { k++; continue }
                val from = k
                while (k + 1 < pieces.size && reads[k + 1]) k++
                add(from..k)
                k++
            }
        }
        val padLeft = FloatArray(pieces.size)
        val padRight = FloatArray(pieces.size)
        val lows = HashMap<Int, Float>()
        val highs = HashMap<Int, Float>()
        for (c in clusters) {
            val kanji = c.sumOf { pieces[it].base.toDouble() }.toFloat()
            val row = c.sumOf { pieces[it].ruby.toDouble() }.toFloat() + (c.first until c.last).sumOf { gap(pieces[it], pieces[it + 1]).toDouble() }.toFloat()
            val left = room(c.first - 1, pieces[c.first], before)
            val right = room(c.last + 1, pieces[c.last], after)
            val short = (row - kanji - left - right).coerceAtLeast(0f)
            val hiddenLeft = pieces.getOrNull(c.first - 1)?.let { !it.bare } == true
            val hiddenRight = pieces.getOrNull(c.last + 1)?.let { !it.bare } == true
            // Starting or ending a line, the room goes at the margin, as a story's word there is indented, rather than
            // before the English, where it reads as a space before a comma.
            val lineStart = c.first == 0 && before <= 0f
            val lineEnd = c.last == pieces.lastIndex && after <= 0f
            padLeft[c.first] = when {
                hiddenLeft && !hiddenRight -> 0f
                hiddenRight && !hiddenLeft -> short
                lineStart && !lineEnd -> short
                lineEnd && !lineStart -> 0f
                else -> short / 2
            }
            padRight[c.last] = short - padLeft[c.first]
            lows[c.first] = left
            highs[c.last] = right
        }
        // Where each piece's kanji starts along the run.
        val starts = FloatArray(pieces.size)
        var x = 0f
        for (k in pieces.indices) {
            starts[k] = x + padLeft[k]
            x += padLeft[k] + pieces[k].base + padRight[k]
        }
        val shifts = FloatArray(pieces.size)
        for (c in clusters) {
            val ks = c.toList()
            // Each reading's start as the row packs them, before it's moved: y = where it starts less what comes before it.
            val packed = FloatArray(ks.size)
            for (j in 1 until ks.size) packed[j] = packed[j - 1] + pieces[ks[j - 1]].ruby + gap(pieces[ks[j - 1]], pieces[ks[j]])
            val width = packed.last() + pieces[ks.last()].ruby
            val ideal = DoubleArray(ks.size) { j -> (starts[ks[j]] + (pieces[ks[j]].base - pieces[ks[j]].ruby) / 2 - packed[j]).toDouble() }
            // Closest to the middles that keeps them in order (pool adjacent violators), then inside the room.
            val values = ArrayList<Double>()
            val counts = ArrayList<Int>()
            for (v in ideal) {
                values += v
                counts += 1
                while (values.size > 1 && values[values.size - 2] > values.last()) {
                    val n = counts.removeAt(counts.lastIndex)
                    val v2 = values.removeAt(values.lastIndex)
                    val n1 = counts.last()
                    values[values.lastIndex] = (values.last() * n1 + v2 * n) / (n1 + n)
                    counts[counts.lastIndex] = n1 + n
                }
            }
            val low = starts[c.first] - padLeft[c.first] - lows.getValue(c.first)
            val high = starts[c.last] + pieces[c.last].base + padRight[c.last] + highs.getValue(c.last) - width
            var j = 0
            for ((v, n) in values.zip(counts)) repeat(n) {
                val y = v.toFloat().coerceIn(low, maxOf(low, high))
                val k = ks[j]
                shifts[k] = y + packed[j] - starts[k] - (pieces[k].base - pieces[k].ruby) / 2
                j++
            }
        }
        var k = 0
        return words.map { word ->
            word.map {
                val place = RubyPlace(padLeft[k] + it.base + padRight[k], padLeft[k], shifts[k])
                k++
                place
            }
        }
    }

    /**
     * A run of Japanese among English ready to draw: each of [words] set as [run] sets it, with [before] and [after]
     * of English either side, and placed. [em] is the width of a character of the text.
     */
    fun amongEnglish(words: List<List<RubyBox>>, em: Float, before: Float, after: Float): List<WordFit> =
        words.zip(run(words, em, before, after)) { pieces, sides -> amongEnglish(pieces, em, sides) }

    /** One word of a run among English, placed on the [sides] that [run] gave it, [em] still the text's own width. */
    fun amongEnglish(pieces: List<RubyBox>, em: Float, sides: RubySides): WordFit {
        val places = sides.places ?: return word(
            pieces, em * 2, after = sides.after, before = sides.before, push = sides.push, pull = sides.pull,
            clear = sides.clear, limit = sides.limit,
        )
        val last = pieces.lastOrNull() ?: return WordFit(places, 0f)
        val place = places.last()
        return WordFit(places, (place.baseAt + (last.base + last.ruby) / 2 + place.shift - place.width).coerceAtLeast(0f))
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
 * reading right to clear it, and how far its last reading moves left ([pull]), how far its last reading keeps
 * from the next word's ([clear]), and, ending its line, how far from its start its last reading may reach ([limit]).
 */
data class RubySides(
    val after: Float, val before: Float, val push: Float?, val pull: Float, val clear: Float = 0f, val limit: Float? = null,
    /** Among English, where [RubyFit.run] keeps a word's kanji with the next word's that the rest would part (#1692): its pieces as placed. */
    val places: List<RubyPlace>? = null,
)

/** The words of paragraph [paragraph] that make up one line. */
data class TextLine(val paragraph: Int, val words: IntRange)

/**
 * The room stage lines take on a page (#2194): [above] each paragraph that has them, over its first line (its name's
 * row where it has one), and [after] the text's [end], its last line. A paragraph's stage lines stay with its first
 * line, so no page ends on one; at the head of a page they're drawn there.
 */
class StageRoom(private val above: Map<Int, Float> = emptyMap(), private val after: Float = 0f, private val end: TextLine? = null) {
    /** How much room stage lines take among [lines], a page or part of one. */
    fun on(lines: List<TextLine>): Float {
        if (above.isEmpty() && after == 0f) return 0f
        var room = 0f
        lines.indices.forEach { k -> if (opens(lines, k)) room += above[lines[k].paragraph] ?: 0f }
        if (end != null && lines.lastOrNull() == end) room += after
        return room
    }

    /** The room over paragraph [p]'s first line. */
    fun above(p: Int): Float = above[p] ?: 0f

    /** The room after the text's last line, [end]. */
    fun after(line: TextLine): Float = if (line == end) after else 0f

    companion object {
        val NONE = StageRoom()

        /** A stage line's size, of the story text's: a little over half, as a warm-up's English is. */
        const val RATIO = 0.6f

        /** Its lines' height, in its own size. */
        const val LINE = 1.4f

        /**
         * The room under a stage line over a speaker's name row, for a name [nameEm] tall (#2200): the name's reading
         * sits at the top of its row, and a text message's row draws up past it by [Speech.NAME_LINE] less
         * [Speech.NAME_ROW], so neither touches the stage line's descenders.
         */
        fun nameClear(nameEm: Float): Float = nameEm * (Speech.NAME_LINE - Speech.NAME_ROW + NAME_AIR)

        /** A little air over a name's reading, in ems of the name, beyond what its row reaches. */
        const val NAME_AIR = 0.2f

        /**
         * The room [stages] take beside [paragraphs]' lines, each stage line [tall] (its wrapped lines): over the
         * paragraph each is drawn before, and those after the last paragraph under the text's last line, a paragraph's
         * [gap] below it, so they read as what happens next, not as its English. [clear] is the room paragraph p's
         * stage lines leave under them, [nameClear], for a paragraph that opens with a speaker's name (#2200).
         */
        fun of(stages: List<StageLine>, paragraphs: List<List<IntRange>>, gap: Float = 0f, clear: (Int) -> Float = { 0f }, tall: (String) -> Float): StageRoom {
            if (stages.isEmpty()) return NONE
            val last = paragraphs.indexOfLast { it.isNotEmpty() }
            val above = HashMap<Int, Float>()
            var after = 0f
            for (stage in stages) {
                if (stage.before > last) after += tall(stage.text) else above.merge(stage.before, tall(stage.text), Float::plus)
            }
            // Clearance under the last of a paragraph's stage lines, over its name's row (#2200).
            for (p in above.keys.toList()) above.merge(p, clear(p), Float::plus)
            return StageRoom(above, if (after > 0f) after + gap else 0f, if (last < 0) null else TextLine(last, paragraphs[last].last()))
        }

        /**
         * Whether [lines]' line [k] is its paragraph's first: a name's row (a line of no words), or one starting at the
         * paragraph's first word that no name's row is over.
         */
        fun opens(lines: List<TextLine>, k: Int): Boolean {
            val line = lines[k]
            if (line.words.isEmpty()) return true
            if (line.words.first != 0) return false
            val before = lines.getOrNull(k - 1)
            return before == null || before.paragraph != line.paragraph || !before.words.isEmpty()
        }
    }
}

/**
 * A paragraph's lines, by word index, as [HorizontalText.spoken] breaks it.
 * With its speaker's name [above] the quote, [lines] starts with an empty
 * line, the name's own, so pages count it, and the quote is still set as
 * speech under it: its 「 a character in from the margin, its wrapped lines a
 * character further, never at the margin where they'd read as narration (#1752).
 * [level], they're level with its 「, where a character further in would break
 * badly (a line starting with って at the largest text).
 */
data class SpokenLines(val lines: List<IntRange>, val above: Boolean, val level: Boolean = false) {
    /** Where the quote's first line starts, for a name [column] wide in text [em] wide a character. */
    fun firstStart(column: Float, em: Float): Float = if (above) em else column

    /** Where a wrapped line starts: a character in from the quote's start, under the text after its 「, unless [level]. */
    fun wrapStart(column: Float, em: Float): Float = firstStart(column, em) + if (level) 0f else em
}

/**
 * A paragraph as the story reader sets it ([HorizontalText.story]): its [lines], by word index, a named one's starting
 * with an empty line, its name's own short row, and how far its wrapped lines are indented ([wrap]).
 */
data class StoryLines(val lines: List<IntRange>, val wrap: Float) {
    /** Where [line]'s words start. */
    fun start(line: IntRange): Float = if (line.first == 0) 0f else wrap
}

/**
 * A paragraph's lines a sentence at a time, as [HorizontalText.sentenceLines] breaks it; the first sentence's start
 * with the name's empty line when it's named, and its wrapped lines and later sentences are indented [wrap].
 */
data class SentenceLines(val sentences: List<List<IntRange>>, val wrap: Float)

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
     * line gets a line of its own; the reader breaks it inside first ([WideWords]).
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

    /**
     * How much each of [words] is drawn shrunk (1 for most) so that none runs off a lesson's card (#1346; the story
     * reader breaks such a word inside it instead, [WideWords], #2022). Lines break
     * only between words, so a word wider than a line (いらっしゃいませ at the largest text) used to get a line of
     * its own and run past the edge. Now it shrinks to fit a line [room] wide, together with what can't be parted
     * from it, an opening bracket before it and closing punctuation after it, all shrunk alike, so
     * 「いらっしゃいませ！」 fits whole and its 」 stays inside the line rather than hanging near the screen's edge.
     * Given room to [hang] (a lesson's line in its card, #1798), the closing marks ending it keep their size and hang
     * past the line instead, by up to [hang] and with their ink at most [margin] past it, as [lines] hangs them, so
     * more of the word is drawn full size; unless they're more than the hang can take (『いらっしゃいませ』。」),
     * where shrinking them alike leaves the word larger.
     * A note's marker ([FlowWord.glued]) keeps its size. Never shrunk by more than [MIN_SCALE].
     */
    fun shrink(words: List<FlowWord>, room: Float, hang: Float = 0f, margin: Float = 0f): List<Float> {
        val scales = MutableList(words.size) { 1f }
        var start = 0
        while (start < words.size) {
            // The words no line may part.
            var end = start
            while (end < words.lastIndex && (words[end + 1].glued || !Kinsoku.mayBreak(words[end].text, words[end + 1].text))) end++
            // The closing marks that may hang, from [tail] on.
            var tail = end + 1
            if (hang > 0f) while (tail - 1 > start && !words[tail - 1].glued && Kinsoku.mayHang(words[tail - 1].text)) tail--
            fun scale(part: IntRange, reach: Float): Float? {
                val fixed = part.filter { words[it].glued }.sumOf { words[it].width.toDouble() }.toFloat()
                val last = part.lastOrNull { !words[it].glued }?.let { if (words.getOrNull(it + 1)?.let { n -> Kinsoku.mayHang(n.text) } == true) 0f else words[it].overhang } ?: 0f
                val own = part.filter { !words[it].glued }.sumOf { words[it].width.toDouble() }.toFloat() + last
                return if (own > 0f && own + fixed > reach) ((reach - fixed) / own).coerceIn(MIN_SCALE, 1f) else if (own > 0f) 1f else null
            }
            val alike = scale(start..end, room)
            val hung = if (tail > end) null else {
                val marks = (tail..end).sumOf { words[it].width.toDouble() }.toFloat()
                val ink = marks - words[end].width * (1f - Kinsoku.inkShare(words[end].text))
                scale(start until tail, minOf(room + hang - marks, room + margin - ink))
            }
            val (part, k) = if (hung != null && hung >= (alike ?: 0f)) (start until tail) to hung else (start..end) to (alike ?: 1f)
            for (i in part) if (!words[i].glued) scales[i] = k
            start = end + 1
        }
        return scales
    }

    /**
     * How much more each of [words] is drawn shrunk so that closing marks hung past the end of a line keep their ink
     * within [margin] past [maxWidth] (#1798): [lines] lets a mark that no word can go down with hang a character
     * past the end whatever the margin, which in a lesson drew it past its card's edge. Such a line's other words
     * shrink alike until the marks' ink fits, never past [MIN_SCALE] with what [shrunk] has shrunk them already.
     * Line n starts [starts] n in. The lines stay as they were broken, as each only gets narrower.
     */
    fun keepHung(
        words: List<FlowWord>, lines: List<IntRange>, starts: List<Float>, maxWidth: Float, margin: Float, shrunk: List<Float> = emptyList(),
    ): List<Float> {
        val scales = MutableList(words.size) { 1f }
        lines.forEachIndexed { n, line ->
            if (line.isEmpty()) return@forEachIndexed
            var tail = line.last + 1
            while (tail - 1 > line.first && !words[tail - 1].glued && Kinsoku.mayHang(words[tail - 1].text)) tail--
            if (tail > line.last) return@forEachIndexed
            val last = words[line.last]
            val ink = starts[n] + line.sumOf { words[it].width.toDouble() }.toFloat() - last.width * (1f - Kinsoku.inkShare(last.text))
            val over = ink - maxWidth - margin
            if (over <= 0f) return@forEachIndexed
            val body = (line.first until tail).filter { !words[it].glued }
            val width = body.sumOf { words[it].width.toDouble() }.toFloat()
            if (width <= 0f) return@forEachIndexed
            val least = body.maxOf { MIN_SCALE / shrunk.getOrElse(it) { 1f } }
            val scale = ((width - over) / width).coerceAtLeast(least).coerceAtMost(1f)
            for (i in body) scales[i] = scale
        }
        return scales
    }

    /** The least a word is shrunk to ([shrink]): a word that would need more is too long for any screen to matter. */
    const val MIN_SCALE = 0.4f

    /**
     * The narrowest line a word in a lesson's paragraph may have to itself, [maxWidth] wide, its speaker's name
     * [column] wide: the whole width for narration; for a quote, two characters ([em]) less, as with its name above
     * it ([spoken]), which a word too wide beside the name makes it do, its wrapped lines start two characters in.
     */
    fun wordRoom(maxWidth: Float, column: Float, em: Float): Float = if (column <= 0f) maxWidth else maxWidth - 2 * em

    /** Pages of this many lines or fewer are large text's, where a page's leftover room is worth filling (#955); normal pages break between paragraphs only. */
    const val LARGE_TEXT_LINES = 8

    /**
     * The fewest characters a wrapped line of a quote holds beside its
     * speaker's name before the name may go above it, when that makes the
     * quote shorter. At the largest text a quote beside ソラ held about six,
     * and its lines ran on to pages of their own (#1469).
     */
    const val MIN_QUOTE = 8

    /** Under this many characters a wrapped line beside the name is a sliver: the name goes above whatever happens under it. */
    const val SLIVER = 5

    /**
     * Breaks a lesson's line of dialogue whose speaker's name takes [column] of the
     * first line, in text [em] wide a character. As a script prints it, the
     * quote starts beside the name and wrapped lines carry on a character
     * further in, under the text after its 「, never back at the margin, where
     * they read as narration (#1752). The name goes on a line of its own above
     * the quote ([SpokenLines.above]) only when the quote can't be set so:
     * when it breaks badly beside the name (a line ending in 「, a word past
     * the margin, a note's marker alone on a line, #656, or a wrapped line
     * starting with closing punctuation, a small kana or ー, #972) and not
     * under it; or when wrapped lines beside it would hold under [MIN_QUOTE]
     * characters (large text, a narrow phone, a long name, #1184) and the quote under the name, with the
     * name's line, takes fewer lines (#1469). With [drawnChars] (a lesson's
     * card) a character there is as wide as the quote's own are drawn, at
     * least [em], so readings wider than what they're over count (#1853). The name's line counts as [nameLine] of a quote's:
     * a whole one in the reader, whose pages count lines, but less in a
     * lesson's card, where it's only as tall as the name, so there a quote no
     * longer under its name goes there rather than squeeze beside it. Under
     * its name the quote is still set as speech, its 「 a character in and its
     * wrapped lines two, or level with the 「 where two would break badly
     * ([SpokenLines.level]). Breaking badly both ways, a sliver under [SLIVER]
     * characters beside the name is the worse of the two.
     * Narration (a [column] of 0) is simply [scriptLines]. [margin] is [lines]'.
     */
    fun spoken(words: List<FlowWord>, maxWidth: Float, column: Float, em: Float, margin: Float = 0f, nameLine: Float = 1f, drawnChars: Boolean = false): SpokenLines {
        if (column <= 0f || words.isEmpty()) return SpokenLines(scriptLines(words, maxWidth, 0f, em, margin), above = false)
        val hang = em
        val under = lines(words, maxWidth, indent = em, wrapIndent = 2 * em, hang = hang, margin = margin)
        val underOk = !breaksBadly(words, under, maxWidth, em, 2 * em, hang)
        val above = above(words, maxWidth, em, margin, under, underOk)
        val beside = scriptLines(words, maxWidth, column, em, margin)
        val besideOk = !breaksBadly(words, beside, maxWidth, column, column + em, hang)
        val room = maxWidth - column - em
        val char = if (drawnChars) charWidth(words, em) else em
        return when {
            // Narrow beside the name: above it, only where the name's own line still leaves the quote shorter (#1469).
            besideOk -> if (room < MIN_QUOTE * char && underOk && under.size + nameLine < beside.size) above else SpokenLines(beside, above = false)
            // Breaking badly either way, a sliver beside the name is the worse of the two.
            underOk || above.level || room < SLIVER * char -> above
            else -> SpokenLines(beside, above = false)
        }
    }

    /**
     * A paragraph as the story reader sets it, in text [em] wide a character (#2146). Its words start at the margin. A
     * [named] line has its speaker's name on a short row of its own above it, and it and any [quote] (「」, named or
     * not) wrap [Speech.QUOTE_HANG] characters in, under the text after its 「, or level with it where that would break
     * badly. Narration wraps at the margin. Closing punctuation hangs up to a character past the end; [margin] is
     * [lines]'.
     */
    fun story(words: List<FlowWord>, maxWidth: Float, em: Float, named: Boolean, quote: Boolean, margin: Float = 0f): StoryLines {
        var wrap = if (named || quote) Speech.QUOTE_HANG * em else 0f
        var set = lines(words, maxWidth, wrapIndent = wrap, hang = em, margin = margin)
        if (wrap > 0f && breaksBadly(words, set, maxWidth, 0f, wrap, em)) {
            val level = lines(words, maxWidth, hang = em, margin = margin)
            if (!breaksBadly(words, level, maxWidth, 0f, 0f, em)) {
                set = level
                wrap = 0f
            }
        }
        return StoryLines(if (named) listOf(0 until 0) + set else set, wrap)
    }

    // Where a character further in breaks badly, wrapped lines level with the 「 may not.
    private fun above(words: List<FlowWord>, maxWidth: Float, em: Float, margin: Float, under: List<IntRange>, underOk: Boolean): SpokenLines {
        if (underOk) return SpokenLines(listOf(0 until 0) + under, above = true)
        val level = lines(words, maxWidth, indent = em, wrapIndent = em, hang = em, margin = margin)
        return if (breaksBadly(words, level, maxWidth, em, em, em)) SpokenLines(listOf(0 until 0) + under, above = true)
        else SpokenLines(listOf(0 until 0) + level, above = true, level = true)
    }

    /**
     * How wide a character of [words] is drawn on average, at least [em]: wider where readings (romaji over kana,
     * furigana over a short base) make room for themselves (#1853). A note's marker isn't counted.
     */
    fun charWidth(words: List<FlowWord>, em: Float): Float {
        val counted = words.filter { !it.glued && it.text.isNotEmpty() }
        val chars = counted.sumOf { it.text.codePointCount(0, it.text.length) }
        if (chars == 0) return em
        return maxOf(em, counted.sumOf { it.width.toDouble() }.toFloat() / chars)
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
     * [story], with each of the paragraph's [sentences] (ranges of [words]) starting a line of its own, for a page with
     * its English under each sentence (#843). A word past the sentences (a note's marker) ends the last one. The first
     * sentence is set as [story] sets it; the rest start where its wrapped lines do. Each sentence's lines, by word
     * index in [words].
     */
    fun sentenceLines(
        words: List<FlowWord>, sentences: List<IntRange>, maxWidth: Float, em: Float, named: Boolean, quote: Boolean, margin: Float = 0f,
    ): SentenceLines {
        if (sentences.isEmpty()) return story(words, maxWidth, em, named, quote, margin).let { SentenceLines(listOf(it.lines), it.wrap) }
        val ranges = sentences.mapIndexed { k, s -> if (k == sentences.size - 1) s.first until words.size else s }
        var wrap = 0f
        val all = ranges.mapIndexed { k, range ->
            val part = words.subList(range.first, range.last + 1)
            val lines = if (k == 0) story(part, maxWidth, em, named, quote, margin).also { wrap = it.wrap }.lines
            else lines(part, maxWidth, indent = wrap, wrapIndent = wrap, hang = em, margin = margin)
            lines.map { r -> if (r.isEmpty()) r else (r.first + range.first)..(r.last + range.first) }
        }
        return SentenceLines(all, wrap)
    }

    /**
     * Fills pages [pageHeight] tall with a warm-up's sentences: each
     * paragraph's sentences, [lines] lines of [lineHeight] each, with its
     * English [english] tall under the last, and [gap] between paragraphs on
     * the same page. Pages break between sentences, so a sentence keeps its
     * English. One taller than a page starts a page and breaks between its
     * lines, its English with its last line; at large text a page may hold
     * only a line or two, and a sentence given a page of its own ran off it,
     * its English with it (#1572). Each page lists its parts of sentences. A named paragraph's first line is its
     * name's row, [short] less than [lineHeight]. [stages] is the room stage lines take (#2194), over a paragraph's
     * first sentence by its index, and under the last sentence at the paragraph count.
     */
    fun blockPages(
        lines: List<List<Int>>, english: List<List<Float>>, lineHeight: Float, gap: Float, pageHeight: Float, scenes: Set<Int> = emptySet(),
        stages: Map<Int, Float> = emptyMap(), short: (Int) -> Float = { 0f },
    ): List<List<SentencePart>> {
        // Stage lines (#2194) over a paragraph's first sentence, and those after the text under its last.
        val lastP = lines.indexOfLast { it.isNotEmpty() }
        val pages = ArrayList<List<SentencePart>>()
        var page = ArrayList<SentencePart>()
        var y = 0f
        fun turn() {
            if (page.isNotEmpty()) pages += page
            page = ArrayList()
            y = 0f
        }
        lines.forEachIndexed { p, sentences ->
            sentences.forEachIndexed { s, count ->
                val trail = if (p == lastP && s == sentences.lastIndex) stages[lines.size] ?: 0f else 0f
                val under = english[p][s] + trail
                val cut = if (s == 0) short(p) else 0f
                val over = if (s == 0) stages[p] ?: 0f else 0f
                val whole = count * lineHeight + under - cut + over
                val space = if (page.isEmpty() || s > 0) 0f else gap + if (p in scenes) lineHeight else 0f
                if (page.isNotEmpty() && y + space + whole > pageHeight) turn() else y += space
                if (y + whole <= pageHeight || count <= 1) {
                    page += SentencePart(p, s, 0 until count)
                    y += whole
                    return@forEachIndexed
                }
                var from = 0
                for (i in 0 until count) {
                    val tall = lineHeight + (if (i == count - 1) under else 0f) + (if (i == 0) over - cut else 0f)
                    // A speaker's name ([cut] short of a line) stays with the line under it.
                    if (i > from && !(cut > 0f && i == 1) && y + tall > pageHeight) {
                        page += SentencePart(p, s, from until i)
                        turn()
                        from = i
                    }
                    y += tall
                }
                page += SentencePart(p, s, from until count)
            }
        }
        if (page.isNotEmpty()) pages += page
        return pages
    }

    /**
     * A warm-up laid out ([layout]) at the largest text size, [size] at most,
     * in steps of [step], at which its sentences are each [whole] on a page
     * with their English; it shrinks no further than [shrink] for that (#1572).
     * Short of it, the largest size from [size] down at which everything
     * [fits] its page, breaking sentences between lines; at [min], whatever
     * that gives. On a short phone at large text a line and its English were
     * taller than the page, and the English was lost. Text that fits keeps its
     * size.
     */
    fun <T> fitGlossed(size: Float, min: Float, shrink: Float, layout: (Float) -> T, whole: (T) -> Boolean, fits: (T) -> Boolean, step: Float = 1f): T {
        var s = size
        var fitting: T? = null
        while (true) {
            val laid = layout(s)
            if (whole(laid)) return laid
            if (fitting == null && fits(laid)) fitting = laid
            if (fitting != null && s - step < shrink) return fitting
            if (s <= min) return fitting ?: laid
            s = maxOf(min, s - step)
        }
    }

    /**
     * The gap drawn between paragraphs on [page], of [pages]' [gap]: all of it
     * where the page's lines leave room, else what they leave, shared between its gaps. [scenes] and [nameHeight] as
     * [pages]'.
     */
    fun pageGap(
        page: List<TextLine>, lineHeight: Float, gap: Float, pageHeight: Float, scenes: Set<Int> = emptySet(),
        stages: StageRoom = StageRoom.NONE, nameHeight: (Int) -> Float = { lineHeight },
    ): Float {
        val gaps = page.zipWithNext().count { (a, b) -> a.paragraph != b.paragraph }
        if (gaps == 0) return gap
        return ((pageHeight - tall(page, lineHeight, scenes, nameHeight) - stages.on(page)) / gaps).coerceIn(0f, gap)
    }

    /**
     * Whether a blank line goes between [before] and [line], next to each other on a page: [line] starts one of the
     * [scenes] (#2162). A page's first line has none before it, so no page starts or ends on the blank.
     */
    fun sceneBreak(before: TextLine, line: TextLine, scenes: Set<Int>) = before.paragraph != line.paragraph && line.paragraph in scenes

    /** How far past a name's end a reading under its row still counts ([readsUnderName]), in ems: readings move a little to make room. */
    const val NAME_RUBY_SLACK = 0.25f

    /**
     * Whether a reading on a quote's first line sits under its speaker's name (#2165). The name's short row ([Speech.NAME_ROW])
     * reaches into the top of the line under it, its room for furigana and romaji, so where a reading shows there the row
     * must take that room as well ([nameClearance]); where none does, it stays short. [items] are the line's words or
     * pieces from [start], each its width as flowed and its pieces' boxes; a reading counts when it starts short of the
     * name's [nameWidth] and [slack] past it, a reading wider than its text taken as centred on it.
     */
    fun readsUnderName(nameWidth: Float, start: Float, items: List<Pair<Float, List<RubyBox>>>, slack: Float): Boolean {
        var x = start
        for ((width, boxes) in items) {
            var at = x
            for (box in boxes) {
                if (box.ruby > 0f && at + minOf(0f, (box.base - box.ruby) / 2) < nameWidth + slack) return true
                at += box.base
            }
            x += width
        }
        return false
    }

    /**
     * How much taller a name's row is where a reading sits under it ([readsUnderName]): the line's room for readings,
     * [rubyRoom], and the part of the name's own line that would reach into it, the name [nameEm].
     */
    fun nameClearance(nameEm: Float, rubyRoom: Float): Float = rubyRoom + nameEm * (Speech.NAME_LINE - Speech.NAME_ROW)

    /**
     * How tall [lines] are together: each [lineHeight], but a speaker's name row (a line of no words) [nameHeight] of
     * its paragraph, with a blank line before each of the [scenes] that starts among them ([sceneBreak]).
     */
    fun tall(lines: List<TextLine>, lineHeight: Float, scenes: Set<Int> = emptySet(), nameHeight: (Int) -> Float): Float {
        var names = 0f
        var rows = 0
        for (line in lines) if (line.words.isEmpty()) names += nameHeight(line.paragraph) else rows++
        if (scenes.isNotEmpty()) rows += lines.zipWithNext().count { (a, b) -> sceneBreak(a, b, scenes) }
        return rows * lineHeight + names
    }

    /**
     * Fills pages [pageHeight] tall with the [paragraphs]' lines, each
     * [lineHeight] tall, with [gap] between paragraphs on the same page.
     * Pages break between paragraphs: one that doesn't fit what's left of a
     * page starts the next, unless at least [Kinsoku.MIN_HEAD] of its lines
     * fit there, on a page of at most [LARGE_TEXT_LINES] lines, and what carries over isn't a stub, when it runs on (#955: at large text a page holds few
     * lines, and leaving the rest empty doubled the page turns). On such a page
     * the gaps close up as far as they must for a line to fit ([pageGap]): a page
     * held five lines only with no gap, so most held four or fewer (#1532). A paragraph
     * taller than a page runs on too, and breaks where [Kinsoku.pageStarts]
     * says, from the lines' text in [words]. Every page holds at least one line. A paragraph's empty first
     * line is its speaker's name above the quote ([story]), [nameHeight] of its paragraph tall, and stays with it.
     * A paragraph in [scenes] starts a new scene, with a blank line above it except at the head of a page (#2162).
     */
    fun pages(
        words: List<List<FlowWord>>, paragraphs: List<List<IntRange>>, lineHeight: Float, gap: Float, pageHeight: Float,
        scenes: Set<Int> = emptySet(), stages: StageRoom = StageRoom.NONE, nameHeight: (Int) -> Float = { lineHeight },
    ): List<List<TextLine>> {
        val perPage = (pageHeight / lineHeight).toInt().coerceAtLeast(1)
        val large = perPage <= LARGE_TEXT_LINES
        // At large text a gap closes up when that fits another line (#1532); [pageGap] says how much of it a page keeps.
        val least = if (large) 0f else gap
        val pages = ArrayList<List<TextLine>>()
        var page = ArrayList<TextLine>()
        var gaps = 0
        val y = { tall(page, lineHeight, scenes, nameHeight) + stages.on(page) + gaps * least }
        fun turn() {
            pages += page
            page = ArrayList()
            gaps = 0
        }
        paragraphs.forEachIndexed { p, lines ->
            if (lines.isEmpty()) return@forEachIndexed
            val texts = { lines.map { r -> r.joinToString("") { words[p][it].text } } }
            val part = { from: Int, to: Int -> lines.subList(from, to).map { TextLine(p, it) }.let { tall(it, lineHeight, nameHeight = nameHeight) + stages.on(it) } }
            val held = { n: Int -> part(0, n) }
            val whole = held(lines.size)
            var starts = when {
                whole <= pageHeight -> listOf(0)
                stages.above(p) == 0f -> if (lines.size <= perPage) listOf(0) else Kinsoku.pageStarts(texts(), perPage)
                lines.size == 1 -> listOf(0)
                else -> {
                    // Its stage lines take room over its first page (#2195), so that page holds fewer of its lines.
                    val fit = (1..lines.size).takeWhile { held(it) <= pageHeight }.size.coerceAtLeast(1)
                    val head = (Kinsoku.headBreak(texts(), fit) ?: fit).coerceIn(1, lines.size - 1)
                    listOf(0, head) + if (lines.size - head <= perPage) emptyList() else Kinsoku.pageStarts(texts().drop(head), perPage).drop(1).map { it + head }
                }
            }
            // Stage lines after the text go under its last line (#2195), so its last page holds fewer of its lines.
            if (lines.size > 1 && part(starts.last(), lines.size) > pageHeight) {
                val tail = (1 until lines.size).takeWhile { part(lines.size - it, lines.size) <= pageHeight }.size.coerceAtLeast(1)
                val cut = lines.size - tail
                starts = starts.filter { it < cut } + cut
            }
            if (page.isNotEmpty()) {
                // The room above the paragraph on this page: a gap, and a scene's blank line.
                val space = least + if (p in scenes) lineHeight else 0f
                if (y() + space + whole <= pageHeight) {
                    gaps++
                } else {
                    // What's left of the page takes the paragraph's first lines when enough fit (large text, #955),
                    // else it starts the next page.
                    val left = pageHeight - y() - space
                    val room = lines.indices.takeWhile { n -> lines.take(n + 1).map { TextLine(p, it) }.let { tall(it, lineHeight, nameHeight = nameHeight) + stages.on(it) } <= left }.size
                    val head = if (large && room >= Kinsoku.MIN_HEAD) Kinsoku.headBreak(texts(), room) else null
                    if (head != null) {
                        gaps++
                        starts = listOf(0, head) + (if (lines.size - head <= perPage) emptyList() else Kinsoku.pageStarts(texts().drop(head), perPage).drop(1).map { it + head })
                    } else {
                        turn()
                    }
                }
            }
            // Nor is a speaker's name parted from its first line, on a page too short for both.
            if (lines.first().isEmpty()) starts = starts.filter { it != 1 }
            starts.forEachIndexed { k, start ->
                if (k > 0) turn()
                for (j in start until (starts.getOrNull(k + 1) ?: lines.size)) {
                    page += TextLine(p, lines[j])
                }
            }
        }
        if (page.isNotEmpty()) pages += page
        return widowless(pages, words, lineHeight, gap, least, pageHeight, perPage, scenes, stages, nameHeight)
    }

    /**
     * [pages] with a last page that isn't a short tail on its own (#1758): 5 to 7% of chapters ended so at any one
     * page height. [Widows.breakAt] decides, in lines: the tail folds back onto the page before where it fits there
     * with that page's gaps closed up to half ([pageGap] draws them), else that page gives it paragraphs or lines,
     * keeping [Widows.kept] of its [perPage], a speaker's name over its quote among them (#1812).
     */
    private fun widowless(
        pages: List<List<TextLine>>, words: List<List<FlowWord>>, lineHeight: Float, gap: Float, least: Float, pageHeight: Float, perPage: Int,
        scenes: Set<Int>, stages: StageRoom, nameHeight: (Int) -> Float,
    ): List<List<TextLine>> {
        if (pages.size < 2) return pages
        val longest = pages.flatten().maxOf { width(it, words) }
        val before = pages[pages.size - 2]
        val last = pages.last()
        fun fits(page: List<TextLine>, between: Float) =
            tall(page, lineHeight, scenes, nameHeight) + stages.on(page) + page.zipWithNext().count { (a, b) -> a.paragraph != b.paragraph } * between <= pageHeight
        val take = Widows.breakAt(
            before, last,
            text = { line -> line.words.joinToString("") { words[line.paragraph][it].text } },
            paragraph = { it.paragraph },
            tail = { tail(it, words, longest, perPage) },
            folds = { fits(it, minOf(least, gap / 2)) },
            fits = { fits(it, least) },
            kept = Widows.kept(perPage),
            namesKept = true,
            half = perPage / 2,
        ) ?: return pages
        val start = pages.dropLast(2)
        if (take == 0) return start + listOf(before + last)
        return start + listOf(before.subList(0, take), before.subList(take, before.size) + last)
    }

    private fun width(line: TextLine, words: List<List<FlowWord>>) = line.words.sumOf { words[line.paragraph][it].width.toDouble() }

    /** Whether [page] is a short tail on pages of [perPage] lines ([Widows.tail]), the chapter's [longest] line that wide. */
    private fun tail(page: List<TextLine>, words: List<List<FlowWord>>, longest: Double, perPage: Int): Boolean {
        val text = page.filter { !it.words.isEmpty() }
        return Widows.tail(text.size, text.sumOf { width(it, words) }, longest, perPage)
    }
}

/** Lines [lines] of sentence [sentence] of paragraph [paragraph], as a page of a warm-up holds them. */
data class SentencePart(val paragraph: Int, val sentence: Int, val lines: IntRange)
