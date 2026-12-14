package ca.danielpower.jstudy.core

import ca.danielpower.jstudy.core.EnglishExtra.Signal
import kotlin.test.Test
import kotlin.test.assertEquals

/** [EnglishExtra]'s signals on lines written out word by word, so they need no dictionary. */
class EnglishExtraTest {
    private val glosses = mapOf(
        "駅" to "station", "行く" to "to go", "日本" to "Japan", "いる" to "to be", "猫" to "cat", "はい" to "yes", "どこ" to "where",
    )

    private val cast = EnglishExtra.castName("ユウタ", listOf(word("ユウタ"))) + EnglishExtra.castName("アレックス", listOf(word("アレックス"))) +
        EnglishExtra.castName("大野さん", listOf(word("大野", "おおの"), word("さん")))

    private val names = mapOf("成田" to "Narita, Tokyo's main international airport", "タイ" to "Thailand", "バン" to "The Band, Daichi's")

    @Test
    fun `a name the Japanese doesn't say is a hit`() {
        assertEquals(listOf("Tokyo"), newNames("I go to the station in Tokyo.", word("駅"), word("に"), word("行く", "いく")))
    }

    @Test
    fun `a name read, glossed or listed in names json is said`() {
        assertEquals(emptyList(), newNames("We're going to the Japanese station.", word("日本", "にほん"), word("駅")))
        assertEquals(emptyList(), newNames("We're at Narita.", word("成田", "なりた")))
        assertEquals(emptyList(), newNames("Look, there's Shibuya.", word("渋谷", "しぶや")))
    }

    @Test
    fun `the cast, honorifics and how people are addressed are never hits`() {
        assertEquals(emptyList(), newNames("Then Yuta and Alex told Ono-san, and Mom too, that I left.", word("行く", "いく")))
    }

    @Test
    fun `a sentence's first word counts only where it's a name`() {
        assertEquals(emptyList(), newNames("Cats. The cat is here. \"Where?\"", word("猫", "ねこ")))
        assertEquals(listOf("Narita"), newNames("\"Narita is far.\"", word("猫", "ねこ")))
    }

    @Test
    fun `English outside a quoted line's quotation marks is a hit`() {
        assertEquals("A message from Yuki:", EnglishExtra.outsideQuote(line("ユキ|「どこ？」", "A message from Yuki: \"Where are you?\"")))
        assertEquals("He points.", EnglishExtra.outsideQuote(line("『あっち。』", "\"That way.\" He points.")))
    }

    @Test
    fun `a quoted line that's all quoted, and narration around a quote, aren't`() {
        assertEquals(null, EnglishExtra.outsideQuote(line("ユキ|「どこ？」", "\"Where are you?\"")))
        assertEquals(null, EnglishExtra.outsideQuote(line("「どこ？」と聞いた。", "I asked, \"Where?\"")))
        assertEquals(null, EnglishExtra.outsideQuote(line("「はい。」", "Yes.")))
    }

    @Test
    fun `English far longer than its story's usual is a hit, and a free translation isn't`() {
        val usual = (1..9).map { line("駅に行く。", "I go to the station.", it, word("駅", "えき"), word("に"), word("行く", "いく")) }
        val free = line("はい。", "Yes, that's right.", 10, word("はい"))
        val padded = line("駅に行く。", "I tell Yuki that I'm on my way over to the station now.", 11, word("駅", "えき"), word("に"), word("行く", "いく"))
        val hits = find(usual + free + padded).filter { it.signal == Signal.LENGTH }
        assertEquals(listOf(11), hits.map { it.line.number })
        assertEquals(true, "unsaid: tell, yuki, way" in hits.single().detail, hits.single().detail)
    }

    @Test
    fun `a long translation whose words are all said is only wordy`() {
        val usual = (1..9).map { line("駅に行く。", "I go to the station.", it, word("駅", "えき"), word("に"), word("行く", "いく")) }
        val wordy = line("駅に行く。", "And then we are all going to go on over to the station.", 10, word("駅", "えき"), word("に"), word("行く", "いく"))
        assertEquals(emptyList(), find(usual + wordy).filter { it.signal == Signal.LENGTH })
    }

    @Test
    fun `small kana don't count as morae`() {
        assertEquals(3, EnglishExtra.morae(listOf(word("今日", "きょう"), word("は"), word("。"))))
    }

    @Test
    fun `the report counts each story's lines and signals`() {
        val report = EnglishExtra.report(find(listOf(line("ユキ|「どこ？」", "Yuki texts from Narita: \"Where?\"", 4, word("どこ")))))
        assertEquals(true, "| trip | 1 | 1 | 1 | 0 |" in report, report)
        assertEquals(true, "trip/a line 4: QUOTE Yuki texts from Narita:; NAME Narita" in report, report)
    }

    private fun newNames(english: String, vararg words: ReadingWord) =
        EnglishExtra.newNames(line(words.joinToString("") { it.surface }, english, 1, *words), ::glossesOf, cast, names)

    private fun find(lines: List<EnglishExtra.Line>) = EnglishExtra.find(lines, ::glossesOf, cast + "yuki", names)

    private fun glossesOf(w: ReadingWord) = listOfNotNull(glosses[w.lemma])

    private fun line(japanese: String, english: String, number: Int = 1, vararg words: ReadingWord) =
        EnglishExtra.Line("trip/a", number, japanese, english, words.toList())

    private fun word(surface: String, reading: String = surface) = ReadingWord(
        surface, surface, reading,
        if (surface.all { it in "。！？「」、" }) WordKind.PUNCTUATION else WordKind.WORD,
        null, emptyList(), emptyList(),
    )
}
