package ca.danielpower.jstudy.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KanaPreviewTest {
    private val day = 20_000L
    private val noon = day * 86_400_000L + 12 * 3_600_000L

    private fun word(vararg ruby: Pair<String, String?>, kind: WordKind = WordKind.WORD) =
        ReadingWord(ruby.joinToString("") { it.first }, "", "", kind, null, emptyList(), ruby.map { Ruby(it.first, it.second) })

    private val period = word("。" to null, kind = WordKind.PUNCTUATION)

    // 日本だ。ついに、日本だ！ as the reader splits it.
    private val chapter = listOf(
        listOf(word("日本" to "にほん"), word("だ" to null, kind = WordKind.GRAMMAR), period),
        listOf(word("ついに" to null), word("日本" to "にほん"), word("だ" to null, kind = WordKind.GRAMMAR), period),
    )

    private fun state(progress: Map<String, KanaProgress> = emptyMap()) = KanaState(KanaKnown.NONE, progress)

    private fun started(vararg kana: String) = kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day) }

    @Test
    fun `a chapter with no kana you haven't practised has no preview`() {
        val all = started("に", "ほ", "ん", "だ", "つ", "い")
        assertEquals(emptyList(), KanaPreview.pick(chapter, state(all).unread))
        assertEquals(emptyList(), KanaPreview.pick(chapter, KanaState(KanaKnown.BOTH, emptyMap()).unread))
    }

    @Test
    fun `it previews the first four in the order the chapter needs them, each in its word`() {
        val picked = KanaPreview.pick(chapter, state().unread)
        assertEquals(listOf("に", "ほ", "ん", "だ"), picked.map { it.kana })
        assertEquals(PreviewKana("に", "日本", "にほん"), picked.first())
        assertEquals("日本だ", picked.last().word)
        // With some practised, the rest move up.
        assertEquals(listOf("だ", "つ", "い"), KanaPreview.pick(chapter, state(started("に", "ほ", "ん")).unread).map { it.kana })
    }

    @Test
    fun `a kana met only as a word of its own is shown in the short phrase it's in, with its sentence`() {
        // Arrival 1: だ is only ever だ.
        val da = KanaPreview.pick(chapter, state(started("に", "ほ", "ん")).unread).first()
        assertEquals(PreviewKana("だ", "日本だ", "にほんだ", sound = "nihon da", sentence = 0), da)
        assertEquals("in 日本だ (にほんだ, nihon da), “It's Japan”", KanaCourse.exampleLine("だ", da.word, da.reading, "It's Japan", da.sound!!))
        // The sentence counts across paragraphs, and with nothing before it, the word after it does.
        val later = listOf(
            listOf(word("ついに" to null), period),
            listOf(word("を" to null, kind = WordKind.GRAMMAR), word("見" to "み"), period),
        )
        assertEquals(PreviewKana("を", "を見", "をみ", sound = "o mi", sentence = 1), KanaPreview.phrase("を", later))
        // A particle は is said wa.
        val wa = listOf(listOf(word("私" to "わたし"), particle("は"), period))
        assertEquals("watashi wa", KanaPreview.phrase("は", wa)?.sound)
        // A word with more than the kana in it comes first, wherever it is.
        val tada = chapter + listOf(listOf(word("ただ" to null), period))
        assertEquals("ただ", KanaPreview.pick(tada, state().unread, own = listOf("だ")).first().word)
    }

    private fun particle(kana: String) = ReadingWord(kana, kana, kana, WordKind.GRAMMAR, null, emptyList(), listOf(Ruby(kana, null)), particles = listOf(0))

    @Test
    fun `a particle said otherwise than its kana says so, and one said the same doesn't`() {
        val wa = KanaPreview.phrase("は", listOf(listOf(word("私" to "わたし"), particle("は"), period)))!!
        assertEquals("wa", wa.said)
        assertEquals("は is ha; as a particle it's said wa", KanaPreview.saidLine(wa))
        val e = KanaPreview.phrase("へ", listOf(listOf(word("日本" to "にほん"), particle("へ"), period)))!!
        assertEquals("へ is he; as a particle it's said e", KanaPreview.saidLine(e))
        // を is always said o.
        assertNull(KanaPreview.phrase("を", listOf(listOf(word("本" to "ほん"), particle("を"), period)))!!.said)
    }

    @Test
    fun `a phrase that's only a little of a long sentence takes the gloss of the word beside it, not the sentence's English`() {
        val i = ReadingWord("私", "私", "わたし", WordKind.WORD, 42L, emptyList(), listOf(Ruby("私", "わたし")))
        // 私は明日駅に行きます。: "I'm going to the station tomorrow" isn't what 私は means.
        val long = listOf(listOf(i, particle("は"), word("明日" to "あした"), word("駅" to "えき"), particle("に"), word("行きます" to null), period))
        val p = KanaPreview.phrase("は", long)!!
        assertNull(p.sentence)
        assertEquals(42L, p.wordId)
        // 私は。 is all phrase, so its English fits.
        assertEquals(0, KanaPreview.phrase("は", listOf(listOf(i, particle("は"), period)))!!.sentence)
    }

    @Test
    fun `a preview's meaning fits exactly the Japanese shown, never a changed form's or a whole line's`() {
        // Arrival 7: わからない isn't "to understand"; it leads with what it means, then its dictionary form.
        val wakaranai = ReadingWord("わからない", "わかる", "わからない", WordKind.WORD, 1L, listOf("negative"), listOf(Ruby("わからない", null)))
        val ra = KanaPreview.pick(listOf(listOf(wakaranai, period)), state().unread, own = listOf("ら")).single()
        assertEquals("わかる", ra.base)
        assertEquals(1L, ra.wordId)
        assertTrue(ra.negative)
        assertEquals("don't understand", KanaPreview.negate("to understand"))
        assertEquals("in わからない (wakaranai), “don't understand”, from わかる", line(ra, KanaPreview.negate("to understand")))
        // A dictionary form in kanji gives its reading, as the app fills it from the dictionary.
        val konai = ReadingWord("来ない", "来る", "こない", WordKind.WORD, 2L, listOf("negative"), listOf(Ruby("来", "こ"), Ruby("ない", null)))
        val ko = KanaPreview.pick(listOf(listOf(konai, period)), state().unread, own = listOf("こ")).single()
        assertEquals("in 来ない (こない, konai), “don't come”, from 来る (くる)", line(ko.copy(baseReading = "くる"), KanaPreview.negate("to come")))
        // An adjective's negative isn't "don't".
        assertEquals("not expensive", KanaPreview.negate("expensive"))
        // A brief meaning's first gloss alone is turned: a list of "don't"s reads badly.
        assertEquals("don't understand", KanaPreview.negate("to understand; to comprehend; to grasp"))
        // And so does a word coming up in a later chapter.
        assertEquals("For わからない (wakaranai, “don't understand”, from わかる), in the next chapter", KanaPreview.laterLine(ra.copy(ahead = 1), "don't understand"))

        // Any other changed form names its dictionary form before the meaning, which is that form's.
        val tabetai = ReadingWord("食べたい", "食べる", "たべたい", WordKind.WORD, 7L, listOf("want to"), listOf(Ruby("食", "た"), Ruby("べたい", null)))
        val be = KanaPreview.pick(listOf(listOf(tabetai, period)), state().unread, own = listOf("べ")).single()
        assertFalse(be.negative)
        assertEquals("in 食べたい (たべたい, tabetai), from 食べる (たべる), “to eat”", line(be.copy(baseReading = "たべる"), "to eat"))
        // A negative with more on it (didn't, must) isn't turned: "don't" would be wrong.
        val nakatta = ReadingWord("来なかった", "来る", "こなかった", WordKind.WORD, 2L, listOf("negative", "past"), listOf(Ruby("来", "こ"), Ruby("なかった", null)))
        assertFalse(KanaPreview.pick(listOf(listOf(nakatta, period)), state().unread, own = listOf("か")).single().negative)

        // Ramen Night 1: 食券を買った。 isn't what 食券を means; 食券 is "meal ticket".
        val shokken = ReadingWord("食券", "食券", "しょっけん", WordKind.WORD, 3L, emptyList(), listOf(Ruby("食券", "しょっけん")))
        val katta = ReadingWord("買った", "買う", "かった", WordKind.WORD, 4L, listOf("past"), listOf(Ruby("買", "か"), Ruby("った", null)))
        val wo = KanaPreview.pick(listOf(listOf(shokken, particle("を"), katta, period)), state().unread, own = listOf("を")).single()
        assertNull(wo.sentence)
        assertEquals(3L, wo.wordId)
        assertEquals("in 食券を (しょっけんを, shokken o), 食券 is “meal ticket”", line(wo, "meal ticket"))

        // Arrival 3: 人が多い！ isn't what 人が means either.
        val hito = ReadingWord("人", "人", "ひと", WordKind.WORD, 5L, emptyList(), listOf(Ruby("人", "ひと")))
        val ooi = ReadingWord("多い", "多い", "おおい", WordKind.WORD, 6L, emptyList(), listOf(Ruby("多", "おお"), Ruby("い", null)))
        val ga = KanaPreview.pick(listOf(listOf(hito, particle("が"), ooi, period)), state().unread, own = listOf("が")).single()
        assertNull(ga.sentence)
        assertEquals("in 人が (ひとが, hito ga), 人 is “person”", line(ga, "person"))

        // A phrase that's its whole sentence keeps the sentence's English, as itself.
        val da = KanaPreview.pick(chapter, state().unread, own = listOf("だ")).single()
        assertEquals(0, da.sentence)
        assertNull(da.meaningOf)
        // A plain word's meaning is its own.
        assertNull(KanaPreview.pick(chapter, state().unread, own = listOf("に")).single().meaningOf)
    }

    private fun line(p: PreviewKana, meaning: String) = KanaCourse.exampleLine(p.kana, p.word, p.reading, meaning, p.sound ?: Romaji.of(p.reading), p.meaningOf, p.meaningFrom)

    @Test
    fun `a preview's meaning is short, one gloss beside a dictionary form, and a gloss never splits`() {
        // A no-break space reads as a space here, so a plain one left in a gloss shows up.
        fun nb(s: String) = s.replace('_', '\u00A0')
        fun shown(p: PreviewKana, vararg glosses: String) = line(p, KanaPreview.meaning(p, glosses.toList()))
        // Yuki's Song, The Band and Kenta's First Job, which ran to four and five lines on a small phone.
        assertEquals(
            nb("in 見ててあげて (みててあげて, miteteagete), from 見る (みる), “to_see”"),
            shown(PreviewKana("げ", "見ててあげて", "みててあげて", base = "見る", baseReading = "みる", changed = true), "to see", "to look", "to watch"),
        )
        assertEquals(
            nb("in 送らなきゃ (おくらなきゃ, okuranakya), from 送る (おくる), “to_send”"),
            shown(PreviewKana("きゃ", "送らなきゃ", "おくらなきゃ", base = "送る", baseReading = "おくる", changed = true), "to send", "to dispatch"),
        )
        assertEquals(
            nb("in 入っちゃ (はいっちゃ, haiccha), from 入る (はいる), “to_enter”"),
            shown(PreviewKana("ちゃ", "入っちゃ", "はいっちゃ", sound = "haiccha", base = "入る", baseReading = "はいる", changed = true), "to enter", "to come in"),
        )
        // A negative's one gloss holds together too.
        val negative = PreviewKana("ら", "わからない", "わからない", base = "わかる", changed = true, negative = true)
        assertEquals(nb("don't_understand"), KanaPreview.meaning(negative, listOf("to understand", "to grasp")))
        // Elsewhere, two glosses at most, each whole, with a break only between them.
        val plain = PreviewKana("み", "見る", "みる")
        assertEquals(nb("to_see; to_look"), KanaPreview.meaning(plain, listOf("to see", "to look", "to watch")))
        // 食券 beside を is no dictionary form: it keeps two.
        assertEquals(nb("meal_ticket; food_coupon"), KanaPreview.meaning(plain.copy(base = "食券"), listOf("meal ticket", "food coupon")))
        // The first stays even past the room, alone; one too long for a card still gives way to the shortest.
        assertEquals(nb("best_regards; pleased"), KanaPreview.meaning(plain, listOf("best regards", "pleased")))
        assertEquals(nb("live_music_club"), KanaPreview.meaning(plain, listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club")))
        // Up to 16 characters holds together, to fit the column at a large font size; longer may wrap between its words.
        assertEquals(nb("to_come_to_visit"), KanaPreview.meaning(plain, listOf("to come to visit")))
        assertEquals("please remember me", KanaPreview.meaning(plain, listOf("please remember me", "please treat me well")))
        assertEquals("", KanaPreview.meaning(negative, emptyList()))
        // A card keeps its three.
        assertEquals("to see; to look; to watch", Gloss.brief(listOf("to see", "to look", "to watch")))
    }

    @Test
    fun `よろしく on meeting Yuki means what Alex's line does, not best regards`() {
        // Arrival, Yuki: 「ユキだよ。よろしくね。」「よろしく！」
        val quote = { mark: String -> word(mark to null, kind = WordKind.PUNCTUATION) }
        val yoroshiku = ReadingWord("よろしく", "よろしく", "よろしく", WordKind.WORD, 1L, emptyList(), listOf(Ruby("よろしく", null)))
        val yuki = listOf(
            listOf(
                quote("「"), word("ユキ" to null, kind = WordKind.NAME), word("だよ" to null, kind = WordKind.GRAMMAR), period,
                yoroshiku, word("ね" to null, kind = WordKind.GRAMMAR), period, quote("」"),
                quote("「"), yoroshiku, quote("！」"),
            ),
        )
        // よろしく is an expression in JMdict, as the app tells it.
        val ro = KanaPreview.pick(yuki, state().unread, own = listOf("ろ"), setPhrase = { it.wordId == 1L }).single()
        assertEquals(1, ro.sentence)
        assertNull(ro.meaningOf)
        assertEquals("in よろしく (yoroshiku), “Nice to meet you!”", line(ro, KanaPreview.lineMeaning("\"Nice to meet you!\"")))
        assertEquals("It's Japan", KanaPreview.lineMeaning("It's Japan."))
        // Any other word keeps its own meaning, though a line is only that word: 食べたい！ may answer "Yes!".
        val tabetai = ReadingWord("食べたい", "食べる", "たべたい", WordKind.WORD, 7L, listOf("want to"), listOf(Ruby("食", "た"), Ruby("べたい", null)))
        assertNull(KanaPreview.pick(listOf(listOf(tabetai, quote("！"))), state().unread, own = listOf("べ"), setPhrase = { it.wordId == 1L }).single().sentence)
    }

    @Test
    fun `a phrase's romaji runs a small っ into the next word`() {
        // Kenta's First Job: 入っちゃ is haiccha, as the app writes あっち acchi, not hai' cha.
        val hai = ReadingWord("入っ", "入る", "はいっ", WordKind.WORD, 8L, emptyList(), listOf(Ruby("入", "はい"), Ruby("っ", null)))
        val cha = word("ちゃ" to null, kind = WordKind.GRAMMAR)
        val p = KanaPreview.phrase("ちゃ", listOf(listOf(hai, cha, word("だめ" to null), period)))!!
        assertEquals("haiccha", p.sound)
        assertEquals("入る", p.base)
    }

    @Test
    fun `a word or name with the kana comes before a grammar piece with it`() {
        // Yuki's Song: すぎだ (a grammar piece, no meaning) came before a word with ぎ.
        val sugida = ReadingWord("すぎだ", "すぎる", "すぎだ", WordKind.GRAMMAR, null, emptyList(), listOf(Ruby("すぎ", null), Ruby("だ", null)))
        val kagi = ReadingWord("かぎ", "かぎ", "かぎ", WordKind.WORD, 9L, emptyList(), listOf(Ruby("かぎ", null)))
        assertEquals("かぎ", KanaPreview.pick(listOf(listOf(sugida, period), listOf(kagi, period)), state().unread, own = listOf("ぎ")).single().word)
        // With no word, the grammar piece still shows the kana, meaning what its point does.
        val sugi = Grammar.points.first { it.id == "sugiru" }
        val withPoint = sugida.copy(grammar = listOf(GrammarUse(sugi, 0, 0)))
        val gi = KanaPreview.pick(listOf(listOf(withPoint, period)), state().unread, own = listOf("ぎ")).single()
        assertEquals("すぎだ", gi.word)
        assertEquals("too much", gi.grammar)
    }

    @Test
    fun `a kana listed ahead of the text that needs it is shown in the word coming up`() {
        val alex = word("アレックス" to null, kind = WordKind.NAME)
        val picked = KanaPreview.pick(chapter, state().unread, own = listOf("ア", "レ", "だ")) { kana -> (alex to 2).takeIf { kana in "アレックス" } }
        // Only the kana it introduces: に, ほ and ん, met here but scheduled earlier, aren't shown.
        assertEquals(listOf("ア", "レ", "だ"), picked.map { it.kana })
        assertEquals(PreviewKana("ア", "アレックス", "アレックス", ahead = 2), picked.first())
        // だ is in this chapter, so it's shown here, in its phrase.
        assertEquals("日本だ", picked[2].word)
        // One practised already is left out.
        assertEquals(listOf("レ", "だ"), KanaPreview.pick(chapter, state(started("ア")).unread, own = listOf("ア", "レ", "だ")).map { it.kana })
    }

    @Test
    fun `the preview puts this chapter's kana first and names a later word once, over its own kana`() {
        val alex = word("アレックス" to null, kind = WordKind.NAME)
        val picked = KanaPreview.pick(chapter, state().unread, own = listOf("ア", "レ", "だ")) { kana -> (alex to 1).takeIf { kana in "アレックス" } }
        val (here, later) = KanaPreview.groups(picked)
        assertEquals(listOf("だ"), here.map { it.kana })
        assertEquals(listOf(listOf("ア", "レ")), later.map { group -> group.map { it.kana } })
        // The name in English with its romaji, or just the romaji without one; a word's reading leads when it's in kanji.
        // How far on it is: the next chapter, or two on.
        assertEquals("For アレックス (arekkusu, Alex), in the next chapter", KanaPreview.laterLine(later.single().first(), "Alex"))
        assertEquals("For アレックス (arekkusu), in the next chapter", KanaPreview.laterLine(later.single().first(), ""))
        assertEquals("For 電車 (でんしゃ, densha, train), in 2 chapters", KanaPreview.laterLine(PreviewKana("で", "電車", "でんしゃ", ahead = 2), "train"))
        // A chapter whose text uses them all has nothing coming up.
        assertEquals(emptyList(), KanaPreview.groups(KanaPreview.pick(chapter, state().unread, own = listOf("に", "ほ"))).second)
    }

    @Test
    fun `Arrival ch 2's ア is shown in アレックス, the word it's listed ahead for, not a word of its own text`() {
        // As kana.json has it, and ch 2 (Narita) as the reader splits it: no katakana at all.
        val schedule = StoryKana.parse("""{"arrival/narita": ["ア", "レ", "ク", "ス"], "arrival/tokyo": ["は", "ユ", "キ", "コ"]}""")
        val narita = listOf(listOf(word("来" to "き"), word("た" to null, kind = WordKind.GRAMMAR), period))
        // The chapters after it, nearest first: ビル in ch 4, then アレックス in ch 9 (The house).
        val after = listOf(
            listOf(listOf(word("ビル" to null))),
            listOf(listOf(word("アレックス" to null, kind = WordKind.NAME), word("は" to null, kind = WordKind.GRAMMAR))),
        )
        val known = state(started("き", "た"))
        val picked = KanaPreview.pick(narita, known.unread, schedule["arrival/narita"]) { kana -> after.withIndex().firstNotNullOfOrNull { (i, text) -> KanaPreview.wordWith(kana, text)?.let { it to i + 1 } } }
        assertEquals(listOf("ア", "レ", "ク", "ス"), picked.map { it.kana })
        assertEquals(PreviewKana("ア", "アレックス", "アレックス", ahead = 2), picked.first())
        assertEquals(setOf("アレックス"), picked.map { it.word }.toSet())
        assertEquals("in アレックス (arekkusu)", KanaCourse.exampleLine("ア", picked.first().word, picked.first().reading, ""))
    }

    @Test
    fun `a kana missed in its preview stays new, in romaji, and comes back if the chapter is opened again`() {
        val before = state()
        val picked = KanaPreview.pick(chapter, before.unread)
        val session = KanaSession(before, day, noon, picked.mapNotNull { KanaCourse.unit(it.kana) }, random = Random(1), preview = true)
        val asked = ArrayList<String>()
        while (true) {
            val q = session.next() ?: break
            asked += q.unit.text
            // に missed, the rest right.
            session.answer(q, if (q.unit.text == "に") q.options.first { it != q.answer } else q.answer, 1000, noon)
        }
        // Asked once each: a miss isn't asked again until it's right.
        assertEquals(listOf("に", "ほ", "ん", "だ"), asked)
        val after = state(session.practised.associateWith { session.progress(it) })
        assertEquals(KanaStage.NEW, after.stage("に"))
        assertEquals(KanaStage.LEARNING, after.stage("ほ"))
        assertNotNull(romajiPieces(word("に" to null), after.unread))
        assertNull(romajiPieces(word("ほ" to null), after.unread))
        assertEquals("に", KanaPreview.pick(chapter, after.unread).first().kana)
    }

    @Test
    fun `a fresh learner opening Arrival 2 still gets the kana listed ahead for it, ア first`() {
        // Arrival 1 (日本だ。ついに、日本だ！) finished, nothing practised; Narita's text has no katakana, but kana.json lists ア レ ク ス for it.
        val narita = listOf(listOf(word("来" to "き"), word("た" to null, kind = WordKind.GRAMMAR), period))
        val alex = word("アレックス" to null, kind = WordKind.NAME)
        val picked = KanaPreview.pick(
            narita,
            state().unread,
            own = listOf("ア", "レ", "ク", "ス"),
            seen = KanaPreview.kanaIn(chapter).toSet(),
        ) { kana -> (alex to 1).takeIf { kana in "アレックス" } }
        assertEquals("ア", picked.first().kana)
        assertEquals(listOf("ア", "レ", "ク", "ス"), picked.map { it.kana })
    }

    @Test
    fun `a re-read of a finished chapter has no preview`() {
        assertEquals(emptyList(), KanaPreview.pick(chapter, state().unread, own = listOf("に", "ほ"), reread = true))
    }

    @Test
    fun `only the kana the chapter introduces are shown, not ones skipped earlier`() {
        // Narita introduces ア レ ク ス; ほ, from Arrival 1's preview, was skipped, and Narita's text uses it too.
        val narita = chapter + listOf(listOf(word("アレックス" to null, kind = WordKind.NAME)))
        val picked = KanaPreview.pick(narita, state().unread, own = listOf("ア", "レ", "ク", "ス"))
        assertEquals(listOf("ア", "レ", "ク", "ス"), picked.map { it.kana })
        // A chapter that introduces none has no preview, whatever it uses you haven't practised.
        assertEquals(emptyList(), KanaPreview.pick(chapter, state().unread, own = emptyList()))
    }

    @Test
    fun `a kana seen in a chapter you've finished isn't previewed, though it's never been practised`() {
        val read = KanaPreview.kanaIn(listOf(listOf(word("日本" to "にほん"), period)))
        assertEquals(listOf("に", "ほ", "ん"), read)
        assertEquals(listOf("だ"), KanaPreview.pick(chapter, state().unread, own = listOf("に", "ほ", "ん", "だ"), seen = read.toSet()).map { it.kana })
        // With no schedule, the same goes for the chapter's own text.
        assertEquals(listOf("だ", "つ", "い"), KanaPreview.pick(chapter, state().unread, seen = read.toSet()).map { it.kana })
    }

    @Test
    fun `a previewed kana counts as started, so its romaji goes and the course doesn't teach it again`() {
        val before = state()
        val picked = KanaPreview.pick(chapter, before.unread).take(1)
        val session = KanaSession(before, day, noon, picked.mapNotNull { KanaCourse.unit(it.kana) }, random = Random(1), preview = true)
        var asked = 0
        while (true) {
            val q = session.next() ?: break
            session.answer(q, q.answer, 1000, noon)
            asked++
        }
        // One quick check, and no checks of kana met before.
        assertEquals(1, asked)
        val after = state(session.practised.associateWith { session.progress(it) })
        assertEquals(KanaStage.LEARNING, after.stage("に"))
        assertNotNull(romajiPieces(word("に" to null), before.unread))
        assertNull(romajiPieces(word("に" to null), after.unread))
        assertEquals(listOf("あ", "い", "う", "え", "お"), after.nextSet())
        // At the n row, the course brings in the rest of it, not に again.
        val rows = KanaCourse.sets.take(4).flatMap { it.kana }.toTypedArray()
        assertEquals(listOf("な", "ぬ", "ね", "の"), state(after.progress + started(*rows)).nextSet())
    }

    @Test
    fun `the first ゛ and the first katakana open their preview with a lesson`() {
        // Before Arrival 1, だ is the first voiced kana a Neither learner meets.
        assertEquals(listOf(KanaLesson.DAKUTEN), state().previewLessons(listOf("だ")))
        // Once one has been practised, in either script, ゛ needs no lesson; ガ is カ with it.
        assertEquals(listOf(KanaLesson.KATAKANA), state(started("だ")).previewLessons(listOf("ガ", "ア")))
        assertEquals(emptyList(), state(started("だ", "ア")).previewLessons(listOf("ガ", "レ")))
        // Both at once: ゛ first, as the course has it.
        assertEquals(listOf(KanaLesson.DAKUTEN, KanaLesson.KATAKANA), state().previewLessons(listOf("ビ", "ル")))
        // Nothing for a script you read at setup.
        assertEquals(emptyList(), KanaState(KanaKnown.BOTH, emptyMap()).previewLessons(listOf("だ", "ア")))
        assertEquals(emptyList(), state().previewLessons(listOf("れ", "っ")))
    }

    @Test
    fun `a kana lesson a preview showed doesn't show again before its set`() {
        // Day 7 of #1118: だ met in a chapter's preview on a day no set started, so ゛'s set would still have its lesson.
        val previewed = mapOf("だ" to KanaProgress("だ", KanaStage.LEARNING, introducedDay = day))
        val hiragana = KanaCourse.sets.takeWhile { it.lesson != KanaLesson.DAKUTEN }.flatMap { it.kana }.toTypedArray()
        val before = KanaState(KanaKnown.NONE, started(*hiragana) + previewed, lastSetDay = day - 1)
        assertEquals(KanaLesson.DAKUTEN, before.nextLesson())
        assertEquals(null, before.copy(lessonsSeen = setOf(KanaLesson.DAKUTEN)).nextLesson())
        // Nor the other way round: a lesson gone on from in a set isn't shown by a preview.
        assertEquals(emptyList(), state().copy(lessonsSeen = setOf(KanaLesson.DAKUTEN)).previewLessons(listOf("だ")))
        assertEquals(listOf(KanaLesson.KATAKANA), state().copy(lessonsSeen = setOf(KanaLesson.DAKUTEN)).previewLessons(listOf("ビ", "ル")))
    }

    @Test
    fun `a katakana is likened to its hiragana once you've met that`() {
        val s = state(started("あ"))
        assertEquals("like あ", s.likeLine("ア"))
        assertNull(s.likeLine("レ"))
        assertNull(s.likeLine("あ"))
        assertNull(s.likeLine("ッ"))
        assertEquals("like る", KanaState(KanaKnown.HIRAGANA, emptyMap()).likeLine("ル"))
    }
}
