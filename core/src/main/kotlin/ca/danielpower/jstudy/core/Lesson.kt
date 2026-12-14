package ca.danielpower.jstudy.core

/**
 * One row of a grammar topic's forms table: usually a form you know and the
 * new form made from it, or a set of related words (これ, それ, あれ, どれ),
 * then a few words of English.
 */
data class FormRow(val cells: List<String>, val english: String) {
    constructor(from: String, to: String, english: String) : this(listOf(from, to), english)
}

/** A grammar topic's forms table, shown after its first example: a heading for each of [FormRow.cells], and the rows. */
data class LessonForms(val head: List<String>, val rows: List<FormRow>)

/**
 * A piece of a grammar page's English: plain text, or Japanese in it, read
 * like the examples so it can be tapped. A lone kana or a written ending
 * (た, ～てる) is plain text: read on its own it would be some other word.
 */
sealed interface LessonPiece {
    data class English(val text: String) : LessonPiece

    /** Japanese, read as the page's run number [run] (see [Lessons.runs]). */
    data class Japanese(val text: String, val run: Int) : LessonPiece
}

/** What a grammar page shows, in order. [more] is true for what's folded under "More on …". */
sealed interface LessonBlock {
    val more: Boolean

    /** The topic's summary, first. */
    data class Summary(val pieces: List<LessonPiece>) : LessonBlock {
        override val more get() = false
    }

    data class Note(val pieces: List<LessonPiece>, override val more: Boolean) : LessonBlock

    /** Example [p], a paragraph of the page's body, with its English. */
    data class Line(val p: Int, override val more: Boolean) : LessonBlock

    /** The forms table, after the first example; each cell's Japanese is one run. */
    data class Forms(val head: List<String>, val rows: List<Row>) : LessonBlock {
        override val more get() = false

        data class Row(val cells: List<LessonPiece.Japanese>, val english: String)
    }
}

/**
 * How a grammar topic's page is laid out: the summary, then its examples with
 * the notes between them and the forms table after the first, then what's
 * folded under "More". Japanese in the English is numbered in the order shown,
 * and the story tools read each of those runs ([runs]) as the app shows them.
 */
object Lessons {
    fun blocks(topic: GrammarTopic): List<LessonBlock> {
        var run = 0
        fun pieces(text: String): List<LessonPiece> = pieces(text, run).also { run += it.count { p -> p is LessonPiece.Japanese } }
        val page = topic.page
        val lines = paragraphs(page.body).size
        val notes = page.notes.groupBy { it.before }
        return buildList {
            add(LessonBlock.Summary(pieces(topic.summary)))
            for (p in 0..lines) {
                for (note in notes[p].orEmpty()) add(LessonBlock.Note(pieces(note.text), note.more))
                if (p == lines) break
                add(LessonBlock.Line(p, p >= topic.moreAt))
                val forms = topic.forms
                if (p == 0 && forms != null) {
                    add(LessonBlock.Forms(forms.head, forms.rows.map { r ->
                        LessonBlock.Forms.Row(r.cells.map { LessonPiece.Japanese(it, run++) }, r.english)
                    }))
                }
            }
        }
    }

    /** Every run of Japanese on [topic]'s page outside its examples, numbered as [blocks] numbers them. */
    fun runs(topic: GrammarTopic): List<String> = blocks(topic).flatMap { block ->
        when (block) {
            is LessonBlock.Summary -> block.pieces
            is LessonBlock.Note -> block.pieces
            is LessonBlock.Forms -> block.rows.flatMap { it.cells }
            is LessonBlock.Line -> emptyList()
        }.filterIsInstance<LessonPiece.Japanese>().map { it.text }
    }

    /**
     * Whether a run of Japanese in a page's English is a piece of a word, shown
     * as it's written rather than read for words: a lone kana (た, に, だ), or
     * an ending written with ～ (～てる, ～った). Read on their own they'd be
     * some unrelated word (たい as 対, versus) or another lesson's grammar.
     */
    fun fragment(run: String): Boolean {
        if (run.first() in "～〜") return true
        val text = run.filter { it !in MARKS }
        return text.length == 1 && Kana.isKana(text)
    }

    /**
     * What ～ in [topic]'s title means, shown with one of its forms: "～ marks
     * where the word goes: ～た means a word with た on the end, like 来た."
     * The example is the first new form in the forms table that ends that
     * way, as the table's own run so it reads and taps the same; with none,
     * the line stops at "on the end". Null when the title has no ～.
     */
    fun tildeNote(topic: GrammarTopic): List<LessonPiece>? {
        val forms = topic.title.split(" / ").filter { it.startsWith("～") }
        if (forms.isEmpty()) return null
        val cells = blocks(topic).filterIsInstance<LessonBlock.Forms>().flatMap { b -> b.rows.mapNotNull { it.cells.getOrNull(1) } }
        val (form, example) = forms.firstNotNullOfOrNull { f -> cells.firstOrNull { it.text.endsWith(f.drop(1)) }?.let { f to it } }
            ?: (forms.first() to null)
        return buildList {
            add(LessonPiece.English("～ marks where the word goes: "))
            add(LessonPiece.English(form))
            add(LessonPiece.English(" means a word with ${form.drop(1)} on the end"))
            if (example != null) {
                add(LessonPiece.English(", like "))
                add(example)
            }
            add(LessonPiece.English("."))
        }
    }

    /**
     * [topic]'s title cut to the forms a chapter uses, given the text of its
     * uses there ([spans]): だ for "だ / です" in a chapter with no です. The
     * whole title when it has one form, or the chapter uses all or none of them.
     *
     * [uses] is each piece of text with the pattern of the point it's drawn
     * for, as a use isn't always written as the title has it: ほうが is blue
     * for ～のほうが, its の a word of its own (#1449).
     */
    fun formsUsed(topic: GrammarTopic, spans: Collection<String>, uses: Collection<Pair<String, String>> = emptyList()): String {
        val forms = topic.title.split(" / ")
        return usedForms(forms, spans, uses)?.joinToString(" / ") { forms[it] } ?: topic.title
    }

    /**
     * The English for [formsUsed]'s forms: "you know / huh" for よ / な, without
     * ね's "right?". The whole [GrammarTopic.titleEn] when the title is whole,
     * or the topic has no meaning for each form ([GrammarTopic.formsEn]).
     */
    fun meaningUsed(topic: GrammarTopic, spans: Collection<String>, uses: Collection<Pair<String, String>> = emptyList()): String {
        val meanings = topic.formsEn ?: return topic.titleEn
        val used = usedForms(topic.title.split(" / "), spans, uses) ?: return topic.titleEn
        return used.map { meanings[it] }.distinct().joinToString(" / ")
    }

    /**
     * Which of [forms] are in [spans], or are the pattern of one of [uses] that
     * has none of them written in it. Null when that's all or none of them.
     */
    private fun usedForms(forms: List<String>, spans: Collection<String>, uses: Collection<Pair<String, String>>): List<Int>? {
        val bare = forms.map(::withoutTilde)
        // てる is written, so it isn't also ～ている, the pattern of its point.
        val unwritten = uses.filter { (text, _) -> bare.none { it.isNotEmpty() && it in text } }.map { withoutTilde(it.second) }.toSet()
        val used = bare.indices.filter { i -> bare[i].let { f -> f.isNotEmpty() && (f in unwritten || spans.any { f in it }) } }
        return used.takeUnless { it.isEmpty() || it.size == forms.size }
    }

    private fun withoutTilde(form: String) = form.filter { it !in "～〜" }

    /**
     * A chapter's line, [words] as the lesson leads with it, without the 「」 or a text's 『』 around it, both ends: shown with no
     * speaker ([GrammarTopic.speaker]), it's a plain sentence, as the lesson's own lines are (#2139). Grammar spans are
     * counted from its new first word.
     */
    fun unquoted(words: List<ReadingWord>): List<ReadingWord> {
        // Only a pair, 「 first and 」 last: 「…」と言った。 keeps its quote.
        fun mark(w: ReadingWord?) = w?.takeIf { it.kind == WordKind.PUNCTUATION && it.surface.length == 1 }?.surface?.single()
        val open = mark(words.firstOrNull())?.let(OPENS::indexOf) ?: -1
        if (open < 0 || words.size < 2 || mark(words.last()) != CLOSES[open]) return words
        val from = 1
        val to = words.size - 1
        val end = to - from - 1
        return words.subList(from, to).map { w ->
            if (w.grammar.isEmpty()) w
            else w.copy(grammar = w.grammar.map { it.copy(first = (it.first - from).coerceIn(0, maxOf(end, 0)), last = (it.last - from).coerceIn(0, maxOf(end, 0))) })
        }
    }

    /**
     * A chapter line's English without the quote marks around it, as [unquoted] leaves its Japanese: "\"Yeah, beer
     * too!\"" is "Yeah, beer too!". Left whole when a quote mark is inside it too (\"Hi,\" she said, \"bye.\").
     */
    fun unquotedEnglish(text: String): String {
        val t = text.trim()
        if (t.length < 2) return text
        val pair = ENGLISH_QUOTES.firstOrNull { (open, close) -> t.first() == open && t.last() == close } ?: return text
        val inner = t.substring(1, t.length - 1)
        return if (inner.any { it == '"' || it == pair.first || it == pair.second }) text else inner
    }

    private val ENGLISH_QUOTES = listOf('"' to '"', '\u201C' to '\u201D')

    private const val OPENS = "「『"
    private const val CLOSES = "」』"

    /** A line as a lesson and a chapter can both write it: without its speaker, the 「」 or a text's 『』 around it, or spaces. */
    fun lineKey(text: String): String = Speech.of(text).text.filter { it !in "「」『』 　" }

    /**
     * Whether a lesson's [line] is a chapter's [sentence]: the same, or its
     * end after a pause, with a name or a lead-in left off (雨、降ってるよ！
     * for アレックス、雨、降ってるよ！; 私、大丈夫かな。 for ソラ…私、大丈夫かな。).
     */
    fun sameLine(line: String, sentence: String): Boolean {
        val a = lineKey(line)
        val b = lineKey(sentence)
        return a == b || (b.length > a.length && b.endsWith(a) && b[b.length - a.length - 1] in PAUSES)
    }

    /** The id the story tools give [topic]'s runs, read, beside its page (grammar/tara/runs). */
    fun runsId(topic: GrammarTopic) = topic.page.id + "/runs"

    /**
     * A chapter's notes, each cut into English and Japanese as a grammar
     * page's are, so the Japanese can show furigana or romaji as the story's
     * does. Runs are numbered on through the notes in order ([noteRuns]).
     */
    fun notes(story: PathStory): List<List<LessonPiece>> {
        var run = 0
        return story.notes.map { note -> pieces(note.text, run).also { run += it.count { p -> p is LessonPiece.Japanese } } }
    }

    /** Every run of Japanese in [story]'s notes, numbered as [notes] numbers them. */
    fun noteRuns(story: PathStory): List<String> = notes(story).flatten().filterIsInstance<LessonPiece.Japanese>().map { it.text }

    /** The id the story tools give [story]'s note runs, read, beside the chapter (arrival/which-way/notes). */
    fun notesId(story: PathStory) = story.id + "/notes"

    /**
     * A grammar point's note, as the word pane's grammar card shows it, cut into English and Japanese as a chapter's
     * notes are ([notes]), so its Japanese shows furigana and romaji as the story's does (#1693). Its runs are numbered
     * from 0, and its example is the run after them ([pointRuns]).
     */
    fun pointNote(point: GrammarPoint): List<LessonPiece> = pieces(point.note, 0).fold(ArrayList<LessonPiece>()) { out, piece ->
        // A kana named as itself (Written を but read お) is English: one piece with the English around it, so its
        // line breaks between words as text does.
        val last = out.lastOrNull()
        if (piece is LessonPiece.English && last is LessonPiece.English) out[out.size - 1] = LessonPiece.English(last.text + piece.text) else out += piece
        out
    }

    /** Every run of Japanese in [point]'s note, numbered as [pointNote] numbers them, then its example. */
    fun pointRuns(point: GrammarPoint): List<String> =
        pointNote(point).filterIsInstance<LessonPiece.Japanese>().map { it.text } + point.example

    /** The id the story tools give [point]'s runs, read: all of them in one small file, read once a grammar card needs one. */
    fun pointId(point: GrammarPoint) = "_points/" + point.id

    /**
     * Readings written in brackets after a word in a note, 母 (はは): the app
     * shows a word's reading itself. A kana named as a sound (ends in い) isn't one.
     */
    fun writtenReadings(text: String): List<String> = WRITTEN_READING.findAll(text).map { it.groupValues[1] }.toList()

    /** [text] cut into English and Japanese, its Japanese runs numbered from [first]. */
    private fun pieces(text: String, first: Int): List<LessonPiece> {
        var run = first
        return split(text).map { (japanese, part) ->
            if (japanese && !fragment(part)) LessonPiece.Japanese(part, run++) else LessonPiece.English(part)
        }
    }

    /**
     * English cut into its runs of Japanese and the rest, each with whether
     * it's Japanese: "add ら: 勝ったら, if" is English, ら, English, 勝ったら,
     * English. A run is kana or kanji, with any Japanese punctuation or ～ in it.
     */
    fun split(text: String): List<Pair<Boolean, String>> {
        val out = ArrayList<Pair<Boolean, String>>()
        var last = 0
        for (m in JAPANESE.findAll(text)) {
            if (m.range.first > last) out += false to text.substring(last, m.range.first)
            out += true to m.value
            last = m.range.last + 1
        }
        if (last < text.length) out += false to text.substring(last)
        return out
    }

    private val WRITTEN_READING = Regex("[\\u3040-\\u30FF\\u3400-\\u4DBF\\u4E00-\\u9FFF々]\\s*[(（]([\\u3040-\\u30FFー]+)[)）]")

    private const val MARKS = "～〜「」『』、。！？…"
    private const val PAUSES = "、。！？…"

    // Kana, kanji and the marks that go with them; a run needs at least one kana or kanji.
    private val JAPANESE = Regex("[～〜「」『』、。！？…ー]*[\\u3040-\\u30FF\\u3400-\\u4DBF\\u4E00-\\u9FFF々][\\u3040-\\u30FF\\u3400-\\u4DBF\\u4E00-\\u9FFF々～〜「」『』、。！？…ー]*")
}
