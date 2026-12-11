package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The long-chapter warning's count on the bundled stories (#1747): every character a chapter's pages show is timed,
 * and The Band's Daichi comes to what the JWJ Student measured. Skipped where the dictionary isn't built.
 */
class ChapterTimeTest {
    @Test
    fun `every character a foundation chapter's pages show is counted once, speakers' names too`() {
        val tools = BundledStories.tools()
        val missed = mutableListOf<String>()
        for (s in tools.catalog.series.filter { it.kind == StoryKind.FOUNDATION }) for (c in s.chapters) {
            val shown = paragraphs(c.story.body).map(Speech::of).sumOf { it.text.length + (it.speaker?.length ?: 0) }
            val counted = ChapterTime.pages(tools.text.getValue(c.story.id), Speech.speakers(c.story.body)).sum()
            if (counted != shown) missed += "${c.story.id}: $counted of $shown"
        }
        assertTrue(missed.isEmpty(), missed.joinToString("\n"))
    }

    @Test
    fun `Daichi is 10 pages, 694 characters and its lesson, about 17·5 minutes`() {
        // The JWJ Student timed it at 17.6 (10 pages, the くらい / ごろ lesson before it); the pages alone, 7 of them
        // on a page too tall, without its 82 characters of speakers' names or the lesson, came to 13.4. Splitting
        // the chapter (#1747) changes these.
        val tools = BundledStories.tools()
        val id = "the-band/daichi"
        val step = tools.walk(tools.catalog.series.first { it.id == "the-band" }).first { it.chapter.story.id == id }
        val pages = ChapterTime.pages(tools.text.getValue(id), Speech.speakers(step.chapter.story.body))
        assertEquals(10, pages.size)
        assertEquals(694, pages.sum())
        assertEquals(listOf("kurai-goro"), step.topics)
        assertEquals("15.5", "%.1f".format(ChapterTime.minutes(pages)))
        assertEquals("17.5", "%.1f".format(tools.minutes(id, step.topics)))
    }
}
