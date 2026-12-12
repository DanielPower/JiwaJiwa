package ca.danielpower.jstudy.core

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Sets every line a grammar lesson shows as dialogue as the lesson does (app ui/KinsokuFlow.kt, which breaks it with
 * [HorizontalText.spoken], as the reader does, #1787): each lead line a chapter gives a lesson and each lesson's own
 * lines, in the lesson's box at each reader text size, and each "From your stories" line at its own size, with the
 * system's text at 1.0, 1.3 (where the lesson's Japanese stops growing, so its box is tightest for its size) and
 * 2.0, on 360 and 411 dp phones, with furigana and without. A word wider than a line is shrunk to fit one first, as
 * the lesson draws it ([HorizontalText.shrink], #1346), its closing marks left full size to hang (#1798). No word may
 * run past the box, and a closing mark hung past it draws its ink no further than the card's side allows
 * ([HorizontalText.keepHung]: 12 dp of its 16, none beside "From your stories"' play button), at 1.0, 1.3 and 2.0
 * alike. No wrapped line may start with closing punctuation, nor with a small kana or ー
 * unless the words either side of the break, with the closing marks after it, are wider than any wrapped line
 * (直せないって。」 at the largest text on a 360 dp phone: words don't break inside). Widths are estimated as in
 * [StoryLayoutTest]. Skipped where the dictionary isn't built.
 */
class LessonLayoutTest {
    // The lesson's numbers, from the app: ReaderStyle.SIZES, STORY_LINE_SIZE (ui/StoryWords.kt), JAPANESE_SCALE_MOST
    // (ui/LessonPage.kt) and the page's 24 dp sides, the line box's 16 dp sides, of which HANG_ROOM may take hung
    // marks' ink, and the 36 dp play button.
    private val hangRoom = 12f
    private val sizes = listOf(22, 26, 30, 34)
    private val storyLineSize = 20f
    private val scales = listOf(1.0f, 1.3f, 2.0f)
    private val phones = listOf(360f, 411f)

    /** The Japanese's size at [scale]: it stops growing at 1.3 times (#1100). */
    private fun capped(sp: Float, scale: Float) = sp * if (scale <= 1.3f) 1f else 1.3f / scale

    /**
     * How tall [sp] is drawn, in dp, with the system's text at [scale]: Android 14 and later grow large text less than
     * small. The tables are Android's FontScaleConverterFactory's for 1.3 and 2.0 (StoryLayoutTest has the 2.0 one).
     */
    private fun dp(sp: Float, scale: Float): Float {
        if (scale == 1.0f) return sp
        val from = floatArrayOf(8f, 10f, 12f, 14f, 18f, 20f, 24f, 30f, 100f)
        val to = if (scale == 1.3f) floatArrayOf(10.4f, 13f, 15.6f, 18.8f, 21.6f, 23.6f, 26.4f, 30f, 100f)
        else floatArrayOf(16f, 20f, 24f, 26f, 30f, 34f, 36f, 38f, 100f)
        val i = from.indexOfLast { it <= sp }.coerceIn(0, from.size - 2)
        return to[i] + (sp - from[i]) / (from[i + 1] - from[i]) * (to[i + 1] - to[i])
    }

    /** A line of dialogue as a lesson has it: its words and its speaker's name. */
    private class Line(val where: String, val words: List<ReadingWord>, val speaker: String)

    @Test
    fun `the ～て lesson's lead keeps its ！」 together at the default size on a 360 dp phone`() {
        // First Shift's 「ちょっと待ってください！」 beside アレックス, in the lesson's 280 dp box at 26: script lines
        // left ！」 alone on a third line (#1787). Set as the reader sets speech, the name goes above.
        val em = 26f
        val words = listOf("「", "ちょっと", "待ってください", "！", "」").map { FlowWord(it, ChapterTime.textWidth(it, em)) }
        val column = ChapterTime.textWidth("アレックス", em * ChapterTime.NAME_RATIO) + em * ChapterTime.NAME_GAP
        val before = HorizontalText.scriptLines(words, 280f, column, em)
        assertEquals("！」", before.last().joinToString("") { words[it].text })
        val set = HorizontalText.spoken(words, 280f, column, em)
        assertTrue(set.above)
        assertEquals(listOf("「ちょっと", "待ってください！」"), set.lines.drop(1).map { line -> line.joinToString("") { words[it].text } })
    }

    @Test
    fun `no line of a lesson's dialogue starts with closing punctuation or runs past its box`() {
        // Spoken lines only, as narration is broken as the reader breaks it already; each once, by speaker and text.
        val (leads, story) = spokenLines()

        // Each phone, system text size and furigana setting in parallel: about 360,000 lines set in all.
        val settings = phones.flatMap { phone -> scales.flatMap { scale -> listOf(true, false).map { ruby -> Triple(phone, scale, ruby) } } }
        val problems = settings.parallelStream().map { (phone, scale, ruby) ->
            val found = mutableListOf<String>()
            for (size in sizes) {
                val em = dp(capped(size.toFloat(), scale), scale)
                for (line in leads.values) check(line, phone - 48f - 32f, em, ruby, hangRoom)?.let { found += "${line.where} at $size × $scale on $phone: $it" }
            }
            val em = dp(capped(storyLineSize, scale), scale)
            for (line in story.values) check(line, phone - 48f - 36f, em, ruby, 0f)?.let { found += "${line.where} from your stories at $scale on $phone: $it" }
            found
        }.toList().flatten()
        assertTrue(problems.isEmpty(), "${problems.size} breaks:\n" + problems.take(40).joinToString("\n"))
    }

    @Test
    fun `the よ lesson's アレックス line goes under his name rather than squeeze beside it`() {
        // Arrival's 「うん、アレックスだよ！」 beside アレックス, romaji over both, in the lesson's 331 dp box on a 411 dp
        // phone at 26 (#1853): the name and its romaji took 108 dp there, leaving wrapped lines under 8 characters, and
        // it broke as 「うん、 / アレックスだ / よ！」, as under the name it took as many rows with the name's. The name's
        // row is shorter than a line of the quote, so it goes there. (The estimated widths make the name a little
        // narrower, so this takes the column as drawn.)
        val tools = BundledStories.tools()
        val words = tools.text.getValue("arrival/the-house").first { p -> p.joinToString("") { it.surface }.contains("アレックスだよ") }
        val em = 26f
        val flow = ChapterTime.flows(listOf(words), em, ruby = true, unread = allKana).single()
        val column = 108f
        fun shown(set: SpokenLines) = set.lines.filterNot { it.isEmpty() }.map { r -> r.joinToString("") { flow[it].text } }
        val reader = HorizontalText.spoken(flow, 331f, column, em, hangRoom)
        assertEquals(listOf("「うん、", "アレックスだ", "よ！」"), shown(reader))
        val lesson = HorizontalText.spoken(flow, 331f, column, em, hangRoom, nameLine(em, ruby = true), drawnChars = true)
        assertTrue(lesson.above)
        assertEquals(listOf("「うん、アレックスだ", "よ！」"), shown(lesson))
    }

    @Test
    fun `no quote in a lesson with romaji is squeezed beside its name`() {
        val (leads, story) = spokenLines()
        // A learner who has practised no kana, and one who has read the warm-ups' rows.
        val readers = listOf(allKana, allKana - KanaCourse.sets.take(5).flatMap { it.kana }.toSet())
        val settings = phones.flatMap { phone -> scales.flatMap { scale -> readers.map { unread -> Triple(phone, scale, unread) } } }
        val problems = settings.parallelStream().map { (phone, scale, unread) ->
            val found = mutableListOf<String>()
            fun each(line: Line, width: Float, em: Float, margin: Float, where: String) {
                check(line, width, em, true, margin, unread)?.let { found += "$where: $it" }
                squeezed(line, width, em, margin, unread)?.let { found += "$where: squeezed beside its name: $it" }
            }
            for (size in sizes) {
                val em = dp(capped(size.toFloat(), scale), scale)
                for (line in leads.values) each(line, phone - 48f - 32f, em, hangRoom, "${line.where} at $size × $scale on $phone")
            }
            val em = dp(capped(storyLineSize, scale), scale)
            for (line in story.values) each(line, phone - 48f - 36f, em, 0f, "${line.where} from your stories at $scale on $phone")
            found
        }.toList().flatten()
        assertTrue(problems.isEmpty(), "${problems.size} lines:\n" + problems.take(40).joinToString("\n"))
    }

    private val allKana = KanaCourse.sets.flatMap { it.kana }.toSet()

    /**
     * How wide a speaker's [name] is set before its quote, the space after it too: its romaji over the kana in
     * [unread], each letter half a character of the furigana's size, may widen it (RubyFit.label, as SpeakerLabel).
     */
    private fun nameColumn(name: String, em: Float, unread: Set<String>): Float {
        val nameEm = em * ChapterTime.NAME_RATIO
        val rubyEm = em * ChapterTime.RUBY_RATIO
        val pieces = romajiPieces(name, unread) ?: return ChapterTime.textWidth(name, nameEm) + em * ChapterTime.NAME_GAP
        val boxes = pieces.map { it.box(ChapterTime.textWidth(it.base, nameEm).roundToInt(), ChapterTime.textWidth(it.ruby.orEmpty(), rubyEm).roundToInt(), true) }
        return RubyFit.label(boxes, nameEm).width + em * ChapterTime.NAME_GAP
    }

    /** How tall a name's row is beside a line of its quote, both with readings over them ([ChapterTime.lineHeight]). */
    private fun nameLine(em: Float, ruby: Boolean): Float {
        val rubyEm = em * ChapterTime.RUBY_RATIO
        return ((if (ruby) rubyEm * 1.2f else 0f) + em * ChapterTime.NAME_RATIO * 1.5f) / ChapterTime.lineHeight(em, rubyEm)
    }

    /**
     * Where [line] wraps beside its name in a column under [HorizontalText.MIN_QUOTE] characters (counted as wide as
     * its own are drawn) though under the name, with the name's row, it would take no more room: how it's set.
     */
    private fun squeezed(line: Line, width: Float, em: Float, margin: Float, unread: Set<String>): String? {
        val flow = ChapterTime.flows(listOf(line.words), em, true, unread = unread).single()
        val column = nameColumn(line.speaker, em, unread)
        val scales = HorizontalText.shrink(flow, HorizontalText.wordRoom(width, column, em), em, margin)
        val words = flow.mapIndexed { i, w -> if (scales[i] < 1f) FlowWord(w.text, floor(w.width * scales[i]), w.glued, w.overhang * scales[i]) else w }
        val set = HorizontalText.spoken(words, width, column, em, margin, nameLine(em, true), drawnChars = true)
        if (set.above || set.lines.size < 2) return null
        if (width - column - em >= HorizontalText.MIN_QUOTE * HorizontalText.charWidth(words, em)) return null
        val under = HorizontalText.lines(words, width, indent = em, wrapIndent = 2 * em, hang = em, margin = margin)
        if (under.size + nameLine(em, true) >= set.lines.size) return null
        // Under the name it would break badly: a wrapped line starting with closing punctuation or a small kana.
        if (under.drop(1).any { !Kinsoku.mayBreak("", words[it.first].text) }) return null
        return "${line.speaker} " + set.lines.joinToString(" / ") { r -> r.joinToString("") { words[it].text } }
    }

    /** Each lead line a chapter gives a lesson and each lesson's own lines, then each "From your stories" line, spoken ones only. */
    private fun spokenLines(): Pair<Map<String, Line>, Map<String, Line>> {
        val tools = BundledStories.tools()
        val leads = LinkedHashMap<String, Line>()
        val story = LinkedHashMap<String, Line>()
        val speakersOf = HashMap<String, List<String?>>()
        fun MutableMap<String, Line>.add(where: String, words: List<ReadingWord>, speaker: String?) {
            if (speaker != null) putIfAbsent(speaker + "|" + words.joinToString("|") { w -> w.ruby.joinToString("") { "${it.base}(${it.ruby})" } }, Line(where, words, speaker))
        }
        fun MutableMap<String, Line>.add(chapter: String, p: Int, range: IntRange) {
            val paragraph = tools.text[chapter]?.getOrNull(p) ?: return
            val speakers = speakersOf.getOrPut(chapter) { tools.catalog.chapter(chapter)?.second?.story?.body?.let(Speech::speakers).orEmpty() }
            add("$chapter ¶$p", paragraph.slice(range), speakers.getOrNull(p))
        }
        for ((chapter, needs) in tools.needs) for (lead in needs.leads.values) leads.add(chapter, lead.p, lead.words)
        for (topic in tools.catalog.grammar) {
            val speakers = Speech.speakers(topic.page.body)
            tools.text[topic.page.id].orEmpty().forEachIndexed { p, words -> leads.add("${topic.page.id} ¶$p", words, speakers.getOrNull(p)) }
        }
        for (line in tools.lines.values.flatten()) story.add(line.chapter, line.p, line.words)
        return leads to story
    }

    /** A paragraph of English with Japanese in it, as one of the app's notes flows it: its children, and how it's set. */
    private class Note(val where: String, val width: (Float) -> Float, val children: (Float, Boolean) -> List<FlowWord>)

    @Test
    fun `no line of a note or a lesson's summary starts with closing punctuation or a small kana`() {
        val tools = BundledStories.tools()
        val notes = ArrayList<Note>()
        // English (bodyLarge 16 sp, bodyMedium 14) a word at a time, as wide as the stories' estimate makes it.
        fun english(text: String, em: Float) = FlowWord(text, ChapterTime.textWidth(text, em))
        // A lesson's summary, notes and "What ～ means" (ui/LessonPage.kt Rich): its English a word at a time, its runs
        // read as words a size up, at most 1.3 times (#1100), on a page with 24 dp sides.
        for (topic in tools.catalog.grammar) {
            val runs = tools.runs[Lessons.runsId(topic)].orEmpty()
            val blocks = Lessons.blocks(topic).mapNotNull { (it as? LessonBlock.Summary)?.pieces ?: (it as? LessonBlock.Note)?.pieces }.map { it to 16f } +
                listOfNotNull(Lessons.tildeNote(topic)?.let { it to 14f })
            for ((n, block) in blocks.withIndex()) notes += Note("${topic.id} block $n", { phone -> phone - 48f }) { scale, ruby ->
                val (pieces, size) = block
                pieces.flatMap { piece ->
                    val run = (piece as? LessonPiece.Japanese)?.let { runs.getOrNull(it.run) }.orEmpty()
                    if (run.isNotEmpty()) ChapterTime.flows(listOf(run), dp(capped(size + 2f, scale), scale), ruby).single()
                    else NoteFlow.lesson(piece, null).map { english(it, dp(size, scale)) }
                }
            }
        }
        // A chapter's note in the reader's pane, 16 sp with 20 dp sides, and a grammar point's in the word pane, 14 sp
        // (ui/ReaderPane.kt NoteLine): a run of Japanese is one child with the bracket before it and the marks after it.
        fun pane(where: String, pieces: List<LessonPiece>, runs: List<List<ReadingWord>>, size: Float) =
            Note(where, { phone -> phone - 40f }) { scale, ruby ->
                val em = dp(size, scale)
                fun run(k: Int) = (pieces[k] as? LessonPiece.Japanese)?.let { runs.getOrNull(it.run) }.orEmpty()
                NoteFlow.note(pieces) { run(it).isNotEmpty() }.map { child ->
                    val k = child.japanese ?: return@map english(child.text, em)
                    val japanese = ChapterTime.flows(listOf(run(k)), em, ruby).single().sumOf { it.width.toDouble() }.toFloat()
                    FlowWord(child.shown, ChapterTime.textWidth(child.lead + child.tail, em) + japanese)
                }
            }
        for ((_, chapter) in tools.catalog.chapters) {
            val runs = tools.runs[Lessons.notesId(chapter.story)].orEmpty()
            for ((n, pieces) in Lessons.notes(chapter.story).withIndex()) notes += pane("${chapter.story.id} note $n", pieces, runs, 16f)
        }
        for (point in grammarPoints()) notes += pane("point ${point.id}", Lessons.pointNote(point), tools.pointRuns[Lessons.pointId(point)].orEmpty(), 14f)

        val problems = phones.flatMap { phone -> scales.flatMap { scale -> listOf(true, false).flatMap { ruby ->
            notes.mapNotNull { note ->
                val words = note.children(scale, ruby)
                val lines = HorizontalText.lines(words, note.width(phone))
                val bad = lines.drop(1).firstOrNull { !it.isEmpty() && !Kinsoku.mayBreak("", words[it.first].text) } ?: return@mapNotNull null
                "${note.where} at $scale on $phone: a line starts with ${words[bad.first].text.trim()}: " +
                    lines.joinToString(" / ") { r -> r.joinToString("") { words[it].text } }
            }
        } } }
        assertTrue(problems.isEmpty(), "${problems.size} breaks:\n" + problems.take(40).joinToString("\n"))
    }

    /**
     * The first wrapped line of [line] that starts with closing punctuation, or runs past the box, set [width] wide at
     * [em] as the lesson sets it: a word too wide for a line shrunk to fit one, then broken as the reader breaks speech.
     */
    private fun check(line: Line, width: Float, em: Float, ruby: Boolean, margin: Float, unread: Set<String> = emptySet()): String? {
        val whole = ChapterTime.flows(listOf(line.words), em, ruby, unread = unread).single()
        val column = nameColumn(line.speaker, em, unread)
        val scales = HorizontalText.shrink(whole, HorizontalText.wordRoom(width, column, em), em, margin)
        val shrunk = whole.mapIndexed { i, w -> if (scales[i] < 1f) FlowWord(w.text, floor(w.width * scales[i]), w.glued, w.overhang * scales[i]) else w }
        val set = HorizontalText.spoken(shrunk, width, column, em, margin, nameLine(em, ruby || unread.isNotEmpty()), drawnChars = true)
        val lines = set.lines.filterNot { it.isEmpty() }
        val starts = lines.indices.map { n -> if (n == 0) set.firstStart(column, em) else set.wrapStart(column, em) }
        val kept = HorizontalText.keepHung(shrunk, lines, starts, width, margin, scales)
        val flow = shrunk.mapIndexed { i, w -> if (kept[i] < 1f) FlowWord(w.text, floor(w.width * kept[i]), w.glued, w.overhang * kept[i]) else w }
        fun shown() = (if (set.above) "${line.speaker} / " else "") + lines.joinToString(" / ") { r -> r.joinToString("") { flow[it].text } }
        for ((n, range) in lines.withIndex()) {
            val start = starts[n]
            val last = flow[range.last]
            val hung = Kinsoku.mayHang(last.text)
            // A hung mark's blank right side may pass the card's side; its ink may not.
            val drawn = range.sumOf { flow[it].width.toDouble() }.toFloat() + if (hung) -last.width * (1f - Kinsoku.inkShare(last.text)) else last.overhang
            if (start + drawn > width + (if (hung) margin else 0f) + 0.5f) return "runs past the ${if (hung) "card" else "box"}: " + shown()
            if (scales.zip(kept).any { (a, b) -> a * b < HorizontalText.MIN_SCALE - 0.001f }) return "shrunk past the least scale: " + shown()
            if (n == 0) continue
            val first = flow[range.first].text
            if (first.isEmpty() || Kinsoku.mayBreak("", first)) continue
            if (!Kinsoku.mayHang(first) && tooWide(flow, range.first, width - em)) continue
            return "a line starts with $first: " + shown()
        }
        return null
    }

    /** Whether the word before [start], it and the words after it that can't start a line are wider than [room]. */
    private fun tooWide(flow: List<FlowWord>, start: Int, room: Float): Boolean {
        var end = start
        while (end + 1 < flow.size && !Kinsoku.mayBreak(flow[end].text, flow[end + 1].text)) end++
        return (start - 1..end).sumOf { flow[it].width.toDouble() } > room
    }
}
