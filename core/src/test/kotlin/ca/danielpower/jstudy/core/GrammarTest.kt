package ca.danielpower.jstudy.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GrammarTest {
    private val reader = Reader { _, _ -> null }

    /** The grammar points in [text], by id, in order. */
    private fun points(text: String): List<String> =
        reader.words(text).flatMap { it.grammar }.map { it.point.id }.distinct()

    @Test
    fun `every point's own example sentence shows that point`() {
        val missing = Grammar.points.filter { it.inText && it.id !in points(it.example) }
        assertTrue(missing.isEmpty(), "examples without their point: " + missing.joinToString { "${it.id} ${it.example} -> ${points(it.example)}" })
    }

    @Test
    fun `points have an id, a level and some text`() {
        assertEquals(Grammar.points.size, Grammar.points.map { it.id }.toSet().size)
        for (p in Grammar.points) {
            assertTrue(p.level in 1..5, p.id)
            assertTrue(listOf(p.pattern, p.meaning, p.note, p.example, p.exampleMeaning).none { it.isBlank() }, p.id)
        }
    }

    @Test
    fun `no grammar topic mixes JLPT levels`() {
        // A reading level counts a topic only when every point in it is at that level or easier, so a
        // topic mixing N5 with N4 points gave an N5 reader no credit for the N5 ones (#732).
        val topics = Json.parseToJsonElement(File("../tools/stories/grammar.json").readText()).jsonArray.map { it.jsonObject }
        val mixed = topics.associate { t ->
            t.getValue("id").jsonPrimitive.content to t.getValue("points").jsonArray.map { grammarPoint(it.jsonPrimitive.content)?.level }.toSet()
        }.filterValues { it.size > 1 }
        assertEquals(emptyMap(), mixed)
    }

    @Test
    fun `no two grammar topics share a title and English, so Home's lesson card tells a repeated word apart`() {
        // から / まで and から (because) both begin with から: the card's "から (because, so), then Ch. 6" must say which (#1360).
        val topics = Json.parseToJsonElement(File("../tools/stories/grammar.json").readText()).jsonArray.map { it.jsonObject }
        val labels = topics.groupBy { "${it.getValue("title").jsonPrimitive.content} (${it.getValue("title_en").jsonPrimitive.content})" }
        assertEquals(emptyMap(), labels.filterValues { it.size > 1 }.mapValues { e -> e.value.map { it.getValue("id").jsonPrimitive.content } })
        val kara = topics.first { it.getValue("id").jsonPrimitive.content == "kara-because" }
        assertEquals("から (because, so)", topicLabel(GrammarTopic("kara-because", "から", kara.getValue("title_en").jsonPrimitive.content, listOf("kara-because"), "", PathStory("x", "x", "", emptyList()))))
    }

    @Test
    fun `conjugation labels map to points that exist`() {
        val missing = LABEL_POINTS.values.flatten().filter { grammarPoint(it) == null }
        assertTrue(missing.isEmpty(), "unknown points: $missing")
    }

    @Test
    fun `a conjugation label no grammar point explains is kept`() {
        fun word(text: String, lemma: String) = reader.words(text).first { it.lemma == lemma }
        assertEquals(listOf("past"), word("弦が切れちゃった。", "切れる").unexplainedConjugation())
        assertEquals(emptyList(), word("ラーメン、食べたい。", "食べる").unexplainedConjugation())
        assertEquals(emptyList(), word("毎日、練習してるじゃん。", "練習する").unexplainedConjugation())
        assertEquals(listOf("past"), word("日本に来ました。", "来る").unexplainedConjugation())
        assertEquals(emptyList(), word("写真を撮ってもいい？", "撮る").unexplainedConjugation())
    }

    @Test
    fun `a pattern covers its particles rather than explaining them one by one`() {
        assertEquals(listOf("wo", "te-wa-ikenai"), points("写真を撮ってはいけません。"))
        assertEquals(listOf("ta-koto-ga-aru"), points("行ったことがない。"))
        assertEquals(listOf("nakute-mo-ii"), points("行かなくてもいい。"))
        assertEquals(listOf("naide-kudasai"), points("行かないでください。"))
        assertEquals(listOf("tokoro-ing"), points("読んでいるところです。"))
    }

    @Test
    fun `particles are told apart by how they're used`() {
        assertEquals(listOf("kara-from"), points("駅から歩く。"))
        assertEquals(listOf("kara-because"), points("疲れたから寝る。").filter { it != "ta" })
        assertEquals(listOf("te-kara"), points("食べてから出かける。"))
        assertEquals(listOf("ga"), points("猫がいる。"))
        assertEquals(listOf("ga-but"), points("寒いが行く。"))
        assertEquals(listOf("to"), points("友達と話す。"))
        assertEquals(listOf("to-omou"), points("行くと思う。"))
        assertEquals(listOf("to-if"), points("春になると暖かくなる。").filter { it != "naru" })
    }

    @Test
    fun `te links, asks casually, and gives way to the patterns built on it`() {
        assertEquals(listOf("te", "wo"), points("朝起きて、コーヒーを飲む。"))
        assertEquals(listOf("te"), points("ゆっくり食べて。"))
        assertEquals(listOf("te"), points("安くて、うまい。"))
        assertEquals(listOf("te"), points("静かで、いい。"))
        assertEquals(listOf("te-kudasai"), points("待ってください。"))
        assertEquals(listOf("te-iru"), points("食べている。"))
    }

    @Test
    fun `guesses and suggestions are told apart from です and ます`() {
        assertEquals(listOf("deshou"), points("いいでしょ？"))
        assertEquals(listOf("wa", "deshou"), points("明日は雨でしょう。"))
        assertEquals(listOf("deshou"), points("雨だろう。"))
        assertEquals(listOf("desu"), points("雨でした。"))
        assertEquals(listOf("ni", "mashou"), points("公園に行きましょう。"))
        assertEquals(listOf("mashouka"), points("行きましょうか。"))
        assertEquals(listOf("volitional"), points("行こう。"))
    }

    @Test
    fun `purpose and change are found after the right words`() {
        assertEquals(listOf("wo", "ni-iku"), points("桜を見に行く。"))
        assertEquals(listOf("ni"), points("公園に行く。"))
        assertEquals(listOf("naru"), points("寒くなった。"))
        assertEquals(listOf("naru", "tai"), points("先生になりたい。"))
        assertEquals(listOf("no", "toki"), points("子供のとき"))
    }

    @Test
    fun `the special verbs of honorific speech are one point, but not いらっしゃいませ or ～なさい`() {
        assertEquals(listOf("to", "keigo"), points("平田と申します。"))
        assertEquals(listOf("ga", "keigo"), points("お客様がいらっしゃいました。"))
        assertEquals(listOf("keigo"), points("すぐに参ります。"))
        assertEquals(listOf("wa", "keigo"), points("平田は、今日は、おりません。"))
        assertEquals(listOf("keigo"), points("よろしくお願いいたします。"))
        assertEquals(listOf("keigo", "ka"), points("ご存知ですか。"))
        assertEquals(emptyList(), points("いらっしゃいませ！"))
        assertEquals(listOf("nasai"), points("早く寝なさい。"))
        // おる after て is the humble いる, a word of 敬語's, not the ending ～ている (#1159).
        assertEquals(listOf("te", "keigo"), points("お待ちしております。"))
    }

    @Test
    fun `casual endings are grammar points`() {
        assertEquals(listOf("na-final"), points("大きいな。"))
        assertEquals(listOf("kana"), points("行くかな。"))
        assertEquals(listOf("jan"), points("いいじゃん。"))
        assertEquals(listOf("desu", "kke"), points("何だっけ？"))
        assertEquals(listOf("tte"), points("それって何？"))
        assertEquals(listOf("no-question"), points("行くの？"))
        assertEquals(listOf("mon"), points("眠いもん。"))
        assertEquals(listOf("volitional", "zo-ze"), points("行こうぜ。"))
    }

    @Test
    fun `an adverb's く is its own point, but not in くて, くない or くなる`() {
        assertEquals(listOf("ku-adverb"), points("遅く起きる。"))
        assertEquals(listOf("te"), points("安くて、うまい。"))
        assertEquals(listOf("nai"), points("高くない。"))
        assertEquals(listOf("naru"), points("寒くなる。"))
        assertEquals(listOf("imperative"), points("行け！"))
        assertEquals(listOf("te-kudasai"), points("待ってください。"))
    }

    @Test
    fun `spoken contractions keep their point`() {
        assertEquals(listOf("te-iru"), points("読んでた。"))
        assertEquals(listOf("te-shimau", "no-question"), points("帰っちゃうの？"))
        assertEquals(listOf("kamoshirenai"), points("雨かも。"))
        assertEquals(listOf("nakereba"), points("行かなきゃいけない。"))
        assertEquals(listOf("nakereba"), points("もう行かなきゃ。"))
        assertEquals(listOf("ga", "n-desu"), points("これがいいんじゃない？"))
    }

    @Test
    fun `after a noun, 後で is ato-de, and だって and 何て are tte`() {
        assertEquals(listOf("no", "ato-de", "wo", "ta"), points("仕事の後で、ラーメンを食べた。"))
        assertEquals(listOf("ga", "tte"), points("ユキが好きだって。"))
        // 何て言う is the casual なんて言う: the て quotes.
        assertEquals(listOf("ni", "tte", "ba"), points("母に、何て言えばいい？"))
        // 後で is one tap, read あとで.
        assertEquals(listOf("あとで"), reader.words("仕事の後で").filter { it.surface == "後で" }.map { it.reading })
    }

    @Test
    fun `くる and いく after a て form are te-kuru and te-iku`() {
        for (text in listOf("家に帰ってくる。", "ちょっと行ってくる。", "母が電話してくる。", "マルが走ってきた。")) {
            assertTrue("te-kuru" in points(text), "$text: ${points(text)}")
        }
        for (text in listOf("カメラを持っていこう。", "カメラ、持っていく。", "飲み物を買っていこう。")) {
            assertTrue("te-iku" in points(text), "$text: ${points(text)}")
        }
        // A change coming up to now, or going on from now: ～くなる, then the direction.
        assertEquals(listOf("naru", "te-kuru"), points("暑くなってきた。").filter { it != "ta" })
        assertEquals(listOf("ga", "naru", "te-kuru"), points("雨が弱くなってきた。").filter { it != "ta" })
        assertEquals(listOf("naru", "te-iku"), points("暗くなっていく。"))
    }

    @Test
    fun `くる and いく after a て form say only what their lesson teaches, toward here or away`() {
        // A beginner reads the pane before the lesson's More, which has the rest (#2118).
        val kuru = Grammar.points.single { it.id == "te-kuru" }
        val iku = Grammar.points.single { it.id == "te-iku" }
        assertEquals("(do and) come; toward you, or toward here and now", kuru.meaning)
        assertEquals("(do and) go; away from you, or on from now", iku.meaning)
        for (p in listOf(kuru, iku)) {
            for (untaught in listOf("start to", "go on", "continu")) assertTrue(untaught !in p.meaning + " " + p.note, "${p.id}: $untaught")
        }
    }

    @Test
    fun `～たらいいな is a wish, and どうしたらいい still asks what to do`() {
        assertEquals(listOf("ga", "tara-ii"), points("暖かい季節が、早く来たらいいな。").filter { it != "ku-adverb" })
        assertTrue("tara-ii" in points("勝ったらいいね。"))
        // Without な or ね, ～たらいい is "should", which the たら lesson doesn't call a wish.
        assertEquals(listOf("tara"), points("どうしたらいい？").filter { it == "tara" || it == "tara-ii" })
        val wish = reader.words("早く来たらいいな。").single { it.lemma == "来る" }.grammar.map { it.point }
        assertEquals(listOf("I hope; it'd be nice if"), wish.map { it.meaning })
    }

    @Test
    fun `と after a plain verb is when or if, after a noun or a quote it isn't`() {
        for (text in listOf("この橋を渡ると、村です。", "山に登ると、村が見える。", "夏になると、川で泳いだ。", "ボタンを押すと、ベッドが動く。", "暗くなると、危ない。")) {
            assertTrue("to-if" in points(text), "$text: ${points(text)}")
        }
        assertTrue("to-if" !in points("友だちと話した。"))
        assertTrue("to" in points("友だちと話した。"))
        assertTrue("to-if" !in points("「行く」と思う。"))
        assertTrue("to-omou" in points("「行く」と思う。"))
    }

    @Test
    fun `a conditional after another point keeps its own point`() {
        assertEquals(listOf("potential", "tara"), points("出られたら、うれしい。"))
        assertEquals(listOf("potential", "nakereba"), points("出られなきゃ。"))
    }

    @Test
    fun `ば on a verb or adjective is if, but なければ is must`() {
        assertEquals(listOf("ba"), points("どうすればいい？"))
        assertEquals(listOf("ni", "ba"), points("教習所に行けばいい。"))
        assertEquals(listOf("ba"), points("練習すれば、できる。"))
        assertEquals(listOf("ba"), points("安ければ、買う。"))
        assertEquals(listOf("ba"), points("良ければ、どうぞ。"))
        // A word of its own: すればいい is one tap.
        assertEquals(listOf("すればいい"), reader.words("もっとバイトすればいい。").filter { "ba" in it.grammar.map { g -> g.point.id } }.map { it.surface })
        assertEquals(listOf("nakereba"), points("行かなければいけない。"))
    }

    @Test
    fun `ても is even if, but ～てもいい and ～なくてもいい keep their own points`() {
        assertEquals(listOf("te-mo", "desu"), points("失敗しても、大丈夫です。"))
        assertEquals(listOf("te-mo"), points("高くても、買う。"))
        assertEquals(listOf("te-mo", "nai"), points("読んでも、わからない。"))
        assertEquals(listOf("te-mo-ii"), points("行ってもいい？"))
        assertEquals(listOf("nakute-mo-ii"), points("行かなくてもいい。"))
        // The polite よろしい asks permission too, not "even if" (#1168).
        val polite = points("お名前を、伺ってもよろしいでしょうか。")
        assertTrue("te-mo-ii" in polite && "te-mo" !in polite, polite.toString())
    }

    @Test
    fun `～ていい and ～なくていい drop the も of ～てもいい and ～なくてもいい, after a verb only`() {
        assertEquals(listOf("te-mo-ii", "yo"), points("寝ていいよ。"))
        assertEquals(listOf("te-mo-ii"), points("音、大きくしていい？").filter { it != "ku-adverb" })
        assertEquals(listOf("nakute-mo-ii", "yo"), points("急がなくていいよ。"))
        assertEquals(listOf("wo", "nakute-mo-ii"), points("電車を待たなくていいでしょ。"))
        // An adjective's くて before いい isn't permission, nor is よかった, "glad".
        assertEquals(listOf("te"), points("高くていい。"))
        assertEquals(listOf("te", "ta"), points("来てよかった。"))
    }

    @Test
    fun `look-alikes of ～て, ～んだ and で are told apart`() {
        // 部屋でまた: the particle, not だ's ～て (#1590).
        assertEquals(listOf("te", "de", "wo", "ta"), points("帰って、部屋でまたベースを弾いた。"))
        assertEquals(listOf("te"), points("元気でね。").filter { it == "te" })
        // 安いのでいい: the cheap one is fine, not ～んだ; でいい is でもいい without its も.
        assertEquals(listOf("no-nominal", "te-mo-ii", "yo"), points("安いのでいいよ。"))
        assertEquals(listOf("te-mo-ii"), points("これでいい。"))
        assertEquals(listOf("te-mo-ii", "yo"), points("ゆっくりでいいよ。"))
        // ～てます is ～ています.
        assertEquals(listOf("te-iru"), points("知ってます。"))
        // でもない: "isn't … either".
        assertEquals(listOf("no", "janai"), points("動画の声でもない。"))
    }

    @Test
    fun `ようになる is coming to, ようにする is making a point of, but ようだ stays seems`() {
        assertEquals(listOf("ni", "mo", "you-ni-naru"), points("右にも曲がれるようになった！"))
        assertEquals(listOf("you-ni-suru", "volitional"), points("毎日、少し運転するようにしよう。"))
        assertEquals(listOf("nai", "you-ni-suru", "te-iru"), points("忘れないようにしてる。"))
        assertEquals(listOf("you-ni-suru"), points("乗るようにする。"))
        assertEquals(listOf("nai", "you"), points("来ないようだ。"))
    }

    @Test
    fun `てほしい after a verb is wanting someone to, but ほしい after a thing is the word`() {
        assertEquals(listOf("ni", "te-hoshii"), points("みんなに来てほしい。"))
        assertEquals(listOf("mo", "te-hoshii"), points("何もしてほしくない。"))
        assertEquals(listOf("ga"), points("ケーキがほしい。"))
        // One tap each: the verb and its ほしい.
        assertEquals(listOf("来てほしい"), reader.words("みんなに来てほしい。").filter { "te-hoshii" in it.grammar.map { g -> g.point.id } }.map { it.surface })
        assertEquals(listOf("してほしくない"), reader.words("何もしてほしくない。").filter { "te-hoshii" in it.grammar.map { g -> g.point.id } }.map { it.surface })
    }

    @Test
    fun `られる on a る verb is can, on a う verb it's the passive`() {
        assertEquals(listOf("potential"), points("食べられる？"))
        assertEquals(listOf("potential"), points("食べれる？"))
        assertEquals(listOf("ni", "passive"), points("先生に呼ばれた。"))
        assertEquals(listOf("causative", "passive"), points("食べさせられた。"))
    }

    @Test
    fun `な before a noun, explaining の, and と after a noun`() {
        assertEquals(listOf("na", "desu", "ne"), points("きれいな部屋だね。"))
        assertEquals(listOf("na", "n-desu"), points("そうなんだ。"))
        assertEquals(listOf("ta", "n-desu", "kana"), points("忘れたのかな。"))
        assertEquals(listOf("no-nominal", "ga"), points("行くのが好き。"))
        assertEquals(listOf("to"), points("友達といる。"))
        assertEquals(listOf("to-quote"), points("「うん」と言った。").filter { it == "to-quote" })
    }

    @Test
    fun `had better follows a verb, and after a noun it's a comparison`() {
        assertEquals(listOf("ta", "hou-ga-ii"), points("寝たほうがいい。"))
        assertEquals(listOf("nai", "hou-ga-ii"), points("行かないほうがいい。"))
        assertEquals(listOf("ta", "hou-ga-ii"), points("休んだほうがいい。"))
        assertEquals(listOf("no", "hou-ga"), points("『雪』のほうがいい。"))
        assertEquals(listOf("na", "hou-ga"), points("静かなほうがいい。"))
    }

    @Test
    fun `before needs a verb in front of it`() {
        assertEquals(listOf("mae-ni"), points("寝る前に"))
        assertEquals(listOf("no"), points("駅の前に").filter { it != "ni" })
    }

    @Test
    fun `a pattern spans the words it's made of`() {
        val words = reader.words("ここで遊んじゃいけない。")
        val uses = words.flatMap { it.grammar }.filter { it.point.id == "te-wa-ikenai" }.distinct()
        assertEquals(1, uses.size)
        val use = uses[0]
        assertEquals("じゃいけない", words.subList(use.first, use.last + 1).joinToString("") { it.surface })
    }

    @Test
    fun `patterns inside a conjugated word are found too`() {
        val w = reader.words("飲んでしまった").single()
        assertEquals(listOf("te-shimau"), w.grammar.map { it.point.id })
        assertEquals(0, w.grammar[0].first)
        assertEquals(0, w.grammar[0].last)
    }
}
