package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** One-kana interjections, laughter and the cry やった stay tappable but never become cards (#1116, #1211, #1603). */
class NotReviewedTest {
    private val ah = 2394370L
    private val yeah = 1001090L

    private fun word(surface: String, id: Long?, kind: WordKind = WordKind.WORD) =
        ReadingWord(surface, surface, surface, kind, id, emptyList(), listOf(Ruby(surface, null)))

    // あ、うん。あ、店。
    private val text = listOf(
        listOf(word("あ", ah), word("、", null, WordKind.PUNCTUATION), word("うん", yeah), word("。", null, WordKind.PUNCTUATION)),
        listOf(word("あ", ah), word("、", null, WordKind.PUNCTUATION), word("店", 1582120), word("。", null, WordKind.PUNCTUATION)),
    )

    @Test
    fun `あ isn't a word to learn, but うん is`() {
        assertFalse(word("あ", ah).counts)
        assertTrue(word("うん", yeah).counts)
        assertFalse(word("ユキ", null, WordKind.NAME).counts)
    }

    @Test
    fun `a chapter's words leave あ out, so finishing it doesn't start it`() {
        assertEquals(listOf("うん", "店"), StoryPath.words(text).map { it.surface })
    }

    @Test
    fun `a chapter doesn't count あ as new, though it's still read`() {
        val needs = StoryPath.needs(PathStory("a", "A", "", emptyList()), text)
        assertEquals(listOf(yeah, 1582120L), needs.words.map { it.wordId })
        assertEquals(4, needs.running)
        assertEquals(2, StoryPath.gap(needs, { false }, emptySet()).words.size)
    }

    @Test
    fun `each word left out is an interjection of one kana, a laugh or a cry, in the dictionary`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        DriverManager.getConnection("jdbc:sqlite:${db.path}").use { sql ->
            for (id in NotReviewed.IDS) {
                sql.prepareStatement("SELECT w.kanji, w.kana, s.pos, s.gloss FROM word w JOIN sense s ON s.word_id = w.id WHERE w.id = ? ORDER BY s.ord LIMIT 1").use { q ->
                    q.setLong(1, id)
                    val r = q.executeQuery()
                    assertTrue(r.next(), "$id isn't in the dictionary")
                    assertEquals(null, r.getString(1), "$id has kanji")
                    assertTrue(r.getString(2).length == 1 || "laugh" in r.getString(4) || "hooray" in r.getString(4), "$id is longer than one kana and isn't a laugh or a cry")
                    assertTrue("\"int\"" in r.getString(3), "$id isn't an interjection")
                }
            }
        }
    }

    @Test
    fun `a level's count leaves out its words never reviewed and those learned as another`() {
        // あ, and 一緒, すぐに, 一人で, 本当 and よろしくお願いします, learned as 一緒に, すぐ, 一人, 本当に and よろしく (#1362),
        // 良い and なん, learned as いい and 何 (#1442), 風呂, learned as お風呂 (#1564), and 早く, learned as 早い (#1566).
        assertEquals(mapOf(5 to 803, 4 to 579), NotReviewed.counted(mapOf(5 to 813, 4 to 579)))
    }

    @Test
    fun `the levels of the words left out are the dictionary's`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        DriverManager.getConnection("jdbc:sqlite:${db.path}").use { sql ->
            sql.prepareStatement("SELECT jlpt FROM word WHERE id = ?").use { q ->
                for (id in NotReviewed.IDS) {
                    q.setLong(1, id)
                    val r = q.executeQuery()
                    assertTrue(r.next(), "$id isn't in the dictionary")
                    assertEquals(NotReviewed.LEVELS[id] ?: 0, r.getInt(1), "$id's level")
                }
            }
        }
    }

    @Test
    fun `the stories read あ as the entry left out`() {
        BundledStories.tools().let { tools ->
            val words = tools.reader.words("あ、そうか。", emptyMap())
            assertEquals(ah, words.first { it.surface == "あ" }.wordId)
            val laugh = tools.reader.words("「ははは。それでいいよ。」", emptyMap()).first { it.surface == "ははは" }
            assertEquals(2826615L, laugh.wordId)
            assertFalse(laugh.counts)
            val cry = tools.reader.words("「やった！」", emptyMap()).first { it.surface == "やった" }
            assertEquals(2016840L, cry.wordId)
            assertFalse(cry.counts)
        }
    }
}
