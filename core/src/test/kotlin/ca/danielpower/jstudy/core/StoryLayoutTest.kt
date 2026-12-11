package ca.danielpower.jstudy.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Sets every chapter of the bundled stories as the reader does, horizontally
 * and vertically, at each text size with the system's text at 1.0 and 2.0,
 * with furigana and without, and checks that no line, column or page starts
 * with closing punctuation, a small kana or ー (#972), and, horizontally,
 * that no speaker's name sits on a line of its own over a quote whose
 * opening would fit beside it (#1724).
 * Widths are estimated
 * (a full-width character one em, others half, furigana at the reader's
 * ratio), so it catches what the rules allow, not a font's exact fit.
 * Skipped where the dictionary isn't built.
 */
class StoryLayoutTest {
    // The reader's numbers, copied from the app (ui/StoryWords.kt and ui/VerticalStory.kt
    // unless said otherwise): change them here when they change there.

    /** ReaderStyle.SIZES (data/ReaderModels.kt). */
    private val sizes = listOf(22, 26, 30, 34)
    private val scales = listOf(1.0f, 2.0f)

    /**
     * How tall [sp] is drawn, in dp, with the system's text at [scale]: Android 14
     * and later grow large text less than small, so 34 is about 41. The table is
     * Android's FontScaleConverterFactory's for 2.0.
     */
    private fun dp(sp: Float, scale: Float): Float {
        if (scale == 1.0f) return sp
        val from = floatArrayOf(8f, 10f, 12f, 14f, 18f, 20f, 24f, 30f, 100f)
        val to = floatArrayOf(16f, 20f, 24f, 26f, 30f, 34f, 36f, 38f, 100f)
        val i = from.indexOfLast { it <= sp }.coerceIn(0, from.size - 2)
        return to[i] + (sp - from[i]) / (from[i + 1] - from[i]) * (to[i + 1] - to[i])
    }

    /**
     * A phone's reading area in dp: the emulator's 411 wide less PAGE_PADDING_H on each
     * side and the 2dp spare, as StoryPages takes it, and about the height of its page.
     */
    private val width = 411f - 2 * 24f - 2f
    private val height = 640f

    /** RUBY_RATIO. */
    private val rubyRatio = 10f / 22f

    /** NAME_RATIO and NAME_GAP: a speaker's name, and the space after it, in ems. */
    private val nameRatio = 0.7f
    private val nameGap = 0.25f

    /** PAGE_PADDING (vertical pages, and above and below horizontal ones) and PARAGRAPH_GAP. */
    private val pagePadding = 16f
    private val paragraphGap = 16f

    private fun charWidth(c: Int, em: Float) = if (c < 0x2000 || c in 0xff61..0xff9f) em * 0.55f else em

    private fun textWidth(text: String, em: Float) = text.codePoints().toArray().sumOf { charWidth(it, em).toDouble() }.toFloat()

    private fun starts(text: String) = text.isNotEmpty() && !Kinsoku.mayBreak("", text)

    /** Each place a speaker's name sat on a line of its own, found by the walk (#1724). */
    private val alone = mutableListOf<String>()

    @Test
    fun `no line, column or page of a chapter starts with closing punctuation, and no speaker's name ends a line alone`() {
        val problems = mutableListOf<String>()
        BundledStories.tools().let { tools ->
            val chapters = tools.catalog.series.flatMap { it.chapters }.map { it.story }
            for (story in chapters) {
                val paragraphs = tools.text[story.id] ?: continue
                val speakers = Speech.speakers(story.body)
                for (size in sizes) for (scale in scales) for (ruby in listOf(true, false)) {
                    val em = dp(size.toFloat(), scale)
                    val where = "${story.id} at $size × $scale${if (ruby) " with furigana" else ""}"
                    horizontal(paragraphs, speakers, em, ruby, where)?.let { problems += "$where, horizontal: $it" }
                    vertical(paragraphs, speakers, em, ruby)?.let { problems += "$where, vertical: $it" }
                }
            }
        }
        assertTrue(problems.isEmpty(), "${problems.size} breaks:\n" + problems.take(40).joinToString("\n"))
        // A name on a line of its own read as a line with nothing said; the quote's start stays beside it, wherever
        // its opening fits there (「ありがとうございます。」 beside a name at 26 has no room, and its name goes above).
        assertTrue(alone.isEmpty(), "${alone.size} names alone on a line:\n" + alone.take(40).joinToString("\n"))
    }

    /** The first line or page that starts with closing punctuation, as the horizontal reader sets it. */
    private fun horizontal(paragraphs: List<List<ReadingWord>>, speakers: List<String?>, em: Float, ruby: Boolean, where: String): String? {
        val flows = paragraphs.map { words ->
            words.mapIndexed { i, word ->
                val boxes = boxes(word, em, ruby)
                val after = RubyFit.after(words.getOrNull(i + 1)?.let { boxes(it, em, ruby).firstOrNull() })
                FlowWord(word.surface, RubyFit.places(boxes, em, after).sumOf { it.width.toDouble() }.toFloat(), overhang = RubyFit.overhang(boxes, em, after))
            }
        }
        val columns = Speech.columns(speakers.take(paragraphs.size), Speech.longestName(width)) { textWidth(it, em * nameRatio) + em * nameGap }
        val spoken = flows.mapIndexed { p, flow -> HorizontalText.spoken(flow, width, columns.getOrNull(p) ?: 0f, em, margin = 24f) }
        for ((p, set) in spoken.withIndex()) {
            val column = columns.getOrNull(p) ?: 0f
            if (set.above && opens(flows[p], em) <= width - column) alone += "$where: ${speakers[p]} over ${text(flows[p], flows[p].indices)}"
        }
        val lines = spoken.map { it.lines }
        for ((p, paragraph) in lines.withIndex()) for ((n, line) in paragraph.withIndex()) {
            if (n == 0 || line.isEmpty() || !starts(flows[p][line.first].text) || nothingToCarry(flows[p], paragraph[n - 1])) continue
            return "a line starts with ${text(flows[p], line)}: " + paragraph.joinToString(" / ") { text(flows[p], it) }
        }
        // RUBY_LINE and TEXT_LINE.
        val lineHeight = em * rubyRatio * 1.2f + em * 1.5f
        HorizontalText.pages(flows, lines, lineHeight, paragraphGap, height).forEachIndexed { k, page ->
            val first = page.firstOrNull { !it.words.isEmpty() } ?: return@forEachIndexed
            // A paragraph may open with …; only a page breaking one may not.
            val opens = lines[first.paragraph].first { !it.isEmpty() } == first.words
            if (k > 0 && !opens && starts(flows[first.paragraph][first.words.first].text)) return "page ${k + 1} starts with ${text(flows[first.paragraph], first.words)}"
        }
        return null
    }

    /**
     * How wide a quote's opening is: its 「 and first word, with whatever no line may part from them, closing marks
     * after it too, less the [em] a closing mark may hang past the line's end. Only a name beside which even that
     * can't start may sit on a line of its own.
     */
    private fun opens(flow: List<FlowWord>, em: Float): Float {
        var end = 0
        while (end < flow.lastIndex && (flow[end + 1].glued || !Kinsoku.mayBreak(flow[end].text, flow[end + 1].text))) end++
        val hangs = if (end > 0 && Kinsoku.mayHang(flow[end].text)) minOf(em, flow[end].width) else 0f
        return (0..end).sumOf { flow[it].width.toDouble() }.toFloat() - hangs
    }

    private fun text(flow: List<FlowWord>, line: IntRange) = line.joinToString("") { flow[it].text }

    /**
     * Whether the rules leave no break in [line] (before its closing marks)
     * to carry words down from: one long word, or 「 and one. Only breaking
     * inside the word would keep the next line from starting with a mark
     * then (「いらっしゃいませ！」 at the largest text), and words don't break.
     */
    private fun nothingToCarry(flow: List<FlowWord>, line: IntRange): Boolean {
        if (line.isEmpty()) return false
        var end = line.last
        while (end > line.first && Kinsoku.mayHang(flow[end].text)) end--
        return (line.first + 1..end).none { Kinsoku.mayBreak(flow[it - 1].text, flow[it].text) }
    }

    private fun boxes(word: ReadingWord, em: Float, ruby: Boolean) = word.ruby.map { part ->
        val reading = part.ruby?.takeIf { ruby }
        RubyBox(textWidth(part.base, em), reading?.let { it.codePointCount(0, it.length) * em * rubyRatio } ?: 0f, bare = part.ruby == null)
    }

    /** The first column or page that starts with closing punctuation, as the vertical reader sets it. */
    private fun vertical(paragraphs: List<List<ReadingWord>>, speakers: List<String?>, em: Float, ruby: Boolean): String? {
        // VerticalStory's cells: 1.15 of the text and of its furigana, and 0.45 of a cell between columns.
        val cell = em * 1.15f
        val rubyCell = em * rubyRatio * 1.15f
        val gap = cell * 0.45f
        val rows = ((height / cell).toInt() - 1).coerceAtLeast(4)
        val perPage = ((width + 2 * 24f + 2f - 2 * pagePadding + gap) / (cell + rubyCell + gap)).toInt().coerceAtLeast(1)
        val longest = Speech.longestName(rows.toFloat(), nameGap)
        val names = Speech.columns(speakers.take(paragraphs.size), longest) { it.length * nameRatio }
        val runs = paragraphs.flatMapIndexed { p, words ->
            var start = true
            words.flatMap { word ->
                word.ruby.flatMap { part ->
                    val chars = part.base.codePoints().toArray().map { String(Character.toChars(it)) }.filter { it.isNotBlank() }
                    val pieces = if (ruby && part.ruby != null) listOf(chars) else chars.map { listOf(it) }
                    pieces.filter { it.isNotEmpty() }.map { piece ->
                        val n = names.getOrNull(p)
                        val indent = n?.let { r -> kotlin.math.ceil(r + nameGap).toInt() }
                        (if (indent == null) VerticalRun(piece, start) else VerticalRun(piece, start, indent = indent, wrapIndent = if (n > longest) 1 else indent + 1)).also { start = false }
                    }
                }
            }
        }
        val spots = VerticalText.paginate(runs, VerticalText.place(runs, rows), perPage)
        val firstInColumn = spots.indices.groupBy { spots[it].col }.mapValues { (_, ks) -> ks.minBy { spots[it].row } }
        for ((col, k) in firstInColumn) {
            if (!runs[k].paragraphStart && starts(runs[k].chars.first())) {
                val page = col / perPage
                return (if (col % perPage == 0) "page ${page + 1}" else "a column") + " starts with ${runs[k].chars.joinToString("")}"
            }
        }
        return null
    }
}
