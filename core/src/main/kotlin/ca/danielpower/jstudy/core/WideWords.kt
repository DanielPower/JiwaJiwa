package ca.danielpower.jstudy.core

/**
 * The pieces a word too wide for a line breaks between ([WideWords]): each kana or mark of its own, a kanji run
 * (its furigana kept over it, where [showRuby] shows it) and a sound's romaji whole, as vertical text sets a word. An
 * unread small っ's romaji says the sound it doubles too ("ccha" over っちゃ, [romajiPieces]); here the っ keeps only
 * its doubling, "c", as it does before a kana you can read, so the word may break after it: a line never starts with っ.
 */
fun RubyPiece.parts(showRuby: Boolean): List<RubyPiece> {
    val reading = ruby
    return when {
        romaji && !runsOn && reading != null && reading.length > 1 && base.length > 1 && Romaji.isSmallTsu(base.take(1)) ->
            listOf(RubyPiece(base.take(1), reading.take(1), romaji = true), RubyPiece(base.drop(1), reading.drop(1), romaji = true))
        romaji || (reading != null && showRuby) -> listOf(this)
        else -> base.codePoints().toArray().map { RubyPiece(String(Character.toChars(it)), null) }
    }
}

/**
 * The pieces a word of [pieces] breaks between when too wide for a line ([RubyPiece.parts]), never leaving one of its
 * kana alone at a break: its first two and its last two go together, so it breaks 「よろしくお願いし / ます。」, not
 * 「よろしくお願いしま / す。」 (#2091's review). Not where either is a kanji run with its furigana, which a kana
 * can't join, nor where the pair would leave no break beside it, nor in a word of under four pieces.
 */
fun wordParts(pieces: List<RubyPiece>, showRuby: Boolean): List<RubyPiece> {
    val parts = pieces.flatMap { it.parts(showRuby) }
    if (parts.size < 4) return parts
    fun join(a: RubyPiece, b: RubyPiece): RubyPiece? = when {
        a.runsOn || b.runsOn -> null
        !a.romaji && !b.romaji && a.ruby == null && b.ruby == null -> RubyPiece(a.base + b.base, null)
        a.romaji && b.romaji && a.ruby != null && b.ruby != null -> RubyPiece(a.base + b.base, a.ruby + b.ruby, romaji = true)
        else -> null
    }
    // Only where a break is left beside the pair: っ and た in だった go together already, and the break before っ is no break.
    val head = if (Kinsoku.mayBreak(parts[1].base, parts[2].base)) join(parts[0], parts[1]) else null
    val tail = if (Kinsoku.mayBreak(parts[parts.size - 3].base, parts[parts.size - 2].base)) join(parts[parts.size - 2], parts[parts.size - 1]) else null
    return buildList {
        if (head != null) add(head) else addAll(parts.take(2))
        addAll(parts.subList(2, parts.size - 2))
        if (tail != null) add(tail) else addAll(parts.takeLast(2))
    }
}

/** Paragraph item [k]'s place in its words: word [word] whole, or, with [part] 0 or more, that piece of it ([RubyPiece.parts]). */
data class FlowPart(val word: Int, val part: Int = -1) {
    val whole: Boolean get() = part < 0
}

/**
 * A paragraph's words as lines are broken over them ([WideWords.wrap]): [words] are its words, but for a word too wide
 * for a line, which is there a piece at a time, and [parts] says which word (and piece) each one is.
 */
class SplitFlow(val words: List<FlowWord>, val parts: List<FlowPart>) {
    /** Whether any word is split. */
    val split: Boolean get() = parts.any { !it.whole }

    /** The word item [k] is part of. */
    fun word(k: Int): Int = parts[k].word

    /** The items word [word] is drawn in. */
    fun items(word: Int): IntRange {
        val first = parts.indexOfFirst { it.word == word }
        if (first < 0) return IntRange.EMPTY
        return first..parts.indexOfLast { it.word == word }
    }

    /** The items words [words] are drawn in. */
    fun items(words: IntRange): IntRange = if (words.isEmpty()) words else items(words.first).first..items(words.last).last

    /** The words [line] (a range of items) draws, each with the pieces of it on the line, or null where it's whole there. */
    fun segments(line: IntRange): List<Pair<Int, IntRange?>> = buildList {
        var k = line.first
        while (k <= line.last) {
            val part = parts[k]
            if (part.whole) {
                add(part.word to null)
                k++
                continue
            }
            var end = k
            while (end < line.last && parts[end + 1].word == part.word) end++
            add(part.word to part.part..parts[end].part)
            k = end + 1
        }
    }
}

/**
 * A word wider than a line breaks inside it, at the page's size, rather than shrink (#2022; until then it was drawn
 * smaller to fit one line, #1346, and a learner could take the smaller type for an aside). Lines still break only
 * between words, the rest of the time: a paragraph is set whole first, and only where a line then runs past the
 * page, or had to start with closing punctuation, a small kana or ー because what's before it couldn't be parted, do
 * the words that couldn't (with the opening bracket before and the closing punctuation after them) break between
 * their kana, as vertical text breaks any word, and by the same rules ([Kinsoku.mayBreak]): never before a small
 * kana, ー or closing punctuation, never after an opening bracket, and never inside a kanji run with its furigana or
 * a kana's romaji. Their pieces then flow as words do ([HorizontalText.lines]), so such a word fills the rest of its
 * line and carries on at the start of the next, and pages count the lines it takes. A word that fits whole under
 * its speaker's name stays whole there, the name going above the quote, rather than break beside it (Daichi's
 * 「あけましておめでとう！」, Sora's 「はい。ソラです。よろしくお願いします。」); Sora's longer
 * 「あけましておめでとうございます！」, too wide even there, wraps. Where even the pieces can't be parted (a kanji run whose furigana
 * shows, with brackets either side, at the largest text on a narrow phone), the lines stay as [HorizontalText.lines]
 * breaks them: the mark wraps rather than run off the screen.
 */
object WideWords {
    /**
     * [HorizontalText.spoken] for a paragraph's [words], [column] its speaker's name, with any word too wide for its line
     * in pieces: [parts] gives word i's pieces as flowed, its last carrying the word's overhang. A note's marker
     * ([FlowWord.glued]) is never split.
     */
    fun spoken(words: List<FlowWord>, maxWidth: Float, column: Float, em: Float, margin: Float, parts: (Int) -> List<FlowWord>): Pair<SplitFlow, SpokenLines> =
        fit(words, maxWidth, column, em, parts, { HorizontalText.spokenAbove(it.words, maxWidth, em, margin) }) { HorizontalText.spoken(it.words, maxWidth, column, em, margin) }

    /** [HorizontalText.sentenceLines] as [spoken] sets [HorizontalText.spoken]: [sentences] are ranges of [words]. */
    fun sentences(
        words: List<FlowWord>, sentences: List<IntRange>, maxWidth: Float, column: Float, em: Float, margin: Float, parts: (Int) -> List<FlowWord>,
    ): Pair<SplitFlow, SentenceLines> {
        val laid = HashMap<SplitFlow, SentenceLines>()
        val (split, _) = fit(words, maxWidth, column, em, parts, null) { flow ->
            val set = HorizontalText.sentenceLines(flow.words, sentences.map(flow::items), maxWidth, column, em, margin)
            laid[flow] = set
            SpokenLines(set.sentences.flatten(), set.above, set.level)
        }
        return split to laid.getValue(split)
    }

    /**
     * Sets [words] with [lay], breaking the words too wide for their lines until none is. Where the quote is beside its
     * speaker's name, a word too wide there that fits whole under the name ([above]) keeps whole, the name going above
     * it: only a word too wide for the line under the name breaks.
     */
    private fun fit(
        words: List<FlowWord>, maxWidth: Float, column: Float, em: Float, parts: (Int) -> List<FlowWord>,
        above: ((SplitFlow) -> SpokenLines)?, lay: (SplitFlow) -> SpokenLines,
    ): Pair<SplitFlow, SpokenLines> {
        var split = SplitFlow(words, words.indices.map { FlowPart(it) })
        var set = lay(split)
        val wide = HashSet<Int>()
        val pieces = HashMap<Int, List<FlowWord>>()
        // Only words with pieces to break between change anything.
        fun more(set: SpokenLines) = (tooWide(split, set, maxWidth, column, em) - wide).filter { pieces.getOrPut(it) { parts(it) }.size > 1 }
        while (true) {
            var more = more(set)
            if (more.isEmpty()) return split to set
            if (above != null && column > 0f && !set.above) {
                val under = above(split)
                more = more(under)
                if (more.isEmpty()) return split to under
            }
            wide += more
            split = build(words, wide, pieces)
            set = lay(split)
        }
    }

    /**
     * The words in runs no line may part that ran a line past the page, by more than closing marks may hang (up to
     * [em] in all, as [HorizontalText.spoken] hangs them), or were broken anyway, so a line starts with a mark.
     */
    private fun tooWide(split: SplitFlow, set: SpokenLines, maxWidth: Float, column: Float, em: Float): Set<Int> {
        val items = split.words
        // Each item's run: the items no line may part.
        val runOf = IntArray(items.size)
        for (k in 1 until items.size) runOf[k] = runOf[k - 1] + if (!items[k].glued && Kinsoku.mayBreak(items[k - 1].text, items[k].text)) 1 else 0
        fun words(r: Int) = items.indices.filter { runOf[it] == r && !items[it].glued && split.parts[it].whole }.map { split.word(it) }
        val out = HashSet<Int>()
        set.lines.forEachIndexed { n, line ->
            if (line.isEmpty()) return@forEachIndexed
            val start = when {
                column <= 0f -> 0f
                line.first == 0 -> set.firstStart(column, em)
                else -> set.wrapStart(column, em)
            }
            val room = maxWidth - start
            var tail = line.last + 1
            while (tail - 1 > line.first && Kinsoku.mayHang(items[tail - 1].text)) tail--
            val body = (line.first until tail).sumOf { items[it].width.toDouble() }.toFloat() + if (tail > line.last) items[line.last].overhang else 0f
            val hung = (tail..line.last).sumOf { items[it].width.toDouble() }.toFloat()
            if (body > room + 0.5f || body + hung > room + em + 0.5f) {
                // The runs wider than the line on their own, else the one ending it, which couldn't go down.
                val runs = line.map { runOf[it] }.distinct().filter { r -> line.filter { runOf[it] == r }.sumOf { items[it].width.toDouble() } > room }
                for (r in runs.ifEmpty { listOf(runOf[line.last]) }) out += words(r)
            }
            // Broken inside a run: a line starts with a mark.
            if (n > 0 && line.first > 0 && runOf[line.first] == runOf[line.first - 1]) out += words(runOf[line.first])
        }
        return out
    }

    private fun build(words: List<FlowWord>, wide: Set<Int>, pieces: Map<Int, List<FlowWord>>): SplitFlow {
        val flowed = ArrayList<FlowWord>()
        val from = ArrayList<FlowPart>()
        words.forEachIndexed { i, word ->
            val parts = if (i in wide && !word.glued) pieces[i].orEmpty() else emptyList()
            if (parts.size < 2) {
                flowed += word
                from += FlowPart(i)
            } else {
                parts.forEachIndexed { n, piece ->
                    flowed += piece
                    from += FlowPart(i, n)
                }
            }
        }
        return SplitFlow(flowed, from)
    }
}
