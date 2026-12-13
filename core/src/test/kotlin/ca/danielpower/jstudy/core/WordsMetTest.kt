package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WordsMetTest {
    private fun word(surface: String, lemma: String, reading: String, id: Long, sense: Int? = null, gloss: String? = null) =
        ReadingWord(surface, lemma, reading, WordKind.WORD, id, emptyList(), listOf(Ruby(surface, reading)), sense = sense, gloss = gloss)

    private val period = ReadingWord("。", "。", "。", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("。", null)))

    @Test
    fun `a chapter meets each word at its first use, with the spelling it wrote and the sense that use meant`() {
        // The Interview 1: 家の部屋が一つ、空く, the repair's "to be vacant" (#1021); then 開いた later in the chapter.
        val aku = word("空く", "空く", "あく", 1586270, sense = 3, gloss = "to be vacant")
        val aita = word("開いた", "開く", "あいた", 1586270)
        val met = MetWord.firstIn(listOf(listOf(aku, period), listOf(aita, period)))
        assertEquals(mapOf(1586270L to MetWord("空く", 3, "to be vacant")), met)
    }

    @Test
    fun `a use in the word's usual sense meets it with no sense, so the card keeps the stories' pin`() {
        val atta = word("会った", "会う", "あった", 1198180)
        assertEquals(MetWord("会う"), MetWord.firstIn(listOf(listOf(atta))).getValue(1198180))
        // 合う is another entry: met on its own.
        val au = word("合う", "合う", "あう", 1284430)
        assertEquals(setOf(1198180L, 1284430L), MetWord.firstIn(listOf(listOf(atta, au))).keys)
    }

    @Test
    fun `a line's pin isn't kept as the word's meeting, and survives the built text`() {
        // The name's bare 違う。 is pinned "to be wrong" for that line alone (#888): the card keeps 違う's own sense.
        val chigau = word("違う", "違う", "ちがう", 1430770, sense = 1, gloss = "to be wrong").copy(linePin = true)
        assertEquals(MetWord("違う"), MetWord.firstIn(listOf(listOf(chigau))).getValue(1430770))
        val read = StoryText.parse(StoryText.write(mapOf("the-band/the-name" to listOf(listOf(chigau)))).values.single())
        assertEquals(chigau, read.getValue("the-band/the-name").single().single())
        // A repair's sense is kept: it's the word's, wherever it's used so.
        val aku = word("空く", "空く", "あく", 1586270, sense = 3, gloss = "to be vacant")
        val again = StoryText.parse(StoryText.write(mapOf("the-interview/the-poster" to listOf(listOf(aku)))).values.single())
        assertEquals(false, again.getValue("the-interview/the-poster").single().single().linePin)
    }

    /** 早い's entry (JMdict 1404975) also covers 速い. The stories' card pin is sense 2, "early" (#1577). */
    private val hayai = listOf(
        listOf("fast", "quick", "rapid", "swift", "speedy", "brisk", "prompt"),
        listOf("early", "soon", "earlier than usual"),
        listOf("premature", "too soon", "too early"),
        listOf("easy", "simple", "quick", "fast"),
        listOf("as soon as ...", "the moment ...", "the instant ..."),
    )

    /** What 早い's card asks a learner who first met it as [met], as the app's `Word.asMet` works it out. */
    private fun hayaiAsks(met: MetWord): String {
        val sense = met.senseIn(hayai, pinned = true, display = "早い")
        return StoryGloss(hayai, sense ?: 1, met.gloss.takeIf { sense != null }).brief(keepNotes = true)
    }

    private fun firstMet(w: ReadingWord) = MetWord.firstIn(listOf(listOf(w, period))) { "早い" }.getValue(1404975)

    @Test
    fun `a pinned card first met in kana keeps its pin over a repair's sense, as one met in its own spelling does`() {
        // できる is shown 出来る and pinned "to be able to do"; 友達、できた？ repairs that use to "to make (a friend)" (#2010).
        val dekiru = listOf(listOf("to be able to do", "can do"), listOf("to be done", "to be ready"), listOf("to come into existence", "to make (a friend)"))
        val met = MetWord("できる", 2, "to make (a friend)")
        assertEquals(null, met.senseIn(dekiru, pinned = true, display = "出来る"))
        // Unpinned, the card asks what the first use meant; another kanji spelling keeps its own sense, pinned or not.
        assertEquals(2, met.senseIn(dekiru, pinned = false, display = "出来る"))
        assertEquals(0, MetWord("速い", 0).senseIn(hayai, pinned = true, display = "早い"))
    }

    @Test
    fun `a card first met as 速い on its pinned line asks fast`() {
        // Four Saturdays' by-four: 高速は、速い。, pinned to sense 1 for that line (#1577, #1583).
        val hayai = word("速い", "速い", "はやい", 1404975, sense = 0).copy(linePin = true)
        assertEquals(MetWord("速い", 0), firstMet(hayai))
        assertEquals("fast; quick; rapid", hayaiAsks(firstMet(hayai)))
    }

    @Test
    fun `a card first met as 早い asks early, whatever its line pinned`() {
        assertEquals("early; soon; earlier than usual", hayaiAsks(firstMet(word("早い", "早い", "はやい", 1404975))))
        // The White Car 4's "quick" 早い is pinned for that line alone: the entry's own spelling keeps the card pin.
        val quick = word("早い", "早い", "はやい", 1404975, sense = 0).copy(linePin = true)
        assertEquals(MetWord("早い"), firstMet(quick))
        assertEquals("early; soon; earlier than usual", hayaiAsks(firstMet(quick)))
        // Nor is a line pin kept in kana, or with the dictionary's spelling unknown.
        assertEquals(MetWord("はやい"), firstMet(word("はやい", "はやい", "はやい", 1404975, sense = 0).copy(linePin = true)))
        val fast = word("速い", "速い", "はやい", 1404975, sense = 0).copy(linePin = true)
        assertEquals(MetWord("速い"), MetWord.firstIn(listOf(listOf(fast))).getValue(1404975))
    }

    @Test
    fun `a line's pin on the entry's spelling with some kanji in kana isn't kept, as on its own spelling`() {
        // New Year's a-letter-from-home (split from kentas-box): 卵とご飯の, ご飯 pinned "cooked rice" for the line (#1629). The entry is shown as 御飯.
        val gohan = word("ご飯", "ご飯", "ごはん", 1270590, sense = 0, gloss = "cooked rice").copy(linePin = true)
        assertEquals(MetWord("ご飯"), MetWord.firstIn(listOf(listOf(gohan))) { "御飯" }.getValue(1270590))
        for ((spelling, display) in listOf("ご飯" to "御飯", "お金" to "御金", "子ども" to "子供", "友だち" to "友達", "時どき" to "時々")) {
            assertEquals(false, MetWord.otherSpelling(spelling, display), "$spelling for $display")
        }
        // Other kanji can mean another sense (#1583), even beside kana or a shared kanji.
        for ((spelling, display) in listOf("速い" to "早い", "空く" to "開く", "遭う" to "会う", "御飯" to "ご飯", "付き合う" to "突き合う", "友逹" to "友達")) {
            assertEquals(true, MetWord.otherSpelling(spelling, display), "$spelling for $display")
        }
    }

    @Test
    fun `names, grammar and words with no entry aren't met`() {
        val name = ReadingWord("ユキ", "ユキ", "ゆき", WordKind.NAME, null, emptyList(), listOf(Ruby("ユキ", null)))
        assertEquals(emptyMap(), MetWord.firstIn(listOf(listOf(name, period))))
    }

    @Test
    fun `a spelling's furigana fits the reading around its kana`() {
        assertEquals(listOf(Ruby("空", "あ"), Ruby("く", null)), MetWord.fit("空く", "あく"))
        assertEquals(listOf(Ruby("引", "ひ"), Ruby("っ", null), Ruby("越", "こ"), Ruby("す", null)), MetWord.fit("引っ越す", "ひっこす"))
        assertEquals(listOf(Ruby("会議", "かいぎ")), MetWord.fit("会議", "かいぎ"))
        assertEquals(listOf(Ruby("遭", "あ"), Ruby("う", null)), MetWord.fit("遭う", "あう"))
        // A reading the spelling doesn't have: no furigana, so the card keeps the dictionary's spelling.
        assertNull(MetWord.fit("空く", "すいた"))
        assertNull(MetWord.fit("あく", "あく"))
    }

    @Test
    fun `a card heads a word with another kanji spelling it was met in, and only that`() {
        // 開く is the entry's heading; the learner met 空く.
        assertEquals(listOf(Ruby("空", "あ"), Ruby("く", null)), MetWord.kanjiOnCard("空く", "開く", "あく"))
        assertEquals(listOf(Ruby("遭", "あ"), Ruby("う", null)), MetWord.kanjiOnCard("遭う", "会う", "あう"))
        // The dictionary's own spelling, kana (the card heads those itself), a noun met as a verb, or nothing met.
        assertNull(MetWord.kanjiOnCard("開く", "開く", "あく"))
        assertNull(MetWord.kanjiOnCard("ついに", "遂に", "ついに"))
        assertNull(MetWord.kanjiOnCard("運転する", "運転", "うんてん"))
        assertNull(MetWord.kanjiOnCard(null, "開く", "あく"))
    }

    @Test
    fun `a kanji page reads a word by the spelling met, the dictionary's when none was kept`() {
        val hiraku = listOf("開" to "あ", "く" to null)
        // 空く met for 開く's entry: its kanji is 空, not 開 (#1110).
        assertEquals(listOf("空" to "あ", "く" to null), MetWord.kanjiSpelling(MetWord("空く", 2, "to be vacant"), hiraku, "開く", "あく"))
        // Met as the dictionary writes it, as a verb, or not met at all: the dictionary's.
        assertEquals(hiraku, MetWord.kanjiSpelling(MetWord("開く"), hiraku, "開く", "あく"))
        assertEquals(listOf("運転" to "うんてん"), MetWord.kanjiSpelling(MetWord("運転する"), listOf("運転" to "うんてん"), "運転", "うんてん"))
        assertEquals(hiraku, MetWord.kanjiSpelling(null, hiraku, "開く", "あく"))
        // Met in kana: under no kanji. ご飯 keeps only its 飯.
        assertNull(MetWord.kanjiSpelling(MetWord("わかる"), listOf("分" to "わ", "かる" to null), "分かる", "わかる"))
        assertEquals(listOf("ご" to null, "飯" to "はん"), MetWord.kanjiSpelling(MetWord("ご飯"), listOf("御" to "ご", "飯" to "はん"), "御飯", "ごはん"))
        // A spelling the reading doesn't fit still has its kanji.
        assertEquals(listOf("明ける" to null), MetWord.kanjiSpelling(MetWord("明ける"), hiraku, "開く", "あく"))
    }

    @Test
    fun `a chapter meets each spelling of a word once, in the order it uses them`() {
        // わかる first, then 分かった and 分かる again: two spellings met, the first as the card keeps it.
        val wakaru = word("わかる", "わかる", "わかる", 1606560)
        val wakatta = word("分かった", "分かる", "わかった", 1606560)
        val again = word("分かる", "分かる", "わかる", 1606560)
        val aku = word("空いて", "空く", "あいて", 1586270, sense = 3, gloss = "to be vacant")
        val met = MetWord.spellingsIn(listOf(listOf(wakaru, period, aku), listOf(wakatta, again, period)))
        assertEquals(mapOf(1606560L to listOf(MetWord("わかる"), MetWord("分かる")), 1586270L to listOf(MetWord("空く", 3, "to be vacant"))), met)
        assertEquals(MetWord.firstIn(listOf(listOf(wakaru, period, aku), listOf(wakatta))), met.mapValues { it.value.first() })
    }

    @Test
    fun `a kanji page lists a word by the first spelling met with that kanji`() {
        val wakaru = listOf("分" to "わ", "かる" to null)
        // わかる met first, then 分かる (#1141): on 分's page as 分かる.
        val met = listOf(MetWord("わかる"), MetWord("分かる"))
        assertEquals(MetWord("分かる") to wakaru, MetWord.onKanji(met, "分", wakaru, "分かる", "わかる"))
        // Only ever met in kana: on no kanji page, as before.
        assertNull(MetWord.onKanji(listOf(MetWord("わかる")), "分", wakaru, "分かる", "わかる"))
        // 空く, then 開く, one entry: on both, each with its own spelling and sense.
        val hiraku = listOf("開" to "あ", "く" to null)
        val both = listOf(MetWord("空く", 3, "to be vacant"), MetWord("開く"))
        assertEquals(MetWord("空く", 3, "to be vacant") to listOf("空" to "あ", "く" to null), MetWord.onKanji(both, "空", hiraku, "開く", "あく"))
        assertEquals(MetWord("開く") to hiraku, MetWord.onKanji(both, "開", hiraku, "開く", "あく"))
        assertNull(MetWord.onKanji(both, "明", hiraku, "開く", "あく"))
        // Nothing met (marked known, imported, filled by level): the dictionary's spelling, as before.
        assertEquals(null to hiraku, MetWord.onKanji(emptyList(), "開", hiraku, "開く", "あく"))
        assertNull(MetWord.onKanji(emptyList(), "空", hiraku, "開く", "あく"))
    }

    @Test
    fun `the pane marks the sense meant here, numbers the rest, and leaves a lone sense bare`() {
        assertEquals(StoryGloss.PaneMark.Here, StoryGloss.paneMark(null, 3))
        assertEquals(StoryGloss.PaneMark.Number(0), StoryGloss.paneMark(0, 3))
        assertEquals(StoryGloss.PaneMark.None, StoryGloss.paneMark(null, 1))
        // 空く's pane, the repair's sense first: Here, then 1 and 2.
        val aku = StoryGloss(listOf(listOf("to open (e.g. doors)"), listOf("to open (e.g. business, etc.)"), listOf("to be empty"), listOf("to be vacant")), pinnedSense = 3)
        val lines = aku.pane()
        assertEquals(
            listOf(StoryGloss.PaneMark.Here, StoryGloss.PaneMark.Number(0), StoryGloss.PaneMark.Number(1)),
            lines.map { (number, _) -> StoryGloss.paneMark(number, lines.size) },
        )
    }
}
