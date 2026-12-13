package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KanaDrillTest {
    private val day = 20_000L
    private val noon = day * 86_400_000L + 12 * 3_600_000L

    @Test
    fun `splits text into kana units, longest first`() {
        assertEquals(listOf("きょ", "う", "は", "雨", "。"), KanaCourse.segments("きょうは雨。"))
        assertEquals(listOf("ティ", "ー"), KanaCourse.segments("ティー"))
        assertEquals(listOf("ぁ"), KanaCourse.segments("ぁ"))
    }

    @Test
    fun `romaji follows small tsu and the long vowel mark`() {
        assertEquals("kitte", Romaji.of("きって"))
        assertEquals("koohii", Romaji.of("コーヒー"))
        assertEquals("maccha", Romaji.of("まっちゃ"))
        assertEquals("nihon", Romaji.of("にほん"))
        assertEquals("a'", Romaji.of("あっ"))
        assertEquals("tsuini", Romaji.of("ついに"))
        assertEquals(listOf("tsu", "i", "ni"), Romaji.split("ついに").map { it.second })
        assertEquals("wa", Romaji.of("は", particles = listOf(0)))
        assertEquals("ha", Romaji.of("は"))
        assertEquals("niwa", Romaji.of("には", particles = listOf(1)))
        assertNull(Romaji.split("雨").single().second)
    }

    @Test
    fun `a small tsu at the end of a piece doubles the sound after it`() {
        assertEquals("nat", Romaji.of("なっ", next = "た"))
        assertEquals("ic", Romaji.of("いっ", next = "ちゃ"))
        assertEquals("a'", Romaji.of("あっ", next = "。"))
        val all = setOf("な", "っ", "た")
        // なった is read なっ and た: the っ still shares た's romaji.
        assertEquals(
            listOf(RubyPiece("な", "na", true), RubyPiece("った", "tta", true)),
            romajiPieces(word("なっ" to null, "た" to null), all),
        )
        // 笑った: the kanji's reading, then っ with the た it doubles, both unread.
        assertEquals(
            listOf(RubyPiece("笑", "わら"), RubyPiece("った", "tta", true)),
            romajiPieces(word("笑" to "わら", "った" to null), setOf("っ", "た")),
        )
        // At the end of a word, the whole pair it says with the next word: 言っ before ちゃ.
        assertEquals(
            listOf(RubyPiece("言", "い"), RubyPiece("っ", "ccha", true, runsOn = true)),
            romajiPieces(word("言" to "い", "っ" to null), setOf("っ"), next = "ちゃ"),
        )
        // Before a kanji the っ doubles its consonant only: the kanji keeps its reading, so it isn't said twice (#1305).
        assertEquals(
            listOf(RubyPiece("言", "い"), RubyPiece("っ", "k", true)),
            romajiPieces(word("言" to "い", "っ" to null), setOf("っ"), next = "か", nextIsKanji = true),
        )
    }

    @Test
    fun `the kana a word-final small tsu doubles has no romaji of its own in the next word`() {
        // だっ and た: the っ says "tta", so た, read or not, is left bare for that romaji to run over.
        assertEquals(listOf(RubyPiece("だ", null), RubyPiece("っ", "tta", true, runsOn = true)), romajiPieces(word("だっ" to null), setOf("っ", "た"), next = "た"))
        assertNull(romajiPieces(word("た" to null), setOf("っ", "た"), before = "だっ"))
        assertEquals(listOf(RubyPiece("た", null), RubyPiece("ら", "ra", true)), romajiPieces(word("たら" to null), setOf("っ", "た", "ら"), before = "だっ"))
        assertEquals(listOf(RubyPiece("ちゃ", null), RubyPiece("う", "u", true)), romajiPieces(word("ちゃう" to null), setOf("っ", "う"), before = "言っ"))
        // A read っ before it says nothing, so the kana has its own sound.
        assertEquals(listOf(RubyPiece("た", "ta", true)), romajiPieces(word("た" to null), setOf("た"), before = "だっ"))
        // Before a vowel or at the end there's nothing to double: the stop shows as an apostrophe.
        assertEquals(listOf(RubyPiece("あ", null), RubyPiece("っ", "'", true)), romajiPieces(word("あっ" to null), setOf("っ"), next = "！"))
    }

    @Test
    fun `an unread small tsu shares its romaji with the kana it doubles when that kana is unread too`() {
        fun over(kana: String, unread: Set<String>) = romajiPieces(word(kana to null), unread)
        assertEquals(listOf(RubyPiece("あ", null), RubyPiece("っち", "cchi", true)), over("あっち", setOf("っ", "ち")))
        assertEquals(listOf(RubyPiece("が", null), RubyPiece("っこ", "kko", true), RubyPiece("う", null)), over("がっこう", setOf("っ", "こ")))
        assertEquals(listOf(RubyPiece("い", null), RubyPiece("っさ", "ssa", true), RubyPiece("い", null)), over("いっさい", setOf("っ", "さ")))
        assertEquals(listOf(RubyPiece("き", null), RubyPiece("って", "tte", true)), over("きって", setOf("っ", "て")))
        assertEquals(listOf(RubyPiece("い", null), RubyPiece("っぱ", "ppa", true), RubyPiece("い", null)), over("いっぱい", setOf("っ", "ぱ")))
        assertEquals(listOf(RubyPiece("ま", null), RubyPiece("っちゃ", "ccha", true)), over("まっちゃ", setOf("っ", "ちゃ")))
        assertEquals(listOf(RubyPiece("チケ", null), RubyPiece("ット", "tto", true)), romajiPieces(word("チケット" to null), setOf("ッ", "ト")))
        // At the end of a word there's nothing to share: the stop shows as an apostrophe.
        assertEquals(listOf(RubyPiece("あ", null), RubyPiece("っ", "'", true)), over("あっ", setOf("っ")))
        // With the kana after it unread too, the pair still reads as one.
        assertEquals(
            listOf(RubyPiece("あ", "a", true), RubyPiece("っち", "cchi", true)),
            romajiPieces(word("あっち" to null), setOf("あ", "っ", "ち")),
        )
    }

    @Test
    fun `an unread small tsu takes the kana it doubles into its romaji even when you can read that kana`() {
        val tsu = setOf("っ", "ッ")
        fun over(kana: String) = romajiPieces(word(kana to null), tsu)
        // Student's あっち: a lone "c" over っ didn't read as a sound (#1289), so it's "cchi" over っち.
        assertEquals(listOf(RubyPiece("あ", null), RubyPiece("っち", "cchi", true)), over("あっち"))
        assertEquals(listOf(RubyPiece("が", null), RubyPiece("っこ", "kko", true), RubyPiece("う", null)), over("がっこう"))
        assertEquals(listOf(RubyPiece("ま", null), RubyPiece("っちゃ", "ccha", true)), over("まっちゃ"))
        assertEquals(listOf(RubyPiece("チケ", null), RubyPiece("ット", "tto", true)), over("チケット"))
        // Only the kana it doubles: the rest of the word stays kana (#1176).
        assertEquals(listOf(RubyPiece("い", null), RubyPiece("っぱ", "ppa", true), RubyPiece("い", null)), over("いっぱい"))
        assertEquals(
            listOf(RubyPiece("笑", "わら"), RubyPiece("った", "tta", true)),
            romajiPieces(word("笑" to "わら", "った" to null), tsu),
        )
        // Before a kanji, it takes in the kanji's reading: 引っ越し is ひ, kko, し.
        assertEquals(
            listOf(RubyPiece("引", "ひ"), RubyPiece("っ越", "kko", true), RubyPiece("し", null)),
            romajiPieces(word("引" to "ひ", "っ" to null, "越" to "こ", "し" to null), tsu),
        )
        // A read っ before an unread kana stays kana; the kana after it has its own sound.
        assertEquals(listOf(RubyPiece("あっ", null), RubyPiece("ち", "chi", true)), romajiPieces(word("あっち" to null), setOf("ち")))
        // No lone doubling letter is ever drawn over a small っ.
        for (w in listOf("あっち", "がっこう", "まっちゃ", "チケット", "きって", "いっさい")) {
            assertTrue(over(w)!!.none { Romaji.isSmallTsu(it.base) }, w)
        }
    }

    @Test
    fun `a combination or a long mark gets romaji only as a whole unread sound`() {
        // きゃ is one sound: all romaji while it's unread, none once read, whatever き alone is.
        assertEquals(listOf(RubyPiece("きゃ", "kya", true), RubyPiece("く", null)), romajiPieces(word("きゃく" to null), setOf("きゃ")))
        assertNull(romajiPieces(word("きゃく" to null), setOf("き")))
        // ー says the vowel before it, over the mark alone.
        assertEquals(listOf(RubyPiece("コ", null), RubyPiece("ー", "o", true), RubyPiece("ヒ", null), RubyPiece("ー", "i", true)), romajiPieces(word("コーヒー" to null), setOf("ー")))
    }

    @Test
    fun `a card front has romaji only over the kana you haven't practised`() {
        // きれい with れ unread: き and い stay kana, not "kirei" (#1172).
        assertEquals(
            listOf(Ruby("き", null) to null, Ruby("れ", null) to "re", Ruby("い", null) to null),
            cardRomaji(listOf(Ruby("きれい", null)), setOf("れ")),
        )
        // 来る with る unread: the kanji keeps its furigana for the card to hide or show.
        assertEquals(listOf(Ruby("来", "く") to null, Ruby("る", null) to "ru"), cardRomaji(listOf(Ruby("来", "く"), Ruby("る", null)), setOf("る")))
        // With く unread, the kanji's whole reading is romaji, as in the stories.
        assertEquals(listOf(Ruby("来", "く") to "ku", Ruby("る", null) to null), cardRomaji(listOf(Ruby("来", "く"), Ruby("る", null)), setOf("く")))
        // A set phrase's は is the particle.
        assertEquals("wa", cardRomaji(listOf(Ruby("こんばんは", null)), setOf("は"))!!.last().second)
        assertNull(cardRomaji(listOf(Ruby("きれい", null)), setOf("あ")))
    }

    @Test
    fun `a card front says an unread small tsu with the kana it doubles`() {
        // あっち with only っ unread: "cchi" over っち, not a lone "c" (#1289).
        assertEquals(listOf(Ruby("あ", null) to null, Ruby("っち", null) to "cchi"), cardRomaji(listOf(Ruby("あっち", null)), setOf("っ")))
        // Joined to the kanji after it, the piece keeps both readings, to hide and say with the kanji's.
        assertEquals(
            listOf(Ruby("引", "ひ") to null, Ruby("っ越", "っこ") to "kko", Ruby("し", null) to null),
            cardRomaji(listOf(Ruby("引", "ひ"), Ruby("っ", null), Ruby("越", "こ"), Ruby("し", null)), setOf("っ")),
        )
    }

    @Test
    fun `the word pane says a small tsu with the sound it doubles`() {
        assertEquals(listOf("a", "cchi"), Romaji.sounds("あっち"))
        assertEquals(listOf("ga", "kko", "u"), Romaji.sounds("がっこう"))
        assertEquals(listOf("a", "'"), Romaji.sounds("あっ"))
        assertEquals(listOf("tsu", "i", "ni"), Romaji.sounds("ついに"))
    }

    @Test
    fun `the word pane says a changed form's sounds after its dictionary form's`() {
        val unclear = setOf("き", "く")
        assertEquals("ku · ru → ki · ta", Romaji.pane("きた", unclear, from = "くる"))
        // Either form's kana is enough to show both.
        assertEquals("ku · ru → ki · ta", Romaji.pane("きた", setOf("く"), from = "くる"))
        assertEquals("tsu · i · ni", Romaji.pane("ついに", setOf("つ"), from = null))
        // A form read like its dictionary form says its sounds once.
        assertEquals("ki · ta", Romaji.pane("きた", unclear, from = "きた"))
        assertNull(Romaji.pane("きた", setOf("あ"), from = "くる"))
    }

    @Test
    fun `a particle named on its own in a title reads as it's said`() {
        val all = setOf("は", "へ", "を", "が", "ず", "い")
        fun said(text: String) = romajiPieces(text, all)!!.mapNotNull { it.ruby }
        assertEquals(listOf("wa"), said("は"))
        assertEquals(listOf("e"), said("へ"))
        assertEquals(listOf("o"), said("を"))
        assertEquals(listOf("wa", "ga"), said("～は／～が"))
        assertEquals(listOf("wa", "e"), said("は / へ"))
        assertEquals(listOf("ha", "i"), said("はい"))
        assertEquals(listOf("ha", "zu"), said("～はず"))
    }

    @Test
    fun `the particle は is said wa wherever it is in a word, and only there`() {
        val ha = setOf("は")
        assertEquals(
            listOf(RubyPiece("こんばん", null), RubyPiece("は", "wa", true)),
            romajiPieces(word("こんばんは" to null, particles = listOf(4)), ha),
        )
        assertEquals(
            listOf(RubyPiece("実", "じつ"), RubyPiece("は", "wa", true)),
            romajiPieces(word("実" to "じつ", "は" to null, particles = listOf(1)), ha),
        )
        assertEquals(
            listOf(RubyPiece("は", "wa", true), RubyPiece("いけ", null), RubyPiece("ませ", null), RubyPiece("ん", null)),
            romajiPieces(word("は" to null, "いけ" to null, "ませ" to null, "ん" to null, kind = WordKind.GRAMMAR, particles = listOf(0)), ha),
        )
        // 母 is haha, and はず (a grammar word) is hazu.
        assertEquals(listOf(RubyPiece("母", "haha", true)), romajiPieces(word("母" to "はは"), ha))
        assertEquals(listOf(RubyPiece("は", "ha", true), RubyPiece("ず", null)), romajiPieces(word("はず" to null, kind = WordKind.GRAMMAR), ha))
        // A word on its own, as on a card: the greetings that end in the particle.
        assertEquals("konbanwa", Romaji.of("こんばんは"))
        assertEquals("jitsuwa", Romaji.of("じつは"))
        assertEquals("haha", Romaji.of("はは"))
        assertEquals(listOf("ko", "n", "ba", "n", "wa"), Romaji.split("こんばんは").map { it.second })
    }

    @Test
    fun `n at the end of a word takes no apostrophe, even before a vowel`() {
        assertEquals("shokken", Romaji.of("しょっけん", next = "を"))
        assertEquals("hon", Romaji.of("ほん", next = "や"))
        val n = setOf("ん")
        assertEquals(listOf(RubyPiece("食券", "shokken", true)), romajiPieces(word("食券" to "しょっけん"), n, next = "を"))
        assertEquals("shokken o katta", romajiLine(listOf(word("食券" to "しょっけん"), word("を" to null, kind = WordKind.GRAMMAR), word("買った" to "かった")), n))
        // Within a word it still does, across its kanji too.
        assertEquals(listOf(RubyPiece("金", "kin'", true), RubyPiece("曜", "you", true)), romajiPieces(word("金" to "きん", "曜" to "よう"), n + "よ" + "う"))
    }

    @Test
    fun `n before a vowel or y takes an apostrophe`() {
        assertEquals("kon'ya", Romaji.of("こんや"))
        assertEquals("kin'en", Romaji.of("きんえん"))
        assertEquals("hon'ya", Romaji.of("ほんや"))
        assertEquals("annai", Romaji.of("あんない"))
        assertEquals("shinbun", Romaji.of("しんぶん"))
        assertEquals("ten'in", Romaji.of("テンイン"))
        assertEquals(listOf(RubyPiece("今夜", "kon'ya", true)), romajiPieces(word("今夜" to "こんや"), setOf("ん")))
        // The reader shows a sound a kana, so there's nothing to split there.
        assertEquals(listOf("ko", "n", "ya"), Romaji.split("こんや").map { it.second })
    }

    @Test
    fun `teaches the chart a row at a time, the voiced rows after the plain ones`() {
        val sets = KanaCourse.sets
        // Every kana once: hiragana in the chart's order, katakana's rows in the stories' (#1374).
        assertEquals(KanaCourse.units.map { it.text }.sorted(), sets.flatMap { it.kana }.sorted())
        val hiragana = KanaCourse.units.filter { it.script == Script.HIRAGANA }.map { it.text }
        // The combinations are the exception: じゃ comes up beside ちゃ (#1959).
        val plain = hiragana.indexOf("きゃ")
        assertEquals(hiragana.take(plain), sets.flatMap { it.kana }.take(plain))
        assertEquals(48, sets.size)
        assertEquals(listOf("あ", "い", "う", "え", "お"), sets[0].kana)
        assertEquals(listOf("か", "き", "く", "け", "こ"), sets[1].kana)
        assertEquals(listOf("わ", "を", "ん"), sets[9].kana)
        assertEquals(listOf("っ"), sets[10].kana)
        assertEquals(listOf("が", "ぎ", "ぐ", "げ", "ご"), sets[11].kana)
        assertEquals(listOf("きゃ", "きゅ", "きょ", "しゃ", "しゅ", "しょ"), sets[16].kana)
        assertEquals(listOf("ア", "イ", "ウ", "エ", "オ"), sets[22].kana)
        // A voiced or combined kana comes in a set after the one it's built on.
        val setOf = sets.withIndex().flatMap { (i, set) -> set.kana.map { it to i } }.toMap()
        for (text in setOf.keys) {
            val base = KanaCourse.base(text) ?: continue
            assertTrue(setOf.getValue(base) < setOf.getValue(text), "$base before $text")
        }
        // Each new idea comes after its lesson, once.
        assertEquals(KanaLesson.entries.toList(), sets.mapNotNull { it.lesson })
        assertEquals(KanaLesson.VOWELS, sets[0].lesson)
        assertEquals(KanaLesson.SMALL_TSU, sets[10].lesson)
        assertEquals(KanaLesson.DAKUTEN, sets[11].lesson)
        assertEquals(KanaLesson.KATAKANA, sets[22].lesson)
        assertNull(sets[32].lesson)
    }

    @Test
    fun `only the vowels', small tsu's, the long vowel's and the borrowed sounds' lessons go straight on to practice, saying all their intro would`() {
        val straight = KanaLesson.entries.filter { it.isSetIntro }
        assertEquals(listOf(KanaLesson.VOWELS, KanaLesson.SMALL_TSU, KanaLesson.LONG_VOWEL, KanaLesson.BORROWED), straight)
        // っ's and ー's intro would be only their row, which the lesson has just said (#1669); the vowels' and the
        // borrowed sounds' pages show their rows themselves (#1689).
        for (set in KanaCourse.sets.filter { it.lesson in straight && it.lesson != KanaLesson.VOWELS && it.lesson != KanaLesson.BORROWED }) {
            assertEquals("", KanaCourse.introLine(set), set.kana.toString())
            assertTrue(KanaLooks.notesFor(set.kana).isEmpty(), set.kana.toString())
            assertTrue(set.kana.all { KanaCourse.unit(it)!!.mark }, set.kana.toString())
        }
    }

    @Test
    fun `a voiced or combined kana's intro says how it's built`() {
        assertEquals("フ with ゛ · fu → bu", KanaCourse.built("ブ"))
        assertEquals("は with ゜ · ha → pa", KanaCourse.built("ぱ"))
        assertEquals("き + small ゃ · kya", KanaCourse.built("きゃ"))
        assertEquals("フ + small ァ · fa", KanaCourse.built("ファ"))
        assertNull(KanaCourse.built("か"))
        assertNull(KanaCourse.built("っ"))
        assertNull(KanaCourse.base("ー"))
    }

    @Test
    fun `a katakana or voiced hiragana intro says the scripts take turns, once plain hiragana is behind and the other script has kana left`() {
        val plain = KanaCourse.plainHiragana
        val state = none().copy(progress = plain.associateWith { KanaProgress(it, KanaStage.CLEAR, introducedDay = day - 5, lastDay = day - 1) })
        assertEquals("The five vowels. Tap one to hear it. Katakana and hiragana now take turns by day: your next new kana are hiragana.", state.introLine("ア", day))
        assertEquals("The k row with ゛: k becomes g. Tap one to hear it. Hiragana and katakana now take turns by day: your next new kana are katakana.", state.introLine("が", day))
        // Only a day's first set says it: once one is practised the day's later sets don't.
        val after = state.copy(progress = state.progress + ("ア" to KanaProgress("ア", KanaStage.LEARNING, introducedDay = day, lastDay = day)))
        assertEquals("The five vowels. Tap one to hear it.", after.introLine("ア", day).substringBefore(" Katakana"))
        assertFalse("take turns" in after.introLine("が", day))
        // Plain hiragana come before the turns start.
        assertEquals("The k row: k + each vowel. Tap one to hear it.", none().introLine("か", day))
    }

    @Test
    fun `the intro stops saying the scripts take turns once each has had a turn`() {
        val plain = through("が")
        val first = plain.met(day, row("ア").kana)
        // The second turn, hiragana's, still says it.
        assertTrue("now take turns" in first.introLine("が", day + 1))
        val both = first.met(day + 1, row("が").kana)
        assertEquals("The k row: k + each vowel. Tap one to hear it.", both.introLine("カ", day + 2))
        // Weeks on, still nothing.
        assertEquals("The s row with ゛: s becomes z, except じ, said ji. Tap one to hear it.", both.introLine("ざ", day + 30))
        // Days with only checks aren't turns, so it's still news after a break.
        assertTrue("now take turns" in first.introLine("が", day + 30))
    }

    @Test
    fun `a set's intro names its row and the kana that bend it`() {
        val lines = KanaCourse.sets.map { KanaCourse.introLine(it) }
        assertEquals("The five vowels. Tap one to hear it.", lines[0])
        assertEquals("The k row: k + each vowel. Tap one to hear it.", lines[1])
        assertEquals("The s row: s + each vowel, except し, said shi. Tap one to hear it.", lines[2])
        assertEquals("The t row: t + each vowel, except ち, said chi, and つ, said tsu. Tap one to hear it.", lines[3])
        assertEquals("The y row: y + a, u and o. Tap one to hear it.", lines[7])
        assertEquals("The w row, which keeps only わ and を, then ん. Tap one to hear it.", lines[9])
        assertEquals("The k row with ゛: k becomes g. Tap one to hear it.", lines[11])
        assertEquals("The t row with ゛: t becomes d, except ぢ, said ji, and づ, said zu. Tap one to hear it.", lines[13])
        assertEquals("The h row with ゛: h becomes b. Tap one to hear it.", lines[14])
        assertEquals("The h row with ゜: h becomes p. Tap one to hear it.", lines[15])
        assertEquals("き and し with small ゃ ゅ ょ. Tap one to hear it.", lines[16])
        assertEquals("ぴ with small ゃ ゅ ょ. Tap one to hear it.", lines[21])
        assertEquals("", lines[10])
        fun line(kana: String) = KanaCourse.introLine(row(kana))
        assertEquals("The h row: h + each vowel, except フ, said fu. Tap one to hear it.", line("ハ"))
        assertEquals("Sounds from other languages. Tap one to hear it.", line("ファ"))
    }

    @Test
    fun `a mark's set has no line over its row, and an example only where it had no lesson`() {
        for (mark in listOf("っ", "ッ", "ー")) {
            val set = row(mark)
            assertEquals(listOf(mark), set.kana)
            assertEquals("", KanaCourse.introLine(set), mark)
            assertNull(KanaCourse.examples[mark], mark)
        }
        assertEquals("", through("っ").introLine("っ", day))
        // っ and ー have just had these on their lesson pages; ッ has no lesson, so it keeps its one example.
        assertNull(KanaCourse.unit("っ")!!.note)
        assertNull(KanaCourse.unit("ー")!!.note)
        assertEquals("アレックス is arekkusu.", KanaCourse.unit("ッ")!!.note)
    }

    @Test
    fun `the worst lookalikes are told apart on the later one's set, and practice mixes them in`() {
        val setOf = KanaCourse.sets.withIndex().flatMap { (i, set) -> set.kana.map { it to i } }.toMap()
        val notes = KanaCourse.sets.flatMap { KanaLooks.notesFor(it.kana) }
        assertEquals(30, notes.size)
        for (note in notes) {
            for (like in note.like) {
                assertTrue(setOf.getValue(like) <= setOf.getValue(note.kana), "$like by ${note.kana}")
                // A katakana beside its own hiragana sounds the same, so it's never a wrong answer for it (#1375).
                if (note.sameSound) assertEquals(Kana.toHiragana(note.kana), like) else assertTrue(KanaLooks.alike(note.kana, like), "${note.kana} and $like")
            }
        }
        // Every katakana set where one looks like a hiragana or another katakana has a note (#1375).
        val noted = KanaCourse.sets.filter { it.script == Script.KATAKANA && KanaLooks.notesFor(it.kana).isNotEmpty() }.map { it.kana.first() }
        assertEquals(listOf("カ", "ヤ", "ラ", "ワ", "サ", "タ", "マ", "ハ", "ナ", "バ", "パ"), noted)
        assertEquals(listOf("カ", "キ", "ケ", "ケ"), KanaLooks.notesFor(row("カ").kana).map { it.kana })
        assertTrue(KanaLooks.notesFor(row("カ").kana).take(3).all { it.sameSound })
        assertFalse(KanaLooks.notesFor(row("カ").kana).last().sameSound)
        // ぬ is in the n row, め in the m row.
        assertEquals(listOf("ぬ"), KanaLooks.notesFor(row("ま").kana).single().like)
        assertEquals(listOf("り", "れ", "ろ"), KanaLooks.notesFor(row("ら").kana).map { it.kana })
        assertTrue(KanaLooks.notesFor(row("か").kana).isEmpty())
    }

    @Test
    fun `a kana warm-up teaches the course's set of its number, as practice would bring it in`() {
        assertEquals(listOf("か", "き", "く", "け", "こ"), none().warmUpSet(2)?.kana)
        assertEquals(KanaLesson.VOWELS, none().warmUpSet(1)?.let { none().lessonFor(it) })
        // Some of its row practised already: only the rest, and no lesson.
        val started = none().copy(progress = mapOf("い" to KanaProgress("い", KanaStage.LEARNING, introducedDay = day)), lastSetDay = day)
        val vowels = started.warmUpSet(1)!!
        assertEquals(listOf("あ", "う", "え", "お"), started.newIn(vowels))
        assertNull(started.lessonFor(vowels))
        // Someone who reads hiragana has no warm-ups.
        assertNull(KanaState(KanaKnown.HIRAGANA, emptyMap()).warmUpSet(1))
    }

    @Test
    fun `a fresh learner who read neither kana gets every warm-up`() {
        for (n in 1..KanaCourse.PROLOGUE_SETS) assertTrue(none().warmUpShown(n, read = false, mainRead = false), "warm-up $n")
        // Partway through warm-up 1: its row practised, nothing later yet, so it stays to read.
        val vowels = row("あ").kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }
        assertTrue(none().copy(progress = vowels).warmUpShown(1, read = false, mainRead = false))
    }

    @Test
    fun `an existing learner past the warm-ups' rows and into the stories gets none of them (#214)`() {
        // Sets 1-9 learned, Arrival and Ramen Night read: the issue's learner.
        val learned = KanaCourse.sets.take(setsBefore("わ")).flatMap { it.kana }.associateWith { KanaProgress(it, KanaStage.CLEAR, introducedDay = day - 30) }
        val state = none().copy(progress = learned)
        for (n in 1..KanaCourse.PROLOGUE_SETS) {
            assertFalse(state.warmUpShown(n, read = false, mainRead = true), "warm-up $n")
            // A chapter of the stories read is enough on its own.
            assertFalse(none().warmUpShown(n, read = false, mainRead = true), "warm-up $n, no kana")
        }
    }

    @Test
    fun `a learner with rows practised but no chapter read skips only those rows' warm-ups`() {
        // The vowels and the k row practised, the s row begun.
        val practised = (row("あ").kana + row("か").kana + row("さ").kana.take(1))
            .associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }
        val state = none().copy(progress = practised)
        assertEquals(listOf(false, false, true, true, true), (1..5).map { state.warmUpShown(it, read = false, mainRead = false) })
    }

    @Test
    fun `a later set's kana started early doesn't hide a warm-up whose row is still new`() {
        // An older version's chapter preview (#212) brought in ア and か by themselves; the vowels and the k row aren't all practised.
        val previewed = listOf("ア", "か").associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }
        val state = none().copy(progress = previewed)
        for (n in 1..KanaCourse.PROLOGUE_SETS) assertTrue(state.warmUpShown(n, read = false, mainRead = false), "warm-up $n")
    }

    @Test
    fun `a Neither learner who skipped ahead keeps the warm-ups for rows not practised aside (#224)`() {
        // Read warm-ups 1 and 2, practised the vowels and the k row, then read Arrival 1.
        val practised = (row("あ").kana + row("か").kana).associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }
        val state = none().copy(progress = practised)
        val read = listOf(true, true, false, false, false)
        // Off the path, as #222 has it: none unread is shown there.
        assertEquals(listOf(true, true, false, false, false), (1..5).map { state.warmUpShown(it, read[it - 1], mainRead = true) })
        // Aside for Read: 3-5, the rows still to practise; not the two read.
        assertEquals(listOf(false, false, true, true, true), (1..5).map { state.warmUpAside(it, read[it - 1], mainRead = true) })
        // With nothing practised at all, every unread one is aside.
        for (n in 1..KanaCourse.PROLOGUE_SETS) assertTrue(none().warmUpAside(n, read = false, mainRead = true), "warm-up $n")
        // Begun the s row: the k row's warm-up is past, so not aside either.
        val moved = state.copy(progress = practised + ("さ" to KanaProgress("さ", KanaStage.LEARNING, introducedDay = day)))
        assertEquals(listOf(false, false, true, true, true), (1..5).map { moved.warmUpAside(it, read = false, mainRead = true) })
    }

    @Test
    fun `nothing is aside before a chapter is read, or for a learner past every warm-up's row`() {
        for (n in 1..KanaCourse.PROLOGUE_SETS) assertFalse(none().warmUpAside(n, read = false, mainRead = false), "warm-up $n")
        // The #214 learner: sets 1-9 learned, stories read.
        val learned = KanaCourse.sets.take(setsBefore("わ")).flatMap { it.kana }.associateWith { KanaProgress(it, KanaStage.CLEAR, introducedDay = day - 30) }
        for (n in 1..KanaCourse.PROLOGUE_SETS) assertFalse(none().copy(progress = learned).warmUpAside(n, read = false, mainRead = true), "warm-up $n")
        // Someone who reads hiragana has none.
        assertFalse(KanaState(KanaKnown.HIRAGANA, emptyMap()).warmUpAside(1, read = false, mainRead = true))
    }

    @Test
    fun `a warm-up you've read stays on the path`() {
        val learned = KanaCourse.sets.take(setsBefore("わ")).flatMap { it.kana }.associateWith { KanaProgress(it, KanaStage.CLEAR, introducedDay = day - 30) }
        assertTrue(none().copy(progress = learned).warmUpShown(1, read = true, mainRead = true))
    }

    @Test
    fun `a set's lesson comes first until one of its kana is practised`() {
        assertEquals(KanaLesson.VOWELS, none().nextLesson(day))
        val started = none().copy(progress = mapOf("い" to KanaProgress("い", KanaStage.LEARNING, introducedDay = day)), lastSetDay = day)
        assertEquals(listOf("あ", "う", "え", "お"), started.nextSet(day))
        assertNull(started.nextLesson(day))
        // A set without one.
        val vowels = row("あ").kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }
        assertNull(none().copy(progress = vowels).nextLesson(day))
        assertEquals(KanaLesson.KATAKANA, KanaState(KanaKnown.HIRAGANA, emptyMap()).nextLesson(day))
        // ア started in an older version's chapter preview, on a day no set was: katakana still gets its lesson, without ア.
        val preview = KanaState(KanaKnown.HIRAGANA, mapOf("ア" to KanaProgress("ア", KanaStage.LEARNING, introducedDay = day + 1)), lastSetDay = day)
        assertEquals(KanaLesson.KATAKANA, preview.nextLesson(day))
        assertEquals(listOf("イ", "ウ", "エ", "オ"), preview.nextSet(day))
    }

    @Test
    fun `classic lookalikes and voicing pairs are alike`() {
        for ((a, b) in listOf("ツ" to "ソ", "シ" to "ン", "シ" to "ツ", "ぬ" to "ね", "ば" to "ぱ", "ブ" to "プ", "は" to "ば", "しゃ" to "じゃ", "きゅ" to "きょ", "ティ" to "ディ")) {
            assertTrue(KanaLooks.alike(a, b), "$a and $b")
            assertTrue(KanaLooks.alike(b, a), "$b and $a")
        }
        assertTrue(KanaLooks.alike("か", "が"))
        assertFalse(KanaLooks.alike("あ", "ア"))
        assertFalse(KanaLooks.alike("ば", "ば"))
        assertFalse(KanaLooks.alike("が", "ぎ"))
        assertFalse(KanaLooks.alike("きゃ", "きゅ"))
    }

    @Test
    fun `unset kana known means both, so older installs don't get kana practice`() {
        assertEquals(KanaKnown.BOTH, KanaKnown.of(null))
        val state = KanaState(KanaKnown.of(null), emptyMap())
        assertTrue(state.done)
        assertTrue(state.unread.isEmpty())
        assertEquals(0, state.counts(day, noon).due)
    }

    @Test
    fun `hiragana only leaves katakana to learn`() {
        val state = KanaState(KanaKnown.HIRAGANA, emptyMap())
        assertTrue(state.toLearn.all { KanaCourse.unit(it)!!.script == Script.KATAKANA })
        // Starting with the katakana lesson.
        assertEquals(KanaLesson.KATAKANA, state.sets.first().lesson)
        assertEquals(1, state.setNumber("ア"))
        assertEquals(KanaStage.CLEAR, state.stage("あ"))
        assertEquals(KanaStage.NEW, state.stage("ア"))
    }

    @Test
    fun `setup tells a hiragana reader about katakana alone, with a katakana word`() {
        val plan = KanaKnown.HIRAGANA.plan!!
        assertTrue(plan.line.startsWith("You'll learn katakana, about 5 to 8 new kana a day."), plan.line)
        assertEquals(listOf("ユ" to "yu", "キ" to "ki"), Romaji.split(plan.example))
        val beginner = KanaKnown.NONE.plan!!
        assertTrue(beginner.line.startsWith("You'll learn about 15 new kana on the first day, about 10 on the second, then up to about 8 a day."), beginner.line)
        assertEquals("ついに", beginner.example)
        assertNull(KanaKnown.BOTH.plan)
    }

    @Test
    fun `a hiragana reader gets 5 to 8 new kana a day, as setup says`() {
        var state = KanaState(KanaKnown.HIRAGANA, emptyMap())
        val days = ArrayList<Int>()
        var on = day
        while (state.nextSet(on) != null) {
            val kana = state.todaysSets(on).flatMap { it.kana }
            days += kana.size
            state = state.met(on, kana)
            on++
        }
        assertEquals(listOf(5, 8, 8, 6, 5), days.take(5))
        // All but one day near the very end, the four of ティ's row.
        assertEquals(listOf(4), days.filter { it !in 5..8 })
    }

    @Test
    fun `a beginner gets 15 new kana, then 10, then at most 8 a day, as setup says`() {
        // Home's path: three warm-ups the first day, the other two the second, then each day's own sets.
        var state = none()
        val days = ArrayList<Int>()
        var on = day
        for (warmUps in listOf(1..3, 4..5)) {
            val kana = warmUps.flatMap { KanaCourse.warmUpSet(it)!!.kana }
            state = state.met(on, kana)
            assertEquals(emptyList(), state.today(on), "nothing more after the warm-ups")
            days += kana.size
            on++
        }
        while (state.nextSet(on) != null) {
            val kana = state.todaysSets(on).flatMap { it.kana }
            days += kana.size
            state = state.met(on, kana)
            on++
        }
        assertEquals(listOf(15, 10, 5, 8, 8, 1, 5, 5, 8), days.take(9))
        assertTrue(days.drop(2).all { it in 1..KanaRules.NEW_PER_DAY }, days.toString())
    }

    @Test
    fun `the katakana lesson says again only to someone who learned hiragana here`() {
        assertTrue(none().katakanaRowsLine().startsWith("Again, a row a day, or two short ones, starting with アイウエオ."))
        for (known in listOf(KanaKnown.HIRAGANA, KanaKnown.BOTH)) {
            val line = KanaState(known, emptyMap()).katakanaRowsLine()
            assertTrue(line.startsWith("A row a day, or two short ones, starting with アイウエオ."), line)
        }
    }

    /** Answers every question right, quickly, and returns the progress. */
    private fun drill(session: KanaSession, wrongFirst: Set<String> = emptySet(), millis: Long = 1000): Map<String, KanaProgress> {
        val missed = HashSet<String>()
        while (true) {
            val q = session.next() ?: break
            val miss = q.unit.text in wrongFirst && missed.add(q.unit.text)
            val choice = if (miss) q.options.first { it != q.answer } else q.answer
            session.answer(q, choice, millis, noon)
        }
        return session.practised.associateWith { session.progress(it) }
    }

    private fun none() = KanaState(KanaKnown.NONE, emptyMap())

    /** The set [kana] is learned in, so a test names a row, not its place in the course. */
    private fun row(kana: String) = KanaCourse.sets.first { kana in it.kana }

    /** How many sets come before [kana]'s. */
    private fun setsBefore(kana: String) = KanaCourse.sets.indexOfFirst { kana in it.kana }

    /** A Neither learner who brought in every set before [kana]'s on [on], learning still. */
    private fun through(kana: String, on: Long = day - 3) =
        none().copy(progress = KanaCourse.sets.take(setsBefore(kana)).flatMap { it.kana }.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = on, lastDay = on) })

    private fun KanaState.today(on: Long = day) = todaysSets(on).map { it.kana }

    @Test
    fun `a day with no new kana yet always brings in the next set whole, at every point of the course`() {
        // #1666: whatever its size or lesson, the next set of the day's script comes on a day with none yet, so the
        // course never stalls; more come with it only while the day stays at eight.
        for (i in 1 until KanaCourse.sets.size) {
            val state = none().copy(progress = KanaCourse.sets.take(i).flatMap { it.kana }.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 3, lastDay = day - 3) })
            val next = state.nextSet(day) ?: continue
            val sets = state.todaysSets(day)
            val label = "after ${KanaCourse.sets[i - 1].kana}"
            assertEquals(next, sets.firstOrNull()?.kana, label)
            assertTrue(sets.size == 1 || sets.sumOf { it.kana.size } <= KanaRules.NEW_PER_DAY, label)
            assertTrue(sets.all { it.script == state.scriptOn(day) }, label)
        }
    }

    @Test
    fun `a set's intro says the scripts take turns only while the other has kana left`() {
        // #1666: plain hiragana done and hiragana's voiced rows still to come, katakana's first day says so (#1501).
        assertTrue(through("が").introLine("ア", day).endsWith("Katakana and hiragana now take turns by day: your next new kana are hiragana."))
        // Every hiragana met already: katakana has every day, so there's no turn to explain.
        val hiragana = KanaCourse.sets.filter { it.script == Script.HIRAGANA }.flatMap { it.kana }
        val allHiragana = none().met(day - 3, hiragana)
        assertEquals(Script.KATAKANA, allHiragana.scriptOn(day))
        assertEquals(KanaCourse.introLine(row("ア")), allHiragana.introLine("ア", day))
    }

    @Test
    fun `a day brings the next set and the one after when both fit in eight`() {
        val h = row("は").kana
        val ma = row("ま").kana
        val ya = row("や").kana
        val ra = row("ら").kana
        val wa = row("わ").kana
        val tsu = row("っ").kana
        val ga = row("が").kana
        val za = row("ざ").kana
        // After the five warm-up rows: the h row alone, since the m row would make 10.
        assertEquals(listOf(h), through("は").today())
        // ま and や are 8 together, as are ら and わ.
        assertEquals(listOf(ma, ya), through("ま").today())
        assertEquals(listOf(ra, wa), through("ら").today())
        // The counts say how many sets that is, for the time each one's pages take (#1147).
        assertEquals(2, through("ま").counts(day, noon).sets)
        assertEquals(1, through("は").counts(day, noon).sets)
        // Small っ is a set of its own right after the わ row. It and the が row each open with a lesson page,
        // and a day has one at most (#1320), so っ comes alone and the が row on hiragana's next day.
        assertEquals(listOf(tsu), through("っ").today())
        assertEquals(listOf(ga), through("が").met(day - 1, row("ア").kana).today())
        // ッ, with no lesson, comes the day of the s row (#1374); ー opens with a lesson, so it can't join a day
        // that has had one, but the m row has none, and they're six together.
        assertEquals(listOf(row("サ").kana, listOf("ッ")), through("サ").met(day - 1, row("か").kana).today())
        assertEquals(listOf(row("マ").kana, listOf("ー")), through("マ").met(day - 1, row("か").kana).today())
        // Voiced rows come one a day, and the combinations, 6 each, too, on hiragana's days (the day after a katakana one).
        fun turn(kana: String) = through(kana).met(day - 1, row("ア").kana)
        assertEquals(listOf(za), turn("ざ").today())
        assertEquals(listOf(row("きゃ").kana), turn("きゃ").today())
    }

    @Test
    fun `more kana are offered only once the day's are all in`() {
        // Nothing new yet today: the next set is today's own, not an extra.
        assertEquals(0, through("た", on = day - 1).extraNew(day))
        // The s row would take today's ten past eight, so it's extra now.
        assertEquals(row("た").kana.size, through("た", on = day).extraNew(day))
    }

    /** The first [count] kana in course order, brought in [perDay] a day over the days ending on [last]. */
    private fun learnedOver(count: Int, perDay: List<Int>, last: Long = day): KanaState {
        val kana = KanaCourse.sets.flatMap { it.kana }.take(count)
        var i = 0
        val progress = HashMap<String, KanaProgress>()
        perDay.forEachIndexed { n, k ->
            val on = last - (perDay.size - 1 - n)
            repeat(k) { kana.getOrNull(i++)?.let { progress[it] = KanaProgress(it, KanaStage.LEARNING, introducedDay = on, lastDay = on) } }
        }
        return none().copy(progress = progress)
    }

    @Test
    fun `the day's allowance is 15 on a learner's first day of kana, 12 on the second, then 8 (#1198)`() {
        assertEquals(15, none().allowance(day))
        assertEquals(15, learnedOver(10, listOf(10)).allowance(day))
        assertEquals(12, learnedOver(20, listOf(15, 5)).allowance(day))
        assertEquals(8, learnedOver(30, listOf(15, 10, 5)).allowance(day))
        // Days with no new kana between don't count: it's the learner's days of kana.
        assertEquals(12, learnedOver(15, listOf(15, 0, 0)).allowance(day))
    }

    @Test
    fun `a hiragana reader gets 8 from their first katakana day, cautioned past 8 and stopped past 16 (#1989)`() {
        val reader = KanaState(KanaKnown.HIRAGANA, emptyMap())
        assertEquals(8, reader.allowance(day))
        // Their first katakana day: the first [n] katakana in today.
        val katakana = KanaCourse.sets.filter { it.script == Script.KATAKANA }.flatMap { it.kana }
        fun met(n: Int) = reader.copy(progress = katakana.take(n).associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = day) })
        val first = met(5)
        assertEquals(8, first.allowance(day))
        assertEquals(KanaOffer.Kind.CAUTION, met(9).offer(day, 5).kind)
        assertEquals(KanaOffer.Kind.STOPPED, first.offer(day, 12).kind)
        assertEquals(KanaOffer.Kind.OPEN, first.offer(day, 3).kind)
        // A from-zero learner keeps 15 and 12 on their first two days, and a Both learner has none to learn.
        assertEquals(15, none().allowance(day))
        assertEquals(12, learnedOver(20, listOf(15, 5)).allowance(day))
        assertEquals(KanaOffer.Kind.OPEN, learnedOver(10, listOf(10)).offer(day, 5).kind)
        assertEquals(15, KanaState(KanaKnown.BOTH, emptyMap()).allowance(day))
    }

    @Test
    fun `offers of more kana caution past the allowance and stop at twice it (#1198)`() {
        // Day 1: 10 new so far, 5 more is still within 15.
        assertEquals(KanaOffer(10, KanaOffer.Kind.OPEN), learnedOver(10, listOf(10)).offer(day, 5))
        // At 15 the offer says that's today's, and what more bring.
        val at15 = learnedOver(15, listOf(15)).offer(day, 5)
        assertEquals(KanaOffer.Kind.REACHED, at15.kind)
        assertEquals("That's today's 15 new kana. 5 more adds checks over the next few days.", at15.line)
        assertTrue(at15.made)
        // Past it, how many came today and what each costs.
        val at20 = learnedOver(20, listOf(20)).offer(day, 5)
        assertEquals(KanaOffer.Kind.CAUTION, at20.kind)
        assertEquals("You've learned 20 new kana today. Each one adds checks over the next few days.", at20.line)
        // Up to 30 it's made; one that would go past it isn't, and more come tomorrow.
        assertEquals(KanaOffer.Kind.CAUTION, learnedOver(25, listOf(25)).offer(day, 5).kind)
        val past = learnedOver(30, listOf(30)).offer(day, 5)
        assertFalse(past.made)
        assertEquals("You've learned 30 new kana today. More come tomorrow.", past.line)
        assertFalse(learnedOver(27, listOf(27)).offer(day, 6).made)
        // Day 3 on, 8 and 16.
        assertEquals(KanaOffer.Kind.REACHED, learnedOver(48, listOf(20, 20, 8)).offer(day, 5).kind)
        assertEquals(KanaOffer.Kind.CAUTION, learnedOver(50, listOf(20, 20, 10)).offer(day, 5).kind)
        assertEquals(KanaOffer.Kind.STOPPED, learnedOver(52, listOf(20, 20, 12)).offer(day, 5).kind)
        // An offer of nothing new (a warm-up whose row is learned) is no offer of kana.
        assertEquals(KanaOffer.Kind.OPEN, learnedOver(30, listOf(30)).offer(day, 0).kind)
        assertNull(learnedOver(10, listOf(10)).offer(day, 5).line)
    }

    @Test
    fun `a keen first day takes the extra sets up to 30 and no further (#1198)`() {
        // Day 1, no warm-ups: today's set, then "Learn more" while it's offered.
        var state = none()
        var offers = 0
        while (true) {
            val more = state.todaysSets(day).sumOf { state.newIn(it).size }.takeIf { it > 0 } ?: state.extraNew(day)
            if (state.newOn(day) > 0 && state.todaysSets(day).isEmpty()) {
                if (!state.offer(day, more).made) break
                offers++
            }
            val set = state.nextSet(day) ?: break
            state = state.copy(progress = state.progress + set.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = day) })
        }
        assertTrue(state.newOn(day) in 25..30, "${state.newOn(day)}")
        assertTrue(offers > 0)
    }

    @Test
    fun `a day never splits a set, and counts every kana brought in that day`() {
        // The vowels and the k row brought in today, by warm-ups: the s row would make 15, so nothing more today.
        val warmUps = through("た", on = day)
        assertEquals(emptyList(), warmUps.today())
        assertEquals(0, warmUps.counts(day, noon).new)
        assertEquals(0, warmUps.counts(day, noon).sets)
        assertFalse(warmUps.setOpens(day, noon))
        // Tomorrow, the day starts over: the t row alone, since the n row would make 10.
        assertEquals(listOf(row("た").kana), warmUps.today(day + 1))
        // "Learn 5 more" counts too: the h row learned today leaves no room for the m row, which comes whole tomorrow.
        val more = through("は").let { s -> s.copy(progress = s.progress + row("は").kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }) }
        assertEquals(emptyList(), more.today())
        assertEquals(5, more.newOn(day))
        // 3 today leave room for a set of 5, never for part of one more.
        val three = through("や").let { s -> s.copy(progress = s.progress + row("や").kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }) }
        assertEquals(listOf(row("ら").kana), three.today())
        assertEquals(5, three.counts(day, noon).new)
        // A set part started counts only what's left of it, and still comes before the next.
        val part = through("は").let { s -> s.copy(progress = s.progress + ("は" to KanaProgress("は", KanaStage.LEARNING, introducedDay = day - 1))) }
        assertEquals(listOf(row("は").kana), part.today())
        assertEquals(4, part.counts(day, noon).new)
        // Kana checked as known, clear straight away, aren't new to learn and don't count.
        val known = none().copy(progress = KanaCourse.sets.take(setsBefore("な")).flatMap { it.kana }.associateWith { KanaProgress(it, KanaStage.CLEAR, introducedDay = day, checkDue = day + 7) })
        assertEquals(0, known.newOn(day))
        assertEquals(listOf(row("な").kana), known.today())
    }

    @Test
    fun `small tsu comes right after the wa row, and a learner past it gets it next`() {
        val wa = KanaCourse.sets.indexOfFirst { "わ" in it.kana }
        assertEquals(listOf("っ"), KanaCourse.sets[wa + 1].kana)
        assertEquals(KanaLesson.SMALL_TSU, KanaCourse.sets[wa + 1].lesson)
        // Katakana's ッ comes alone right after the s row, the last アレックス needs; ー right after the m row,
        // which ラーメン needs, with its lesson (#1374).
        val tsu = KanaCourse.sets.indexOfFirst { "ッ" in it.kana }
        assertEquals(listOf(listOf("サ", "シ", "ス", "セ", "ソ"), listOf("ッ")), KanaCourse.sets.subList(tsu - 1, tsu + 1).map { it.kana })
        assertNull(KanaCourse.sets[tsu].lesson)
        val long = KanaCourse.sets.indexOfFirst { "ー" in it.kana }
        assertEquals(listOf(listOf("マ", "ミ", "ム", "メ", "モ"), listOf("ー")), KanaCourse.sets.subList(long - 1, long + 1).map { it.kana })
        assertEquals(KanaLesson.LONG_VOWEL, KanaCourse.sets[long].lesson)
        // Updated mid-course, past the わ row and into the voiced rows: っ is next, and nothing's lost.
        val started = KanaCourse.sets.take(wa + 1).flatMap { it.kana } + listOf("が", "ぎ", "ぐ", "げ", "ご")
        val learner = none().copy(progress = started.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 1, lastDay = day - 1) })
        assertEquals(listOf("っ"), learner.nextSet(day))
        assertEquals(listOf(listOf("っ"), listOf("ざ", "じ", "ず", "ぜ", "ぞ")), learner.today())
        assertEquals(KanaLesson.SMALL_TSU, learner.nextLesson(day))
        // Short of the わ row, the order is as it was.
        assertEquals(listOf("ら", "り", "る", "れ", "ろ"), through("ら").nextSet(day))
        // っ has a word to be asked in once the plain rows are met.
        val met = KanaCourse.sets.take(wa + 1).flatMap { it.kana }.toSet()
        assertTrue(KanaSession.readable("っ") { it in met }.isNotEmpty())
    }

    @Test
    fun `a beginner's first three weeks start katakana on day 7, then the scripts take turns`() {
        // A Neither learner: warm-ups 1 to 3 on day 1 and 4 and 5 on day 2, each its row, then practice
        // every morning (today's sets, one after another) and the second look in the afternoon. All quick and right.
        var state = none()
        val order = ArrayList<String>()
        val days = ArrayList<List<String>>()
        fun sit(on: Long, at: Long, set: List<String>) {
            val s = KanaSession(state, on, at, set.map { KanaCourse.unit(it)!! }, random = Random(on))
            while (true) {
                val q = s.next() ?: break
                s.answer(q, q.answer, 1000, at)
            }
            state = state.copy(progress = state.progress + s.practised.associateWith { s.progress(it) })
            order += set
        }
        for (n in 1..21) {
            val on = day + n
            val morning = on * 86_400_000L + 8 * 3_600_000L
            val before = order.size
            val warmUps = when (n) {
                1 -> 1..3
                2 -> 4..5
                else -> IntRange.EMPTY
            }
            for (w in warmUps) sit(on, morning, state.newIn(state.warmUpSet(w)!!))
            // Then practice: the checks, and today's sets, each whole, while the day has room.
            sit(on, morning, emptyList())
            while (state.setOpens(on, morning)) {
                val next = state.nextSet(on)!!
                assertEquals(state.todaysSets(on).first().kana, next, "day $n")
                sit(on, morning, next)
            }
            sit(on, morning + KanaRules.LATE_CHECK_MILLIS, emptyList())
            days += order.drop(before)
            assertEquals(days.last().size, state.newOn(on), "day $n")
        }
        // Each day's sets, by their first kana.
        val table = days.map { kana -> KanaCourse.sets.filter { it.kana.first() in kana }.joinToString(" ") { it.kana.first() } to kana.size }
        table.forEachIndexed { i, (sets, count) -> println("day ${i + 1}: $sets ($count)") }
        assertEquals(
            listOf(
                "あ か さ" to 15, "た な" to 10, "は" to 5, "ま や" to 8, "ら わ" to 8, "っ" to 1,
                "ア" to 5, "が" to 5, "カ ヤ" to 8, "ざ" to 5, "ラ ワ" to 8, "だ" to 5, "サ ッ" to 6, "ば" to 5,
                "タ" to 5, "ぱ" to 5, "マ ー" to 6, "きゃ" to 6, "ハ" to 5, "ちゃ" to 6, "ナ" to 5,
            ),
            table,
        )
        // One script a day, and from day 3 at most eight.
        assertTrue(days.all { kana -> kana.map { KanaCourse.unit(it)!!.script }.distinct().size == 1 })
        assertTrue(days.drop(2).all { it.size <= KanaRules.NEW_PER_DAY })
        // Each script in chart order, and each day's a run of whole sets.
        for (script in Script.entries) {
            val mine = order.filter { KanaCourse.unit(it)!!.script == script }
            assertEquals(state.toLearn.filter { KanaCourse.unit(it)!!.script == script }.take(mine.size), mine)
        }
        assertTrue(days.all { kana -> KanaCourse.sets.filter { set -> set.kana.any { it in kana } }.flatMap { it.kana } == kana })
        // Practice on day 1 after the warm-ups brings nothing more: the day is full.
        assertEquals(0, through("た", on = day + 1).counts(day + 1, (day + 1) * 86_400_000L + 9 * 3_600_000L).new)
    }

    /** [state] with [kana] brought in on [on]. */
    private fun KanaState.met(on: Long, kana: List<String>) =
        copy(progress = progress + kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = on, lastDay = on) })

    @Test
    fun `learn more takes the next set of the day's script`() {
        // Plain hiragana and っ done before today, so today is katakana's.
        val katakana = through("が").met(day, row("ア").kana)
        assertEquals(Script.KATAKANA, katakana.scriptOn(day))
        assertEquals(emptyList(), katakana.today())
        assertEquals(row("カ").kana, katakana.nextSet(day))
        assertEquals(row("カ").kana.size, katakana.extraNew(day))
        // The next day is hiragana's, and so is its extra set.
        assertEquals(row("が").kana, katakana.nextSet(day + 1))
        val hiragana = katakana.met(day + 1, row("が").kana)
        assertEquals(row("ざ").kana, hiragana.nextSet(day + 1))
        assertEquals(row("カ").kana, hiragana.nextSet(day + 2))
    }

    @Test
    fun `a day with no new kana doesn't lose a script its turn`() {
        val state = through("が").met(day, row("ア").kana)
        for (later in 1L..4L) assertEquals(Script.HIRAGANA, state.scriptOn(day + later))
    }

    @Test
    fun `once a script runs out, the other has every day, and no day mixes the two`() {
        val katakana = KanaCourse.sets.filter { it.script == Script.KATAKANA }.flatMap { it.kana }
        val last = KanaCourse.sets.last().kana
        // Every kana of both but katakana's last set and the hiragana after が.
        var state = through("ざ").met(day - 1, katakana - last.toSet())
        assertEquals(row("ざ").kana, state.nextSet(day))
        state = state.met(day, row("ざ").kana)
        // Katakana's last set, on its day: the day ends with it, though hiragana has more.
        state = state.met(day + 1, last)
        assertEquals(emptyList(), state.today(day + 1))
        assertNull(state.nextSet(day + 1))
        assertEquals(0, state.extraNew(day + 1))
        // Then hiragana, day after day.
        assertEquals(Script.HIRAGANA, state.scriptOn(day + 2))
        state = state.met(day + 2, row("だ").kana)
        assertEquals(row("ば").kana, state.nextSet(day + 3))
    }

    @Test
    fun `sets are numbered as they're met, not by their place in the chart`() {
        val before = through("が")
        val soFar = setsBefore("が")
        assertEquals(soFar + 1, before.setNumber("ア"))
        assertEquals(soFar + 2, before.met(day, row("ア").kana).setNumber("が"))
    }

    @Test
    fun `a katakana is said like its hiragana, and none of the first set has an example`() {
        val vowels = KanaCourse.sets.first { "ア" in it.kana }.kana
        val state = KanaState(KanaKnown.NONE, mapOf("あ" to KanaProgress("あ", KanaStage.LEARNING, introducedDay = day)))
        assertEquals("said like あ", state.likeLine("ア"))
        assertTrue(vowels.none { it in KanaCourse.examples })
    }

    @Test
    fun `no two kana of a set share a hand-picked example`() {
        // A word under two kana reads as one example twice: a kana with no word of its own shows just its sound.
        for (set in KanaCourse.sets) {
            val words = set.kana.mapNotNull { KanaCourse.examples[it]?.first }
            assertEquals(words.distinct(), words, set.kana.toString())
        }
    }

    @Test
    fun `every hand-picked example is readable by its set, with the sets before it practised`() {
        var practised = mapOf<String, KanaProgress>()
        val unused = KanaCourse.examples.keys.toMutableSet()
        for (set in KanaCourse.sets) {
            val state = KanaState(KanaKnown.NONE, practised)
            for (kana in set.kana) {
                val (word, _) = KanaCourse.examples[kana] ?: continue
                unused.remove(kana)
                assertTrue(kana in KanaCourse.unitsIn(word).map { it.text }, "$word for $kana")
                assertTrue(state.canRead(word, set.kana), "$word for $kana")
            }
            practised = practised + set.kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }
        }
        assertEquals(emptySet(), unused)
        // Every plain hiragana has a word; a plain katakana may have none.
        val plainHiragana = KanaCourse.sets.filter { it.script == Script.HIRAGANA }.take(setsBefore("っ")).flatMap { it.kana }
        assertEquals(46, plainHiragana.size)
        for (kana in plainHiragana) assertNotNull(KanaCourse.examples[kana], kana)
        assertEquals("デザート", KanaCourse.examples["ザ"]?.first)
    }

    @Test
    fun `an example is written in its own script, so it reads in either order the scripts take turns in`() {
        // The check above reads the course's order, all of hiragana before katakana. A learner of both takes
        // turns a day each (#1279), and a hiragana reader starts at katakana: a word in one script reads the same
        // in every order.
        for ((kana, example) in KanaCourse.examples) {
            val script = KanaCourse.unit(kana)!!.script
            assertTrue(KanaCourse.unitsIn(example.first).all { it.script == script }, "${example.first} for $kana")
            assertEquals(example.first.length, KanaCourse.unitsIn(example.first).sumOf { it.text.length }, "${example.first} is all kana")
        }
    }

    @Test
    fun `every kana with a dakuten has an example in the story's sense, or a note in its place`() {
        // ヴ is a borrowed sound with no everyday word.
        val voiced = KanaCourse.units.filter { KanaCourse.voiced(it.text) && it.text != "ヴ" }
        assertEquals(40, voiced.size)
        for (unit in voiced) assertTrue(unit.note != null || unit.text in KanaCourse.examples, unit.text)
        // The dictionary's first sense gave すごい as "terrible", two days after a story taught it as "amazing" (#1552).
        assertEquals("すごい" to "amazing", KanaCourse.examples["ご"])
        assertEquals("げんき" to "well", KanaCourse.examples["げ"])
        assertEquals("つぎ" to "next", KanaCourse.examples["ぎ"])
    }

    @Test
    fun `the rarer sounds have everyday words, not mimetic ones`() {
        assertEquals("きょう", KanaCourse.examples["きょ"]?.first)
        assertEquals("ちょっと", KanaCourse.examples["ちょ"]?.first)
        assertEquals("コーヒー", KanaCourse.examples["ヒ"]?.first)
        assertTrue(KanaCourse.examples.values.none { it.first in setOf("きょとん", "ごにょごにょ", "うひゃ", "よろしゅう", "ちゃんと") })
    }

    @Test
    fun `a set's example word uses only kana from the set or practised already`() {
        val vowels = listOf("あ", "い", "う", "え", "お")
        val k = listOf("か", "き", "く", "け", "こ")
        val fresh = none()
        assertTrue(fresh.canRead("いい", vowels))
        assertFalse(fresh.canRead("あっち", vowels), "small っ comes much later")
        assertFalse(fresh.canRead("駅", vowels), "kanji")
        assertFalse(fresh.canRead("ここ", vowels))
        assertFalse(fresh.canRead("", vowels))

        val practised = KanaState(KanaKnown.NONE, vowels.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) })
        assertTrue(practised.canRead("ここ", k))
        assertTrue(practised.canRead("いく", k))
        assertFalse(practised.canRead("いく", listOf("さ")), "く is neither in the set nor practised")
        assertFalse(practised.canRead("アイ", k), "katakana isn't practised")
        assertTrue(KanaState(KanaKnown.HIRAGANA, emptyMap()).canRead("アイス", listOf("ア", "イ", "ス")))
        assertTrue(KanaState(KanaKnown.HIRAGANA, emptyMap()).canRead("きって", listOf("カ")), "hiragana already read")
    }

    @Test
    fun `a new set is practised until each is right three times, then looked at again later that day`() {
        val state = none()
        val set = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        assertEquals(5, set.size)
        val session = KanaSession(state, day, noon, set, random = Random(1))
        var asked = 0
        val shown = ArrayList<String>()
        while (true) {
            val q = session.next() ?: break
            shown.add(q.unit.text)
            session.answer(q, q.answer, 1000, noon)
            asked++
        }
        assertEquals(15, asked)
        // Never the same kana twice running, while there are others to ask.
        assertTrue(shown.take(10).zipWithNext().none { (a, b) -> a == b })
        for (unit in set) {
            val p = session.progress(unit.text)
            assertEquals(KanaStage.LEARNING, p.stage)
            assertEquals(day, p.introducedDay)
            assertEquals(noon + KanaRules.LATE_CHECK_MILLIS, p.lateCheckAt)
        }
        val after = state.copy(progress = set.associate { it.text to session.progress(it.text) }, lastSetDay = day)
        assertTrue(after.unread.none { it in set.map(KanaUnit::text) })
        assertEquals(0, after.counts(day, noon).due)
        assertEquals(5, after.counts(day, noon).later)
        assertEquals(5, after.counts(day, noon + KanaRules.LATE_CHECK_MILLIS).check)
    }

    @Test
    fun `kana progress counts what moved, with no total`() {
        val set = KanaState(KanaKnown.NONE, emptyMap()).nextSet(day)!!
        val after = KanaState(KanaKnown.NONE, set.associate { it to KanaProgress(it, KanaStage.LEARNING, introducedDay = day) })
        val counts = after.counts(day, noon)
        assertEquals("5 learning · 0 clear", KanaCounts.progress(counts.learning, counts.clear))
        // The hint explains the rule, so it has to say the same number of days.
        assertTrue("on ${KanaRules.CLEAR_DAYS} more days" in KanaCounts.CLEAR_HINT)
    }

    @Test
    fun `a miss in the first sitting means at least two more rights`() {
        val state = none()
        val set = state.nextSet(day)!!.take(2).map { KanaCourse.unit(it)!! }
        val session = KanaSession(state, day, noon, set, random = Random(2))
        var asked = 0
        val missed = HashSet<String>()
        while (true) {
            val q = session.next() ?: break
            val choice = if (q.unit == set[0] && missed.add(q.unit.text)) q.options.first { it != q.answer } else q.answer
            session.answer(q, choice, 1000, noon)
            asked++
        }
        // Three rights each, and the miss.
        assertEquals(7, asked)
    }

    @Test
    fun `a kana is clear after two quick days, 3 days apart, and a miss starts the count again`() {
        var state = none()
        val set = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        state = state.copy(progress = drill(KanaSession(state, day, noon, set, random = Random(3))))
        val text = set[0].text
        fun dayOf(d: Long, wrong: Set<String> = emptySet(), millis: Long = 1000) {
            val now = d * 86_400_000L + 12 * 3_600_000L
            val s = KanaSession(state, d, now, emptyList(), random = Random(d))
            val missed = HashSet<String>()
            while (true) {
                val q = s.next() ?: break
                val choice = if (q.unit.text in wrong && missed.add(q.unit.text)) q.options.first { it != q.answer } else q.answer
                s.answer(q, choice, millis, now)
            }
            state = state.copy(progress = state.progress + s.practised.associateWith { s.progress(it) })
        }
        dayOf(day + 1)
        assertEquals(1, state.progress.getValue(text).passDays)
        // The second quick day is 3 days on (#2049): missed there, the count starts again, the next day.
        dayOf(day + 1 + KanaRules.LEARNING_GAP, wrong = setOf(text))
        assertEquals(0, state.progress.getValue(text).passDays)
        // Slow but right doesn't count, and isn't a miss.
        dayOf(day + 5, millis = 5000)
        assertEquals(0, state.progress.getValue(text).passDays)
        dayOf(day + 6)
        assertEquals(KanaStage.LEARNING, state.progress.getValue(text).stage)
        dayOf(day + 6 + KanaRules.LEARNING_GAP)
        assertEquals(KanaStage.CLEAR, state.progress.getValue(text).stage)
        assertEquals(day + 6 + KanaRules.LEARNING_GAP + KanaRules.CHECK_DAYS, state.progress.getValue(text).checkDue)
        // The others had no misses, so they were clear days earlier.
        assertEquals(KanaStage.CLEAR, state.progress.getValue(set[1].text).stage)
        assertTrue(state.done || state.nextSet(day) != null)
    }

    @Test
    fun `a kana is never asked by sound when it can't be heard`() {
        val text = "あ"
        val p = KanaProgress(text, KanaStage.CLEAR, introducedDay = day - 17, passDays = 3, lastDay = day - 7, checkDue = day, checks = 2)
        val state = KanaState(KanaKnown.NONE, mapOf(text to p))
        // With sound, a due kana is asked by sound now and then; without, never.
        assertTrue((0 until 200).any { KanaSession(state, day, noon, emptyList(), random = Random(it)).next()!!.listen })
        assertTrue((0 until 200).none { KanaSession(state, day, noon, emptyList(), random = Random(it)).next(canHear = false)!!.listen })
    }

    @Test
    fun `can't listen now asks the same kana by sight without counting a miss`() {
        val text = "あ"
        val p = KanaProgress(text, KanaStage.CLEAR, introducedDay = day - 17, passDays = 3, lastDay = day - 7, checkDue = day, checks = 2)
        val state = KanaState(KanaKnown.NONE, mapOf(text to p))
        val s = (0 until 200).map { KanaSession(state, day, noon, emptyList(), random = Random(it)) }.first { it.next()!!.listen }
        val q = s.next(canHear = false)!!
        assertFalse(q.listen)
        assertEquals(text, q.unit.text)
        assertEquals(0, s.answered)
        val r = s.answer(q, q.answer, 1000, noon)
        assertTrue(r.correct)
        assertEquals(KanaStage.CLEAR, r.progress.stage)
        assertTrue(s.isEmpty)
    }

    @Test
    fun `a missed check costs a clear kana one day, and its gap a step`() {
        val text = "あ"
        val p = KanaProgress(text, KanaStage.CLEAR, introducedDay = day - 17, passDays = 3, lastDay = day - 7, checkDue = day, checks = 2)
        var state = KanaState(KanaKnown.NONE, mapOf(text to p))
        assertEquals(listOf(text), state.due(day, noon))
        val s = KanaSession(state, day, noon, emptyList(), random = Random(4))
        val q = s.next()!!
        val r = s.answer(q, q.options.first { it != q.answer }, 1000, noon)
        assertFalse(r.correct)
        assertEquals(KanaStage.LEARNING, r.progress.stage)
        assertNull(r.progress.checkDue)
        assertEquals(KanaRules.CLEAR_DAYS - 1, r.progress.passDays)
        // The next day, quick and right: clear again, its checks a step closer, 18 days on, not 44 (#2049).
        state = state.copy(progress = mapOf(text to r.progress))
        val next = day + 1
        val at = noon + 86_400_000L
        assertEquals(listOf(text), state.due(next, at))
        val again = KanaSession(state, next, at, emptyList(), random = Random(5))
        val q2 = again.next()!!
        val r2 = again.answer(q2, q2.answer, 1000, at)
        assertEquals(KanaStage.CLEAR, r2.progress.stage)
        assertEquals(next + KanaRules.clearGap(1), r2.progress.checkDue)
        assertEquals(1, r2.progress.checks)
    }

    @Test
    fun `kana due for a check come before a new set, even after days away`() {
        var state = none()
        val first = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        state = state.copy(progress = drill(KanaSession(state, day, noon, first, random = Random(6))), lastSetDay = day)
        // Back three days later: the first set is overdue, and the next set is ready.
        val back = day + 3
        val at = back * 86_400_000L + 12 * 3_600_000L
        val due = state.due(back, at)
        assertEquals(first.map { it.text }.toSet(), due.toSet())
        val next = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        val s = KanaSession(state, back, at, next, random = Random(7))
        val asked = ArrayList<KanaQuestion>()
        while (true) {
            val q = s.next() ?: break
            asked.add(q)
            s.answer(q, q.answer, 1000, at)
        }
        assertEquals(due.toSet(), asked.take(due.size).map { it.unit.text }.toSet())
        assertTrue(asked.take(due.size).none { it.first })
        assertTrue(asked[due.size].first)
    }

    /** A week after learning the first set: its kana all due for a check, and the next set ready. */
    private fun weekLater(): Triple<KanaState, Long, Long> {
        val state = none()
        val first = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        val back = day + 7
        return Triple(state.copy(progress = drill(KanaSession(state, day, noon, first, random = Random(6))), lastSetDay = day), back, back * 86_400_000L + 12 * 3_600_000L)
    }

    /** Answers everything, missing the asks [miss] picks, and returns what was asked. */
    private fun sit(s: KanaSession, at: Long, miss: (Int, KanaQuestion) -> Boolean): List<KanaQuestion> {
        val asked = ArrayList<KanaQuestion>()
        while (true) {
            val q = s.next() ?: break
            val wrong = miss(asked.size, q)
            asked.add(q)
            s.answer(q, if (wrong) q.options.first { it != q.answer } else q.answer, 1000, at)
        }
        return asked
    }

    @Test
    fun `a missed check is asked again before the new set starts, never straight after its miss`() {
        val (state, back, at) = weekLater()
        val due = state.due(back, at)
        val next = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        // Each check missed the first time, the last one too, whose retry would otherwise fall after the new set's first kana.
        val missed = HashSet<String>()
        val asked = sit(KanaSession(state, back, at, next, random = Random(8)), at) { _, q -> q.unit.text in due && missed.add(q.unit.text) }
        val start = asked.indexOfFirst { it.first }
        assertEquals(due.size * 2, start)
        assertTrue(asked.drop(start).none { it.unit.text in due })
        // A kana asked twice in a row only has the set's lesson and intro between.
        for (i in 1 until asked.size) {
            if (asked[i].unit.text == asked[i - 1].unit.text && asked[i].unit.text in due) assertTrue(asked[i].opensSet, "${asked[i].unit.text} at $i")
        }
    }

    @Test
    fun `with a new set to come, the last check's retry comes after its lesson and intro, before its first kana`() {
        val (state, back, at) = weekLater()
        val due = state.due(back, at)
        val next = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        val asked = sit(KanaSession(state, back, at, next, random = Random(9)), at) { i, _ -> i == due.size - 1 }
        val missed = asked[due.size - 1]
        // The app shows the set's pages before a question that opens the set.
        assertEquals(missed.unit.text, asked[due.size].unit.text)
        assertTrue(asked[due.size].opensSet)
        assertFalse(asked[due.size].first)
        assertTrue(asked[due.size + 1].first)
        assertEquals(1, asked.count { it.opensSet })
    }

    @Test
    fun `with no new set, the last check's retry waits for a kana answered right already, not a lookalike`() {
        val (state, back, at) = weekLater()
        val due = state.due(back, at)
        for (seed in 0 until 20) {
            val s = KanaSession(state, back, at, emptyList(), random = Random(seed))
            val asked = ArrayList<KanaQuestion>()
            var gapBefore: KanaProgress? = null
            while (true) {
                val q = s.next() ?: break
                asked.add(q)
                if (asked.size == due.size + 1) gapBefore = s.progress(q.unit.text)
                s.answer(q, if (asked.size == due.size) q.options.first { it != q.answer } else q.answer, 1000, at)
            }
            val missed = asked[due.size - 1].unit.text
            val gap = asked[due.size].unit.text
            assertEquals(due.size + 2, asked.size)
            assertTrue(gap != missed && gap in asked.take(due.size - 1).map { it.unit.text })
            assertFalse(KanaLooks.alike(gap, missed), "$gap looks like $missed")
            assertEquals(missed, asked[due.size + 1].unit.text)
            assertFalse(asked.any { it.opensSet })
            // Asking it again as a gap changes nothing.
            assertEquals(gapBefore, s.progress(gap))
        }
    }

    @Test
    fun `a missed check's retry in the same sitting doesn't count towards clear`() {
        val texts = listOf("あ", "い", "う", "え", "お")
        val learning = KanaProgress("あ", KanaStage.LEARNING, introducedDay = day - 5, passDays = KanaRules.CLEAR_DAYS - 1, lastDay = day - 1)
        val clear = KanaProgress("い", KanaStage.CLEAR, introducedDay = day - 10, passDays = KanaRules.CLEAR_DAYS, lastDay = day - 7, checkDue = day, checks = 1)
        val others = texts.drop(2).associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 5, passDays = 1, lastDay = day - 1) }
        val state = KanaState(KanaKnown.NONE, others + mapOf("あ" to learning, "い" to clear))
        val s = KanaSession(state, day, noon, emptyList(), random = Random(4))
        val asked = sit(s, noon) { i, q -> q.unit.text in setOf("あ", "い") && i < texts.size }
        assertEquals(2, asked.count { it.unit.text == "あ" })
        // Quick and right on the retry, but the miss stands: no pass day, and not clear.
        assertEquals(KanaStage.LEARNING, s.progress("あ").stage)
        assertEquals(0, s.progress("あ").passDays)
        assertEquals(KanaStage.LEARNING, s.progress("い").stage)
        assertEquals(KanaRules.CLEAR_DAYS - 1, s.progress("い").passDays)
        assertNull(s.progress("い").checkDue)
    }

    @Test
    fun `the second look never falls in the night, and kana learned before the rollover wait three hours`() {
        val zone = ZoneId.of("America/St_Johns")
        val clock = StudyClock(zone)
        fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
        // In the afternoon: three hours on, the same day.
        assertEquals(at("2026-10-20T17:00"), KanaRules.lateCheckAt(at("2026-10-20T14:00"), clock))
        // At 10pm it would fall after midnight, so it's the next study day's check.
        assertEquals(at("2026-10-21T04:00"), KanaRules.lateCheckAt(at("2026-10-20T22:00"), clock))
        // At 3:30am, just before the rollover: not before 6:30.
        assertEquals(at("2026-10-21T06:30"), KanaRules.lateCheckAt(at("2026-10-21T03:30"), clock))

        fun learnAt(time: String): KanaState {
            val now = at(time)
            val day = clock.dayOf(now)
            val state = none()
            val set = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
            val s = KanaSession(state, day, now, set, random = Random(9), lateCheck = { KanaRules.lateCheckAt(it, clock) })
            while (true) {
                val q = s.next() ?: break
                s.answer(q, q.answer, 1000, now)
            }
            return state.copy(progress = s.practised.associateWith { s.progress(it) }, lastSetDay = day)
        }
        fun counts(state: KanaState, time: String): KanaCounts {
            val now = at(time)
            val day = clock.dayOf(now)
            return state.counts(day, now, clock.startOf(day + 1))
        }

        val afternoon = learnAt("2026-10-20T14:00")
        assertEquals(5, counts(afternoon, "2026-10-20T15:00").later)
        // The time "Done for now" gives for it.
        assertEquals(at("2026-10-20T17:00"), counts(afternoon, "2026-10-20T15:00").laterAt)
        assertEquals(5, counts(afternoon, "2026-10-20T17:00").check)

        // At 10pm: nothing later that night, and the next day's check from the rollover.
        val evening = learnAt("2026-10-20T22:00")
        assertEquals(0, counts(evening, "2026-10-20T22:30").later)
        assertEquals(null, counts(evening, "2026-10-20T22:30").laterAt)
        assertEquals(0, counts(evening, "2026-10-21T02:00").check)
        assertEquals(5, counts(evening, "2026-10-21T04:01").check)

        // At 3:30am: not due just after the rollover, half an hour on, but by 6:30.
        val night = learnAt("2026-10-21T03:30")
        assertEquals(0, counts(night, "2026-10-21T03:45").later)
        assertEquals(0, counts(night, "2026-10-21T04:05").check)
        assertEquals(5, counts(night, "2026-10-21T06:31").check)
        // And that check counts a day's pass.
        val now = at("2026-10-21T06:31")
        val s = KanaSession(night, clock.dayOf(now), now, emptyList(), random = Random(10))
        while (true) {
            val q = s.next() ?: break
            s.answer(q, q.answer, 1000, now)
        }
        for (text in s.practised) {
            assertEquals(1, s.progress(text).passDays, text)
            assertNull(s.progress(text).lateCheckAt, text)
        }
    }

    @Test
    fun `i know these clears each kana answered quickly`() {
        val state = none()
        val set = state.nextSet(day)!!.map { KanaCourse.unit(it)!! }
        val session = KanaSession(state, day, noon, set, random = Random(5))
        session.checkKnown()
        val progress = drill(session, wrongFirst = setOf(set[0].text))
        assertEquals(KanaStage.LEARNING, progress.getValue(set[0].text).stage)
        for (unit in set.drop(1)) assertEquals(KanaStage.CLEAR, progress.getValue(unit.text).stage)
    }

    @Test
    fun `wrong answers never sound the same as the right one`() {
        val pool = KanaCourse.units.filter { !it.mark }
        val random = Random(6)
        for (unit in pool) {
            for (listen in listOf(true, false)) {
                val wrong = Distractors.pick(unit, pool, emptyList(), 3, listen, random)
                assertEquals(3, wrong.size)
                assertTrue(wrong.none { it.romaji == unit.romaji }, unit.text)
                assertEquals(3, wrong.map { it.romaji }.distinct().size)
            }
        }
        val ji = KanaCourse.unit("じ")!!
        assertTrue(Distractors.pick(ji, pool, emptyList(), 3, false, random).none { it.text == "ぢ" })
    }

    @Test
    fun `wrong answers lean on lookalikes and past mix-ups`() {
        val pool = KanaCourse.units.filter { !it.mark && it.script == Script.HIRAGANA }
        val me = KanaCourse.unit("め")!!
        val wrong = Distractors.pick(me, pool, listOf("ろ"), 3, false, Random(7)).map { it.text }
        assertEquals("ろ", wrong.first())
        assertTrue("ぬ" in wrong || "の" in wrong || "あ" in wrong)
    }

    @Test
    fun `a mark's wrong answers differ only in what the marks do`() {
        // Each answer is the same sounds, doubled or held in different places: bedo, beedo, beddoo for beddo.
        fun bare(romaji: String) = romaji.replace(Regex("(.)\\1+"), "$1")
        for ((mark, words) in KanaSession.MARK_WORDS) {
            for ((word, options) in words) {
                assertEquals(Romaji.of(word), options.first(), word)
                assertEquals(4, options.distinct().size, word)
                assertEquals(1, options.map(::bare).distinct().size, "$mark: $word $options")
            }
        }
    }

    @Test
    fun `a mark is asked only in words whose other kana you've met`() {
        // Before Arrival 3 a learner has the prologue's rows and ア レ ク ス, so no ネット or ケーキ (#285).
        val met = KanaCourse.prologue + listOf("ア", "レ", "ク", "ス")
        val progress = met.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 1) }
        val marks = listOf("っ", "ッ", "ー").map { KanaCourse.unit(it)!! }
        val prompts = HashSet<String>()
        for (seed in 0 until 40) {
            val s = KanaSession(KanaState(KanaKnown.NONE, progress), day, noon, marks, random = Random(seed))
            while (true) {
                val q = s.next() ?: break
                // Only the marks' questions: the kana met before come up too, as checks and the gap after a miss.
                if (q.unit.mark) prompts += q.prompt
                s.answer(q, q.answer, 1000, noon)
            }
        }
        assertEquals(setOf("あっち", "きって", "アレックス", "レース"), prompts)
    }

    @Test
    fun `a mark with no word you can read yet is left out`() {
        // No katakana met: ー has no word to show it in, so it waits, still new.
        val s = KanaSession(none(), day, noon, listOf("ー", "あ").map { KanaCourse.unit(it)!! }, random = Random(3))
        val asked = HashSet<String>()
        while (true) {
            val q = s.next() ?: break
            asked += q.unit.text
            s.answer(q, q.answer, 1000, noon)
        }
        assertEquals(setOf("あ"), asked)
        assertFalse("ー" in s.practised)
    }

    @Test
    fun `every mark has a word to read where the course brings it in`() {
        val met = HashSet<String>()
        for (set in KanaCourse.sets) {
            met += set.kana
            for (mark in set.kana.filter { KanaCourse.unit(it)!!.mark }) {
                assertTrue(KanaSession.readable(mark) { it in met }.isNotEmpty(), mark)
            }
        }
    }

    @Test
    fun `marks are asked in a word`() {
        val met = listOf("き", "て").associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 1, lastDay = day) }
        val q = KanaSession(KanaState(KanaKnown.NONE, met), day, noon, listOf(KanaCourse.unit("っ")!!), random = Random(8)).next()!!
        assertEquals("っ", q.unit.text)
        assertTrue(q.prompt.contains("っ"))
        assertEquals(Romaji.of(q.prompt), q.answer)
        assertNotNull(q.options.single { it == q.answer })
    }

    private fun word(vararg ruby: Pair<String, String?>, kind: WordKind = WordKind.WORD, particles: List<Int> = emptyList()) =
        ReadingWord(ruby.joinToString("") { it.first }, "", "", kind, null, emptyList(), ruby.map { Ruby(it.first, it.second) }, particles = particles)

    @Test
    fun `romaji sits over unread kana, and over a kanji's whole reading`() {
        val unread = setOf("つ", "に", "き", "ほ", "ん")
        assertEquals(
            listOf(RubyPiece("つ", "tsu", true), RubyPiece("い", null), RubyPiece("に", "ni", true)),
            romajiPieces(word("ついに" to null), unread),
        )
        assertEquals(
            listOf(RubyPiece("来", "ki", true), RubyPiece("た", null)),
            romajiPieces(word("来" to "き", "た" to null), unread),
        )
        assertEquals(listOf(RubyPiece("日本", "nihon", true)), romajiPieces(word("日本" to "にほん"), unread))
        // Kana you've practised need nothing.
        assertNull(romajiPieces(word("いた" to null), unread))
        assertNull(romajiPieces(word("ついに" to null), emptySet()))
        // The topic particle is said "wa".
        assertEquals(listOf(RubyPiece("は", "wa", true)), romajiPieces(word("は" to null, kind = WordKind.GRAMMAR, particles = listOf(0)), setOf("は")))
    }

    @Test
    fun `a preview line reads as romaji while any hiragana is still to be practised, whatever its own kana`() {
        val line = listOf(
            word("成田" to "なりた", kind = WordKind.NAME), word("だ" to null, kind = WordKind.GRAMMAR), word("。" to null, kind = WordKind.PUNCTUATION),
            word("日本" to "にほん"), word("だ" to null, kind = WordKind.GRAMMAR), word("！" to null, kind = WordKind.PUNCTUATION),
        )
        assertEquals("narita da. nihon da!", romajiLine(line, setOf("だ")))
        assertEquals("narita da. nihon da!", romajiLine(line, setOf("ほ")))
        // A hiragana the line doesn't use keeps it on too, so every card on a day is the same (#1949).
        assertEquals("narita da. nihon da!", romajiLine(line, setOf("ぴゃ")))
        // Katakana alone doesn't: the reader still puts romaji over it.
        assertNull(romajiLine(line, setOf("ア", "ピャ")))
        assertNull(romajiLine(line, emptySet()))
    }

    @Test
    fun `previews have romaji until the last hiragana is practised, whichever learner`() {
        assertTrue(previewsShowRomaji(unread(KanaKnown.NONE)))
        assertFalse(previewsShowRomaji(unread(KanaKnown.HIRAGANA)))
        assertFalse(previewsShowRomaji(unread(KanaKnown.BOTH)))
        // Every hiragana the course teaches counts, its combinations too; no katakana does.
        assertEquals(KanaCourse.units.filter { it.script == Script.HIRAGANA }.map { it.text }.toSet(), KanaCourse.hiragana)
    }

    @Test
    fun `a preview line keeps its speaker, quotes and particles, and a verb with its endings`() {
        // As the tokenizer reads them: a verb is one word with its endings.
        fun verb(kanji: Pair<String, String>, ending: String, conjugation: String) =
            word(kanji, ending to null).copy(conjugation = listOf(conjugation))
        val line = listOf(
            word("「" to null, kind = WordKind.PUNCTUATION), word("私" to "わたし"), word("は" to null, kind = WordKind.GRAMMAR, particles = listOf(0)),
            verb("行" to "い", "った", "past"), word("」" to null, kind = WordKind.PUNCTUATION),
        )
        assertEquals("yuki: \"watashi wa itta\"", romajiLine(line, setOf("ユ", "ぴゃ"), speaker = Speech.plainLabel("ユキ")))
        assertNull(romajiLine(line, setOf("ユ"), speaker = Speech.plainLabel("ユキ")))
        val endings = listOf(
            verb("食" to "た", "べた", "past"),
            verb("分" to "わ", "からない", "negative"),
            verb("行" to "い", "きたい", "want to"),
        )
        assertEquals("tabeta wakaranai ikitai", romajiLine(endings, setOf("た")))
    }

    // Speaker labels as the story tools read them (#735): 男の人 is three words, each with its reading.
    private val man = listOf(word("男" to "おとこ"), word("の" to null, kind = WordKind.GRAMMAR), word("人" to "ひと"))
    private val manager = listOf(word("店" to "てん", "長" to "ちょう"))
    private val mother = listOf(word("母" to "はは"))
    private val yuki = listOf(word("ユキ" to null, kind = WordKind.NAME))

    /** The kana a learner hasn't practised yet, just after setup's Kana page. */
    private fun unread(known: KanaKnown) = KanaCourse.units.filter { !known.covers(it.script) }.map { it.text }.toSet()

    private fun labelPieces(label: List<ReadingWord>, unread: Set<String>) =
        label.mapIndexed { i, w -> romajiPieces(w, unread, label.getOrNull(i + 1)?.ruby?.firstOrNull()?.let { it.ruby ?: it.base }) }

    @Test
    fun `a speaker label reading no kana has romaji over each kanji and kana, never glued into the kanji`() {
        val none = unread(KanaKnown.NONE)
        assertEquals(
            listOf(listOf(RubyPiece("男", "otoko", true)), listOf(RubyPiece("の", "no", true)), listOf(RubyPiece("人", "hito", true))),
            labelPieces(man, none),
        )
        assertEquals(listOf(listOf(RubyPiece("店", "ten", true), RubyPiece("長", "chou", true))), labelPieces(manager, none))
        assertEquals(listOf(listOf(RubyPiece("母", "haha", true))), labelPieces(mother, none))
        assertEquals(listOf(listOf(RubyPiece("ユ", "yu", true), RubyPiece("キ", "ki", true))), labelPieces(yuki, none))
        assertEquals(listOf("otoko no hito", "tenchou", "haha", "yuki"), listOf(man, manager, mother, yuki).map(::labelRomaji))
        assertTrue(listOf(man, manager, mother, yuki).all { needsRomaji(it, none) })
    }

    @Test
    fun `a speaker label reading hiragana only keeps furigana over kanji and has romaji over katakana`() {
        val hiragana = unread(KanaKnown.HIRAGANA)
        // No romaji: the reader shows the kanji's furigana, as over the text's words.
        assertEquals(listOf(null, null, null), labelPieces(man, hiragana))
        assertEquals(listOf(null), labelPieces(manager, hiragana))
        assertEquals(listOf(null), labelPieces(mother, hiragana))
        assertEquals(listOf(listOf(RubyPiece("ユ", "yu", true), RubyPiece("キ", "ki", true))), labelPieces(yuki, hiragana))
        assertEquals(listOf(false, false, false, true), listOf(man, manager, mother, yuki).map { needsRomaji(it, hiragana) })
    }

    @Test
    fun `a speaker label reading both kana has no romaji at all`() {
        val both = unread(KanaKnown.BOTH)
        for (label in listOf(man, manager, mother, yuki)) {
            assertEquals(label.map { null }, labelPieces(label, both))
            assertFalse(needsRomaji(label, both))
        }
    }

    @Test
    fun `a preview line says a kanji speaker's reading in romaji`() {
        val line = listOf(word("「" to null, kind = WordKind.PUNCTUATION), word("いらっしゃい" to null), word("」" to null, kind = WordKind.PUNCTUATION))
        // Kanji in the label alone need romaji when their reading has a kana you haven't practised.
        assertEquals("tenchou: \"irasshai\"", romajiLine(line, setOf("ちょ"), speaker = manager))
        assertEquals("otoko no hito: \"irasshai\"", romajiLine(line, unread(KanaKnown.NONE), speaker = man))
        assertNull(romajiLine(line, unread(KanaKnown.HIRAGANA), speaker = man))
    }

    @Test
    fun `a preview line writes in kana the words whose furigana the reader would show`() {
        val spring = word("春" to "はる")
        val morning = word("朝" to "あさ")
        val line = listOf(spring, word("の" to null, kind = WordKind.GRAMMAR), morning, word("だ" to null, kind = WordKind.GRAMMAR), word("。" to null, kind = WordKind.PUNCTUATION))
        assertEquals("はるのあさだ。", kanaLine(line, { true }))
        // Only the words the rule says: 春 read, 朝 not yet.
        assertEquals("春のあさだ。", kanaLine(line, { it != spring }))
        // A verb keeps its kana ending, and a katakana reading turns hiragana as the reader shows it.
        assertEquals("のんでいる", kanaLine(listOf(word("飲" to "ノ", "んで" to null), word("いる" to null)), { true }))
        // Every word read as written: the line as the story writes it.
        assertNull(kanaLine(line, { false }))
        // Kana alone has nothing to change, whatever the rule says.
        assertNull(kanaLine(listOf(word("いらっしゃい" to null)), { true }))
    }

    @Test
    fun `a preview line's kanji speaker goes in kana by the same rule, before the line`() {
        val line = listOf(word("「" to null, kind = WordKind.PUNCTUATION), word("さいこう" to null), word("！" to null, kind = WordKind.PUNCTUATION), word("」" to null, kind = WordKind.PUNCTUATION))
        assertEquals("おとこのひと「さいこう！」", kanaLine(line, { true }, speaker = man))
        assertEquals("てんちょう「さいこう！」", kanaLine(line, { true }, speaker = manager))
        assertNull(kanaLine(line, { false }, speaker = man))
    }

    @Test
    fun `a preview line joins a word cut after a small tsu or before a contracted cha`() {
        // As the stories' tokens come: 言っ|ちゃ|だめ and だっ|たら.
        val said = listOf(
            word("言" to "い", "っ" to null), word("ちゃ" to null, kind = WordKind.GRAMMAR),
            word("だめ" to null), word("。" to null, kind = WordKind.PUNCTUATION),
        )
        assertEquals("iccha dame.", romajiLine(said, setOf("ちゃ")))
        assertEquals("dattara", romajiLine(listOf(word("だっ" to null, kind = WordKind.GRAMMAR), word("たら" to null, kind = WordKind.GRAMMAR)), setOf("ら")))
        val must = listOf(
            word("行" to "い", "かなく" to null).copy(conjugation = listOf("negative")), word("ちゃ" to null, kind = WordKind.GRAMMAR),
        )
        assertEquals("ikanakucha", romajiLine(must, setOf("ちゃ")))
        // じゃない after a noun is its own word.
        assertEquals("gakusei janai", romajiLine(listOf(word("学生" to "がくせい"), word("じゃない" to null, kind = WordKind.GRAMMAR)), setOf("じゃ")))
    }

    @Test
    fun `a Neither learner reads Neither, then Hiragana once those sets are clear, then Both (#2051)`() {
        fun clearing(script: Script?) = none().copy(
            progress = KanaCourse.sets.filter { script == null || it.script == script }.flatMap { it.kana }
                .associateWith { KanaProgress(it, KanaStage.CLEAR, introducedDay = 1) },
        )
        assertEquals(KanaKnown.NONE, none().reads)
        // Part way through hiragana.
        val part = none().copy(progress = KanaCourse.sets.take(3).flatMap { it.kana }.associateWith { KanaProgress(it, KanaStage.CLEAR, introducedDay = 1) })
        assertEquals(KanaKnown.NONE, part.reads)
        assertEquals(KanaKnown.HIRAGANA, clearing(Script.HIRAGANA).reads)
        assertEquals(KanaKnown.BOTH, clearing(null).reads)
        // Setup's own answers hold: Hiragana only until katakana is clear, Both always.
        assertEquals(KanaKnown.HIRAGANA, KanaState(KanaKnown.HIRAGANA, emptyMap()).reads)
        assertEquals(KanaKnown.BOTH, KanaState(KanaKnown.BOTH, emptyMap()).reads)
    }

    @Test
    fun `hiragana stays read once it was clear, though a missed check sends a kana back to learning (#2051)`() {
        val missed = none().copy(
            progress = KanaCourse.sets.filter { it.script == Script.HIRAGANA }.flatMap { it.kana }
                .associateWith { KanaProgress(it, if (it == "あ") KanaStage.LEARNING else KanaStage.CLEAR, introducedDay = 1) },
            hiraganaCleared = true,
        )
        assertEquals(KanaKnown.HIRAGANA, missed.reads)
        assertEquals(KanaKnown.NONE, missed.copy(hiraganaCleared = false).reads)
    }

    @Test
    fun `hiragana practised and hiragana clear are two points, with progress between them (#2051)`() {
        val hiragana = KanaCourse.sets.filter { it.script == Script.HIRAGANA }.flatMap { it.kana }
        fun with(stillLearning: Int) = none().copy(
            progress = hiragana.withIndex().associate { (i, k) ->
                k to KanaProgress(k, if (i >= hiragana.size - stillLearning) KanaStage.LEARNING else KanaStage.CLEAR, introducedDay = 1)
            },
        )
        assertFalse(none().hiraganaPractised)
        assertNull(none().hiraganaProgress)
        // Every hiragana met, six still being checked: the romaji has gone (previewsShowRomaji) but it isn't clear.
        val between = with(6)
        assertTrue(between.hiraganaPractised)
        assertFalse(between.hiraganaClear)
        assertEquals(KanaKnown.NONE, between.reads)
        assertEquals(hiragana.size - 6 to hiragana.size, between.hiraganaProgress)
        assertFalse(previewsShowRomaji(between.unread))
        // All clear: read, and no progress line.
        assertTrue(with(0).hiraganaClear)
        assertNull(with(0).hiraganaProgress)
        // A hiragana kana never met: still to learn, no progress line.
        assertFalse(with(0).copy(progress = with(0).progress - "あ").hiraganaPractised)
    }
}
