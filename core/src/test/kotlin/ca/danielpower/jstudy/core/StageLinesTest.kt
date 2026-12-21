package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Stage lines (#2194): the room they take on horizontal and vertical pages, their time, and what echoes a line. */
class StageLinesTest {
    /** Three paragraphs of two one-word lines each, 10 tall. */
    private val words = listOf(listOf("あい", "うえ"), listOf("かき", "くけ"), listOf("さし", "すせ")).map { p -> p.map { FlowWord(it, 1f) } }
    private val lines = words.map { listOf(0..0, 1..1) }

    private fun pages(height: Float, stages: List<StageLine>) =
        HorizontalText.pages(words, lines, 10f, 0f, height, stages = StageRoom.of(stages, lines) { 5f })

    @Test
    fun `a stage line takes its room above its paragraph's first line, so the paragraph goes on to the next page when it won't fit`() {
        // Six lines fit 60 exactly; a stage line over the second paragraph doesn't fit with them.
        assertEquals(1, pages(60f, emptyList()).size)
        val split = pages(60f, listOf(StageLine(1, "Yuki waves.")))
        // Paragraph 2 can't go with its stage line, so the page ends before it, not between the two.
        assertEquals(listOf(listOf(0, 0, 1, 1), listOf(2, 2)), split.map { page -> page.map { it.paragraph } })
        assertEquals(1, pages(65f, listOf(StageLine(1, "Yuki waves."))).size)
    }

    @Test
    fun `a paragraph that fits a page alone but not with its stage line runs on, so no page overflows`() {
        // Two lines fill a page 20 tall; with a stage line over them the first page holds only the first (#2195).
        val stages = listOf(StageLine(0, "Alex lands."))
        val room = StageRoom.of(stages, lines) { 5f }
        val split = pages(20f, stages)
        assertEquals(listOf(TextLine(0, 0..0)), split.first())
        assertTrue(split.all { page -> HorizontalText.tall(page, 10f) { 10f } + room.on(page) <= 20f })
    }

    @Test
    fun `a last paragraph that fills a page with a stage line after it runs on, so no page overflows`() {
        // The last paragraph's two lines fill a page 20 tall; the stage line under them doesn't fit there with both.
        val stages = listOf(StageLine(3, "They go."))
        val room = StageRoom.of(stages, lines) { 5f }
        val split = pages(20f, stages)
        assertEquals(listOf(TextLine(2, 1..1)), split.last())
        assertTrue(split.all { page -> HorizontalText.tall(page, 10f) { 10f } + room.on(page) <= 20f })
    }

    @Test
    fun `stage lines after the last paragraph go under the text's last line and count on its page`() {
        val room = StageRoom.of(listOf(StageLine(3, "They go."), StageLine(0, "Alex lands.")), lines) { 5f }
        val page = lines.flatMapIndexed { p, ls -> ls.map { TextLine(p, it) } }
        assertEquals(10f, room.on(page))
        assertEquals(5f, room.after(TextLine(2, 1..1)))
        assertEquals(0f, room.after(TextLine(2, 0..0)))
        assertEquals(5f, room.above(0))
        // Only a paragraph's first line, or its name's row, opens it.
        val named = listOf(TextLine(0, IntRange.EMPTY), TextLine(0, 0..0), TextLine(0, 1..1))
        assertEquals(listOf(true, false, false), named.indices.map { StageRoom.opens(named, it) })
        val plain = listOf(TextLine(0, 1..1), TextLine(1, 0..0))
        assertEquals(listOf(false, true), plain.indices.map { StageRoom.opens(plain, it) })
    }

    @Test
    fun `the gap between paragraphs closes up past the stage lines' room, not into it`() {
        val page = lines.flatMapIndexed { p, ls -> ls.map { TextLine(p, it) } }
        val room = StageRoom.of(listOf(StageLine(1, "Yuki waves.")), lines) { 4f }
        // 60 of lines, 4 of stage, two gaps share the 6 left.
        assertEquals(3f, HorizontalText.pageGap(page, 10f, 5f, 70f, stages = room) { 10f })
    }

    @Test
    fun `a warm-up's stage lines go over its paragraph's first sentence and after its last`() {
        val pages = HorizontalText.blockPages(listOf(listOf(1), listOf(1)), listOf(listOf(0f), listOf(0f)), 10f, gap = 0f, pageHeight = 25f, stages = mapOf(1 to 6f))
        // 10 and 6 and 10 is past 25, so the second sentence starts a page with its stage line.
        assertEquals(listOf(listOf(0), listOf(1)), pages.map { page -> page.map { it.paragraph } })
        assertEquals(1, HorizontalText.blockPages(listOf(listOf(1), listOf(1)), listOf(listOf(0f), listOf(0f)), 10f, gap = 0f, pageHeight = 26f, stages = mapOf(1 to 6f)).size)
        assertEquals(2, HorizontalText.blockPages(listOf(listOf(1), listOf(1)), listOf(listOf(0f), listOf(0f)), 10f, gap = 0f, pageHeight = 25f, stages = mapOf(2 to 6f)).size)
    }

    /** Two paragraphs of [chars] characters each, the second [staged]. */
    private fun runs(chars: Int, staged: Boolean) = List(2) { p ->
        (0 until chars).map { i -> VerticalRun(listOf("あ"), paragraphStart = i == 0, indent = 0, staged = staged && p == 1 && i == 0) }
    }.flatten()

    @Test
    fun `a vertical paragraph's stage lines take their own column before it, and go on with it to the next page`() {
        fun cols(staged: Boolean, perPage: Float, wide: Float) =
            VerticalText.paginate(runs(3, staged), VerticalText.place(runs(3, staged), 3), perPage, stage = { wide }).filterIndexed { k, _ -> k % 3 == 0 }.map { it.at }
        assertEquals(listOf(0f, 1f), cols(false, 4f, 0f))
        // A stage column half a column wide puts the paragraph that much further on.
        assertEquals(listOf(0f, 1.5f), cols(true, 4f, 0.5f))
        // Too wide to fit beside the first paragraph: it goes on to the next page with its stage column.
        assertEquals(listOf(0f, 4.5f), cols(true, 3f, 1.5f))
    }

    @Test
    fun `down the page, stage lines after the text stay on its last page, taking its last column on with them where they don't fit`() {
        // Two paragraphs of three characters, three rows: a column each.
        val runs = runs(3, staged = false)
        val placed = VerticalText.place(runs, 3)
        fun ends(perPage: Float, after: Float): Pair<List<Int>, Pair<Int, Float>> {
            val spots = VerticalText.paginate(runs, placed, perPage, after = after)
            return spots.filterIndexed { k, _ -> k % 3 == 0 }.map { it.page } to VerticalText.trail(spots, perPage, after)
        }
        // Room after the last column: they follow it on its page.
        assertEquals(listOf(0, 0) to (0 to 2f), ends(3f, 1f))
        // No room: the last column goes on with them, not they alone, so no page holds only English.
        assertEquals(listOf(0, 1) to (1 to 1f), ends(2f, 1f))
        // A page that can't hold a column and them both: they have one of their own.
        assertEquals(listOf(0, 0) to (1 to 0f), ends(2f, 1.5f))
        // Without them, nothing moves.
        assertEquals(listOf(0, 0), ends(2f, 0f).first)
    }

    @Test
    fun `across, stage lines after the text have a paragraph's gap above them, counted on its page`() {
        val room = StageRoom.of(listOf(StageLine(3, "They go.")), lines, gap = 3f) { 5f }
        assertEquals(8f, room.after(TextLine(2, 1..1)))
        // Over a paragraph, its own gap is the one between paragraphs.
        assertEquals(5f, StageRoom.of(listOf(StageLine(1, "Yuki waves.")), lines, gap = 3f) { 5f }.above(1))
    }

    @Test
    fun `a stage line adds a second and a half to a chapter's time, and its English isn't counted as characters`() {
        fun word(text: String) = ReadingWord(text, text, text, WordKind.WORD, 1, emptyList(), listOf(Ruby(text, null)))
        val paragraphs = listOf(listOf(word("ねこ"), word("だ")), listOf(word("いぬ")))
        val speakers = listOf<String?>(null, null)
        val stages = listOf(StageLine(1, "Yuki laughs."))
        assertEquals(ChapterTime.pages(paragraphs, speakers).sum(), ChapterTime.pages(paragraphs, speakers, stages = stages).sum())
        assertEquals(ChapterTime.STAGE_SECONDS / 60, ChapterTime.minutes(paragraphs, speakers, stages = stages) - ChapterTime.minutes(paragraphs, speakers), 1e-9)
        // One line of English on a phone's page; a long one takes two.
        val line = ChapterTime.DEFAULT_SIZE * StageRoom.RATIO * StageRoom.LINE
        assertEquals(line, ChapterTime.stageHeight("Yuki laughs.", ChapterTime.DEFAULT_SIZE))
        assertEquals(2 * line, ChapterTime.stageHeight("Alex walks past the station and the konbini, then stops at the noodle bar's door.", ChapterTime.DEFAULT_SIZE))
    }

    @Test
    fun `vertical reading opens after the N5 stories or at a level past N5`() {
        assertFalse(VerticalReading.opens(ReadLevel.NONE) { false })
        assertFalse(VerticalReading.opens(5) { false })
        assertTrue(VerticalReading.opens(ReadLevel.NONE) { true })
        assertTrue(VerticalReading.opens(4) { error("a level past N5 needs no path") })
        assertTrue(VerticalReading.opens(1) { false })
    }

    @Test
    fun `a stage line echoes a line whose English has most of its words, endings aside`() {
        assertTrue(StageEcho.echoes("The train arrives.", "The train arrived."))
        assertTrue(StageEcho.echoes("Yuki is laughing.", "Yuki laughs."))
        assertFalse(StageEcho.echoes("Yuki points at the ticket machine.", "There's the ticket machine."))
        assertFalse(StageEcho.echoes("It rains.", "It's raining."))
        assertEquals(setOf("train", "arriv"), StageEcho.words("The train is arriving!"))
    }

    @Test
    fun `a stage line over a name's row leaves room under it, which pages count, and none over a paragraph with no name`() {
        val room = StageRoom.of(listOf(StageLine(1, "Yuki waves."), StageLine(2, "They go.")), lines, clear = { p -> if (p == 1) 3f else 0f }) { 5f }
        assertEquals(8f, room.above(1))
        assertEquals(5f, room.above(2))
        // The room is in the page's total, so a paragraph that no longer fits moves on.
        val page = lines.flatMapIndexed { p, ls -> ls.map { TextLine(p, it) } }
        assertEquals(13f, room.on(page))
        // More than the name's row reaches up past its box, which is what a text message's name draws into.
        assertTrue(StageRoom.nameClear(10f) > 10f * (Speech.NAME_LINE - Speech.NAME_ROW))
    }
}
