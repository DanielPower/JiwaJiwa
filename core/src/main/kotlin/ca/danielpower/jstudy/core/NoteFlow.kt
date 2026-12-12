package ca.danielpower.jstudy.core

/**
 * How English with Japanese in it flows into lines: a chapter's note in the reader's pane, a grammar point's note in
 * the word pane, and a lesson's summary and notes. Each child is a word of English with the space after it, or
 * Japanese, and the app breaks them by the reader's rules ([HorizontalText.lines], [Kinsoku.mayBreak]), so no wrapped
 * line starts with 。、！？」 or a small kana: the word before goes down with it (#1838). English never hangs a mark
 * past the line's end, as a story's Japanese does; it has no card side to hang into.
 */
object NoteFlow {
    private val WORD = Regex("\\S+\\s*|\\s+")

    /** Opening brackets at the end of a note's English, which go on the line of the Japanese after them. */
    private val OPENING = Regex("[(（「『\\[]+$")

    /** The punctuation (and a space) right after Japanese, which stays on its line ("おお, but"). */
    private val TAIL = Regex("^\\S*\\s?")

    /** [text] a word at a time, each with the spaces after it, so a line breaks between words as text would. */
    fun englishWords(text: String): List<String> = WORD.findAll(text).map { it.value }.toList()

    /**
     * Whether a word of English is only a Japanese mark it's about ("。 ends a sentence", "A line in 「」"). It's drawn
     * as a character shown in its square, not as punctuation ending the English before it, which read as a stray dot
     * where it started the note.
     */
    fun namedMark(word: String): Boolean = word.trim().let { mark -> mark.isNotEmpty() && mark.all { it in MARKS } }

    private const val MARKS = "。、！？「」『』（）"

    /**
     * One child of a note's line: a word of English, or the Japanese of piece [japanese] (its run drawn read, with
     * furigana and romaji), with the opening bracket before it ([lead]) and the punctuation after it ([tail]) that go
     * on its line.
     */
    class Child(val text: String, val japanese: Int? = null, val lead: String = "", val tail: String = "") {
        /** What it shows, for the line-break rules. */
        val shown: String get() = lead + text + tail
    }

    /** A chapter's or grammar point's note as the reader's pane flows it, [read] saying which pieces are drawn read. */
    fun note(pieces: List<LessonPiece>, read: (Int) -> Boolean): List<Child> {
        fun text(k: Int) = when (val piece = pieces[k]) {
            is LessonPiece.English -> piece.text
            is LessonPiece.Japanese -> piece.text
        }
        fun plain(k: Int) = k in pieces.indices && !read(k)
        val out = ArrayList<Child>()
        // How much of this piece went with the Japanese before it.
        var drop = 0
        for (k in pieces.indices) {
            val all = text(k).drop(drop)
            drop = 0
            if (!read(k)) {
                val own = if (k + 1 in pieces.indices && read(k + 1)) all.dropLast(OPENING.find(all)?.value.orEmpty().length) else all
                englishWords(own).mapTo(out) { Child(it) }
                continue
            }
            val tail = (k + 1).takeIf(::plain)?.let { TAIL.find(text(it))?.value }.orEmpty()
            val lead = (k - 1).takeIf(::plain)?.let { OPENING.find(text(it))?.value }.orEmpty()
            out += Child(text(k), japanese = k, lead = lead, tail = tail)
            drop = tail.length
        }
        return out
    }

    /**
     * A lesson's summary or note piece as its page flows it ([words] of a run drawn read, else the piece's text a word
     * at a time), each child's text.
     */
    fun lesson(piece: LessonPiece, words: List<String>?): List<String> = when {
        !words.isNullOrEmpty() -> words
        else -> englishWords((piece as? LessonPiece.English)?.text ?: (piece as LessonPiece.Japanese).text)
    }
}
