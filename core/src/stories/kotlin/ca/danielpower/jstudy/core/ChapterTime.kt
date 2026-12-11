package ca.danielpower.jstudy.core

/**
 * A chapter's pages as the horizontal reader sets them, and how long a from-zero beginner takes to read them: the
 * long-chapter warning and the split planner both go by it, so they agree (#1747). The page is StoryLayoutTest's,
 * whose numbers are these: a phone's reading area in dp, widths estimated (a full-width character one em, others
 * half, furigana at the reader's ratio), so it's close to a real page, not a font's exact fit.
 */
object ChapterTime {
    /** The emulator's 411 dp wide less PAGE_PADDING_H on each side and the 2 dp spare, as StoryPages takes it. */
    const val WIDTH = 411f - 2 * 24f - 2f

    /** About the height of its page. */
    const val HEIGHT = 640f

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
     * How many characters each page of [paragraphs] has, set horizontally at [em] with furigana, [speakers] each
     * paragraph's speaker (from [Speech.speakers]), as the reader sets it.
     */
    fun pages(paragraphs: List<List<ReadingWord>>, speakers: List<String?>, em: Float = DEFAULT_SIZE): List<Int> {
        if (paragraphs.isEmpty()) return emptyList()
        val flows = flows(paragraphs, em, ruby = true)
        val columns = Speech.columns(speakers.take(paragraphs.size), Speech.longestName(WIDTH)) { textWidth(it, em * NAME_RATIO) + em * NAME_GAP }
        val lines = flows.mapIndexed { p, flow -> HorizontalText.spoken(flow, WIDTH, columns.getOrNull(p) ?: 0f, em, margin = 24f).lines }
        return HorizontalText.pages(flows, lines, lineHeight(em), PARAGRAPH_GAP, HEIGHT).map { page ->
            page.sumOf { line -> line.words.sumOf { flows[line.paragraph][it].text.length } }
        }
    }

    /** Minutes to read pages of [pages] characters at a beginner's pace. */
    fun minutes(pages: List<Int>): Double = pages.sumOf { it * SECONDS_PER_CHAR + SECONDS_PER_PAGE } / 60

    /** Minutes for a beginner to read [paragraphs], [speakers] each one's speaker. */
    fun minutes(paragraphs: List<List<ReadingWord>>, speakers: List<String?>): Double = minutes(pages(paragraphs, speakers))
}
