package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Words spelled alike that the tokenizer tells apart by their form, not their
 * sense (#969): the plain 空く is always すく to it, 空き and 空い always あ;
 * 甘かった is うまかった, every other form of 甘い あまい. The reader reads them
 * by the sense. Needs the dictionary built, so it's skipped where it isn't.
 */
class SpelledAlikeTest {
    private fun read(text: String, surface: String, readings: Map<String, String> = emptyMap()): String {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        return StoryTools.open(root).use { tools ->
            val w = tools.reader.words(text, readings).first { it.surface == surface }
            "${w.reading} ${w.wordId}"
        }
    }

    /** What the pane and the end page show for [surface] in [text]: the sense's index and gloss a repair gives it, if any. */
    private fun meaning(text: String, surface: String): String {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        return StoryTools.open(root).use { tools ->
            val w = tools.reader.words(text, emptyMap()).first { it.surface == surface }
            "${w.sense} ${w.gloss}"
        }
    }

    private val vacant = "1586270"
    private val hungry = "1586265"
    private val sweet = "1213400"
    private val tasty = "1310460"

    @Test
    fun `空く is あく, to become free, in any form`() {
        assertEquals("あく $vacant", read("家の部屋が一つ、空く。", "空く"))
        assertEquals("あきます $vacant", read("僕が行ったら、部屋が一つ空きます。", "空きます"))
        assertEquals("あいたら $vacant", read("あの部屋が空いたら、ここは", "空いたら"))
        assertEquals("あいた $vacant", read("風呂、空いたよ。", "空いた"))
        assertEquals("あいている $vacant", read("でも、椅子が一つ、空いている。", "空いている"))
    }

    @Test
    fun `空く read あく means to be vacant, not 開く's to open, which shares its entry`() {
        assertEquals("3 to be vacant", meaning("家の部屋が一つ、空く。", "空く"))
        assertEquals("3 to be vacant", meaning("僕が行ったら、部屋が一つ空きます。", "空きます"))
        assertEquals("3 to be vacant", meaning("風呂、空いたよ。", "空いた"))
        assertEquals("null null", meaning("ドアが、ゆっくり開いた。", "開いた"))
        assertEquals("null null", meaning("お腹が空いた。", "空いた"))
    }

    @Test
    fun `空く of a stomach is すく, to be hungry, in any form`() {
        assertEquals("すく $hungry", read("お腹が空く。", "空く"))
        assertEquals("すいた $hungry", read("お腹が空いた。", "空いた"))
        assertEquals("すいた $hungry", read("お腹空いた！", "空いた"))
        assertEquals("すきました $hungry", read("腹が空きました。", "空きました"))
    }

    @Test
    fun `甘い is あまい, sweet, in any form`() {
        assertEquals("あまかった $sweet", read("ソラも、チョコを一つ食べた。甘かった。", "甘かった"))
        assertEquals("あまい $sweet", read("ちょっと、甘い。", "甘い"))
        assertEquals("あまくない $sweet", read("ナオのカレーは、甘くない。", "甘くない"))
        assertEquals("あまくて $sweet", read("お菓子は、甘くて、おいしい。", "甘くて"))
    }

    @Test
    fun `甘い written for うまい keeps its reading where a chapter pins it`() {
        assertEquals("うまかった $tasty", read("甘かった。", "甘かった", mapOf("甘い" to "うまい")))
        assertEquals("うまい $tasty", read("甘い！", "甘い", mapOf("甘い" to "うまい")))
        // うまい in kana stays うまい.
        assertEquals("うまかった $tasty", read("うまかった。", "うまかった"))
    }

    @Test
    fun `二十日 counting days is 20 days, and the 20th as a date`() {
        // A count: after あと or もう, before ぐらい, も, 前 or a verb (#1023).
        assertEquals("1 20 days", meaning("大会まで、あと二十日ぐらいだ。", "二十日"))
        assertEquals("1 20 days", meaning("二十日もかかった。", "二十日"))
        assertEquals("1 20 days", meaning("二十日かかる。", "二十日"))
        assertEquals("1 20 days", meaning("二十日前に来た。", "二十日"))
        assertEquals("1 20 days", meaning("もう二十日、待っている。", "二十日"))
        // A date, the dictionary's first sense: after a month, or before まで, に or の.
        assertEquals("null null", meaning("十月二十日も、休みだ。", "二十日"))
        assertEquals("null null", meaning("十月二十日に走る。", "二十日"))
        assertEquals("null null", meaning("二十日までに、お願いします。", "二十日"))
        assertEquals("null null", meaning("二十日の夜に、ゲームに出します。", "二十日"))
        // 二十日間 is 二, 十 and 日間, the count read a piece at a time.
        assertEquals(listOf("二", "十", "日間"), words("二十日間、走った。").take(3))
    }

    @Test
    fun `other day words count days the same way`() {
        assertEquals("1 two days", meaning("二日走って、一日休む。", "二日"))
        assertEquals("1 three days", meaning("締め切りまで、あと三日。", "三日"))
        assertEquals("1 three days", meaning("「三日も！？」", "三日"))
        assertEquals("1 ten days", meaning("十五日まで、あと十日。", "十日"))
        assertEquals("null null", meaning("三月三日の朝。", "三日"))
        assertEquals("null null", meaning("七日で八十だよ。", "七日"))
    }

    private fun words(text: String): List<String> {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        return StoryTools.open(root).use { tools -> tools.reader.words(text, emptyMap()).map { it.surface } }
    }
}
