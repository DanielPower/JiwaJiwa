package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KanaCourseTest {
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
