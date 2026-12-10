package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class PaneSensesTest {
    // No dictionary: no repair gives a sense, so every use shows the stories' own, as a reader that missed would.
    private val reader = Reader { _, _ -> null }

    /** [text] as read, its words given ids, as the dictionary would; the word written [surface] shows [gloss]. */
    private fun read(text: String, surface: String? = null, gloss: String? = null, lemma: String? = null) =
        reader.words(text, names = setOf("ユキ")).map { w ->
            val word = if (w.kind == WordKind.WORD) w.copy(wordId = 1) else w
            if (w.surface == surface) word.copy(gloss = gloss, lemma = lemma ?: word.lemma) else word
        }

    private fun rules(words: List<ReadingWord>) = PaneSenses.find(words).map { it.rule }

    @Test
    fun `a use whose sense follows from what comes after it passes`() {
        val fine = listOf(
            read("外は、すごく暑い。", "すごく", "awfully"),
            read("すごくなった。"),
            read("汗が、すごい。"),
            read("大きい声で笑った。", "大きい", "loud"),
            read("声が小さい。", "小さい", "soft (e.g. voice)"),
            read("音を小さくして。", "小さく", "low (e.g. sound)"),
            read("大きい家だ。"),
            read("一番好き。", "一番", "most"),
            read("一番、楽しかった。", "一番", "most"),
            read("一番だから。"),
            read("一番に来る。"),
            read("最後まで描いた。", "最後", "end"),
            read("今年の最後だから。", "最後", "end"),
            read("最後の日。"),
            read("今日で最後。"),
            read("最後だね。"),
            read("最後だけ、特急です。", "最後", "end"),
            read("やった！", "やった", lemma = "やった"),
            read("ユキさん、やった！", "やった", lemma = "やった"),
            read("宿題、やった！"),
        )
        for (words in fine) assertEquals(emptyList(), rules(words), words.joinToString("") { it.surface })
    }

    @Test
    fun `a use that misses the sense what follows gives it is found`() {
        assertEquals(listOf("sense-sugoku"), rules(read("外は、すごく暑い。")))
        assertEquals(listOf("sense-loud"), rules(read("大きい声で笑った。")))
        assertEquals(listOf("sense-soft"), rules(read("声が、とても小さい。")))
        assertEquals(listOf("sense-most"), rules(read("一番前に、ソラがいる。")))
        assertEquals(listOf("sense-end"), rules(read("最後に、もう一回。")))
        assertEquals(listOf("sense-yatta"), rules(read("やった！", "やった", lemma = "やる")))
    }

    @Test
    fun `a sense given where what follows doesn't call for it is found`() {
        assertEquals(listOf("sense-sugoku"), rules(read("すごくなった。", "すごく", "awfully")))
        assertEquals(listOf("sense-loud"), rules(read("大きい家だ。", "大きい", "loud")))
        assertEquals(listOf("sense-most"), rules(read("一番だから。", "一番", "most")))
        assertEquals(listOf("sense-end"), rules(read("最後の日。", "最後", "end")))
        assertEquals(listOf("sense-yatta"), rules(read("宿題、やった！", "やった", lemma = "やった")))
    }

    @Test
    fun `a line's own pin is left to the author`() {
        assertEquals(emptyList(), rules(read("外は、すごく暑い。").map { if (it.surface == "すごく") it.copy(linePin = true) else it }))
    }
}
