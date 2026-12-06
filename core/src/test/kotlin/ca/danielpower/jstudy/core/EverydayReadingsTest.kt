package ca.danielpower.jstudy.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Everyday words the tokenizer reads the formal way, read the everyday way
 * from [StoryReadings.EVERYDAY] (#781): the token's furigana, the card's
 * reading, and the formal reading left as the pane's "also". Needs the
 * dictionary built, so it's skipped where it isn't.
 */
class EverydayReadingsTest {
    /** In [text], [surface] reads [kana], with furigana [ruby]; [also] is the pane's other reading. */
    private data class Case(val text: String, val surface: String, val kana: String, val ruby: String, val also: String?)

    private val cases = listOf(
        Case("明後日は、また、夕方に走るかな。", "明後日", "あさって", "明後日|あさって", "みょうごにち"),
        Case("明後日、井上さんと。", "明後日", "あさって", "明後日|あさって", "みょうごにち"),
        Case("一昨年、日本に来た。", "一昨年", "おととし", "一昨年|おととし", "いっさくねん"),
        Case("昨夜は、よく寝た。", "昨夜", "ゆうべ", "昨夜|ゆうべ", "さくや"),
        Case("鶏肉を買った。", "鶏肉", "とりにく", "鶏肉|とりにく", "けいにく"),
        Case("大勢の人が来た。", "大勢", "おおぜい", "大勢|おおぜい", null),
        Case("米を洗った。", "米", "こめ", "米|こめ", null),
        Case("この間、会った。", "この間", "このあいだ", "この;間|あいだ", "このかん"),
        Case("その間に寝た。", "その間", "そのあいだ", "その;間|あいだ", "そのかん"),
        // The ones the tokenizer already reads the everyday way stay so, with no also.
        Case("明日、行く。", "明日", "あした", "明日|あした", null),
        Case("今日は、休み。", "今日", "きょう", "今日|きょう", null),
        Case("昨日、走った。", "昨日", "きのう", "昨日|きのう", null),
        Case("一昨日から、ない。", "一昨日", "おととい", "一昨日|おととい", null),
        Case("今朝、起きた。", "今朝", "けさ", "今朝|けさ", null),
        Case("大人になった。", "大人", "おとな", "大人|おとな", null),
        Case("二人で行った。", "二人", "ふたり", "二人|ふたり", null),
        Case("今年の夏。", "今年", "ことし", "今年|ことし", null),
        Case("去年の夏。", "去年", "きょねん", "去年|きょねん", null),
        Case("今晩、行く。", "今晩", "こんばん", "今晩|こんばん", null),
        Case("歌が上手だ。", "上手", "じょうず", "上手|じょうず", null),
        Case("歌が下手だ。", "下手", "へた", "下手|へた", null),
    )

    @Test
    fun `everyday words read the everyday way on the page, on the card and in the pane`() {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        StoryTools.open(root).use { tools ->
            val wrong = ArrayList<String>()
            for (c in cases) {
                val words = tools.reader.words(c.text)
                val w = words.first { it.surface == c.surface }
                val id = w.wordId ?: run { wrong += "${c.text}: ${c.surface} has no entry"; null } ?: continue
                val ruby = w.ruby.joinToString(";") { r -> r.ruby?.let { "${r.base}|$it" } ?: r.base }
                if (w.reading != c.kana || ruby != c.ruby) wrong += "${c.text}: ${c.surface} read ${w.reading} ($ruby)"
                // The card reads the story's reading where it isn't the entry's own (stories/readings.json).
                val entry = tools.lexicon.readingEntry(id)!!
                val card = StoryReadings.of(listOf(listOf(words)), tools.lexicon::readingEntry) { k, r -> Reader.ruby(k, r) }[id]?.kana ?: entry.kana
                if (card != c.kana) wrong += "${c.text}: ${c.surface}'s card reads $card"
                val head = Headword.card(w, entry.kanji ?: entry.kana, entry.kana)
                if (head.reading != c.kana || head.alsoRead != c.also) wrong += "${c.text}: ${c.surface}'s pane says ${head.reading} also ${head.alsoRead}"
                // The also is the same word read formally: its own entry's reading, or another entry's (昨夜 さくや).
                if (c.also != null && c.also !in entry.readings && tools.lexicon.find(c.surface, c.also)?.reading != c.also) wrong += "the dictionary has no ${c.surface} read ${c.also}"
            }
            assertEquals(emptyList(), wrong)
        }
    }

    @Test
    fun `a compound with a table word in it is still read whole from the dictionary`() {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        StoryTools.open(root).use { tools ->
            for ((text, compound, kana) in listOf(Triple("米国に行った。", "米国", "べいこく"), Triple("日米の話だ。", "日米", "にちべい"), Triple("お米を買った。", "お米", "おこめ"))) {
                val w = tools.reader.words(text).firstOrNull { it.surface == compound }
                assertEquals(kana, w?.reading, "$text: ${tools.reader.words(text).map { it.surface + "/" + it.reading }}")
            }
        }
    }

    @Test
    fun `every everyday reading is one the dictionary has for its spelling`() {
        val root = File("..")
        assumeTrue(StoryTools.dictionary(root).exists(), "dictionary not built")
        StoryTools.open(root).use { tools ->
            for ((spelling, everyday) in StoryReadings.EVERYDAY) {
                val match = tools.lexicon.find(spelling, everyday.kana)
                assertEquals(everyday.kana, match?.reading, "$spelling read ${everyday.kana}")
            }
        }
    }
}
