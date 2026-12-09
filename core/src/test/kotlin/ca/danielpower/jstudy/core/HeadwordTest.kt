package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeadwordTest {
    private fun word(surface: String, lemma: String, id: Long?, kind: WordKind = WordKind.WORD) =
        ReadingWord(surface, lemma, surface, kind, id, emptyList(), emptyList())

    @Test
    fun `a word is headed as the story wrote it, with the dictionary's kanji spelling as also`() {
        assertEquals(Headword("ついに", "遂に"), Headword.of("ついに", "遂に"))
    }

    @Test
    fun `a kana spelling of another kana form isn't offered as also`() {
        // あちら is a politer word than あっち, not the same word written another way.
        assertEquals(Headword("あっち", null), Headword.of("あっち", "あちら"))
    }

    @Test
    fun `a word written as the dictionary spells it has no also`() {
        assertEquals(Headword("日本", null), Headword.of("日本", "日本"))
    }

    @Test
    fun `without the story's spelling the dictionary's heads the word`() {
        assertEquals(Headword("遂に", null), Headword.of(null, "遂に"))
        assertEquals(Headword("遂に", null), Headword.of("*", "遂に"))
    }

    @Test
    fun `a suru verb the dictionary has as its noun is read with the suru`() {
        assertEquals("きんちょうする", Headword.reading("緊張する", "緊張", "きんちょう"))
        assertEquals("きんちょう", Headword.reading("緊張", "緊張", "きんちょう"))
        assertEquals("あっち", Headword.reading("あっち", "あちら", "あちら"))
    }

    @Test
    fun `only a suru tail is read onto the noun's reading`() {
        // 話す resolved to the noun 話 would otherwise read はなしす.
        assertEquals("はなし", Headword.reading("話す", "話", "はなし"))
        assertEquals(Headword("話す", "話"), Headword.of("話す", "話"))
    }

    @Test
    fun `spellings take each word's dictionary form, the first time it's used`() {
        val paragraphs = listOf(
            listOf(word("来た", "来る", 1), word("ついに", "ついに", 2), word("アレックス", "アレックス", null, WordKind.NAME)),
            listOf(word("きた", "くる", 1), word("は", "は", 9, WordKind.GRAMMAR)),
        )
        assertEquals(mapOf(1L to "来る", 2L to "ついに"), Headword.spellings(paragraphs))
    }

    private fun conjugated(surface: String, lemma: String, reading: String) =
        ReadingWord(surface, lemma, reading, WordKind.WORD, 1, listOf("past"), emptyList())

    @Test
    fun `a conjugated word's card leads with the form on the page and how it's read there`() {
        // 来た is きた, not the く of 来る: the card mustn't leave only くる to go by.
        assertEquals(
            WordHead("来た", "きた", null, "来る", "くる"),
            Headword.card(conjugated("来た", "来る", "きた"), "来る", "くる"),
        )
    }

    @Test
    fun `a dictionary form in kana isn't read twice, and its kanji spelling stays with it`() {
        assertEquals(
            WordHead("わかった", "わかった", "分かる", "わかる", null),
            Headword.card(conjugated("わかった", "わかる", "わかった"), "分かる", "わかる"),
        )
    }

    @Test
    fun `a word in its dictionary form is headed by it alone`() {
        assertEquals(WordHead("来る", "くる", null, null, null), Headword.card(word("来る", "来る", 1), "来る", "くる"))
        assertEquals(WordHead("ついに", "ついに", "遂に", null, null), Headword.card(word("ついに", "ついに", 2), "遂に", "ついに"))
        assertEquals(WordHead("あっち", "あっち", null, null, null), Headword.card(word("あっち", "あっち", 3), "あちら", "あちら"))
    }

    private fun read(surface: String, reading: String) = ReadingWord(surface, surface, reading, WordKind.WORD, 1, emptyList(), emptyList())

    @Test
    fun `a word the text reads another way is headed with that reading, and the dictionary's as also`() {
        // 九時 reads 九 as く; the card mustn't contradict the furigana above it.
        assertEquals(WordHead("九", "く", null, null, null, "きゅう"), Headword.card(read("九", "く"), "九", "きゅう"))
        assertEquals(WordHead("何", "なん", null, null, null, "なに"), Headword.card(read("何", "なん"), "何", "なに"))
    }

    @Test
    fun `an everyday word read the everyday way keeps its formal reading as also`() {
        assertEquals(WordHead("明後日", "あさって", null, null, null, "みょうごにち"), Headword.card(read("明後日", "あさって"), "明後日", "あさって"))
        // Read formally, by a chapter's pin, it's only the dictionary's reading that's also.
        assertEquals(WordHead("明後日", "みょうごにち", null, null, null, "あさって"), Headword.card(read("明後日", "みょうごにち"), "明後日", "あさって"))
        // Another word's reading (大勢 たいせい, "general trend") isn't offered.
        assertEquals(WordHead("大勢", "おおぜい", null, null, null), Headword.card(read("大勢", "おおぜい"), "大勢", "おおぜい"))
    }

    @Test
    fun `a word read as the dictionary reads it has no other reading`() {
        assertEquals(WordHead("九", "きゅう", null, null, null), Headword.card(read("九", "きゅう"), "九", "きゅう"))
        // Only the script differs: not another reading.
        assertEquals(WordHead("消しゴム", "けしゴム", null, null, null), Headword.card(read("消しゴム", "けしごむ"), "消しゴム", "けしゴム"))
    }

    @Test
    fun `a suru verb's card is headed with the suru in brackets, read with it, with no also for its noun`() {
        assertEquals(Headword("緊張(する)", null), Headword.of("緊張する", "緊張"))
        assertEquals("きんちょうする", Headword.reading("緊張(する)", "緊張", "きんちょう"))
        // Not conjugated: 運転する heads its card as 運転(する), read うんてんする.
        assertEquals(WordHead("運転(する)", "うんてんする", null, null, null), Headword.card(read("運転する", "うんてんする"), "運転", "うんてん"))
        // Conjugated: 失敗した, from 失敗(する).
        assertEquals(
            WordHead("失敗した", "しっぱいした", null, "失敗(する)", "しっぱいする"),
            Headword.card(conjugated("失敗した", "失敗する", "しっぱいした"), "失敗", "しっぱい"),
        )
        // Met only as a noun, it's the noun.
        assertEquals(WordHead("電話", "でんわ", null, null, null), Headword.card(read("電話", "でんわ"), "電話", "でんわ"))
    }

    @Test
    fun `the end page heads a noun the chapter also used as a verb with its suru`() {
        val paragraphs = listOf(listOf(word("運転", "運転", 1), word("電話", "電話", 2)), listOf(word("運転した", "運転する", 1), word("話す", "話す", 2)))
        assertEquals(mapOf(1L to "運転する", 2L to "電話"), Headword.spellings(paragraphs))
        assertEquals("運転(する)", Headword.of(Headword.spellings(paragraphs)[1L], "運転").title)
    }

    @Test
    fun `outside the reader a suru noun gets its (suru) only once met as a verb`() {
        assertEquals("運転(する)", Headword.shown("運転する", "運転", metAsVerb = true))
        assertEquals("運転", Headword.shown("運転する", "運転"))
        // The stories' kana spelling, with it: ゆっくり(する).
        assertEquals("ゆっくり(する)", Headword.shown("ゆっくり", "緩り", metAsVerb = true))
    }

    @Test
    fun `a word with no dictionary entry keeps the form's reading and leaves the dictionary form unread`() {
        assertEquals(
            WordHead("来た", "きた", null, "来る", null),
            Headword.card(conjugated("来た", "来る", "きた"), null, null),
        )
    }

    @Test
    fun `story spellings come from the chapters in reading order, the first one winning`() {
        val needs = mapOf(
            "a" to needs(StepWord(2, "ついに"), StepWord(null, "アレックス")),
            "b" to needs(StepWord(2, "遂に"), StepWord(3, "きれい")),
        )
        assertEquals(mapOf(2L to "ついに", 3L to "きれい"), Headword.storySpellings(catalog(series("s", "a", "b")), needs))
    }

    @Test
    fun `the kana prologue's spelling never heads a card`() {
        // The prologue writes 高い in kana for a reader who knows only kana; the stories write it 高い.
        val needs = mapOf("warm-up" to needs(StepWord(1, "たかい")), "arrival" to needs(StepWord(1, "高い")))
        val spellings = Headword.storySpellings(catalog(series("kana", "warm-up", prologue = true), series("s", "arrival")), needs)
        assertEquals(mapOf(1L to "高い"), spellings)
        assertEquals("高い", Headword.shown(spellings[1], "高い"))
    }

    @Test
    fun `outside the reader a word is shown in the stories' kana, else the dictionary's spelling`() {
        assertEquals("ついに", Headword.shown("ついに", "遂に"))
        assertEquals("綺麗", Headword.shown("奇麗", "綺麗"))
        assertEquals("遂に", Headword.shown(null, "遂に"))
    }

    private fun needs(vararg words: StepWord) = StepNeeds(words.toList(), words.size, emptySet(), emptySet())

    private fun series(id: String, vararg chapters: String, prologue: Boolean = false) = PathSeries(
        id, id, "", emptyList(),
        chapters.mapIndexed { i, c -> Chapter(PathStory(c, c, "", emptyList()), i + 1, null, emptyList()) },
        prologue = prologue,
    )

    private fun catalog(vararg series: PathSeries) = StoryCatalog(series.toList(), emptyList())

    @Test
    fun `a card takes the story's kana spelling over the dictionary's kanji one`() {
        assertEquals("ついに", Headword.onCard("ついに", "遂に"))
        assertEquals("きれい", Headword.onCard("きれい", "綺麗"))
    }

    @Test
    fun `a card keeps the dictionary's spelling when the story wrote it that way, in other kanji or not at all`() {
        assertNull(Headword.onCard("来る", "来る"))
        assertNull(Headword.onCard("奇麗", "綺麗"))
        assertNull(Headword.onCard(null, "遂に"))
    }

    @Test
    fun `a recent word's chip is its kanji over their furigana, drawn as the reader draws a word`() {
        val furigana = listOf(Ruby("食", "た"), Ruby("べる", null))
        val word = Headword.chip("食べる", "食べる", furigana, 1L)
        assertEquals(furigana, word.ruby)
        // Furigana while the word's reading isn't mastered, as in a story; romaji only over kana not practised.
        assertEquals(true, Furigana.shows(word, 20, false, ReadingsMet()))
        assertEquals(false, Furigana.shows(word, 80, false, ReadingsMet()))
        assertNull(romajiPieces(word, emptySet()))
        assertEquals(listOf(RubyPiece("食", "ta", true), RubyPiece("べる", null)), romajiPieces(word, setOf("た")))
    }

    @Test
    fun `a chip met in kana, or as a verb, has no furigana of its own`() {
        val kana = Headword.chip("ついに", "遂に", listOf(Ruby("遂", "つい"), Ruby("に", null)), 2L)
        assertEquals(listOf(Ruby("ついに", null)), kana.ruby)
        val verb = Headword.chip("運転(する)", "運転", listOf(Ruby("運転", "うんてん")), 3L)
        assertEquals(listOf(Ruby("運転", "うんてん"), Ruby("(する)", null)), verb.ruby)
        assertEquals(listOf(4), Headword.chip("こんにちは", "こんにちは", null, 4L).particles)
    }

    @Test
    fun `a chip reads kanji side by side as one run`() {
        val word = Headword.chip("学校", "学校", listOf(Ruby("学", "がっ"), Ruby("校", "こう")), 5L)
        assertEquals(listOf(Ruby("学校", "がっこう")), word.ruby)
        val mixed = Headword.chip("食い違う", "食い違う", listOf(Ruby("食", "く"), Ruby("い", null), Ruby("違", "ちが"), Ruby("う", null)), 6L)
        assertEquals(4, mixed.ruby.size)
    }
}
