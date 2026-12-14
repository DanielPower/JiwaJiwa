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
            // A name the story's speakerLabels hides isn't drawn, so it isn't counted (Kenta's Village).
            val names = c.story.shownSpeakers()
            val shown = paragraphs(c.story.body).map(Speech::of).withIndex().sumOf { (i, it) -> it.text.length + (names[i]?.length ?: 0) }
            val counted = ChapterTime.pages(tools.text.getValue(c.story.id), names, scenes = c.story.sceneStarts).sum()
            if (counted != shown) missed += "${c.story.id}: $counted of $shown"
        }
        assertTrue(missed.isEmpty(), missed.joinToString("\n"))
    }

    @Test
    fun `Daichi, split from 17·5 minutes, is about 10·1 with its lesson, and Not famous 7·4`() {
        // Whole, the JWJ Student timed it at 17.6 (10 pages and the くらい / ごろ lesson before it); the pages alone, 7
        // of them on a page too tall, without its 82 characters of speakers' names or the lesson, came to 13.4. It was
        // split in two (#1747): its 694 characters are the two parts', and the lesson stays with the first. Three lines
        // since say who speaks in the narration (「…」と聞いた), 706 in all.
        val tools = BundledStories.tools()
        val walk = tools.walk(tools.catalog.series.first { it.id == "the-band" })
        val parts = listOf("the-band/daichi", "the-band/not-famous").map { id -> walk.first { it.chapter.story.id == id } }
        assertEquals(706, parts.sumOf { ChapterTime.pages(tools.text.getValue(it.chapter.story.id), it.chapter.story.shownSpeakers(), scenes = it.chapter.story.sceneStarts).sum() })
        assertEquals(listOf(listOf("kurai-goro"), emptyList()), parts.map { it.topics })
        assertEquals(listOf("10.1", "7.4"), parts.map { "%.1f".format(tools.minutes(it.chapter.story.id, it.topics)) })
    }
}
