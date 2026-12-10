package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class GrammarTagsTest {
    private val reader = Reader { _, _ -> null }

    /** [text] as read, with the grammar of the word [surface] replaced by [point], as a tagger that got it wrong would give it. */
    private fun misread(text: String, surface: String, point: String, from: Int = 0, to: Int? = null, words: Int = 1): List<ReadingWord> {
        val read = reader.words(text)
        val i = read.indexOfFirst { it.surface == surface }
        check(i >= 0) { "no $surface in ${read.map { it.surface }}" }
        val use = GrammarUse(grammarPoint(point)!!, i, i + words - 1, from, to)
        return read.mapIndexed { j, w -> if (j in i until i + words) w.copy(grammar = listOf(use)) else w }
    }

    private fun rules(words: List<ReadingWord>) = GrammarTags.find(words).map { it.rule }

    @Test
    fun `the stories' own tags pass`() {
        for (text in listOf("帰って、部屋でまたベースを弾いた。", "安いのでいいよ。", "寝ていいよ。", "急がなくていいよ。", "知ってます。", "静かで、優しい。", "元気でね。", "ゆっくりでいいよ。", "これでいい。", "高くていい。", "来てよかった。", "冬なのに、寒い。")) {
            assertEquals(emptyList(), rules(reader.words(text)), text)
        }
    }

    @Test
    fun `で after a noun before more of the sentence isn't ～て`() {
        assertEquals(listOf("tag-de-as-te"), rules(misread("帰って、部屋でまたベースを弾いた。", "で", "te")))
    }

    @Test
    fun `でいい after a noun isn't plain ～て`() {
        assertEquals(listOf("tag-deii-as-te"), rules(misread("これでいい。", "で", "te")))
    }

    @Test
    fun `ので isn't ～んだ`() {
        assertEquals(listOf("tag-node-as-n-desu"), rules(misread("安いのでいいよ。", "の", "n-desu", words = 2)))
    }

    @Test
    fun `～ていい after a verb isn't plain ～て`() {
        assertEquals(listOf("tag-ii-as-te"), rules(misread("寝ていいよ。", "寝ていい", "te", 1, 2)))
    }

    @Test
    fun `～てます isn't plain ～て`() {
        assertEquals(listOf("tag-temasu-as-te"), rules(misread("知ってます。", "知ってます", "te", 2)))
    }

    @Test
    fun `で before もない isn't the particle`() {
        assertEquals(listOf("tag-de-mo-nai"), rules(misread("動画の声でもない。", "でも", "de", 0, 1)))
    }
}
