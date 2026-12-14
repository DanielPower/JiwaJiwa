package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadingTest {
    private val ids = mapOf(
        "食べる" to 1L, "読む" to 2L, "高い" to 3L, "勉強" to 4L, "行く" to 5L, "来る" to 6L, "見る" to 7L,
        "本" to 8L, "部屋" to 9L, "静か" to 10L, "図書館" to 11L, "猫" to 12L, "好き" to 13L, "魔導士" to 14L,
        "きれい" to 15L, "言う" to 16L, "飲む" to 17L, "お茶" to 18L, "持つ" to 19L, "雨" to 20L, "降る" to 21L,
    )
    private val readings = mapOf(14L to "まどうし")
    private val reader = Reader { text, reading -> ids[text]?.let { LexiconMatch(it, readings[it] ?: reading.orEmpty()) } }

    private fun word(text: String): ReadingWord {
        val words = reader.words(text).filter { it.kind != WordKind.PUNCTUATION }
        assertEquals(1, words.size, "one word in $text: $words")
        return words[0]
    }

    @Test
    fun aPinnedReadingPicksTheWord() {
        // 方 is ほう (direction, ～のほうが) or かた (person); after a noun the tokenizer only knows ほう, the direction
        // where it isn't comparing.
        val hou = LexiconMatch(30, "ほう")
        val kata = LexiconMatch(31, "かた")
        val reader = Reader { text, reading -> if (text == "方") (if (reading == "かた") kata else hou) else null }
        assertEquals(30L, reader.words("東の方").first { it.surface == "方" }.wordId)
        val w = reader.words("東の方", mapOf("方" to "かた")).first { it.surface == "方" }
        assertEquals(WordKind.WORD, w.kind)
        assertEquals(31L, w.wordId)
        assertEquals(listOf(Ruby("方", "かた")), w.ruby)
        // A reading the dictionary doesn't have for the word changes nothing.
        assertEquals(30L, reader.words("東の方", mapOf("方" to "がた")).first { it.surface == "方" }.wordId)
        // After あの it's a person without a pin.
        assertEquals(31L, reader.words("あの方").first { it.surface == "方" }.wordId)
    }

    @Test
    fun aPinnedDictionaryFormPinsItsConjugations() {
        // 描く is えがく or かく; the tokenizer reads it えがく.
        val kaku = LexiconMatch(50, "かく")
        val reader = Reader { text, reading -> if (text == "描く") (if (reading == "かく") kaku else LexiconMatch(51, "えがく")) else null }
        val w = reader.words("絵を描いた。", mapOf("描く" to "かく")).first { it.lemma == "描く" }
        assertEquals("描いた", w.surface)
        assertEquals(50L, w.wordId)
        assertEquals("かいた", w.reading)
        assertEquals(listOf(Ruby("描", "か"), Ruby("いた", null)), w.ruby)
    }

    @Test
    fun aPinnedDictionaryFormPinsItsHowToForm() {
        // 描き方 is 描く and ～方: read かきかた, as 描く is pinned かく, not えがきかた (#1422).
        val kaku = LexiconMatch(50, "かく")
        val reader = Reader { text, reading -> if (text == "描く") (if (reading == "かく") kaku else LexiconMatch(51, "えがく")) else null }
        val w = reader.words("線の描き方を見た。", mapOf("描く" to "かく")).first { it.lemma == "描く" }
        assertEquals("描き方", w.surface)
        assertEquals(50L, w.wordId)
        assertEquals("かきかた", w.reading)
        assertEquals(listOf(Ruby("描", "か"), Ruby("き", null), Ruby("方", "かた")), w.ruby)
    }

    @Test
    fun aCastNameIsANameNotAWord() {
        val reader = Reader { text, _ -> if (text == "リン") LexiconMatch(60, "りん") else null }
        assertEquals(WordKind.WORD, reader.words("リンが来た。").first { it.surface == "リン" }.kind)
        val rin = reader.words("リンが来た。", names = setOf("リン")).first { it.surface == "リン" }
        assertEquals(WordKind.NAME, rin.kind)
        assertEquals(null, rin.wordId)
    }

    @Test
    fun wentIsGoNotCarryOut() {
        val reader = Reader { _, _ -> null }
        val w = reader.words("電車で行った。").first { it.surface == "行った" }
        assertEquals("行く", w.lemma)
        assertEquals("いった", w.reading)
    }

    @Test
    fun aConjunctionOpeningASentenceIsAWord() {
        val reader = Reader { text, reading -> if (text == "でも") LexiconMatch(40, "でも") else null }
        val demo = reader.words("うるさい！でも、いい！").first { it.surface == "でも" }
        assertEquals(WordKind.WORD, demo.kind)
        assertEquals(40L, demo.wordId)
        assertEquals(WordKind.GRAMMAR, reader.words("コーヒーでも飲む？").first { it.surface == "でも" }.kind)
    }

    @Test
    fun aFormNoGrammarExplainsIsASetPhrase() {
        val reader = Reader { text, _ -> mapOf("いらっしゃる" to 41L, "いらっしゃいませ" to 42L)[text]?.let { LexiconMatch(it, "いらっしゃいませ") } }
        val w = reader.words("いらっしゃいませ！").first()
        assertEquals(42L, w.wordId)
        assertEquals("いらっしゃいませ", w.lemma)
        assertTrue(w.conjugation.isEmpty())
    }

    @Test
    fun aPotentialIsItsVerbThatCan() {
        fun verb(id: Long, kana: String, godan: Boolean, usuallyKana: Boolean = false, potential: Boolean = false) =
            VerbEntry(id, kana, godan, usuallyKana, potential)
        val verbs = mapOf(
            "話す" to verb(50, "はなす", true), "帰る" to verb(51, "かえる", true), "行く" to verb(52, "いく", true),
            "売る" to verb(53, "うる", true), "来る" to verb(54, "くる", false),
            "弾く" to verb(55, "ひく", true), "歌う" to verb(56, "うたう", true),
            // The dictionary's own entries for some of the forms.
            "話せる" to verb(60, "はなせる", false, potential = true), "行ける" to verb(61, "いける", false, usuallyKana = true),
            "売れる" to verb(62, "うれる", false),
        )
        val reader = Reader(object : Lexicon {
            override fun find(text: String, reading: String?) = verbs[text]?.let { LexiconMatch(it.id, it.kana) }
            override fun verbs(text: String) = listOfNotNull(verbs[text])
        })
        fun read(text: String) = reader.words(text).first()
        for ((text, id) in listOf("話せる" to 50L, "帰れない" to 51L, "行ける" to 52L, "来れる" to 54L)) {
            val w = read(text)
            assertEquals(id, w.wordId, text)
            assertEquals("potential", w.conjugation.first(), text)
            assertEquals(listOf("potential"), w.grammar.map { it.point.id }.filter { it == "potential" }, text)
        }
        // A う verb's potential is one token: what it shares with 話す is the word, the rest the point.
        assertEquals(1..2, read("話せる").grammarChars(0, setOf("potential")))
        // It stops where the word's next point starts: け in 弾けて (て is ～て), え in 歌えなかった.
        assertEquals(1..1, read("弾けて").grammarChars(0, setOf("potential")))
        assertEquals(2..2, read("弾けて").grammarChars(0, setOf("te")))
        assertEquals(1..1, read("歌えなかった").grammarChars(0, setOf("potential")))
        // 売れる sells well: a verb of its own, not "can sell".
        assertEquals(62L, read("売れる").wordId)
        assertTrue(read("売れる").grammar.isEmpty())
    }

    @Test
    fun aStemJoinsThePointAfterIt() {
        val mi = reader.words("見に行く").first()
        assertEquals(7L, mi.wordId)
        assertEquals(listOf("ni-iku"), mi.grammar.map { it.point.id })
        assertEquals(listOf("naru"), reader.words("高くなる").first().grammar.map { it.point.id })
    }

    @Test
    fun `a stem is shown in the lessons' words, never as "stem"`() {
        assertEquals("form before ます", shownLabel("stem (continuing)"))
        assertEquals("without its い", shownLabel("stem"))
        assertEquals("て form", shownLabel("te-form"))
        assertEquals("past", shownLabel("past"))
        // Inside, the names are unchanged, so a stem still joins the point after it.
        assertTrue(reader.words("見に行く").first().stem)
    }

    @Test
    fun aKanaNounIsJoinedOnlyByItsOwnSmallKana() {
        // Pretend each run spells a noun, so only the guard on where the small kana comes from keeps them apart.
        val nouns = mapOf("としょかん" to 80L, "そうじゃ" to 81L, "いきましょう" to 82L, "いきましょ" to 83L, "でしょう" to 84L, "あめでしょう" to 85L)
        val reader = Reader { text, _ -> nouns[text]?.let { LexiconMatch(it, text, 5, setOf(WordClass.NOUN)) } }
        for (text in listOf("『としょかん』です。", "そうじゃない。", "いきましょう。", "あめでしょう。")) reader.words(text)
        assertEquals(mapOf("としょかん" to "と・しょ・かん"), reader.joins.toMap())
    }

    @Test
    fun aGreetingWithItsPoliteEndingIsOneWord() {
        val reader = Reader { text, _ -> mapOf("ありがとう" to 70L, "ありがとうございます" to 71L)[text]?.let { LexiconMatch(it, "ありがとうございます") } }
        assertEquals(listOf(71L), reader.words("ありがとうございます。").filter { it.kind == WordKind.WORD }.map { it.wordId })
    }

    @Test
    fun aSetPhraseIsOneWordWithNoGrammarInside() {
        val reader = Reader { text, _ -> mapOf("ただいま" to 90L, "いってきます" to 91L, "来る" to 92L)[text]?.let { LexiconMatch(it, text) } }
        val tadaima = reader.words("ただいま！").first()
        assertEquals(90L, tadaima.wordId)
        val ittekimasu = reader.words("いってきます。").first()
        assertEquals(91L, ittekimasu.wordId)
        assertTrue(ittekimasu.grammar.isEmpty())
        // ～ないで来た is "came without", so 来た is its own word.
        assertEquals(92L, reader.words("食べないで来た。").first { it.surface == "来た" }.wordId)
    }

    @Test
    fun aTimeNounNoPointExplainsIsAWord() {
        val reader = Reader { text, _ -> mapOf("休み" to 80L, "日" to 81L)[text]?.let { LexiconMatch(it, "ひ") } }
        val hi = reader.words("休みの日").first { it.surface == "日" }
        assertEquals(WordKind.WORD, hi.kind)
        assertEquals(81L, hi.wordId)
    }

    @Test
    fun aSpeakersNameIsntPartOfTheText() {
        assertEquals(Speech("ユキ", "「でしょ？」"), Speech.of("ユキ|「でしょ？」"))
        assertEquals(Speech(null, "ラーメンが来た。"), Speech.of("ラーメンが来た。"))
        assertEquals("ユキ「でしょ？」", Speech.of("ユキ|「でしょ？」").toString())
        assertEquals("「でしょ？」", reader.read("ユキ|「でしょ？」").single().joinToString("") { it.surface })
    }

    @Test
    fun `a named line in double brackets is a text message`() {
        assertEquals(listOf(true, true), Speech.messages("ユキ|『着いた？』\nアレックス|『着いた！』"))
    }

    @Test
    fun `double brackets with no name are a sign, not a text message`() {
        assertEquals(listOf(false, false), Speech.messages("『下北沢』\nあ、あっちだ！"))
    }

    @Test
    fun `a named line in plain brackets is speech, a phone call too`() {
        assertEquals(listOf(false, false), Speech.messages("ユキ|「でしょ？」\nママ|「もしもし、アレックス？」"))
    }

    @Test
    fun `double brackets quoted inside speech leave the line speech`() {
        assertEquals(listOf(false, false), Speech.messages("ユキ|「…『夏の雪』です。」\nアレックス|「『一人の夜じゃない』、すごくいい言葉だね。」"))
    }

    @Test
    fun `a text whose closing bracket comes in a later paragraph takes the lines up to it along`() {
        val text = "ユキ|『あのね。\n明日、来る？』\nラーメンが来た。\nユキ|『またね。』"
        assertEquals(listOf(true, true, false, true), Speech.messages(text))
        // Left open, it takes the narration after it along, until a named line.
        assertEquals(listOf(true, true, false), Speech.messages("ユキ|『あのね。\nラーメンが来た。\nアレックス|「何？」"))
        // A name or a line after the 』 ends it.
        assertEquals(listOf(true, false), Speech.messages("ユキ|『あのね。\nアレックス|「何？」"))
    }

    @Test
    fun `a label that isn't a cast name sends texts as any name does`() {
        assertEquals(listOf(false, true, true), Speech.messages("姉から、メッセージが来た。\n姉|『元気？』\nケンタの母|『ご飯、食べた？』"))
    }

    @Test
    fun `a text message's name column is wider by its phone mark`() {
        val speakers = listOf("ユキ", "ユキ", null, "ユキ")
        assertEquals(listOf(12f, 12f, null, 10f), Speech.columns(speakers, listOf(false, true, false, false), 2f) { 10f })
    }

    @Test
    fun aSpeakersLabelIsReadAsTheTextIsWithAReadingForEachKanji() {
        // As the story tools read a page's speakers (#735): each once, in the order they first speak.
        val ids = mapOf("男" to 40L, "人" to 41L, "店長" to 42L, "母" to 43L)
        val reader = Reader { text, reading -> ids[text]?.let { LexiconMatch(it, reading.orEmpty()) } }
        val body = "男の人|「あの」\n店長|「はい」\n雨だ。\n母|「うん」\nユキ|「でしょ？」\n男の人|「どうも」"
        assertEquals(listOf("男の人", "店長", "母", "ユキ"), Speech.names(body))
        val runs = Speech.names(body).map { reader.read(it, names = setOf("ユキ")).flatten() }
        val labels = Speech.labels(body, runs)
        assertEquals(6, labels.size)
        assertNull(labels[2])
        fun ruby(p: Int) = labels[p]!!.flatMap { it.ruby }
        assertEquals(listOf(Ruby("男", "おとこ"), Ruby("の", null), Ruby("人", "ひと")), ruby(0))
        assertEquals(ruby(0), ruby(5))
        assertEquals(listOf(Ruby("店長", "てんちょう")), ruby(1).let { r -> listOf(Ruby(r.joinToString("") { it.base }, r.joinToString("") { it.ruby.orEmpty() })) })
        assertEquals(listOf(Ruby("母", "はは")), ruby(3))
        assertEquals(listOf(Ruby("ユキ", null)), ruby(4))
        // A speaker with no run is shown as written, never dropped.
        assertEquals(Speech.plainLabel("ユキ"), Speech.labels("ユキ|「でしょ？」", emptyList()).single())
        assertEquals("speakers", Speech.labelsId("arrival/narita").substringAfterLast('/'))
    }

    @Test
    fun aRunOfDialogueLinesUpOnItsWidestName() {
        val speakers = listOf("アレックス", "ユキ", null, "ユキ", "ケンタ", null)
        assertEquals(listOf(5f, 5f, null, 3f, 3f, null), Speech.columns(speakers) { it.length.toFloat() })
    }

    @Test
    fun aNameGoesAboveItsQuoteOnlyPastMaxName() {
        // A line 16 wide holds a name of 6 beside its quote, the gap after it counted in.
        assertEquals(6f, Speech.longestName(16f))
        assertFalse(Speech.nameAbove(6f, 16f))
        assertTrue(Speech.nameAbove(6.5f, 16f))
        // A vertical column of 16 rows: the name, without its gap of 0.25, may be 5.75.
        assertEquals(5.75f, Speech.longestName(16f, gap = 0.25f))
        assertFalse(Speech.nameAbove(5.75f, 16f, gap = 0.25f))
        assertTrue(Speech.nameAbove(6f, 16f, gap = 0.25f))
    }

    @Test
    fun aNameAsLongAsTheLongestStillLinesUpItsRunInAColumn() {
        // In 16 rows, a name exactly the longest (5.75 with its gap) widens its run; one longer doesn't.
        val longest = Speech.longestName(16f, gap = 0.25f)
        val lengths = mapOf("ばあちゃん" to 5.75f, "モモ" to 2f, "モモのばあちゃん" to 8f)
        assertEquals(listOf(5.75f, 5.75f), Speech.columns(listOf("ばあちゃん", "モモ"), longest) { lengths.getValue(it) })
        assertEquals(listOf(8f, 2f), Speech.columns(listOf("モモのばあちゃん", "モモ"), longest) { lengths.getValue(it) })
    }

    @Test
    fun aNameTooWideForTheColumnDoesNotWidenItsRun() {
        val speakers = listOf("モモのばあちゃん", "モモ", "モモのばあちゃん", null, "モモのばあちゃん")
        assertEquals(listOf(8f, 2f, 8f, null, 8f), Speech.columns(speakers, max = 5f) { it.length.toFloat() })
    }

    @Test
    fun conjugationsAttachToTheirVerb() {
        val w = word("食べさせられた")
        assertEquals("食べる", w.lemma)
        assertEquals(1L, w.wordId)
        assertEquals(listOf("causative", "passive", "past"), w.conjugation)
        assertEquals(listOf(Ruby("食", "た"), Ruby("べ", null), Ruby("させ", null), Ruby("られ", null), Ruby("た", null)), w.ruby)
    }

    @Test
    fun labels() {
        assertEquals(listOf("past"), word("読んだ").conjugation)
        assertEquals(listOf("past"), word("高かった").conjugation)
        assertEquals(listOf("polite", "negative", "past"), word("言われませんでした").conjugation.drop(1))
        assertEquals(listOf("passive"), word("言われませんでした").conjugation.take(1))
        assertEquals(listOf("want to", "negative", "past"), word("行きたくなかった").conjugation)
        assertEquals(listOf("must"), word("行かなければならない").conjugation)
        assertEquals(listOf("polite", "past"), word("来ました").conjugation)
        assertEquals(listOf("please"), word("見てください").conjugation)
        assertEquals(listOf("completely or regrettably", "past"), word("飲んでしまった").conjugation)
        assertEquals(listOf("conditional (if/when)"), word("行ったら").conjugation)
        assertEquals(listOf("volitional (let's)"), word("行こう").conjugation)
        assertEquals(listOf("past"), word("きれいだった").conjugation)
        assertEquals(listOf("probably"), word("食べるだろう").conjugation)
        assertEquals(listOf("polite", "probably"), word("行くでしょう").conjugation)
        assertEquals(listOf("probably"), word("高かろう").conjugation)
    }

    @Test
    fun `a bare なきゃ is must at the end of a clause and if-not before more of it`() {
        assertEquals(listOf("must"), reader.words("もう行かなきゃ。")[1].conjugation)
        assertEquals(listOf("must"), reader.words("行かなきゃね")[0].conjugation)
        assertEquals(listOf("must"), reader.words("行かなきゃだめだ")[0].conjugation)
        assertEquals(listOf("negative", "conditional (if)"), reader.words("行かなきゃわからない")[0].conjugation)
        assertEquals(listOf("must"), reader.words("行かなきゃいけない")[0].conjugation)
        assertEquals(listOf("must"), reader.words("行かなきゃならない")[0].conjugation)
    }

    @Test
    fun ongoingVerbAndSuruNoun() {
        val w = word("勉強しています")
        assertEquals("勉強する", w.lemma)
        assertEquals(4L, w.wordId)
        assertEquals(listOf("ongoing or resulting state", "polite"), w.conjugation)
    }

    @Test
    fun plainWordsAndParticles() {
        val words = reader.words("静かな部屋で本を読んでいる。")
        assertEquals(listOf("静か", "な", "部屋", "で", "本", "を", "読んでいる", "。"), words.map { it.surface })
        assertEquals(WordKind.GRAMMAR, words[1].kind)
        assertEquals(WordKind.PUNCTUATION, words.last().kind)
        assertTrue(words[0].conjugation.isEmpty())
        assertEquals(listOf("ongoing or resulting state"), words[6].conjugation)
    }

    @Test
    fun compoundNounsFromTheDictionary() {
        val words = reader.words("魔導士は図書館に行った")
        assertEquals("魔導士", words[0].surface)
        assertEquals(14L, words[0].wordId)
        assertEquals(listOf(Ruby("魔導士", "まどうし")), words[0].ruby)
    }

    @Test
    fun namesAndDigitsAreNotVocabulary() {
        val words = reader.words("タロウさんは3匹の猫と東京へ行く")
        val kinds = words.associate { it.surface to it.kind }
        assertEquals(WordKind.NAME, kinds["タロウ"])
        assertEquals(WordKind.NAME, kinds["さん"])
        assertEquals(WordKind.NAME, kinds["3"])
        assertEquals(WordKind.NAME, kinds["東京"])
        assertEquals(WordKind.WORD, kinds["猫"])
        assertNull(words.first { it.surface == "タロウ" }.wordId)
    }

    @Test
    fun numbersInKanjiAndCountersAreWords() {
        // 二人 isn't read に・にん, so it's a word; 三時 is just さん・じ, so it's 三 and 時.
        val dictionary = mapOf("三" to LexiconMatch(30, "さん"), "時" to LexiconMatch(31, "じ"), "二人" to LexiconMatch(32, "ふたり"), "三時" to LexiconMatch(33, "さんじ"), "一回" to LexiconMatch(34, "いっかい"))
        val reader = Reader { text, _ -> dictionary[text] }
        assertEquals(listOf("三" to 30L, "時" to 31L), reader.words("三時に来る").take(2).map { it.surface to it.wordId })
        val pair = reader.words("二人").single()
        assertEquals(32L, pair.wordId)
        assertEquals(listOf(Ruby("二人", "ふたり")), pair.ruby)
        assertEquals(34L, reader.words("一回").single().wordId)
        assertEquals(WordKind.WORD, reader.words("三匹").first().kind)
    }

    @Test
    fun rubyMatchesKanaInsideWords() {
        assertEquals(
            listOf(Ruby("取", "と"), Ruby("り", null), Ruby("扱", "あつか"), Ruby("い", null)),
            Reader.ruby("取り扱い", "とりあつかい"),
        )
        assertEquals(listOf(Ruby("ねこ", null)), Reader.ruby("ねこ", "ねこ"))
        assertEquals(listOf(Ruby("今日", "きょう")), Reader.ruby("今日", "キョウ"))
    }

    @Test
    fun grammarPiecesOfOnePointAreOneTap() {
        val words = reader.words("雨でした。").filter { it.kind != WordKind.PUNCTUATION }
        assertEquals(listOf("雨", "でした"), words.map { it.surface })
        assertEquals(listOf(GrammarUse(grammarPoint("desu")!!, 1, 1)), words[1].grammar)
        // Different points stay apart, and the points after a joined piece still find their words.
        val apart = reader.words("学生だったんです。").filter { it.kind != WordKind.PUNCTUATION }
        assertEquals(listOf("学生", "だった", "んです"), apart.map { it.surface })
        assertEquals(listOf(2 to 2), apart[2].grammar.map { it.first to it.last })
        assertEquals(listOf("だっ", "たら"), reader.words("雨だったら").drop(1).map { it.surface })
        // A pattern spread over a word and a particle still spans both.
        val go = reader.words("食べに行く")
        assertEquals(listOf(0 to 2), go[1].grammar.map { it.first to it.last })
    }

    @Test
    fun paragraphs() {
        assertEquals(2, reader.read("猫が好きです。\n\n本を読む。").size)
    }

    @Test
    fun aPointKnowsWhereItStartsInsideItsWord() {
        val words = reader.words("雨が降ったら。")
        val i = words.indexOfFirst { it.surface == "降ったら" }
        // The verb is the word; only たら is ～たら.
        assertEquals(2..3, words[i].grammarChars(i, setOf("tara")))
        assertNull(words[i].grammarChars(i, setOf("te-iru")))
        // A particle on its own is all grammar.
        val k = words.indexOfFirst { it.surface == "が" }
        assertEquals(0..0, words[k].grammarChars(k, setOf("ga")))
        // And the app reads back what the tools wrote.
        assertEquals(listOf(words), StoryText.parse(StoryText.write(mapOf("a/b" to listOf(words))).values.single()).getValue("a/b"))
    }

    @Test
    fun `the particles は and へ are marked where they're said wa and e`() {
        val words = reader.words("こんばんは。母は元気。実は、学校へ行ってはいけない。")
        fun particles(surface: String) = words.first { it.surface == surface }.particles
        assertEquals(listOf(4), particles("こんばんは"))
        assertEquals(listOf(1), particles("実は"))
        assertEquals(emptyList(), particles("母"))
        assertEquals(listOf(0), particles("は"))
        assertEquals(listOf(0), particles("へ"))
        assertEquals(listOf(0), words.first { it.surface.startsWith("はいけ") }.particles)
        // And the app reads them back.
        assertEquals(listOf(words), StoryText.parse(StoryText.write(mapOf("a/b" to listOf(words))).values.single()).getValue("a/b"))
    }

    @Test
    fun `each chapter's first paragraph and its speaker are kept again in one small file`() {
        val narration = listOf(ReadingWord("春", "春", "はる", WordKind.WORD, 1, emptyList(), listOf(Ruby("春", "はる"))))
        val quote = listOf(ReadingWord("「", "「", "「", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("「", null))))
        val man = listOf(ReadingWord("男", "男", "おとこ", WordKind.WORD, 2, emptyList(), listOf(Ruby("男", "おとこ"))))
        val pages = mapOf("a/one" to listOf(narration, quote), "b/two" to listOf(quote, narration), "grammar/wa" to listOf(narration))
        val labels = mapOf(Speech.labelsId("b/two") to listOf(man, narration))
        val firsts = StoryText.firstLines(listOf("a/one", "b/two"), pages, labels)
        // One file, whatever story each chapter is in, and no grammar page.
        val files = StoryText.write(firsts)
        assertEquals(setOf(StoryText.file(StoryText.firstId("a/one"))), files.keys)
        assertEquals(StoryText.file(StoryText.firstId("a/one")), StoryText.file(StoryText.firstId("b/two")))
        val read = StoryText.parse(files.values.single())
        assertEquals(listOf(narration), read.getValue(StoryText.firstId("a/one")))
        assertEquals(listOf(quote), read.getValue(StoryText.firstId("b/two")))
        // The first speaker's run only, read as Speech.labels reads a page's.
        assertEquals(listOf(man), read.getValue(Speech.labelsId(StoryText.firstId("b/two"))))
        assertNull(read[Speech.labelsId(StoryText.firstId("a/one"))])
    }

    @Test
    fun `a file's pages are found without parsing the rest and read back as a whole parse reads them`() {
        val tricky = listOf(ReadingWord("\"[{", "\"[{", "\"[{", WordKind.PUNCTUATION, null, emptyList(), listOf(Ruby("\"[{", null))))
        val narration = listOf(ReadingWord("春", "春", "はる", WordKind.WORD, 1, emptyList(), listOf(Ruby("春", "はる"))))
        val pages = mapOf("a/one" to listOf(narration, tricky), "a/\"two\"" to listOf(tricky), "a/three" to listOf(narration))
        val json = StoryText.write(pages).values.single()
        val lazy = StoryText.Pages(json)
        assertEquals(pages.keys, lazy.ids)
        val whole = StoryText.parse(json)
        for (id in pages.keys) assertEquals(whole.getValue(id), lazy[id])
        assertNull(lazy["a/four"])
    }

    @Test
    fun `a word's own sense and gloss read back as written`() {
        val words = listOf(ReadingWord("もう", "もう", "もう", WordKind.WORD, 1012480, emptyList(), listOf(Ruby("もう", null)), sense = 2, gloss = "more"))
        assertEquals(listOf(words), StoryText.parse(StoryText.write(mapOf("a/b" to listOf(words))).values.single()).getValue("a/b"))
    }

    /** The part of [text] its first use of [point] colours. */
    private fun coloured(text: String, point: String): String {
        val words = reader.words(text)
        val use = words.flatMap { it.grammar }.first { it.point.id == point }
        val span = (use.first..use.last).joinToString("") { words[it].surface }
        val last = words[use.last].surface
        return span.substring(use.from, span.length - last.length + (use.to ?: last.length))
    }

    @Test
    fun `a volitional is coloured from where the verb leaves its dictionary form`() {
        // A う verb of each ending row: the vowel that changes and the う after it (#1757).
        val godan = mapOf(
            "買おう。" to "おう", "行こう。" to "こう", "いこう。" to "こう", "泳ごう。" to "ごう", "話そう。" to "そう",
            "待とう。" to "とう", "死のう。" to "のう", "遊ぼう。" to "ぼう", "飲もう。" to "もう", "帰ろう。" to "ろう", "やろう。" to "ろう",
        )
        // A る verb adds よう to its stem; する and 来る change whole, so よう is the part to notice.
        val others = mapOf(
            "食べよう。" to "よう", "見よう。" to "よう", "しよう。" to "よう", "勉強しよう。" to "よう", "来よう。" to "よう", "こよう。" to "よう",
        )
        val wanted = godan + others
        assertEquals(wanted, wanted.mapValues { (text, _) -> coloured(text, "volitional") })
        assertEquals("ようと思う", coloured("見ようと思う。", "you-to-omou"))
    }

    @Test
    fun `the other forms split from their stem start where the word changes, and endings at the ending`() {
        val forms = mapOf(
            ("行けば" to "ba") to "けば", ("食べれば" to "ba") to "れば", ("すれば" to "ba") to "れば", ("来れば" to "ba") to "れば",
            ("高ければ" to "ba") to "ければ",
            ("行かれる。" to "passive") to "かれる", ("言われた。" to "passive") to "われた", ("される。" to "passive") to "される", ("勉強される。" to "passive") to "される",
            ("行かせる。" to "causative") to "かせる", ("食べさせる。" to "causative") to "させる", ("させる。" to "causative") to "させる",
            ("来させる。" to "causative") to "させる",
            // An ending added to a stem is the ending alone, as before.
            ("行って" to "te") to "て", ("食べて" to "te") to "て", ("行った" to "ta") to "た", ("行かない" to "nai") to "ない",
            ("行きます" to "masu") to "ます", ("行きましょう" to "mashou") to "ましょう", ("行け" to "imperative") to "け",
        )
        assertEquals(forms, forms.mapValues { (key, _) -> coloured(key.first, key.second) })
    }
}
