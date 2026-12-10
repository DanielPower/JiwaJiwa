package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Words read whole for their own meaning but learned as another entry (#1362): 一緒 and 一緒に, すぐ and すぐに,
 * 一人 and 一人で, 本当 and 本当に, よろしく and よろしくお願いします are one word each for a learner, as are いい and
 * 良い, 何 read なに or なん (#1442), お風呂 and 風呂 (#1564), and 早い and 早く (#1566): so one new
 * word, one card and one allowance slot. The reading tests are skipped where the dictionary isn't built.
 */
class LearnedAsTest {
    /** A sentence using each entry learned as another, the word in it, and a sentence using the word it's learned as. */
    private data class Pair(val own: Long, val text: String, val surface: String, val learnedText: String, val learnedSurface: String)

    private val pairs = listOf(
        Pair(1163400, "友達と一緒？", "一緒", "一緒に、花火を見た。", "一緒に"),
        Pair(1430620, "すぐに来て。", "すぐに", "すぐ来て。", "すぐ"),
        Pair(1163700, "一人で行った。", "一人で", "一人だけ来た。", "一人"),
        Pair(1523060, "本当？", "本当", "本当に、ありがとう。", "本当に"),
        Pair(2133750, "よろしくお願いします。", "よろしくお願いします", "よろしく！", "よろしく"),
        Pair(1605820, "良い運転だ。", "良い", "いい天気だ。", "いい"),
        Pair(2846738, "村の人が、何人も来た。", "何", "何を食べる？", "何"),
        Pair(1500100, "風呂、空いたよ。", "風呂", "お風呂に入った。", "お風呂"),
        Pair(1400150, "早く起きた。", "早く", "朝が早い。", "早い"),
    )

    @Test
    fun `every pair is tested, and no entry is learned as one that's itself learned as another`() {
        assertEquals(LearnedAs.WORDS.keys, pairs.map { it.own }.toSet())
        assertTrue(LearnedAs.WORDS.values.none { LearnedAs.has(it.id) })
        assertEquals(LearnedAs.WORDS.keys, LearnedAs.LEVELS.keys)
    }

    @Test
    fun `each pair's entries, levels and spellings are the dictionary's`() {
        val db = StoryTools.dictionary(File(".."))
        assumeTrue(db.exists(), "dictionary not built")
        DriverManager.getConnection("jdbc:sqlite:${db.path}").use { conn ->
            fun row(id: Long) = conn.prepareStatement("SELECT kanji, kana, usually_kana, jlpt FROM word WHERE id = ?").use { st ->
                st.setLong(1, id)
                st.executeQuery().use { r -> if (r.next()) listOf(r.getString(1), r.getString(2), r.getInt(3), r.getInt(4)) else null }
            }
            for ((own, learned) in LearnedAs.WORDS) {
                val mine = row(own) ?: error("$own isn't in the dictionary")
                assertEquals(LearnedAs.LEVELS[own], mine[3], "$own's level")
                val (kanji, kana, usuallyKana) = row(learned.id) ?: error("${learned.id} isn't in the dictionary")
                // Written as the stories write it: its kanji, or its kana where it's usually written so (すぐ, not 直ぐ).
                assertEquals(if (kanji == null || usuallyKana == 1) kana else kanji, learned.spelling, "${learned.id}'s spelling")
                assertEquals(kana, learned.kana, "${learned.id}'s kana")
            }
        }
    }

    @Test
    fun `each entry is read whole as written, its own entry kept for the pane, and counts as the word it's learned as`() {
        val tools = BundledStories.tools()
        for (p in pairs) {
            val learned = LearnedAs.WORDS.getValue(p.own)
            val w = tools.reader.words(p.text).single { it.surface == p.surface }
            assertEquals(learned.id, w.wordId, p.text)
            assertEquals(p.own, w.entry, p.text)
            assertEquals(learned.spelling, w.lemma, p.text)
            val plain = tools.reader.words(p.learnedText).single { it.surface == p.learnedSurface }
            assertEquals(learned.id, plain.wordId, p.learnedText)
            assertEquals(null, plain.entry, p.learnedText)
        }
    }

    @Test
    fun `a chapter using both forms has one new word, and finishing it makes one card`() {
        val tools = BundledStories.tools()
        for (p in pairs) {
            val paragraphs = listOf(tools.reader.words(p.text), tools.reader.words(p.learnedText))
            val story = PathStory("both", "Both", p.text + "\n\n" + p.learnedText, emptyList())
            val needs = StoryPath.needs(story, paragraphs)
            val learned = LearnedAs.WORDS.getValue(p.own).id
            val pair = setOf(p.own, learned)
            // The gap counts it once, and a learner who knows the word has nothing new in it.
            assertEquals(listOf(learned), StoryPath.gap(needs, { false }, emptySet()).words.mapNotNull { it.wordId }.filter { it in pair }, p.text)
            assertEquals(emptyList(), StoryPath.gap(needs, { it == learned }, emptySet()).words.mapNotNull { it.wordId }.filter { it in pair }, p.text)
            // Finishing starts StoryPath.words' cards: one, headed as the first use's word.
            assertEquals(listOf(learned), StoryPath.words(paragraphs).mapNotNull { it.wordId }.filter { it in pair }, p.text)
            assertEquals(LearnedAs.WORDS.getValue(p.own).spelling, MetWord.firstIn(paragraphs).getValue(learned).spelling, p.text)
        }
    }

    @Test
    fun `良い's changed forms count as いい too, while a phrase's changed form stays its own word`() {
        val tools = BundledStories.tools()
        val w = tools.reader.words("よかった。").single { it.surface == "よかった" }
        assertEquals(2820690L, w.wordId)
        assertEquals(1605820L, w.entry)
        assertEquals(null, tools.reader.words("お願いした。").single { it.surface == "お願いした" }.entry)
    }

    @Test
    fun `Summer to Snow 5 has 一緒 and 一緒に as one new word`() {
        val tools = BundledStories.tools()
        val words = tools.needs.getValue("fireworks-photo/fireworks-photo").words.mapNotNull { it.wordId }
        assertEquals(listOf(1163420L), words.filter { it in setOf(1163400L, 1163420L) })
    }

    @Test
    fun `no chapter has an entry learned as another as a word of its own`() {
        val tools = BundledStories.tools()
        val own = tools.needs.filterValues { n -> n.words.any { LearnedAs.has(it.wordId) } }.keys
        assertEquals(emptySet(), own)
    }
}
