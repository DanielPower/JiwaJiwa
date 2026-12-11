package ca.danielpower.jstudy.core

/**
 * A chapter's pages as the horizontal reader sets them, and how long a from-zero beginner takes to read them: the
 * long-chapter warning and the split planner both go by it, so they agree (#1747). It counts what the learner
 * reads in that sitting: every character the pages show, speakers' names too, the chapter's notes, and the lesson
 * that opens before it ([lesson]). The line is StoryLayoutTest's, whose numbers are these: a phone's reading area in
 * dp, widths estimated (a full-width character one em, others half, furigana at the reader's ratio), so it's close
 * to a real page, not a font's exact fit.
 */
object ChapterTime {
    /** The emulator's 411 dp wide less PAGE_PADDING_H on each side and the 2 dp spare, as StoryPages takes it. */
    const val WIDTH = 411f - 2 * 24f - 2f

    /** About the height of its page, for StoryLayoutTest's checks. */
    const val HEIGHT = 640f

    /**
     * The height pages are timed at: the reader's page on that emulator (411 × 914 dp) under its title and the word
     * pane, less PAGE_PADDING above and below and the page number's 28 dp, measured from the JWJ Student's screens
     * (#1747: Daichi is 10 pages there, as here, where [HEIGHT] made it 7).
     */
    const val PAGE_HEIGHT = 508f

    /** RUBY_RATIO. */
    const val RUBY_RATIO = 10f / 22f

    /** NAME_RATIO and NAME_GAP: a speaker's name, and the space after it, in ems. */
    const val NAME_RATIO = 0.7f
    const val NAME_GAP = 0.25f

    /** PAGE_PADDING (vertical pages, and above and below horizontal ones) and PARAGRAPH_GAP. */
    const val PAGE_PADDING = 16f
    const val PARAGRAPH_GAP = 16f

    /** The reader's default text size (ReaderStyle), with the system's text at 1.0 and furigana on. */
    const val DEFAULT_SIZE = 26f

    /**
     * A from-zero beginner's pace: JWJ Student's model, 1.2 s a character and 10 s a page, the walk's
     * `WalkPace.BEGINNER` in IntroPathBundledTest (#1655), agreed with Lesson Planner for #1747. Not the app's
     * `StudyTime.pageCap` (20 s and 3 s a character), which is the most a page may count, not an estimate.
     */
    const val SECONDS_PER_CHAR = 1.2
    const val SECONDS_PER_PAGE = 10.0

    /**
     * English read in that sitting (a lesson's summary, notes and lines' English, a chapter's notes): the JWJ Student's
     * model, as for the pages, which reads Japanese written in it at [SECONDS_PER_CHAR].
     */
    const val ENGLISH_WORDS_PER_MINUTE = 170.0

    /** A foundation chapter over this many minutes at [SECONDS_PER_CHAR] is a warning: look for a scene break to split at. */
    const val LONG_MINUTES = 12.0

    fun charWidth(c: Int, em: Float) = if (c < 0x2000 || c in 0xff61..0xff9f) em * 0.55f else em

    fun textWidth(text: String, em: Float) = text.codePoints().toArray().sumOf { charWidth(it, em).toDouble() }.toFloat()

    /** A word's pieces as boxes: its base, and its furigana when [ruby]. */
    fun boxes(word: ReadingWord, em: Float, ruby: Boolean) = word.ruby.map { part ->
        val reading = part.ruby?.takeIf { ruby }
        RubyBox(textWidth(part.base, em), reading?.let { it.codePointCount(0, it.length) * em * RUBY_RATIO } ?: 0f, bare = part.ruby == null)
    }

    /** Each paragraph's words as the reader flows them. */
    fun flows(paragraphs: List<List<ReadingWord>>, em: Float, ruby: Boolean): List<List<FlowWord>> = paragraphs.map { words ->
        words.mapIndexed { i, word ->
            val boxes = boxes(word, em, ruby)
            val after = RubyFit.after(words.getOrNull(i + 1)?.let { boxes(it, em, ruby).firstOrNull() })
            FlowWord(word.surface, RubyFit.places(boxes, em, after).sumOf { it.width.toDouble() }.toFloat(), overhang = RubyFit.overhang(boxes, em, after))
        }
    }

    /** The height of a line of text with its furigana: RUBY_LINE and TEXT_LINE. */
    fun lineHeight(em: Float) = em * RUBY_RATIO * 1.2f + em * 1.5f

    /**
     * How many characters each page of [paragraphs] shows, set horizontally at [em] with furigana, [speakers] each
     * paragraph's speaker (from [Speech.speakers]), as the reader sets it: its text, punctuation and quote marks, and
     * each speaker's name on the page where their line starts. Furigana isn't counted: it's a reading of a character
     * already counted.
     */
    fun pages(paragraphs: List<List<ReadingWord>>, speakers: List<String?>, em: Float = DEFAULT_SIZE): List<Int> {
        if (paragraphs.isEmpty()) return emptyList()
        val flows = flows(paragraphs, em, ruby = true)
        val columns = Speech.columns(speakers.take(paragraphs.size), Speech.longestName(WIDTH)) { textWidth(it, em * NAME_RATIO) + em * NAME_GAP }
        val lines = flows.mapIndexed { p, flow -> HorizontalText.spoken(flow, WIDTH, columns.getOrNull(p) ?: 0f, em, margin = 24f).lines }
        val named = HashSet<Int>()
        return HorizontalText.pages(flows, lines, lineHeight(em), PARAGRAPH_GAP, PAGE_HEIGHT).map { page ->
            page.sumOf { line ->
                val name = speakers.getOrNull(line.paragraph)?.takeIf { named.add(line.paragraph) }
                line.words.sumOf { flows[line.paragraph][it].text.length } + (name?.length ?: 0)
            }
        }
    }

    /** Minutes to read pages of [pages] characters at a beginner's pace. */
    fun minutes(pages: List<Int>): Double = pages.sumOf { it * SECONDS_PER_CHAR + SECONDS_PER_PAGE } / 60

    /** Minutes for a beginner to read [paragraphs], [speakers] each one's speaker. */
    fun minutes(paragraphs: List<List<ReadingWord>>, speakers: List<String?>): Double = minutes(pages(paragraphs, speakers))

    /**
     * Minutes for a beginner to read a chapter in one sitting: its pages, the [notes] it shows (each a tap on its 注
     * away), and [lessons], each lesson that opens before it ([lesson]).
     */
    fun minutes(paragraphs: List<List<ReadingWord>>, speakers: List<String?>, notes: List<String>, lessons: List<List<String>>): Double =
        minutes(paragraphs, speakers) + (notes + lessons.flatten()).sumOf(::seconds) / 60

    /** Whether [c] is Japanese as the reader counts it: kana, kanji, and Japanese punctuation and marks (～ 「 」 、). */
    fun japanese(c: Int) = c in 0x3000..0x30ff || c in 0x3400..0x4dbf || c in 0x4e00..0x9fff || c in 0xff00..0xffef

    /**
     * Seconds for a beginner to read [text]: each Japanese character at [SECONDS_PER_CHAR], and the English between
     * at [ENGLISH_WORDS_PER_MINUTE].
     */
    fun seconds(text: String): Double {
        val chars = text.codePoints().toArray()
        val english = String(chars.map { if (japanese(it)) ' '.code else it }.toIntArray(), 0, chars.size)
            .split(Regex("\\s+")).count { word -> word.any { it.isLetterOrDigit() } }
        return chars.count(::japanese) * SECONDS_PER_CHAR + english * 60 / ENGLISH_WORDS_PER_MINUTE
    }

    /**
     * What [topic]'s lesson shows before a chapter, above "More on …", a piece at a time: its pattern and English,
     * its summary, [lead] (the chapter's lead line and its English, with its speaker) in place of its first line, the
     * forms table, and its other lines (with their English) and notes. A topic about words has no lead and opens with
     * its own first line.
     */
    fun lesson(topic: GrammarTopic, lead: List<String>?): List<String> = buildList {
        add(topic.title)
        add(topic.titleEn)
        add(topic.summary)
        val lines = paragraphs(topic.page.body)
        for (i in 0 until minOf(topic.moreAt, lines.size)) {
            if (i == 0 && lead != null) addAll(lead)
            else {
                add(Speech.of(lines[i]).toString())
                topic.page.translations.getOrNull(i)?.let(::add)
            }
        }
        topic.forms?.let { f -> addAll(f.head); for (row in f.rows) { addAll(row.cells); add(row.english) } }
        addAll(topic.page.notes.filter { !it.more }.map { it.text })
    }
}
