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
        // A date, the dictionary's first sense: after a month it's said so, over a chapter's pin (#1040);
        // before まで, に or の nothing says which, so the dictionary's first stands.
        assertEquals("0 20th day of the month", meaning("十月二十日も、休みだ。", "二十日"))
        assertEquals("0 20th day of the month", meaning("十月二十日に走る。", "二十日"))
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
        assertEquals("null null", meaning("七日で八十だよ。", "七日"))
    }

    @Test
    fun `三日 and the other day words after a month are the date, and a count after あと or もう or before ぐらい or も`() {
        // The date: after 〜月, as Saving the House and Spring Again write it (#1040).
        assertEquals("0 3rd day of the month", meaning("三月三日の朝。", "三日"))
        assertEquals("0 3rd day of the month", meaning("四月三日は、日曜日だ。", "三日"))
        assertEquals("0 3rd day of the month", meaning("三月三日も、休みだ。", "三日"))
        val dates = listOf("二日" to "2nd", "四日" to "4th", "五日" to "5th", "六日" to "6th", "七日" to "7th", "八日" to "8th", "九日" to "9th", "十日" to "10th", "二十日" to "20th")
        for ((day, nth) in dates) assertEquals("0 $nth day of the month", meaning("五月${day}に会う。", day), day)
        // The count: after あと or もう, before ぐらい or も.
        assertEquals("1 three days", meaning("あと三日。", "三日"))
        assertEquals("1 three days", meaning("もう三日、待っている。", "三日"))
        assertEquals("1 three days", meaning("三日ぐらい休む。", "三日"))
        assertEquals("1 three days", meaning("三日も休んだ。", "三日"))
        val counts = listOf("二日" to "two", "四日" to "four", "五日" to "five", "六日" to "six", "七日" to "seven", "八日" to "eight", "九日" to "nine", "十日" to "ten", "二十日" to "20")
        for ((day, n) in counts) assertEquals("1 $n days", meaning("あと${day}だ。", day), day)
    }

    private val minute = "1502840"
    private val enough = "1335080"
    private val fraction = "2145670"

    @Test
    fun `分 after a number is the minute, before の too, and 分の the fraction only before a number`() {
        // #1096: 四時五十分の was 分の, "-th". Each minute is 分 the word, read ふん or ぷん.
        assertEquals("ぷん $minute", read("四時五十分の、一番のバスだ。", "分"))
        assertEquals("ふん $minute", read("五分の電車。", "分"))
        assertEquals("ぷん $minute", read("一分待って。", "分"))
        assertEquals("ふん $minute", read("二分。", "分"))
        assertEquals("ふん $minute", read("九分。", "分"))
        assertEquals("ぷん $minute", read("何分かかる？", "分"))
        assertEquals("ぶんの $fraction", read("三分の一を食べた。", "分の"))
        assertEquals("ぶんの $fraction", read("四分の三。", "分の"))
    }

    @Test
    fun `十分 after an hour or before a stretch's word is ten minutes, and "enough" elsewhere`() {
        assertEquals("ぷん $minute", read("一時間十分くらいだった。", "分"))
        assertEquals("ぷん $minute", read("四時十分に出る。", "分"))
        assertEquals("ぷん $minute", read("十分ぐらい待った。", "分"))
        assertEquals("ぷん $minute", read("あと十分で着く。", "分"))
        assertEquals("ぷん $minute", read("あと十分。", "分"))
        assertEquals("ぷん $minute", read("十分かかる。", "分"))
        assertEquals("ぷん $minute", read("駅まで十分かかった。", "分"))
        assertEquals("ぷん $minute", read("十分で終わる。", "分"))
        assertEquals("ぷん $minute", read("歩いて十分で駅だ。", "分"))
        assertEquals("じゅうぶん $enough", read("一人で十分。", "十分"))
        assertEquals("じゅうぶん $enough", read("もう十分だ。", "十分"))
        assertEquals("じゅうぶんです $enough", read("もう十分です。", "十分です"))
        assertEquals("じゅうぶんでした $enough", read("それで十分でした。", "十分でした"))
        assertEquals("じゅうぶん $enough", read("十分では足りない。", "十分"))
        assertEquals("じゅうぶん $enough", read("十分だ。", "十分"))
        assertEquals("じゅうぶん $enough", read("十分な時間がある。", "十分"))
        assertEquals("じゅうぶん $enough", read("もう十分すぎる。", "十分"))
    }

    @Test
    fun `自分, 半分 and 気分 keep their own words`() {
        assertEquals("じぶん", read("自分の部屋。", "自分").substringBefore(' '))
        assertEquals("はんぶん", read("半分くらい。", "半分").substringBefore(' '))
        assertEquals("きぶん", read("気分がいい。", "気分").substringBefore(' '))
    }

    private fun words(text: String): List<String> {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        return StoryTools.open(root).use { tools -> tools.reader.words(text, emptyMap()).map { it.surface } }
    }
}
