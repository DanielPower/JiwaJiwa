package ca.danielpower.jstudy.core

import java.io.File
import kotlin.test.Test
import kotlin.math.roundToInt
import kotlin.test.assertTrue

/**
 * Sets every chapter of the bundled stories as the reader does, horizontally
 * and vertically, at each text size with the system's text at 1.0 and 2.0,
 * with furigana and without, and checks that no line, column or page starts
 * with closing punctuation, a small kana or ー (#972), and, horizontally,
 * that no page ends on a speaker's name row, parted from its line (#2146),
 * and that no chapter ends on a page of one
 * short line or column that the page before could have taken back or given
 * more to, nor gets round it by leaving the page before nearly empty (#1758,
 * #1769, #1812). Pages are the reader's real ones (#1812, #1818). Vertically, at
 * page heights between those too, no closing mark hung below a column's foot
 * reaches past the page's bottom padding (#1847), and no column holds only
 * opening brackets (#1848).
 * Widths are estimated
 * (a full-width character one em, others half, furigana at its own size),
 * so it catches what the rules allow, not a font's exact fit.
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
     * Android's FontScaleConverterFactory's for 2.0. Furigana goes through it on its own
     * (its sp, not the text's dp times RUBY_RATIO), as the reader sizes it.
     */
    private fun dp(sp: Float, scale: Float): Float {
        if (scale == 1.0f) return sp
        val from = floatArrayOf(8f, 10f, 12f, 14f, 18f, 20f, 24f, 30f, 100f)
        val to = floatArrayOf(16f, 20f, 24f, 26f, 30f, 34f, 36f, 38f, 100f)
        val i = from.indexOfLast { it <= sp }.coerceIn(0, from.size - 2)
        return to[i] + (sp - from[i]) / (from[i + 1] - from[i]) * (to[i + 1] - to[i])
    }

    // The page and its numbers are ChapterTime's, which the long-chapter warning and the split planner time.
    private val width = ChapterTime.WIDTH

    /**
     * The page heights with the system's text at [scale]: the reader's real page on the 411 × 914 dp emulator, under
     * the title and the word pane (ChapterTime.PAGE_HEIGHT, LARGE_PAGE_HEIGHT at 2.0, #1812), and a taller phone's.
     */
    private fun heights(scale: Float): List<Float> {
        val page = if (scale == 1.0f) ChapterTime.PAGE_HEIGHT else ChapterTime.LARGE_PAGE_HEIGHT
        return listOf(page, page + ChapterTime.HEIGHT - ChapterTime.PAGE_HEIGHT)
    }
    private val rubyRatio = ChapterTime.RUBY_RATIO
    private val nameRatio = ChapterTime.NAME_RATIO
    private val pagePadding = ChapterTime.PAGE_PADDING
    private val paragraphGap = ChapterTime.PARAGRAPH_GAP

    private fun textWidth(text: String, em: Float) = ChapterTime.textWidth(text, em)

    /** The kana a learner fresh from the five warm-ups hasn't practised: all but the あ, か, さ, た and な rows. */
    private val warmUp = KanaCourse.units.map { it.text }.toSet() - "あいうえおかきくけこさしすせそたちつてとなにぬねの".map { it.toString() }.toSet()

    private fun starts(text: String) = text.isNotEmpty() && !Kinsoku.mayBreak("", text)

    @Test
    fun `no line, column or page of a chapter starts with closing punctuation, and no speaker's name is parted from its line`() {
        val problems = mutableListOf<String>()
        BundledStories.tools().let { tools ->
            val chapters = tools.catalog.series.flatMap { it.chapters }.map { it.story }
            for (story in chapters) {
                val paragraphs = tools.text[story.id] ?: continue
                val speakers = story.shownSpeakers()
                for (size in sizes) for (scale in scales) {
                    val em = dp(size.toFloat(), scale)
                    val label = "${story.id} at $size × $scale"
                    // Furigana is sized on its own, so at 2.0 it grows more than the text it's over (#1812).
                    val rubyEm = dp(size * rubyRatio, scale)
                    for (ruby in listOf(true, false)) {
                        val furigana = if (ruby) " with furigana" else ""
                        for (height in heights(scale)) {
                            val where = "$label, ${height.toInt()} dp tall$furigana"
                            horizontal(paragraphs, speakers, story.sceneStarts, em, rubyEm, ruby, height, where, stages = story.stages)?.let { problems += "$where, horizontal: $it" }
                        }
                        for (height in verticalHeights(scale)) {
                            vertical(paragraphs, speakers, story.sceneStarts, size.toFloat(), scale, ruby, height, story.stages)?.let { problems += "$label, ${height.toInt()} dp tall$furigana, vertical: $it" }
                        }
                    }
                    // A beginner just past the warm-ups reads romaji over most kana, which breaks lines elsewhere: the
                    // issue's own short last page was one (#1812). Set where pages are short enough for the widow rule
                    // to bite, at 2.0.
                    if (scale == 2.0f) for (height in heights(scale)) {
                        val where = "$label, ${height.toInt()} dp tall with romaji"
                        horizontal(paragraphs, speakers, story.sceneStarts, em, rubyEm, true, height, where, unread = warmUp, stages = story.stages)?.let { problems += "$where, horizontal: $it" }
                    }
                }
            }
        }
        assertTrue(problems.isEmpty(), "${problems.size} breaks:\n" + problems.take(40).joinToString("\n"))
    }

    @Test
    fun `at any page height a mark hung below a vertical column keeps its ink inside the page's bottom padding, and no column starts with a closing mark or keeps only a 「`() {
        // Pages from the largest text's (418 dp) to a tall phone's, a dp at a time, so the room left
        // under a column's spare cell runs from none to nearly a cell (#1847). Where a mark can't hang, nothing else may leave a column starting with it (#1818).
        val heights = (418..640).map { it.toFloat() }
        val marks = "、。，．」』）】〕".toList()
        val problems = mutableListOf<String>()
        var hung = 0
        BundledStories.tools().let { tools ->
            for (story in tools.catalog.series.flatMap { it.chapters }.map { it.story }) {
                val paragraphs = tools.text[story.id] ?: continue
                val speakers = story.shownSpeakers()
                // A chapter's runs turn only on the column's rows, whatever the size, and how they're placed only on
                // which marks' ink the room under the spare cell takes, so each is set once.
                val sets = HashMap<Boolean, List<VerticalRun>>()
                val layouts = HashMap<Triple<Boolean, Int, Int>, Pair<String?, List<Pair<Int, Char>>>>()
                for (size in listOf(30f, 34f)) for (scale in scales) for (ruby in listOf(true, false)) {
                    val cell = dp(size * 1.15f, scale)
                    for ((rows, tall) in heights.groupBy { ((it / cell).toInt() - 1).coerceAtLeast(4) }) {
                        for (height in tall) {
                            val foot = (height + pagePadding) / cell - (rows + 1)
                            val (lone, hangs) = layouts.getOrPut(Triple(ruby, rows, marks.count { Kinsoku.inkDepth(it) <= foot })) {
                                val runs = sets.getOrPut(ruby) { verticalRuns(paragraphs, speakers, story.sceneStarts, ruby) }
                                val spots = placed(runs, rows, cell, height)
                                // A column that starts with a mark that can't start one (#1818) or holds only opening brackets,
                                // and each run whose last cell is below the spare one: that cell's row and its mark.
                                val opens = spots.indices.firstOrNull { k ->
                                    k > 0 && !runs[k].paragraphStart && spots[k].col != spots[k - 1].col && starts(runs[k].chars.first())
                                }?.let { k -> "a column starts with ${runs[k].chars.joinToString("")}" }
                                (opens ?: lone(runs, spots)) to spots.indices.mapNotNull { k ->
                                    val last = spots[k].row + runs[k].chars.size - 1
                                    if (last > rows) last to runs[k].chars.last().first() else null
                                }
                            }
                            fun where() = "${story.id} at ${size.toInt()} × $scale, ${height.toInt()} dp tall${if (ruby) " with furigana" else ""}"
                            lone?.let { problems += "${where()}: $it" }
                            for ((row, mark) in hangs) {
                                hung++
                                val ink = (row + Kinsoku.inkDepth(mark)) * cell
                                if (ink > height + pagePadding) {
                                    problems += "${where()}: $mark reaches ${"%.1f".format(ink - height - pagePadding)} dp past the padding"
                                }
                            }
                        }
                    }
                }
            }
        }
        println("$hung marks hung below a column; ${problems.size} problems")
        assertTrue(problems.isEmpty(), "${problems.size} hung marks past the padding, or columns starting with a closing mark or of only brackets:\n" + problems.take(40).joinToString("\n"))
    }

    /** The first line or page that starts with closing punctuation, as the horizontal reader sets it. */
    private fun horizontal(
        paragraphs: List<List<ReadingWord>>,
        speakers: List<String?>,
        scenes: Set<Int>,
        em: Float,
        rubyEm: Float,
        ruby: Boolean,
        height: Float,
        where: String,
        unread: Set<String> = emptySet(),
        stages: List<StageLine> = emptyList(),
    ): String? {
        // A word too wide for a line breaks inside it, as the reader breaks it (#2022).
        val wrapped = ChapterTime.wrap(paragraphs, ChapterTime.flows(paragraphs, em, ruby, rubyEm, unread), speakers, em, ruby, rubyEm, unread)
        val flows = wrapped.map { it.first.words }
        val spoken = wrapped.map { it.second }
        val lines = spoken.map { it.lines }
        for ((p, paragraph) in lines.withIndex()) for ((n, line) in paragraph.withIndex()) {
            if (n == 0 || line.isEmpty() || paragraph[n - 1].isEmpty() || !starts(flows[p][line.first].text) || nothingToCarry(flows[p], paragraph[n - 1])) continue
            return "a line starts with ${text(flows[p], line)}: " + paragraph.joinToString(" / ") { text(flows[p], it) }
        }
        val lineHeight = ChapterTime.lineHeight(em, rubyEm)
        val names = ChapterTime.nameHeights(paragraphs, wrapped, speakers, em, rubyEm, ruby, unread)
        // Stage lines (#2194) take their room as the reader gives it.
        val room = StageRoom.of(stages, lines, paragraphGap) { ChapterTime.stageHeight(it, em) }
        val pages = HorizontalText.pages(flows, lines, lineHeight, paragraphGap, height, scenes, room, names)
        pages.indexOfFirst { it.last().words.isEmpty() }.takeIf { it >= 0 }?.let { return "page ${it + 1} ends on a speaker's name" }
        // A last page of one line, or two shorter than a line, turned a page for almost nothing (#1758), where the page
        // before could fold it back or give it a paragraph and keep Widows.kept lines, a name over its quote among
        // them (#1812). At the largest text a page holds 4 lines, and short quotes often leave no such split.
        val perPage = (height / lineHeight).toInt()
        val floor = Widows.kept(perPage)
        val least = if (perPage <= HorizontalText.LARGE_TEXT_LINES) 0f else paragraphGap
        fun texts(page: List<TextLine>) = page.filter { !it.words.isEmpty() }
        // The reader's rule: two lines are short together where they're shorter than the chapter's longest line, not
        // the page's width, which a line hanging a mark past it can outrun (#2165's romaji put 「卵も？」 and 「…卵も。」
        // between the two).
        fun wide(line: TextLine) = line.words.sumOf { flows[line.paragraph][it].width.toDouble() }
        val longest = pages.flatten().maxOf(::wide)
        fun short(page: List<TextLine>) = texts(page).let { tail -> Widows.tail(tail.size, tail.sumOf(::wide), longest, perPage) }
        fun fits(page: List<TextLine>, gap: Float) =
            HorizontalText.tall(page, lineHeight, scenes, names) + room.on(page) + page.zipWithNext().count { (a, b) -> a.paragraph != b.paragraph } * gap <= height
        fun show(page: List<TextLine>) = texts(page).joinToString(" / ") { text(flows[it.paragraph], it.words) }
        if (pages.size > 1 && short(pages.last())) {
            val before = pages[pages.size - 2]
            val last = pages.last()
            if (fits(before + last, minOf(least, paragraphGap / 2))) return "it ends on a page of ${show(last)}, which fits on the page before"
            val gives = (1 until before.size).firstOrNull { i ->
                val moved = before.drop(i) + last
                before[i].paragraph != before[i - 1].paragraph && (i >= floor && i >= before.size - i || texts(last).size <= 1 && texts(before.take(i)).size >= maxOf(2, perPage / 2)) && fits(moved, least) && !short(moved)
            }
            if (gives != null) return "it ends on a page of ${show(last)}, though the page before could give it ${show(before.drop(gives))}"
        }
        // Nor does the page before it give the last its lines and keep fewer than that, or than half a page where the last
        // was a line alone (#2067): the short page would only move back one. A short page is fine where the paragraph after it was too tall to join it, as pages always broke.
        if (pages.size > 2) {
            val before = pages[pages.size - 2]
            val next = pages.last().first()
            val opens = lines[next.paragraph].first() == next.words
            if (before.size < minOf(floor, maxOf(2, perPage / 2)) && opens) {
                val gaps = before.zipWithNext().count { (a, b) -> a.paragraph != b.paragraph } + 1
                val both = before + lines[next.paragraph].map { TextLine(next.paragraph, it) }
                if (HorizontalText.tall(both, lineHeight, scenes, names) + gaps * paragraphGap <= height) {
                    return "the page before its last keeps only ${show(before)}"
                }
            }
        }
        pages.forEachIndexed { k, page ->
            val first = page.firstOrNull { !it.words.isEmpty() } ?: return@forEachIndexed
            // A paragraph may open with …; only a page breaking one may not.
            val opens = lines[first.paragraph].first { !it.isEmpty() } == first.words
            if (k > 0 && !opens && starts(flows[first.paragraph][first.words.first].text)) return "page ${k + 1} starts with ${text(flows[first.paragraph], first.words)}"
        }
        return null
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

    private fun boxes(word: ReadingWord, em: Float, ruby: Boolean) = ChapterTime.boxes(word, em, ruby)

    /**
     * The vertical reader's page heights with the system's text at [scale]: the real page, as tall as the horizontal
     * one at 1.0 and [pagePadding] shorter at 2.0, where horizontal pages halve their margins and vertical ones don't
     * (#1818), and a taller phone's.
     */
    private fun verticalHeights(scale: Float): List<Float> =
        if (scale == 1.0f) listOf(ChapterTime.PAGE_HEIGHT, ChapterTime.HEIGHT) else listOf(ChapterTime.LARGE_PAGE_HEIGHT - pagePadding, ChapterTime.HEIGHT)

    /** The phone widths vertical pages are set at: columns are as tall on each, but a narrower page holds fewer. */
    private val phones = listOf(411f, 360f)

    /**
     * The first column or page that starts with closing punctuation, or a chapter that ends on a short tail (#1769), as the
     * vertical reader sets it on each of [phones].
     */
    private fun vertical(
        paragraphs: List<List<ReadingWord>>, speakers: List<String?>, scenes: Set<Int>, size: Float, scale: Float, ruby: Boolean, height: Float,
        stages: List<StageLine> = emptyList(),
    ): String? {
        // VerticalStory's cells: 1.15 of the text and of its furigana, each in its own sp, and 0.45 of a cell between columns.
        val cell = dp(size * 1.15f, scale)
        val rubyCell = dp(size * rubyRatio * 1.15f, scale)
        val gap = cell * 0.45f
        val rows = ((height / cell).toInt() - 1).coerceAtLeast(4)
        val staged = stagesBefore(stages)
        val runs = verticalRuns(paragraphs, speakers, scenes, ruby, staged.keys)
        val placed = placed(runs, rows, cell, height)
        // Stage lines run sideways, as long as a column, each its wrapped lines wide (#2194).
        val stageWide = staged.mapValues { (_, texts) -> texts.sumOf { ChapterTime.stageHeight(it, dp(size, scale), rows * cell).toDouble() }.toFloat() }
        for ((n, phone) in phones.withIndex()) {
            val capacity = ((phone - 2 * pagePadding + gap) / (cell + rubyCell + gap)).coerceAtLeast(1f)
            // Each name's column, in columns: its characters, its furigana where it has kanji, and the room past it.
            val names = speakers.map { name ->
                val furigana = if (ruby && name.orEmpty().any { it in '\u4e00'..'\u9fff' }) rubyCell else 0f
                (cell * nameRatio + furigana + cell * 0.15f) / (cell + rubyCell + gap)
            }
            val owners = runs.indices.runningFold(-1) { p, k -> if (runs[k].paragraphStart) p + 1 else p }.drop(1)
            val name = { k: Int -> names.getOrElse(owners[k]) { 0f } }
            val columns = { wide: Float -> (wide + gap) / (cell + rubyCell + gap) }
            val stage = { k: Int -> stageWide[owners[k]]?.let(columns) ?: 0f }
            val after = stageWide.filterKeys { it >= paragraphs.size }.values.sum().takeIf { it > 0f }?.let(columns) ?: 0f
            val spots = VerticalText.paginate(runs, placed, capacity, stage, after, name)
            // Pages move whole columns, so what starts a column is the same at every width: checked at the first.
            if (n == 0) {
                lone(runs, spots)?.let { return it }
                val firstInColumn = spots.indices.groupBy { spots[it].col }.mapValues { (_, ks) -> ks.minBy { spots[it].row } }
                for ((col, k) in firstInColumn) {
                    if (!runs[k].paragraphStart && starts(runs[k].chars.first())) {
                        return (if (spots[k].along == 0f) "page ${spots[k].page + 1}" else "a column") + " starts with ${runs[k].chars.joinToString("")}"
                    }
                }
            }
            verticalEnd(runs, spots, capacity, name, stage)?.let { return "$it, ${phone.toInt()} dp wide" }
        }
        return null
    }

    /** The runs VerticalStory sets a chapter in. */
    private fun verticalRuns(paragraphs: List<List<ReadingWord>>, speakers: List<String?>, scenes: Set<Int>, ruby: Boolean, staged: Set<Int> = emptySet()): List<VerticalRun> =
        paragraphs.flatMapIndexed { p, words ->
            var start = true
            words.flatMap { word ->
                word.ruby.flatMap { part ->
                    val chars = part.base.codePoints().toArray().map { String(Character.toChars(it)) }.filter { it.isNotBlank() }
                    val pieces = if (ruby && part.ruby != null) listOf(chars) else chars.map { listOf(it) }
                    pieces.filter { it.isNotEmpty() }.map { piece ->
                        VerticalText.storyRun(piece, start, speakers.getOrNull(p) != null, Speech.opensQuote(words), scene = start && p in scenes, staged = p in staged).also { start = false }
                    }
                }
            }
        }

    /** [VerticalText.place] on a chapter's runs, with the share of a cell a page [height] tall has below a column's spare cell. */
    private fun placed(runs: List<VerticalRun>, rows: Int, cell: Float, height: Float) =
        VerticalText.place(runs, rows, foot = (height + pagePadding) / cell - (rows + 1))

    /**
     * A column of only opening brackets, 「『, the rest of its paragraph moved on to the next column: beside a
     * speaker's name it reads as the name with a stray bracket, and elsewhere as an empty quote (#1848).
     */
    private fun lone(runs: List<VerticalRun>, spots: List<VerticalSpot>): String? {
        var k = 0
        while (k < runs.size) {
            var end = k + 1
            while (end < runs.size && !runs[end].paragraphStart) end++
            val columns = (k until end).groupBy { spots[it].col }.values.map { ks -> ks.joinToString("") { runs[it].chars.joinToString("") } }
            columns.firstOrNull { column -> column.all { it.toString() in Kinsoku.OPENING } }?.let { return "a column holds only $it: " + columns.joinToString(" / ") }
            k = end
        }
        return null
    }

    /**
     * Whether a vertical chapter ends on a short tail, one column or two shorter together than its longest, that the
     * page before could have given a paragraph to and kept [VerticalText.kept] columns of text and as many as it
     * gave; or gave its columns and kept fewer, where the last page's first paragraph would have fit beside them; or
     * gave it the end of a paragraph shorter than [Kinsoku.MIN_PAGE_TAIL], which breaks a page inside a word
     * (お願いしま / す。」, #1769). Where every split leaves one page or the other too short, the tail stays, as in
     * [VerticalText.paginate].
     */
    private fun verticalEnd(runs: List<VerticalRun>, spots: List<VerticalSpot>, capacity: Float, name: (Int) -> Float, stage: (Int) -> Float = { 0f }): String? {
        val pageUnits = (capacity * 1000).toInt()
        val perPage = pageUnits / 1000
        val pages = spots.maxOf { it.page } + 1
        if (pages < 2) return null
        // Each column's paragraph, width and text, by how far along the pages it is, in thousandths of a column; a
        // speaker's name is a narrow column with no text before its quote's.
        val paragraph = HashMap<Int, Int>()
        val widths = HashMap<Int, Int>()
        val built = HashMap<Int, StringBuilder>()
        // The first column of each new scene, which has a blank one before it except at the head of a page (#2162).
        val scenes = HashSet<Int>()
        var p = -1
        runs.forEachIndexed { k, run ->
            if (run.paragraphStart || k == 0) p++
            val at = (spots[k].at * 1000).roundToInt()
            val named = if (run.paragraphStart && run.named) (name(k) * 1000).roundToInt() else 0
            // Stage lines (#2194) take their room before the name's column, as paginate places them.
            val staged = if (run.paragraphStart && run.staged) (stage(k) * 1000).roundToInt() else 0
            if (run.paragraphStart && run.scene) scenes += at - named - staged
            if (named > 0) {
                paragraph[at - named] = p
                widths[at - named] = named
            }
            if (staged > 0) {
                paragraph[at - named - staged] = p
                widths[at - named - staged] = staged
            }
            paragraph[at] = p
            widths[at] = 1000
            val column = built.getOrPut(at) { StringBuilder() }
            run.chars.forEach { column.append(it) }
        }
        val text = built.mapValues { it.value.toString() }
        val longest = text.values.maxOf { it.codePointCount(0, it.length) }
        fun page(n: Int) = paragraph.keys.filter { it / pageUnits == n }.sorted()
        fun room(cols: Collection<Int>) = cols.sumOf { widths.getValue(it) } + cols.drop(1).count { it in scenes } * 1000 <= pageUnits
        fun words(cols: List<Int>) = cols.mapNotNull { text[it] }
        fun tail(cols: List<Int>) = words(cols).let { Widows.tail(it.size, it.sumOf { t -> t.codePointCount(0, t.length) }.toDouble(), longest.toDouble(), perPage) }
        val before = page(pages - 2)
        val last = page(pages - 1)
        val floor = VerticalText.kept(perPage)
        val opens = paragraph.getValue(last.first())
        val part = last.filter { paragraph[it] == opens }
        if (paragraph.any { (c, q) -> q == opens && c < last.first() } && words(part).sumOf { it.codePointCount(0, it.length) } < Kinsoku.MIN_PAGE_TAIL) {
            return "its last page starts with ${words(part).joinToString(" / ")}, the end of a paragraph"
        }
        if (tail(last)) {
            val gives = (1 until before.size).firstOrNull { i ->
                val kept = words(before.take(i)).size
                val moved = before.drop(i) + last
                paragraph[before[i]] != paragraph[before[i - 1]] && (kept >= floor && kept >= before.size - i || words(last).size <= 1 && kept >= maxOf(2, perPage / 2)) && room(moved) && !tail(moved)
            }
            if (gives != null) return "it ends on a page of ${words(last).joinToString(" / ")}, though the page before could give it ${words(before.drop(gives)).joinToString(" / ")}"
        }
        if (pages > 2 && words(before).size < minOf(floor, maxOf(2, perPage / 2))) {
            // A short page is fine where the paragraph after it was too long to join it, as pages always broke.
            val first = paragraph.filter { it.value == opens }.keys
            if (first.min() == last.first() && room(before + first)) {
                return "the page before its last keeps only ${words(before).joinToString(" / ")}"
            }
        }
        return null
    }
}
