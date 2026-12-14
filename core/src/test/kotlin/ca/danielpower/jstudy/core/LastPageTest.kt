package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Sets every bundled chapter as the horizontal reader does at its default text size, with the system's text at 1.0
 * and 2.0, on the reader's real page (ChapterTime), and checks that no chapter ends on a page of fewer than three lines
 * of text, or half a page at large text, and that no page is drawn taller than the page (#2067: The White Car 10 ended
 * on a page of 12 characters). Skipped where the dictionary isn't built.
 */
class LastPageTest {
    @Test
    fun `no chapter ends on a page of one or two lines, and no page overflows`() {
        val problems = mutableListOf<String>()
        var chapters = 0
        val tools = BundledStories.tools()
        for (story in tools.catalog.series.flatMap { it.chapters }.map { it.story }) {
            val paragraphs = tools.text[story.id] ?: continue
            val speakers = Speech.speakers(story.body)
            chapters++
            for ((scale, height) in listOf(1.0f to ChapterTime.PAGE_HEIGHT, 2.0f to ChapterTime.LARGE_PAGE_HEIGHT)) {
                // The default size, 26 sp, as Android draws it with the system's text at 2.0 (StoryLayoutTest's table).
                val em = if (scale == 1.0f) ChapterTime.DEFAULT_SIZE else 36f + 2f / 6f * 2f
                val rubyEm = if (scale == 1.0f) em * ChapterTime.RUBY_RATIO else 20f + (ChapterTime.DEFAULT_SIZE * ChapterTime.RUBY_RATIO - 10f) / 2f * 4f
                val flows = ChapterTime.flows(paragraphs, em, ruby = true, rubyEm = rubyEm)
                val columns = Speech.columns(speakers.take(paragraphs.size), Speech.messagesIn(speakers, paragraphs), em * ChapterTime.NAME_RATIO * Speech.MESSAGE_MARK, Speech.longestName(ChapterTime.WIDTH)) {
                    ChapterTime.textWidth(it, em * ChapterTime.NAME_RATIO) + em * ChapterTime.NAME_GAP
                }
                val lines = flows.mapIndexed { p, flow -> HorizontalText.spoken(flow, ChapterTime.WIDTH, columns.getOrNull(p) ?: 0f, em, margin = 24f).lines }
                val lineHeight = ChapterTime.lineHeight(em, rubyEm)
                val gap = ChapterTime.PARAGRAPH_GAP
                val pages = HorizontalText.pages(flows, lines, lineHeight, gap, height)
                val where = "${story.id} at 26 × $scale"
                fun show(page: List<TextLine>) = page.filter { !it.words.isEmpty() }.joinToString(" / ") { line -> line.words.joinToString("") { flows[line.paragraph][it].text } }
                pages.forEachIndexed { k, page ->
                    val gaps = page.zipWithNext().count { (a, b) -> a.paragraph != b.paragraph }
                    val tall = page.size * lineHeight + gaps * HorizontalText.pageGap(page, lineHeight, gap, height)
                    if (tall > height + 0.01f && page.size > 1) problems += "$where: page ${k + 1} is ${tall.toInt()} dp, past ${height.toInt()}: ${show(page)}"
                }
                val perPage = (height / lineHeight).toInt()
                // Widows.least, written out so the walk says what it checks.
                val least = minOf(3, perPage / 2)
                val last = pages.last().count { !it.words.isEmpty() }
                if (pages.size > 1 && last < least) {
                    problems += "$where: page ${pages.size} of ${pages.size} holds $last of $perPage lines: ${show(pages.last())} (page before: ${show(pages[pages.size - 2])})"
                }
            }
        }
        println("$chapters chapters, ${problems.size} problems")
        assertTrue(problems.isEmpty(), "${problems.size} short last pages or overflowing pages:\n" + problems.joinToString("\n"))
    }
}
