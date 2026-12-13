package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KanaCourseTest {
    @Test
    fun `two kana a chart tile take three columns, single kana five (#2071)`() {
        for (text in listOf("きゃ", "ショ", "ファ", "ティ")) assertEquals(3, KanaCourse.chartColumns(text), text)
        for (text in listOf("あ", "ガ", "ッ", "ー")) assertEquals(5, KanaCourse.chartColumns(text), text)
    }

    @Test
    fun `a set is named by its script and what it teaches (#1327)`() {
        fun name(first: String) = KanaCourse.setName(KanaCourse.sets.first { first in it.kana })
        assertEquals("Hiragana · the vowels", name("あ"))
        assertEquals("Katakana · the vowels", name("ア"))
        assertEquals("Hiragana · the w row", name("ん"))
        assertEquals("Katakana · the w row", name("を".replace("を", "ヲ")))
        assertEquals("Hiragana · the k row", name("か"))
        assertEquals("Hiragana · the k row with ゛", name("が"))
        assertEquals("Hiragana · the h row with ゜", name("ぱ"))
        assertEquals("Hiragana · combinations", name("きゃ"))
        assertEquals("Hiragana · small っ", name("っ"))
        // ん and を are in the わ set, never first, so no set gets a row with no consonant.
        for (s in KanaCourse.sets) {
            val n = KanaCourse.setName(s)
            assertTrue("the  row" !in n, n)
            assertTrue(s.kana.first() !in listOf("ん", "ン", "を", "ヲ"), n)
        }
    }

    @Test
    fun `an example word shows its romaji`() {
        assertEquals("in あお (ao), “blue”", KanaCourse.exampleLine("あ", "あお", "あお", "blue"))
        assertEquals("in わたし (watashi), “I”", KanaCourse.exampleLine("わ", "わたし", "わたし", "I"))
        assertEquals("in ネクタイ (nekutai), “necktie”", KanaCourse.exampleLine("ネ", "ネクタイ", "ネクタイ", "necktie"))
    }

    @Test
    fun `a word that's the kana alone has no romaji, its sound is beside it`() {
        assertEquals("in え, “picture”", KanaCourse.exampleLine("え", "え", "え", "picture"))
        val (word, meaning) = KanaCourse.examples.getValue("を")
        assertEquals("in を, “marks the object (said o)”", KanaCourse.exampleLine("を", word, word, meaning))
    }

    @Test
    fun `a text's kana are the course's units, each once, with no kanji or punctuation`() {
        assertEquals(listOf("だ", "つ", "い", "に"), KanaCourse.inText("日本だ。ついに、日本だ！"))
        assertEquals(listOf("ア", "レ", "ッ", "ク", "ス", "しゃ", "い", "ま", "せ"), KanaCourse.inText("アレックス|「しゃいませ」"))
    }

    @Test
    fun `the prologue gives the vowels and the か, さ, た and な rows`() {
        val prologue = KanaCourse.prologue
        assertEquals(25, prologue.size)
        assertTrue("に" in prologue && "の" in prologue && "だ" !in prologue && "は" !in prologue)
    }

    @Test
    fun `the course teaches its sets in the order AGENTS md gives`() {
        // Each set by its first kana, and its lesson where it has one: hiragana's rows, small っ, the ゛ and ゜ rows,
        // the combinations two rows a set; then katakana's rows in the stories' order, with ッ after the s row and ー
        // after the m row (#1374), its ゛ and ゜ rows and combinations, and borrowed sounds.
        val hiragana = listOf(
            "あ VOWELS", "か", "さ", "た", "な", "は", "ま", "や", "ら", "わ",
            "っ SMALL_TSU",
            "が DAKUTEN", "ざ", "だ", "ば", "ぱ HANDAKUTEN",
            "きゃ SMALL_YA", "ちゃ", "にゃ", "みゃ", "ぎゃ", "ぴゃ",
        )
        val katakana = listOf(
            "ア KATAKANA", "カ", "ヤ", "ラ", "ワ", "サ", "ッ", "タ", "マ", "ー LONG_VOWEL", "ハ", "ナ",
            "ガ", "バ", "ダ", "ザ", "パ",
            "キャ", "チャ", "ニャ", "ミャ", "ギャ", "ピャ",
            "ファ BORROWED", "ティ", "シェ",
        )
        // Combined kana follow story need: じゃ is paired with ちゃ (#1959).
        val sets = KanaCourse.sets
        assertEquals(listOf("ちゃ", "ちゅ", "ちょ", "じゃ", "じゅ", "じょ"), sets.first { it.kana.first() == "ちゃ" }.kana)
        assertEquals(listOf("チャ", "チュ", "チョ", "ジャ", "ジュ", "ジョ"), sets.first { it.kana.first() == "チャ" }.kana)
        assertEquals(hiragana + katakana, KanaCourse.sets.map { set -> listOfNotNull(set.kana.first(), set.lesson?.name).joinToString(" ") })
    }

    @Test
    fun `the prologue is the warm-ups' sets, one each`() {
        assertEquals((1..KanaCourse.PROLOGUE_SETS).flatMap { KanaCourse.warmUpSet(it)!!.kana }.toSet(), KanaCourse.prologue)
        assertEquals(listOf("あ", "か", "さ", "た", "な"), (1..KanaCourse.PROLOGUE_SETS).map { KanaCourse.warmUpSet(it)!!.kana.first() })
        assertNull(KanaCourse.warmUpSet(0))
        assertNull(KanaCourse.warmUpSet(KanaCourse.PROLOGUE_SETS + 1))
    }

    @Test
    fun `a warm-up's lock text names the kana its practice teaches`() {
        val series = PathSeries(
            "kana-prologue", "Warm-ups", "", emptyList(),
            (1..KanaCourse.PROLOGUE_SETS).map { Chapter(PathStory("kana-prologue/$it", "Warm-up $it", "", emptyList()), it, null, emptyList()) },
            prologue = true,
        )
        val fresh = KanaState(KanaKnown.NONE, emptyMap())
        for (c in series.chapters) {
            val entry = ChapterEntry(series, c, StoryRow(c.number.toLong(), c.story.id, readAt = null), StepGap(emptyList(), emptyList(), 0), null)
            assertEquals(fresh.warmUpSet(c.number)!!.kana, warmUpKana(entry), "warm-up ${c.number}")
            assertEquals("New kana: " + fresh.warmUpSet(c.number)!!.kana.joinToString(" "), newLabel(entry))
        }
    }

    @Test
    fun `a phrase's romaji has its words apart, and its kana may break only between them`() {
        val (word, meaning) = KanaCourse.examples.getValue("ざ")
        assertEquals("in ありがとう\u200Bございます (arigatou gozaimasu), “$meaning”", KanaCourse.exampleLine("ざ", word, word, meaning))
    }

    @Test
    fun `a word in kanji gives its reading and romaji`() {
        assertEquals("in 駅 (えき, eki), “station”", KanaCourse.exampleLine("え", "駅", "えき", "station"))
        // A name has no meaning.
        assertEquals("in アレックス (arekkusu)", KanaCourse.exampleLine("ア", "アレックス", "アレックス", ""))
    }

    @Test
    fun `the particle notes on は and へ use only kana taught by their set, with romaji and English`() {
        val set = KanaCourse.sets.indexOfFirst { "は" in it.kana }
        val taught = KanaCourse.sets.take(set + 1).flatMap { it.kana }.toSet()
        for (kana in listOf("は", "へ")) {
            val note = KanaCourse.unit(kana)!!.note!!
            val japanese = Regex("[ぁ-ゖ]+").findAll(note).map { it.value }.toList()
            assertEquals(1, japanese.size, note)
            assertTrue(KanaCourse.unitsIn(japanese.single()).all { it.text in taught }, note)
        }
        assertEquals("Said \"wa\" when it marks the topic: あなたは (anata wa), “as for you”.", KanaCourse.unit("は")!!.note)
        assertEquals("Said \"e\" when it means \"to\": いえへ (ie e), “to the house”.", KanaCourse.unit("へ")!!.note)
    }
}
