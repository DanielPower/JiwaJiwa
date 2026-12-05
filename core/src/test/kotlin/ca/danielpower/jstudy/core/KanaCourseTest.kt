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
    fun `a word in kanji gives its reading and romaji`() {
        assertEquals("in 駅 (えき, eki), “station”", KanaCourse.exampleLine("え", "駅", "えき", "station"))
        // A name in a chapter's preview has no meaning.
        assertEquals("in アレックス (arekkusu)", KanaCourse.exampleLine("ア", "アレックス", "アレックス", ""))
    }

    @Test
    fun `a short gloss stops at a semicolon and drops brackets`() {
        assertEquals("to come", KanaCourse.shortGloss("to come (spatially or temporally)"))
        assertEquals("that way", KanaCourse.shortGloss("that way; over there"))
        assertEquals("mother", KanaCourse.shortGloss("(one's) mother"))
        assertEquals("station", KanaCourse.shortGloss("station"))
        assertEquals("(something)", KanaCourse.shortGloss("(something)"))
        // Brackets inside brackets go too: JMdict's first gloss for いぬ.
        assertEquals("dog", KanaCourse.shortGloss("dog (Canis (lupus) familiaris)"))
        assertEquals("to go", KanaCourse.shortGloss("to go (to (somewhere)) (formal)"))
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

    @Test
    fun `a sense's long first gloss gives way to its shortest`() {
        assertEquals("live music club", KanaCourse.senseGloss(listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club")))
        assertEquals("perfectly", KanaCourse.senseGloss(listOf("perfectly", "properly", "exactly")))
        assertEquals("open", KanaCourse.senseGloss(listOf("open (car, collar, tournament, etc.)")))
    }
}
