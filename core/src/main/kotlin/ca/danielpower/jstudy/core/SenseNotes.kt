package ca.danielpower.jstudy.core

/**
 * Short notes for words whose senses differ only by who says them (#882): 僕, 俺 and 私 are
 * all "I; me" in the dictionary, which keeps the difference in a sense note no card shows.
 * Cards, a chapter's end page and the reader's pane show the note ([StoryGloss.brief],
 * [StoryGloss.paneGlosses]); the word's page keeps the dictionary's own sense info.
 *
 * An explicit list, worded by Lesson Planner, and only for the pronoun sense: a general rule from
 * JMdict's tags left 僕 and 俺 alike and gave 私 nothing.
 *
 * The verbs of 敬語 have one too (#1159): the dictionary glosses いらっしゃる and 参る alike, "to go; to
 * come", so each says which way it goes, in the lesson's words: it raises the other person, or lowers you.
 *
 * So do お願いします and お願い (#1432), both "please" on a card: one is polite, one casual. And so does
 * every other pair of foundation cards that would ask the same English (#1442), which `CardFrontsTest` holds to.
 *
 * The two words written 家 look alike once furigana fades (#1546), so each says whose house it is. いえ's
 * keeps "home": the stories say 家に帰る with it.
 *
 * 休み's is for plainer English (#1452): the stories mean a day off, which the dictionary's "vacation;
 * holiday; absence" doesn't say.
 */
object SenseNotes {
    /**
     * What a card says for one sense: [shown], then the [note] in brackets. [shown] stands for the
     * sense's first [glosses], as the dictionary writes them, which the dictionary test checks:
     * お前ら's "you (plural)" is shown "you all". [text] is the two together; a note that reads before
     * the meaning gives its own ("(someone else's) name"). The pane lists only this sense when [alone]: 申す's
     * other sense, "to do", is いたす's, and next to it would say they're the same word (#1168).
     */
    data class Note(
        val sense: Int,
        val glosses: List<String>,
        val note: String,
        val shown: String = glosses.joinToString("; "),
        /** "I; me (male, gentle)". */
        val text: String = "$shown ($note)",
        val alone: Boolean = false,
    )

    /** By word id. */
    val byWord: Map<Long, Note> = mapOf(
        1311110L to Note(0, listOf("I", "me"), "polite; casual for women"), // 私
        1521400L to Note(0, listOf("I", "me"), "male, gentle"), // 僕
        1576870L to Note(0, listOf("I", "me"), "male, casual"), // 俺
        1311125L to Note(0, listOf("I", "me"), "female, casual"), // あたし
        2015370L to Note(0, listOf("I", "me"), "old man"), // わし
        1311300L to Note(0, listOf("we", "us"), "polite"), // 私たち
        1521420L to Note(0, listOf("we"), "male, gentle", "we; us"), // 僕たち
        1521410L to Note(0, listOf("we", "us"), "male, gentle"), // 僕ら
        1863230L to Note(0, listOf("we", "us"), "male, casual"), // 俺たち
        1607050L to Note(0, listOf("we"), "formal", "we; us"), // 我々
        1002290L to Note(0, listOf("you"), "rough, or between close friends"), // お前
        2831677L to Note(0, listOf("you (plural)"), "rough, or between close friends", "you all"), // お前ら
        1247250L to Note(0, listOf("you"), "to an equal or junior"), // 君
        1247310L to Note(0, listOf("you (plural)", "all of you", "you all"), "to equals or juniors", "you all"), // 君たち
        1979920L to Note(0, listOf("you"), "casual, can be rude"), // あんた
        1223615L to Note(0, listOf("you"), "polite; often avoided"), // あなた
        // 敬語 (#1159). 伺う's is its "to hear" sense, the one the stories pin for cards, shown with "to ask", which they use too.
        1000940L to Note(0, listOf("to come", "to go", "to be (somewhere)"), "raises them", "to come; to go; to be"), // いらっしゃる
        1346370L to Note(0, listOf("to eat", "to drink"), "raises them"), // 召し上がる
        1238840L to Note(0, listOf("to say", "to speak", "to tell"), "raises them"), // おっしゃる
        1157090L to Note(0, listOf("to do"), "raises them"), // なさる
        1593570L to Note(0, listOf("knowing", "being aware (of)"), "raises them", "knowing; being aware"), // ご存知
        1302070L to Note(0, listOf("to go", "to come"), "lowers you"), // 参る
        1363090L to Note(0, listOf("to say", "to be called"), "lowers you", alone = true), // 申す
        1577985L to Note(0, listOf("to be (animate)", "to be"), "lowers you", "to be"), // おる
        1421900L to Note(0, listOf("to do"), "lowers you"), // いたす
        1305700L to Note(2, listOf("to hear", "to be told"), "lowers you", "to ask; to hear"), // 伺う: the stories use both (#1168)
        1587290L to Note(0, listOf("to receive", "to get"), "lowers you"), // いただく
        // Two cards that would both ask "please" (#1432). お願い's is the sense the stories pin for cards; its
        // "a wish" and "a favor" lines pin their own gloss, which leaves the note out.
        1001720L to Note(0, listOf("please"), "polite"), // お願いします
        2036870L to Note(1, listOf("please"), "casual"), // お願い
        // Other pairs that would ask the same (#1442): how polite each is, or how it's used.
        1588880L to Note(0, listOf("big", "large", "great"), "the usual word"), // 大きい
        1412890L to Note(0, listOf("big", "large", "great"), "only before a noun"), // 大きな
        1000930L to Note(0, listOf("welcome"), "polite, in shops"), // いらっしゃいませ
        1000920L to Note(1, listOf("welcome"), "casual"), // いらっしゃい
        1612820L to Note(0, listOf("good morning"), "casual"), // おはよう
        1002340L to Note(0, listOf("good morning"), "polite"), // おはようございます
        1586820L to Note(0, listOf("thank you", "thanks"), "the usual word"), // ありがとう
        1009000L to Note(0, listOf("thank you", "thanks"), "short"), // どうも
        1005900L to Note(0, listOf("then", "well", "so"), "casual"), // じゃあ
        1008450L to Note(0, listOf("then", "well", "so"), "formal"), // では
        1270670L to Note(0, listOf("I'm sorry", "my apologies", "excuse me"), "casual"), // ごめん
        // Not "polite": at work or to a customer it's すみません or 申し訳ありません.
        1270680L to Note(0, listOf("I'm sorry", "my apologies", "excuse me"), "full form, not for work", "I'm sorry"), // ごめんなさい
        1416830L to Note(0, listOf("who"), "everyday"), // 誰
        1189370L to Note(0, listOf("who"), "polite"), // どなた
        1008910L to Note(0, listOf("how", "in what way", "how about"), "everyday"), // どう
        2845606L to Note(0, listOf("how", "in what way", "how about"), "polite"), // いかが
        1474910L to Note(0, listOf("white"), "an adjective"), // 白い
        1474900L to Note(0, listOf("white"), "the color, a noun"), // 白
        1287420L to Note(0, listOf("black"), "an adjective"), // 黒い
        1287410L to Note(0, listOf("black"), "the color, a noun"), // 黒
        1383240L to Note(0, listOf("red", "crimson", "scarlet"), "an adjective"), // 赤い
        2013900L to Note(0, listOf("red", "crimson", "scarlet"), "the color, a noun"), // 赤
        1381390L to Note(0, listOf("blue", "azure"), "an adjective"), // 青い
        1381380L to Note(0, listOf("blue", "azure"), "the color, a noun"), // 青
        // "usually": a narrator says ケンタの兄 of someone else's brother too.
        1249900L to Note(0, listOf("older brother", "elder brother"), "usually my own"), // 兄
        1001830L to Note(0, listOf("older brother", "elder brother"), "usually someone else's"), // お兄さん
        1307630L to Note(0, listOf("older sister", "elder sister"), "usually my own"), // 姉
        1001990L to Note(0, listOf("older sister", "elder sister"), "usually someone else's"), // お姉さん
        // Both written 家 (#1546).
        1191740L to Note(0, listOf("one's house", "one's home", "one's family"), "one's own", "home; family"), // 家 うち
        1191730L to Note(0, listOf("house", "residence", "dwelling", "home"), "any house", "house; home"), // 家 いえ
        // The sense the stories pin for cards (#1452).
        1227500L to Note(1, listOf("vacation", "holiday", "absence"), "from work or school", "day off; holiday; break"), // 休み
        // お名前 is only ever someone else's (#1168).
        2853328L to Note(0, listOf("name"), "someone else's", "name", "(someone else's) name"), // お名前
        // The foundation card audit's pairs (#1566): cards whose English the dictionary gives alike, or nearly.
        // お父さん and お母さん are said of your own parents too, at home and by younger speakers, so "anyone's".
        1497610L to Note(0, listOf("father"), "usually my own"), // 父
        1002590L to Note(0, listOf("father", "dad"), "anyone's"), // お父さん
        1514990L to Note(0, listOf("mother"), "usually my own"), // 母
        1002650L to Note(0, listOf("mother", "mom"), "anyone's"), // お母さん
        1202150L to Note(0, listOf("everyone", "everybody", "all"), "everyday"), // みんな
        1202170L to Note(0, listOf("all", "everyone", "everybody"), "polite", "everyone; everybody"), // 皆さん
        1541040L to Note(0, listOf("thank you"), "polite"), // ありがとうございます
        1611020L to Note(0, listOf("why?", "what for?"), "casual", "why; what for"), // なんで
        1466940L to Note(1, listOf("why", "for what reason"), "everyday"), // どうして
        1577120L to Note(0, listOf("why"), "formal"), // なぜ
        // Both read あつい; 熱い's "(to the touch)" is the dictionary's own.
        1343460L to Note(0, listOf("hot", "warm"), "weather", "hot"), // 暑い, without the "warm" 暖かい asks
        // Not "narrow", which 狭い asks: a narrow road is 細い道 or 狭い道.
        1295510L to Note(0, listOf("thin", "slender"), "long and slim"), // 細い
        1475480L to Note(0, listOf("thin (of an object)"), "flat, like paper", "thin"), // 薄い
        // They differ by distance as well as register (あちら is polite あっち, そっち casual そちら), so each says both.
        1483185L to Note(0, listOf("that way", "that direction", "over there"), "casual", "that way; over there"), // あっち
        1006780L to Note(0, listOf("that way", "that direction"), "polite; near you", "that direction"), // そちら
        1242130L to Note(0, listOf("near", "close"), "an adjective"), // 近い
        1242160L to Note(0, listOf("near", "neighborhood", "vicinity"), "a noun"), // 近く
        1012980L to Note(0, listOf("to do"), "casual"), // やる
        // Counting things, apart from the bare numbers 一, 二 and 三 ("one; 1").
        1160820L to Note(0, listOf("one"), "counting things"), // 一つ
        1461160L to Note(0, listOf("two"), "counting things"), // 二つ
        1299740L to Note(0, listOf("three"), "counting things"), // 三つ
        // The こ・そ・あ・ど words: this one, or this before a noun.
        1582920L to Note(0, listOf("this"), "before a noun"), // この
        1006830L to Note(0, listOf("that", "the"), "near you, before a noun", "that"), // その
        1000420L to Note(0, listOf("that", "those", "the"), "over there, before a noun", "that"), // あの
        1000580L to Note(0, listOf("that", "that thing"), "over there"), // あれ
        1920240L to Note(0, listOf("which"), "before a noun"), // どの
        // The audit's doubtful pairs, as Lesson Planner decided them (#1566): each says what sets it apart from the
        // card that asks nearly the same (もう一度 and また, やっと and ついに, 大変 and 難しい, 帰る and 戻る, 考える and
        // 思う, 嫌 and 嫌い, ええ and はい, 玄関 and 入口, 家庭 and 家族, おめでとうございます and おめでとう).
        2005860L to Note(0, listOf("once more", "again"), "one more time"), // もう一度
        1012800L to Note(0, listOf("at last", "finally"), "after a struggle"), // やっと
        1415000L to Note(3, listOf("difficult", "hard", "challenging"), "a lot of work"), // 大変
        1221270L to Note(0, listOf("to return"), "home"), // 帰る
        1281020L to Note(0, listOf("to think (about, of)", "to think over"), "think it over", "to think"), // 考える
        1589350L to Note(0, listOf("to think", "to consider", "to believe"), "have an opinion", "to think"), // 思う
        1587610L to Note(0, listOf("disliking", "not wanting"), "I don't want to"), // 嫌
        1001140L to Note(0, listOf("yes"), "softer"), // ええ
        1263400L to Note(0, listOf("entrance", "front door", "entryway"), "of a house"), // 玄関
        1192280L to Note(0, listOf("home", "household", "family"), "a household"), // 家庭
        1001540L to Note(0, listOf("congratulations"), "polite"), // おめでとうございます
        // Foundation cards whose questions lead with a gloss another asks (#1580), worded by Lesson Planner.
        1422970L to Note(0, listOf("to arrive at", "to reach"), "of a person or vehicle: get there"), // 着く
        1457200L to Note(0, listOf("to reach", "to touch", "to get to"), "of a letter or parcel; or a hand that reaches"), // 届く
        1516925L to Note(1, listOf("person", "lady", "gentleman"), "polite word for a person"), // 方
        1416840L to Note(0, listOf("someone", "somebody"), "an unknown person"), // 誰か
        1397350L to Note(0, listOf("lovely", "wonderful", "charming"), "wonderful: praise for things, ideas, people"), // 素敵
        1591900L to Note(0, listOf("pretty", "lovely", "beautiful"), "also: clean"), // きれい
        1310460L to Note(1, listOf("delicious", "tasty", "good"), "of food; also: good at; casual"), // うまい
        1001090L to Note(0, listOf("yes", "yeah", "uh huh"), "casual"), // うん
        1010080L to Note(0, listOf("yes", "that is correct"), "polite"), // はい
        1583250L to Note(0, listOf("no"), "polite"), // いいえ
        2002400L to Note(1, listOf("nuh-uh", "no"), "casual"), // ううん
        1269060L to Note(0, listOf("morning", "a.m."), "a.m.: before noon on the clock"), // 午前
        1237680L to Note(0, listOf("narrow", "confined", "small"), "of a room or space"), // 狭い
        1163940L to Note(0, listOf("a little", "a bit", "slightly"), "casual"), // ちょっと
        1198180L to Note(0, listOf("to meet", "to encounter", "to see"), "a person"), // 会う
        1321900L to Note(0, listOf("photograph", "photo", "picture"), "taken with a camera"), // 写真
        1202270L to Note(0, listOf("picture", "drawing", "painting"), "drawn or painted"), // 絵
        1239700L to Note(0, listOf("composition", "piece of music", "song"), "a piece of music, with or without words"), // 曲
        1193180L to Note(0, listOf("song", "singing"), "sung"), // 歌
        2137720L to Note(0, listOf("in that way", "thus", "such"), "like that: with a verb"), // そう
        1007130L to Note(0, listOf("such", "that sort of", "that kind of"), "before a noun"), // そんな
        1605870L to Note(0, listOf("nicely", "properly", "well"), "also: often"), // よく
        1006980L to Note(0, listOf("and then", "after that"), "next in time"), // それから
        1006730L to Note(0, listOf("and", "and then", "thus"), "joins two things"), // そして
        1237180L to Note(0, listOf("training institute", "school"), "driving school"), // 教習所
        1382250L to Note(0, listOf("seat"), "a place to sit: train, theatre, class"), // 席
        1584800L to Note(0, listOf("gate"), "gateway in a wall or fence"), // 門
        // Its first sense is "long (distance, length)", but the stories mean time as often ("長い時間").
        1429750L to Note(0, listOf("long (distance, length)"), "in space or time", "long"), // 長い
        // The foundation pane audit: each card asks one sense the stories use often (前's and だめ's are met
        // first; 笑う's is used most, though a smile comes first), and the note names the other, which their
        // lines pin in the pane.
        1392580L to Note(1, listOf("before", "earlier", "previously"), "also: in front of"), // 前
        1351360L to Note(0, listOf("to laugh"), "also: to smile"), // 笑う
        1409110L to Note(2, listOf("cannot", "must not", "not allowed"), "also: no good, useless"), // だめ
        // First-week cards in plainer English (#1600): the stories never mean まだ "only", and ビル is just a building.
        1527110L to Note(0, listOf("still", "as yet", "only"), "also: not yet", "still"), // まだ
        1106010L to Note(0, listOf("multi-floor building", "multi-story building"), "many floors", "building"), // ビル
        // カタカナ's own gloss, "katakana", gave its card's answer away under the romaji (#1600); the back still names it.
        1511600L to Note(0, listOf("katakana", "angular Japanese syllabary used primarily for loanwords"), "katakana", "the script for foreign words", "the script for foreign words"), // カタカナ
        // 乗る is taught on the house bike (#1612), and its first gloss names only trains, planes, buses and ships.
        1355120L to Note(0, listOf("to get on (train, plane, bus, ship, etc.)"), "a bike, train or bus", "to ride; to get on"), // 乗る
        // 漢字's card gave its answer away under the romaji, as カタカナ's did (#1628).
        1213170L to Note(0, listOf("kanji", "Chinese character"), "kanji", "Chinese characters", "Chinese characters"), // 漢字
        // 先's card asks "first; before", and the stories also use it for the way ahead and a tip (#1628).
        1387210L to Note(2, listOf("first", "before", "ahead (of)"), "also: ahead; the tip", "first; before"), // 先
        // Foundation cards that didn't fit the line that teaches them (#1631, #1625). もう is pinned "already", but the
        // path meets it first in もう一回, "more"; the note names that use in English, as Japanese would give the card away.
        1012480L to Note(0, listOf("already", "yet", "by now"), "also: more, as in once more"), // もう
        // 休む is first met as ユキさん、今日は、休んで, "rest"; Yuki's Song 8 pins the sense, and day-off lines pin theirs.
        1227560L to Note(1, listOf("to rest", "to have a break"), "also: to take a day off"), // 休む
        // 覚える is first met as 今も、覚えている, "remember", the last of its first sense's glosses.
        1206050L to Note(0, listOf("to memorize", "to commit to memory", "to learn by heart", "to bear in mind", "to remember"), "also: to memorize", "to remember"), // 覚える
        // The dictionary's "(for the meal just served)" doesn't say when it's said.
        1410800L to Note(0, listOf("thank you (for the meal just served)"), "said before eating", "thank you"), // いただきます
        // First-week cards in plainer English (#1600). 眠い's "somnolent" goes, with nothing to add, so its note is empty.
        1529330L to Note(0, listOf("sleepy", "drowsy", "somnolent"), "", "sleepy; drowsy", "sleepy; drowsy"), // 眠い
        // The stories use 好き as "like" (ゲーム好き？); the note is in English, as Japanese would give the card away.
        1277450L to Note(0, listOf("liking", "being fond of", "to one's liking"), "as in: I like X", "liked; to like"), // 好き
    )
}
