package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Sets every chapter of the bundled stories horizontally on the narrowest phone the reader supports (360 dp), at
 * each text size with the system's text at 1.0 and 2.0, with furigana and without, and checks that every line is
 * drawn at the page's size: no line is wider than the page, beyond a closing mark's hang into the margin, so no word
 * needs drawing smaller to fit (#2022: あけましておめでとうございます was drawn smaller than the lines round it, as
 * the reader shrank a word too wide for a line, #1346). A word that wide breaks inside it ([WideWords]), and no line
 * starts with closing punctuation, a small kana or ー. And no page holds more lines than it's tall. Widths are
 * estimated as in [StoryLayoutTest]. Skipped where the dictionary isn't built.
 */
class LineFitTest {
    /** ReaderStyle.SIZES (data/ReaderModels.kt). */
    private val sizes = listOf(22, 26, 30, 34)
    private val scales = listOf(1.0f, 2.0f)

    /** A 360 dp phone less PAGE_PADDING_H on each side and the 2 dp spare, as StoryPages takes it. */
    private val width = 360f - 2 * 24f - 2f

    /** PAGE_PADDING_H, which closing punctuation may hang into. */
    private val margin = 24f

    /**
     * Pages on that phone: at 1.0 the emulator's page less the 274 dp it's taller (914 × 640), at 2.0 less that and
     * the larger pane, and the emulator's own.
     */
    private fun heights(scale: Float) =
        if (scale == 1.0f) listOf(ChapterTime.PAGE_HEIGHT, ChapterTime.PAGE_HEIGHT - 274f * 0.7f) else listOf(ChapterTime.LARGE_PAGE_HEIGHT, ChapterTime.LARGE_PAGE_HEIGHT - 274f * 0.7f)

    /** StoryLayoutTest's: how tall [sp] is drawn, in dp, with the system's text at [scale] (Android's 2.0 table). */
    private fun dp(sp: Float, scale: Float): Float {
        if (scale == 1.0f) return sp
        val from = floatArrayOf(8f, 10f, 12f, 14f, 18f, 20f, 24f, 30f, 100f)
        val to = floatArrayOf(16f, 20f, 24f, 26f, 30f, 34f, 36f, 38f, 100f)
        val i = from.indexOfLast { it <= sp }.coerceIn(0, from.size - 2)
        return to[i] + (sp - from[i]) / (from[i + 1] - from[i]) * (to[i + 1] - to[i])
    }

    /** The kana a learner fresh from the five warm-ups hasn't practised, who reads romaji over the rest. */
    private val warmUp = KanaCourse.units.map { it.text }.toSet() - "あいうえおかきくけこさしすせそたちつてとなにぬねの".map { it.toString() }.toSet()

    /** Each paragraph where a line starts with a mark after one that couldn't break. */
    private val stuckLines = mutableListOf<String>()

    @Test
    fun `every line of every chapter is drawn at the page's size on a 360 dp phone, and no page overflows`() {
        val problems = mutableListOf<String>()
        var split = 0
        val tools = BundledStories.tools()
        for (story in tools.catalog.series.flatMap { it.chapters }.map { it.story }) {
            val paragraphs = tools.text[story.id] ?: continue
            val speakers = Speech.speakers(story.body)
            for (size in sizes) for (scale in scales) {
                val em = dp(size.toFloat(), scale)
                val rubyEm = dp(size * ChapterTime.RUBY_RATIO, scale)
                val sets = listOf(true to emptySet(), false to emptySet<String>()) + if (scale == 2.0f) listOf(true to warmUp) else emptyList()
                for ((ruby, unread) in sets) {
                    val where = "${story.id} at $size × $scale${if (unread.isNotEmpty()) " with romaji" else if (ruby) " with furigana" else ""}"
                    val columns = Speech.columns(speakers.take(paragraphs.size), Speech.messagesIn(speakers, paragraphs), em * ChapterTime.NAME_RATIO * Speech.MESSAGE_MARK, Speech.longestName(width)) {
                        ChapterTime.textWidth(it, em * ChapterTime.NAME_RATIO) + em * ChapterTime.NAME_GAP
                    }
                    val whole = ChapterTime.flows(paragraphs, em, ruby, rubyEm, unread)
                    val wrapped = ChapterTime.wrap(paragraphs, whole, columns, em, ruby, rubyEm, unread, width)
                    split += wrapped.count { it.first.split }
                    val flows = wrapped.map { it.first.words }
                    val spoken = wrapped.map { it.second }
                    // No word is broken where the quote would fit whole with its speaker's name above it (#2091's review).
                    wrapped.forEachIndexed { p, (flow, set) ->
                        val column = columns.getOrNull(p) ?: return@forEachIndexed
                        if (!flow.split) return@forEachIndexed
                        val above = HorizontalText.spokenAbove(whole[p], width, em, margin)
                        if (over(listOf(whole[p]), listOf(above), listOf(column), em, mutableListOf(), strict = true) == null) problems += "$where: broken though it fits whole under the name: " + set.lines.joinToString(" / ") { l -> l.joinToString("") { flow.words[it].text } }
                    }
                    over(flows, spoken, columns, em, stuckLines)?.let { problems += "$where: $it" }
                    val lineHeight = ChapterTime.lineHeight(em, rubyEm)
                    for (height in heights(scale)) {
                        val pages = HorizontalText.pages(flows, spoken.map { it.lines }, lineHeight, ChapterTime.PARAGRAPH_GAP, height)
                        pages.withIndex().firstOrNull { (_, page) ->
                            page.size > 1 && page.size * lineHeight + page.zipWithNext().count { (a, b) -> a.paragraph != b.paragraph } *
                                HorizontalText.pageGap(page, lineHeight, ChapterTime.PARAGRAPH_GAP, height) > height + 0.5f
                        }?.let { (k, page) -> problems += "$where, ${height.toInt()} dp tall: page ${k + 1} of ${page.size} lines overflows" }
                    }
                }
            }
        }
        println("$split paragraphs with a word broken inside it; ${stuckLines.size} lines start with a mark after a kanji run too wide to break:")
        stuckLines.distinct().forEach { println("  $it") }
        assertTrue(problems.isEmpty(), "${problems.size} chapters with a line too wide or a page too tall:\n" + problems.take(40).joinToString("\n"))
    }

    /**
     * The first line whose words are wider than the page, or that starts with a closing mark. Closing punctuation
     * ending a line may hang past it, as [HorizontalText.lines] hangs it, by up to a character in all ([em]).
     */
    private fun over(flows: List<List<FlowWord>>, spoken: List<SpokenLines>, columns: List<Float?>, em: Float, stuckSink: MutableList<String>, strict: Boolean = false): String? {
        for ((p, set) in spoken.withIndex()) {
            val flow = flows[p]
            val column = columns.getOrNull(p)
            set.lines.forEachIndexed { n, line ->
                if (line.isEmpty()) return@forEachIndexed
                val start = when {
                    column == null -> 0f
                    line.first == 0 -> set.firstStart(column, em)
                    else -> set.wrapStart(column, em)
                }
                var tail = line.last + 1
                while (tail - 1 > line.first && Kinsoku.mayHang(flow[tail - 1].text)) tail--
                val body = (line.first until tail).sumOf { flow[it].width.toDouble() }.toFloat() + if (tail > line.last) flow[line.last].overhang else 0f
                val hung = (tail..line.last).sumOf { flow[it].width.toDouble() }.toFloat()
                val room = width - start
                val text = line.joinToString("") { flow[it].text }
                // Where the rules leave no break in the line, only a kanji run with its furigana is too wide to break.
                val stuck = !strict && unbreakable(flow, line)
                val all = set.lines.joinToString(" / ") { l -> l.joinToString("") { flow[it].text } }
                if (body > room + 0.5f) return "$text is ${"%.0f".format(body - room)} dp too wide (would be drawn at ${"%.2f".format(room / body)} of its size): $all"
                if (body + hung > room + em + 0.5f && !stuck) return "$text hangs ${"%.0f".format(body + hung - room)} dp past the line: $all"
                // Strictly, no line may break where the rules don't allow (after 「『, before 。), whatever was before it.
                if (strict && n > 0 && line.first > 0 && !Kinsoku.mayBreak(flow[line.first - 1].text, flow[line.first].text)) return "a line breaks inside a run at $text: $all"
                val first = flow[line.first].text
                // Closing punctuation, a small kana or ー starts one only after a line the rules left no break in, a kanji
                // run whose furigana shows being the one piece of a word that can't break (『大丈夫』って), where the
                // mark wraps rather than run off the screen ([HorizontalText.lines]).
                if (n > 0 && line.first > 0 && !Kinsoku.mayBreak("", first)) {
                    if (strict || !unbreakable(flow, set.lines[n - 1])) return "a line starts with $text: $all"
                    stuckSink += all
                }
            }
        }
        return null
    }

    /** Whether the rules leave no break in [line] before its closing marks to carry words down from: a word and its brackets. */
    private fun unbreakable(flow: List<FlowWord>, line: IntRange): Boolean {
        if (line.isEmpty()) return false
        var end = line.last
        while (end > line.first && Kinsoku.mayHang(flow[end].text)) end--
        return (line.first + 1..end).none { Kinsoku.mayBreak(flow[it - 1].text, flow[it].text) }
    }
}
