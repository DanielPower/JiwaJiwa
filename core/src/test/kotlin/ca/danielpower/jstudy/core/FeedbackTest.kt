package ca.danielpower.jstudy.core

import java.net.URI
import java.net.URLDecoder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class FeedbackTest {
    private val reader = FeedbackContext(
        screen = "Reader",
        version = "0.1.812",
        commit = "47ccc8c",
        story = "Arrival",
        chapter = 2,
        chapterTitle = "Narita",
        chapterId = "arrival/narita",
        page = 3,
        pages = 7,
        line = 12,
        speaker = "ユキ",
        lineText = "「日本へようこそ！」",
        word = FeedbackWord("ようこそ", reading = "ようこそ", sense = "welcome", id = 1004600),
        day = "Study day 4 (2026-12-13)",
        kana = "Neither",
    )

    /** The query's fields, decoded. */
    private fun fields(url: String): Map<String, String> =
        URI(url).rawQuery.split("&").associate { part ->
            val (k, v) = part.split("=", limit = 2)
            k to URLDecoder.decode(v, Charsets.UTF_8.name())
        }

    @Test
    fun `a chapter's report is titled by its story and chapter and carries where in it`() {
        assertEquals("Feedback: Arrival ch. 2", Feedback.title(reader))
        assertEquals(
            """
            App: 0.1.812 · 47ccc8c
            Screen: Reader
            Story: Arrival
            Chapter: ch. 2 Narita (arrival/narita)
            Page: 3 of 7
            Line: 12 · ユキ|「日本へようこそ！」
            Word: ようこそ 【ようこそ】 · welcome · JMdict 1004600
            Day: Study day 4 (2026-12-13)
            Kana read at setup: Neither
            """.trimIndent(),
            Feedback.context(reader),
        )
    }

    @Test
    fun `a conjugated word names its dictionary form`() {
        val c = reader.copy(word = FeedbackWord("食べた", form = "食べる", reading = "たべる", sense = "to eat", id = 1358280))
        assertTrue("Word: 食べた (食べる) 【たべる】 · to eat · JMdict 1358280" in Feedback.context(c))
    }

    @Test
    fun `a lesson, a card and Home are titled by their screen`() {
        val lesson = FeedbackContext(screen = "Lesson", lesson = "～た (past) · ta-past", leadsInto = "Landed? (arrival/landed)", day = "Study day 2 (2026-12-12)", kana = "Both")
        assertEquals("Feedback: Lesson ～た", Feedback.title(lesson))
        assertTrue("Lesson: ～た (past) · ta-past\nLeads into: Landed? (arrival/landed)" in Feedback.context(lesson))
        assertFalse("Story:" in Feedback.context(lesson))

        val card = FeedbackContext(screen = "Review card", card = "猫 【ねこ】 · Japanese → English · cat")
        assertEquals("Feedback: Review card 猫", Feedback.title(card))
        assertTrue("Card: 猫 【ねこ】 · Japanese → English · cat" in Feedback.context(card))

        val home = FeedbackContext(screen = "Home", version = "0.1.9", day = "Study day 1 (2026-12-13)", kana = "Hiragana only")
        assertEquals("Feedback: Home", Feedback.title(home))
        assertEquals("App: 0.1.9\nScreen: Home\nDay: Study day 1 (2026-12-13)\nKana read at setup: Hiragana only", Feedback.context(home))
    }

    @Test
    fun `a lesson's report names what's on screen, by name alone when the URL is too long`() {
        val lesson = FeedbackContext(screen = "Lesson", lesson = "～た (past) · ta-past", onScreen = listOf("Note “Ends a verb”", "Forms table"))
        assertTrue("On screen: Note “Ends a verb” · Forms table" in Feedback.context(lesson))
        val long = lesson.copy(onScreen = listOf("Note “" + "あ".repeat(900) + "”", "Forms table"))
        assertEquals("Lesson: ～た (past) · ta-past\nOn screen: Note · Forms table", fields(Feedback.url(long))[Feedback.BODY]!!.substringAfter("Screen: Lesson\n").removeSuffix("\n```"))
    }

    @Test
    fun `the URL carries where you were in the issue's body, and Japanese survives the round trip`() {
        val url = Feedback.url(reader)
        assertTrue(url.startsWith("https://github.com/DanielPower/JiwaJiwa/issues/new?template=report.md&"))
        // Encoded throughout: nothing a browser could take apart, and no + for a space.
        assertFalse(url.any { it.code > 127 || it == ' ' || it == '+' })
        val f = fields(url)
        assertEquals(setOf("template", "title", "body"), f.keys)
        assertEquals("report.md", f["template"])
        assertEquals(Feedback.title(reader), f["title"])
        assertEquals("### What's wrong?\n\n\n\n### Where you were\n\n```text\n${Feedback.context(reader)}\n```", f["body"])
    }

    @Test
    fun `an over-long line is cut, and then left out, while the location stays`() {
        val long = reader.copy(lineText = "あ".repeat(1000), word = reader.word!!.copy(sense = "a very long sense; ".repeat(20)))
        val cut = Feedback.url(long)
        assertTrue(cut.length <= Feedback.MAX_URL)
        val shortened = fields(cut)[Feedback.BODY]!!
        assertTrue("Line: 12 · ユキ|" + "あ".repeat(119) + "…" in shortened)
        assertTrue("Chapter: ch. 2 Narita (arrival/narita)" in shortened && "Page: 3 of 7" in shortened)
        assertTrue(shortened.lines().single { it.startsWith("Word: ようこそ") }.let { it.length < 120 && it.endsWith("… · JMdict 1004600") })

        val huge = reader.copy(lineText = "あ".repeat(1000), chapterTitle = "い".repeat(800))
        val dropped = Feedback.url(huge)
        val context = fields(dropped)[Feedback.BODY]!!
        assertFalse("あ" in context)
        assertTrue("Line: 12 · ユキ|" in context)
        assertTrue("Page: 3 of 7" in context && "い".repeat(800) in context)
        assertTrue("Word: ようこそ 【ようこそ】 · JMdict 1004600" in context)
    }
}
