package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A word read whole for its own meaning but learned as another entry (#1362): the pane glosses すぐに as すぐに
 * ("immediately; right away"), and 一緒 in 一緒だね as 一緒, though each counts as the word it's learned as
 * (すぐ, 一緒に), whose status and card it shares.
 */
class LearnedAsPaneTest {
    private fun word(id: Long, kanji: String?, kana: String, vararg senses: List<String>) =
        Word(id, kanji, kana, kanji == null, null, 5, senses.map { Sense(emptyList(), it, null) })

    private val sugu = word(1430610, null, "すぐ", listOf("immediately", "at once", "right away", "directly"), listOf("soon", "before long", "shortly"))
    private val suguni = word(1430620, null, "すぐに", listOf("immediately", "right away", "at once", "instantly"))
    private val issho = word(1163400, "一緒", "いっしょ", listOf("(doing) together"), listOf("one lump", "one mixture", "the same category"))
    private val isshoni = word(1163420, "一緒に", "いっしょに", listOf("together (with)"), listOf("at the same time"))

    // As the reader writes them: すぐに learned as すぐ, a bare 一緒 learned as 一緒に, and 一緒に as itself.
    private val readSuguni = ReadingWord("すぐに", "すぐ", "すぐに", WordKind.WORD, sugu.id, emptyList(), listOf(Ruby("すぐに", null)), entry = suguni.id)
    private val readIssho = ReadingWord("一緒", "一緒に", "いっしょ", WordKind.WORD, isshoni.id, emptyList(), listOf(Ruby("一緒", "いっしょ")), entry = issho.id)
    private val readIsshoni = ReadingWord("一緒に", "一緒に", "いっしょに", WordKind.WORD, isshoni.id, emptyList(), listOf(Ruby("一緒", "いっしょ"), Ruby("に", null)))

    private val reading = StoryReading(
        story = SavedStory(1, "ch1", "Fireworks", "一緒に"),
        paragraphs = listOf(listOf(readSuguni, readIssho, readIsshoni)),
        words = listOf(sugu, suguni, issho, isshoni).associateBy { it.id },
        statuses = emptyMap(),
    )

    @Test
    fun `the pane glosses a word by the entry it's read as`() {
        assertEquals(suguni, reading.shownEntry(readSuguni))
        assertEquals(listOf(null to listOf("immediately", "right away", "at once", "instantly")), reading.paneSenses(suguni, readSuguni))
        assertEquals(issho, reading.shownEntry(readIssho))
        assertEquals(listOf(0 to listOf("(doing) together"), 1 to listOf("one lump", "one mixture", "the same category")), reading.paneSenses(issho, readIssho))
    }

    @Test
    fun `一緒に still glosses as the phrase`() {
        assertEquals(isshoni, reading.shownEntry(readIsshoni))
        assertEquals(listOf(0 to listOf("together (with)"), 1 to listOf("at the same time")), reading.paneSenses(isshoni, readIsshoni))
    }

    @Test
    fun `both forms are one word to learn`() {
        assertEquals(1, reading.paragraphs.flatten().filter { it.counts }.mapNotNull { it.wordId }.distinct().count { it == isshoni.id || it == issho.id })
    }
}
