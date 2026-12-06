package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StoryReadingsTest {
    private val kaku = 1583460L
    private val kuru = 1547720L
    private val taberu = 1358280L
    private val kyuu = 1578150L
    private val nana = 1319210L
    private val achira = 1483185L
    private val ji = 1315920L
    private val yon = 1579470L

    private val entries = mapOf(
        kaku to StoryReadings.Entry("描く", "えがく", listOf("えがく", "かく")),
        kuru to StoryReadings.Entry("来る", "くる", listOf("くる")),
        taberu to StoryReadings.Entry("食べる", "たべる", listOf("たべる")),
        kyuu to StoryReadings.Entry("九", "きゅう", listOf("きゅう", "く", "ここの")),
        nana to StoryReadings.Entry("七", "しち", listOf("しち", "なな")),
        achira to StoryReadings.Entry("彼方", "あちら", listOf("あちら", "あっち")),
        ji to StoryReadings.Entry("時", "じ", listOf("じ")),
        yon to StoryReadings.Entry("四", "し", listOf("し", "よん", "よ")),
    )

    private fun word(surface: String, lemma: String, reading: String, id: Long, conjugation: List<String> = emptyList()) =
        ReadingWord(surface, lemma, reading, WordKind.WORD, id, conjugation, listOf(Ruby(surface, null)))

    private fun of(vararg chapters: List<ReadingWord>) =
        StoryReadings.of(chapters.map { listOf(it) }, entries::get) { kanji, kana -> Reader.ruby(kanji, kana) }

    @Test
    fun `a word read another of its entry's readings is carried with that reading and its furigana`() {
        val readings = of(listOf(word("描く", "描く", "かく", kaku)))
        assertEquals(mapOf(kaku to StoryReadings.Reading("かく", "描|か;く")), readings)
    }

    @Test
    fun `a conjugated word gives its dictionary form's reading`() {
        assertEquals("かく", StoryReadings.dictionaryForm(word("描いて", "描く", "かいて", kaku, listOf("te-form"))))
        assertEquals("かく", of(listOf(word("描いて", "描く", "かいて", kaku, listOf("te-form"))))[kaku]?.kana)
    }

    @Test
    fun `an irregular form that doesn't give one of the entry's readings is passed over`() {
        // 来た read きた would make きる, which 来る isn't read.
        assertEquals("きる", StoryReadings.dictionaryForm(word("来た", "来る", "きた", kuru, listOf("past"))))
        assertEquals(emptyMap(), of(listOf(word("来た", "来る", "きた", kuru, listOf("past")))))
    }

    @Test
    fun `a word read as its entry's own kana is left out`() {
        assertEquals(emptyMap(), of(listOf(word("食べる", "食べる", "たべる", taberu), word("来る", "来る", "くる", kuru))))
    }

    @Test
    fun `a word written in kana is a spelling, not a reading`() {
        assertEquals(emptyMap(), of(listOf(word("あっち", "あっち", "あっち", achira))))
    }

    @Test
    fun `a number before a counter isn't read as it is on its own`() {
        assertEquals(emptyMap(), of(listOf(word("九", "九", "く", kyuu), word("時", "時", "じ", ji))))
    }

    @Test
    fun `四, 七 and 九 show the reading said when counting`() {
        val readings = of(listOf(word("四", "四", "よ", yon), word("時", "時", "じ", ji), word("七", "七", "しち", nana), word("時", "時", "じ", ji), word("九", "九", "く", kyuu)))
        assertEquals(mapOf(yon to StoryReadings.Reading("よん", "四|よん"), nana to StoryReadings.Reading("なな", "七|なな")), readings)
    }

    @Test
    fun `a word met with two readings keeps the first in path order`() {
        assertEquals(emptyMap(), of(listOf(word("描く", "描く", "えがく", kaku)), listOf(word("描く", "描く", "かく", kaku))))
        assertEquals("かく", of(listOf(word("描く", "描く", "かく", kaku)), listOf(word("描く", "描く", "えがく", kaku)))[kaku]?.kana)
    }

    @Test
    fun `readings survive a round trip through the json the app reads`() {
        val readings = mapOf(kaku to StoryReadings.Reading("かく", "描|か;く"), 1L to StoryReadings.Reading("ぼく", null))
        assertEquals(readings, StoryReadings.parse(StoryReadings.write(readings)))
        assertEquals(emptyMap(), StoryReadings.parse(StoryReadings.write(emptyMap())))
        assertNull(StoryReadings.parse(StoryReadings.write(readings))[1L]?.furigana)
    }
}
