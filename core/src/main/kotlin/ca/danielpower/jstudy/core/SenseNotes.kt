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
 *
 * And every foundation card leads with one plain meaning (#1656): 曲 is "song (a piece of music)", not
 * "composition; piece of music; song (…)", and 寂しい "lonely", not "lonely; lonesome; forlorn". A second
 * meaning stays only where the stories use it (早い "early; soon"), and a note only where it tells the card
 * from a close one or says something the learner needs, one job a note.
 */
object SenseNotes {
    /**
     * What a card says for one sense: [shown], then the [note] in brackets. [shown] stands for the
     * sense's first [glosses], as the dictionary writes them, which the dictionary test checks:
     * お前ら's "you (plural)" is shown "you all". [text] is the two together; a note that reads before
     * the meaning gives its own ("(someone else's) name"). The pane lists only this sense when [alone]: 申す's
     * other sense, "to do", is いたす's, and next to it would say they're the same word (#1168). In the pane
     * [text] leads its sense, and what follows it is up to [replaces].
     */
    data class Note(
        val sense: Int,
        val glosses: List<String>,
        /** Null where the card needs only its plain meaning (#1656): 新しい is "new", not "new; novel; fresh". */
        val note: String?,
        val shown: String = glosses.joinToString("; "),
        /** "I; me (male, gentle)". */
        val text: String = if (note == null) shown else "$shown ($note)",
        val alone: Boolean = false,
        /**
         * Whether, in the pane, [text] stands in for [glosses], so they're left out and only the sense's other
         * glosses follow it ([StoryGloss.paneGlosses]). Without it every gloss of the sense follows, but for any
         * that says again what [shown] or [note] says (帰る's "to go home"). It's true by default for a [note],
         * false for a plain wording; either can be set. Cards don't read it: they show [text] alone.
         */
        val replaces: Boolean = note != null,
    )

    /** By word id. */
    val byWord: Map<Long, Note> = mapOf(
        1311110L to Note(0, listOf("I", "me"), "polite; casual for women"), // 私
        1521400L to Note(0, listOf("I", "me"), "male, gentle", alone = true), // 僕, not "you" (to a boy) or "manservant" (#2118)
        1576870L to Note(0, listOf("I", "me"), "male, casual"), // 俺
        1311125L to Note(0, listOf("I", "me"), "female, casual"), // あたし
        2015370L to Note(0, listOf("I", "me"), "old man"), // わし
        1311300L to Note(0, listOf("we", "us"), "polite; casual for women"), // 私たち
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
        1588880L to Note(0, listOf("big", "large", "great"), "the usual word", "big"), // 大きい
        1412890L to Note(0, listOf("big", "large", "great"), "only before a noun", "big"), // 大きな
        1000930L to Note(0, listOf("welcome"), "polite, in shops"), // いらっしゃいませ
        1000920L to Note(1, listOf("welcome"), "casual"), // いらっしゃい
        1612820L to Note(0, listOf("good morning"), "casual"), // おはよう
        1002340L to Note(0, listOf("good morning"), "polite"), // おはようございます
        1586820L to Note(0, listOf("thank you", "thanks"), "the usual word", "thank you"), // ありがとう
        1009000L to Note(0, listOf("thank you", "thanks"), "short", "thanks"), // どうも
        1005900L to Note(0, listOf("then", "well", "so"), "casual", "well then"), // じゃあ
        1008450L to Note(0, listOf("then", "well", "so"), "formal", "well then"), // では
        1270670L to Note(0, listOf("I'm sorry", "my apologies", "excuse me"), "casual", "I'm sorry"), // ごめん
        // Not "polite": at work or to a customer it's すみません or 申し訳ありません.
        1270680L to Note(0, listOf("I'm sorry", "my apologies", "excuse me"), "full form, not for work", "I'm sorry"), // ごめんなさい
        1416830L to Note(0, listOf("who"), "everyday"), // 誰
        1189370L to Note(0, listOf("who"), "polite"), // どなた
        1008910L to Note(0, listOf("how", "in what way", "how about"), "everyday", "how; how about"), // どう
        2845606L to Note(0, listOf("how", "in what way", "how about"), "polite", "how; how about"), // いかが
        1474910L to Note(0, listOf("white"), "an adjective"), // 白い
        1474900L to Note(0, listOf("white"), "the color, a noun"), // 白
        1287420L to Note(0, listOf("black"), "an adjective"), // 黒い
        1287410L to Note(0, listOf("black"), "the color, a noun"), // 黒
        1383240L to Note(0, listOf("red", "crimson", "scarlet"), "an adjective", "red"), // 赤い
        2013900L to Note(0, listOf("red", "crimson", "scarlet"), "the color, a noun", "red"), // 赤
        1381390L to Note(0, listOf("blue", "azure"), "an adjective", "blue"), // 青い
        1381380L to Note(0, listOf("blue", "azure"), "the color, a noun", "blue"), // 青
        // "usually": a narrator says ケンタの兄 of someone else's brother too.
        1249900L to Note(0, listOf("older brother", "elder brother"), "usually my own", "older brother", alone = true), // 兄, not "brother-in-law": the foundation means Kenta's own (#2118)
        1001830L to Note(0, listOf("older brother", "elder brother"), "usually someone else's", "older brother"), // お兄さん
        1307630L to Note(0, listOf("older sister", "elder sister"), "usually my own", "older sister"), // 姉
        1001990L to Note(0, listOf("older sister", "elder sister"), "usually someone else's", "older sister"), // お姉さん
        // Both written 家 (#1546).
        1191740L to Note(0, listOf("one's house", "one's home", "one's family"), "one's own", "home; family"), // 家 うち
        1191730L to Note(0, listOf("house", "residence", "dwelling", "home"), "any house", "house; home"), // 家 いえ
        // The sense the stories pin for cards (#1452).
        1227500L to Note(1, listOf("vacation", "holiday", "absence"), "from work or school", "day off; holiday; break"), // 休み
        // The library's family pairs (#1738). The plain words are said of others too (先生の息子), but 息子さん and 娘さん
        // only of someone else's.
        1404390L to Note(0, listOf("son"), "usually my own", alone = true), // 息子, not its second sense in the pane (#2078)
        2261490L to Note(0, listOf("uncle"), null, alone = true), // 叔父さん, not "manybar goatfish" (#2078)
        1404400L to Note(0, listOf("son"), "someone else's"), // 息子さん
        1531190L to Note(0, listOf("daughter"), "usually my own"), // 娘
        1531200L to Note(0, listOf("daughter"), "someone else's"), // 娘さん
        1294330L to Note(0, listOf("wife"), "usually my own"), // 妻
        1396860L to Note(0, listOf("grandmother"), "usually my own"), // 祖母
        // おばあさん and おじいさん are as often any old woman or man.
        1002330L to Note(0, listOf("grandmother"), "also: old woman"), // おばあさん
        1002320L to Note(0, listOf("grandfather"), "also: old man"), // おじいさん
        // The dictionary glosses these two alike; ばあちゃん drops the お.
        2009460L to Note(0, listOf("granny", "grandma"), null), // おばあちゃん
        2009465L to Note(0, listOf("granny", "grandma", "gran"), "more casual", "gran"), // ばあちゃん
        // お名前 is only ever someone else's (#1168).
        2853328L to Note(0, listOf("name"), "someone else's", "name", "(someone else's) name"), // お名前
        // The foundation card audit's pairs (#1566): cards whose English the dictionary gives alike, or nearly.
        // お父さん and お母さん are said of your own parents too, at home and by younger speakers, so "anyone's".
        1497610L to Note(0, listOf("father"), "usually my own"), // 父
        1002590L to Note(0, listOf("father", "dad"), "anyone's", "dad"), // お父さん
        1514990L to Note(0, listOf("mother"), "usually my own"), // 母
        1002650L to Note(0, listOf("mother", "mom"), "anyone's", "mom"), // お母さん
        1202150L to Note(0, listOf("everyone", "everybody", "all"), "everyday", "everyone"), // みんな
        1202170L to Note(0, listOf("all", "everyone", "everybody"), "polite", "everyone"), // 皆さん
        1541040L to Note(0, listOf("thank you"), "polite"), // ありがとうございます
        1611020L to Note(0, listOf("why?", "what for?"), "casual", "why"), // なんで
        1466940L to Note(1, listOf("why", "for what reason"), "everyday", "why"), // どうして
        1577120L to Note(0, listOf("why"), "formal"), // なぜ
        // Both read あつい; 熱い's "(to the touch)" is the dictionary's own.
        1343460L to Note(0, listOf("hot", "warm"), "weather", "hot"), // 暑い, without the "warm" 暖かい asks
        // Not "narrow", which 狭い asks: a narrow road is 細い道 or 狭い道.
        1295510L to Note(0, listOf("thin", "slender"), "long and slim", "thin", alone = true), // 細い, not billiards slang "unlucky" (#2118)
        1475480L to Note(0, listOf("thin (of an object)"), "flat, like paper", "thin"), // 薄い
        // They differ by distance as well as register (あちら is polite あっち, そっち casual そちら), so each says both.
        1483185L to Note(0, listOf("that way", "that direction", "over there"), "casual", "that way; over there"), // あっち
        1006780L to Note(0, listOf("that way", "that direction"), "polite; near you", "that direction"), // そちら
        1242130L to Note(0, listOf("near", "close"), "an adjective", "near"), // 近い
        1242160L to Note(0, listOf("near", "neighborhood", "vicinity"), "a noun", "nearby"), // 近く
        1012980L to Note(0, listOf("to do"), "casual"), // やる
        // Counting things, apart from the bare numbers 一, 二 and 三 ("one; 1").
        1160820L to Note(0, listOf("one"), "counting things"), // 一つ
        1461160L to Note(0, listOf("two"), "counting things"), // 二つ
        1299740L to Note(0, listOf("three"), "counting things"), // 三つ
        // The こ・そ・あ・ど words: this one, or this before a noun.
        1582920L to Note(0, listOf("this"), "before a noun"), // この
        1006830L to Note(0, listOf("that", "the"), "near you, before a noun", "that"), // その
        1000420L to Note(0, listOf("that", "those", "the"), "over there, before a noun", "that"), // あの
        1000580L to Note(0, listOf("that", "that thing"), "over there", "that one"), // あれ
        1920240L to Note(0, listOf("which"), "before a noun"), // どの
        // The audit's doubtful pairs, as Lesson Planner decided them (#1566): each says, in its wording or a note, what
        // sets it apart from the card that asks nearly the same (もう一度 and また, やっと and ついに, 大変 and 難しい, 帰る and
        // 戻る, 考える and 思う, 嫌 and 嫌い, ええ and はい, 玄関 and 入口, 家庭 and 家族, おめでとうございます and おめでとう).
        2005860L to Note(0, listOf("once more", "again"), null, "one more time"), // もう一度
        1012800L to Note(0, listOf("at last", "finally"), "after a struggle", "at last"), // やっと
        1415000L to Note(3, listOf("difficult", "hard", "challenging"), "a lot of work", "hard"), // 大変
        1221270L to Note(0, listOf("to return"), null, "to go home"), // 帰る
        1281020L to Note(0, listOf("to think (about, of)", "to think over"), null, "to think it over"), // 考える
        1589350L to Note(0, listOf("to think", "to consider", "to believe"), "have an opinion", "to think"), // 思う
        1587610L to Note(0, listOf("disliking", "not wanting"), null, "I don't want to"), // 嫌
        1001140L to Note(0, listOf("yes"), "softer"), // ええ
        1263400L to Note(0, listOf("entrance", "front door", "entryway", "entranceway", "entry hall", "vestibule", "porch", "foyer", "mud room"), null, "entryway", replaces = true), // 玄関, where shoes come off (#2078)
        1192280L to Note(0, listOf("home", "household", "family"), null, "household"), // 家庭
        1001540L to Note(0, listOf("congratulations"), "polite"), // おめでとうございます
        // Foundation cards whose questions lead with a gloss another asks (#1580), worded by Lesson Planner, some plainer since #1656.
        1422970L to Note(0, listOf("to arrive at", "to reach"), null, "to arrive"), // 着く
        1457200L to Note(0, listOf("to reach", "to touch", "to get to"), "of a letter, or a hand", "to reach"), // 届く
        1516925L to Note(1, listOf("person", "lady", "gentleman"), "polite", "person"), // 方
        1416840L to Note(0, listOf("someone", "somebody"), null, "someone"), // 誰か
        // Plain wordings for long gloss lists (#2078)
        1599390L to Note(0, listOf("to repair", "to mend", "to fix", "to correct (a mistake, bad habit, etc.)", "to put right", "to restore", "to straighten (e.g. a tie)", "to tidy up (one's hair, make-up, etc.)", "to revive (one's spirits)"), null, "to fix", replaces = true), // 直す
        1429060L to Note(0, listOf("to examine", "to look up", "to investigate", "to check up", "to sense", "to study", "to inquire", "to search"), null, "to look into", replaces = true), // 調べる
        1205900L to Note(0, listOf("confirmation", "verification", "validation", "review", "check", "affirmation", "identification"), null, "check", replaces = true), // 確認
        1386460L to Note(0, listOf("explanation", "exposition", "description", "account", "caption", "legend"), null, "explanation", replaces = true), // 説明
        1130040L to Note(0, listOf("condominium (usu. mid or high-rise)", "apartment building", "apartment house", "block of flats", "apartment", "flat"), null, "apartment building", replaces = true), // マンション
        1172590L to Note(0, listOf("rumor", "report", "hearsay", "gossip", "common talk"), null, "rumor", replaces = true), // 噂
        1153890L to Note(0, listOf("peace of mind", "relief", "(sense of) security", "safety", "assurance", "confidence"), null, "relief", replaces = true), // 安心
        1004890L to Note(0, listOf("so", "like this", "in this way", "this much", "to this extent"), null, "this much", replaces = true), // こんなに
        1397350L to Note(0, listOf("lovely", "wonderful", "charming", "enchanting", "nice", "great", "splendid", "marvellous (marvelous)", "fantastic", "superb"), null, "wonderful", replaces = true), // 素敵
        1591900L to Note(0, listOf("pretty", "lovely", "beautiful"), "also: clean", "pretty"), // きれい
        // うまい parts from おいしい "delicious" by its own word and its register (#1656).
        1310460L to Note(1, listOf("delicious", "tasty", "good"), "casual", "tasty"), // うまい
        1001090L to Note(0, listOf("yes", "yeah", "uh huh"), "casual", "yeah"), // うん
        1010080L to Note(0, listOf("yes", "that is correct"), "polite", "yes"), // はい
        1583250L to Note(0, listOf("no"), "polite"), // いいえ
        2002400L to Note(1, listOf("nuh-uh", "no"), "casual", "no", alone = true), // ううん: every story use is "no", not "um" or "oof" (#2118)
        1269060L to Note(0, listOf("morning", "a.m."), "before noon", "a.m."), // 午前
        1237680L to Note(0, listOf("narrow", "confined", "small"), "a room or space", "narrow"), // 狭い
        1163940L to Note(0, listOf("a little", "a bit", "slightly"), "casual", "a little"), // ちょっと
        1198180L to Note(0, listOf("to meet", "to encounter", "to see"), null, "to meet"), // 会う
        1321900L to Note(0, listOf("photograph", "photo", "picture"), null, "photo", alone = true), // 写真, not the obsolete "movie" (#2118)
        1202270L to Note(0, listOf("picture", "drawing", "painting"), "drawn or painted", "picture"), // 絵
        1239700L to Note(0, listOf("composition", "piece of music", "song"), "a piece of music", "song"), // 曲
        1193180L to Note(0, listOf("song", "singing"), null), // 歌
        2137720L to Note(0, listOf("in that way", "thus", "such"), null, "like that"), // そう
        1007130L to Note(0, listOf("such", "that sort of", "that kind of"), null, "that kind of"), // そんな
        1605870L to Note(0, listOf("nicely", "properly", "well"), "also: often", "well"), // よく
        1006980L to Note(0, listOf("and then", "after that"), null, "after that"), // それから
        1006730L to Note(0, listOf("and", "and then", "thus"), null, "and"), // そして
        1237180L to Note(0, listOf("training institute", "school"), null, "driving school", alone = true), // 教習所
        1382250L to Note(0, listOf("seat"), null), // 席
        1584800L to Note(0, listOf("gate"), null, alone = true), // 門, without "school" and "phylum" (#2078)
        // Its first sense is "long (distance, length)", but the stories mean time as often ("長い時間").
        1429750L to Note(0, listOf("long (distance, length)"), "in space or time", "long"), // 長い
        // The foundation pane audit: each card asks one sense the stories use often (前's and だめ's are met
        // first; 笑う's is used most, though a smile comes first), and the note names the other, which their
        // lines pin in the pane.
        1392580L to Note(1, listOf("before", "earlier", "previously"), "also: in front of", "before"), // 前
        1351360L to Note(0, listOf("to laugh"), "also: to smile"), // 笑う
        1409110L to Note(2, listOf("cannot", "must not", "not allowed"), "also: no good", "not allowed"), // だめ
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
        // 休む is first met as ユキさん、今日は、休んで, "rest"; Yuki's Song 13 pins the sense, and day-off lines pin theirs.
        1227560L to Note(1, listOf("to rest", "to have a break"), "also: to take a day off", "to rest"), // 休む
        // 覚える is first met as 今も、覚えている, "remember", the last of its first sense's glosses.
        1206050L to Note(0, listOf("to memorize", "to commit to memory", "to learn by heart", "to bear in mind", "to remember"), "also: to memorize", "to remember"), // 覚える
        // The dictionary's "(for the meal just served)" doesn't say when it's said.
        1410800L to Note(0, listOf("thank you (for the meal just served)"), "said before eating", "thank you"), // いただきます
        // The stories use 好き as "like" (ゲーム好き？); the note is in English, as Japanese would give the card away.
        1277450L to Note(0, listOf("liking", "being fond of", "to one's liking"), "as in: I like X", "liked; to like"), // 好き
        // Foundation cards in one plain meaning (#1656): the word a learner would say, a second only where
        // the stories use another meaning, and a note only where it tells the card from a close one. The pane
        // keeps the dictionary's other glosses after it.
        1372630L to Note(0, listOf("finally"), null), // ついに
        1606560L to Note(0, listOf("to understand"), null), // わかる
        1580640L to Note(0, listOf("person"), null), // 人
        1407460L to Note(0, listOf("many"), null), // 多い
        1175140L to Note(0, listOf("railway station", "train station"), null, "train station", alone = true), // 駅, not a pre-modern "staging post" (#2118)
        1443530L to Note(0, listOf("train"), null), // 電車
        1302680L to Note(0, listOf("mountain"), null), // 山
        1295060L to Note(0, listOf("excuse me", "pardon me", "I'm sorry"), null, "excuse me; I'm sorry"), // すみません
        1288810L to Note(0, listOf("here"), null), // ここ
        1577140L to Note(0, listOf("where"), null), // どこ
        2820690L to Note(0, listOf("good"), null), // いい
        1499320L to Note(0, listOf("room"), null, alone = true), // 部屋, not a sumo "stable" (#2118)
        1203250L to Note(0, listOf("outside"), null), // 外
        2846370L to Note(0, listOf("best regards", "pleased to meet you"), null, "pleased to meet you"), // よろしく
        1002610L to Note(0, listOf("belly", "abdomen", "stomach"), null, "stomach"), // お腹
        1008460L to Note(0, listOf("but"), null), // でも
        1137720L to Note(0, listOf("ramen"), null), // ラーメン
        1277140L to Note(0, listOf("opposite side"), null, "the other side"), // 向こう
        1536350L to Note(0, listOf("night"), null), // 夜
        1473740L to Note(0, listOf("to buy"), null), // 買う
        1628530L to Note(0, listOf("this", "this one"), null, "this one"), // これ
        1013050L to Note(0, listOf("slowly"), null), // ゆっくり
        2688030L to Note(0, listOf("ramen restaurant"), null), // ラーメン屋
        1097870L to Note(0, listOf("part-time job"), null), // バイト
        1524930L to Note(0, listOf("again"), null), // また
        1289520L to Note(0, listOf("this evening", "tonight"), null, "tonight"), // 今夜
        1169870L to Note(0, listOf("to drink", "to swallow", "to take (medicine)"), null, "to drink; to take (medicine)"), // 飲む
        1318290L to Note(0, listOf("bicycle"), null), // 自転車
        1374550L to Note(1, listOf("amazing (e.g. of strength)"), null, "amazing"), // すごい
        1579110L to Note(0, listOf("today"), null), // 今日
        1369900L to Note(0, listOf("rubbish", "trash"), null, "trash"), // ゴミ
        1463770L to Note(0, listOf("day"), "as in 'that day'"), // 日 (ひ), apart from 日 (にち) and 一日: その日, 次の日, 雨の日
        1486650L to Note(0, listOf("good(-tasting)", "nice", "delicious"), null, "delicious", replaces = true), // おいしい
        1347750L to Note(0, listOf("small"), null), // 小さい
        1497980L to Note(0, listOf("to lose"), null), // 負ける
        1161310L to Note(0, listOf("once", "one time"), null, "one time"), // 一回
        1009290L to Note(0, listOf("which (of three or more)"), "of three or more", "which one"), // どれ
        1526920L to Note(0, listOf("cartoon"), null, "comics"), // マンガ
        1582120L to Note(0, listOf("store", "shop"), null, "shop"), // 店
        1289400L to Note(0, listOf("hello"), null), // こんにちは
        1533580L to Note(0, listOf("interesting"), null), // おもしろい
        1481920L to Note(0, listOf("noisy"), null), // うるさい
        2845313L to Note(1, listOf("bass guitar"), null), // ベース
        1390980L to Note(0, listOf("washing", "laundry"), null, "laundry"), // 洗濯
        1282790L to Note(0, listOf("to fall (of rain, snow, ash, etc.)"), "rain or snow", "to fall"), // 降る
        1138270L to Note(1, listOf("live performance"), null, "live show"), // ライブ
        1138290L to Note(0, listOf("shop, bar, etc. where live jazz, pop, rock, etc. is performed", "live music club"), null, "live music club", replaces = true), // ライブハウス, so the pane drops the description too
        1578850L to Note(0, listOf("to go"), null), // 行く
        1207250L to Note(1, listOf("anticipation", "looking forward to"), null, "looking forward to"), // 楽しみ
        1341000L to Note(0, listOf("spring"), null), // 春
        1273270L to Note(0, listOf("(public) park"), null, "park"), // 公園
        1593710L to Note(0, listOf("cherry tree", "cherry blossom"), null, "cherry blossom", alone = true), // 桜, not "light pink" or "shill" (#2118)
        1157170L to Note(0, listOf("to do"), null), // する
        1540170L to Note(0, listOf("friend"), null), // 友達
        1303490L to Note(0, listOf("to fall (e.g. blossoms, leaves)"), "blossoms or leaves", "to fall"), // 散る
        1443840L to Note(0, listOf("telephone call", "phone call"), null, "phone call"), // 電話
        1260720L to Note(1, listOf("healthy", "well"), "in health", "well"), // 元気
        1371260L to Note(0, listOf("water (esp. cool or cold)"), null, "water"), // 水
        1604130L to Note(0, listOf("festival"), null), // 祭り
        1000320L to Note(0, listOf("there", "over there"), null, "over there", alone = true), // あそこ, not "genitals" (#2118)
        1375610L to Note(0, listOf("to become"), null), // なる
        1245290L to Note(0, listOf("sky"), null), // 空
        1198550L to Note(0, listOf("company"), null), // 会社
        1304970L to Note(0, listOf("work"), null), // 仕事
        1332650L to Note(0, listOf("autumn"), null), // 秋
        1210360L to Note(0, listOf("cold (e.g. weather)"), "weather", "cold"), // 寒い
        1361490L to Note(0, listOf("new"), null), // 新しい
        1386500L to Note(0, listOf("snow"), null), // 雪
        1293810L to Note(1, listOf("last"), null), // 最後
        1611580L to Note(0, listOf("really"), null), // 本当に
        1579720L to Note(0, listOf("lonely (e.g. person, feeling)"), null, "lonely"), // 寂しい
        1293990L to Note(0, listOf("beginning", "outset", "first"), null, "first"), // 最初
        1451750L to Note(0, listOf("same"), null), // 同じ
        1195430L to Note(0, listOf("luggage"), null), // 荷物
        1413240L to Note(0, listOf("university"), null, alone = true), // 大学
        1577980L to Note(0, listOf("to be (of animate objects)"), "people and animals", "to be"), // いる
        1288850L to Note(0, listOf("now"), null), // 今
        1066680L to Note(0, listOf("suit (clothing)"), null, "suit", alone = true), // スーツ
        1188890L to Note(0, listOf("always"), null), // いつも
        1305990L to Note(0, listOf("to use (a tool, method, etc.)"), null, "to use"), // 使う
        1390990L to Note(0, listOf("washing machine"), null), // 洗濯機
        1420470L to Note(0, listOf("to know"), null), // 知る
        1100240L to Note(0, listOf("band (group of musicians)"), null, "band"), // バンド
        1483740L to Note(0, listOf("to get tired"), null, alone = true), // 疲れる, not the archaic "to starve" (#2118)
        1004880L to Note(0, listOf("this sort of", "this kind of"), null, "this kind of"), // こんな
        1576150L to Note(3, listOf("by oneself", "alone"), null, "alone"), // 一人
        1250750L to Note(0, listOf("honorific"), null, "polite language"), // 敬語
        1011710L to Note(0, listOf("look!"), null), // ほら
        1327190L to Note(0, listOf("hand"), null), // 手
        1093450L to Note(0, listOf("notebook"), null, alone = true), // ノート, not a "(musical) note" (#2118)
        1415870L to Note(0, listOf("a lot"), null), // たくさん
        1597890L to Note(0, listOf("to make"), null), // 作る
        90000001L to Note(0, listOf("open mic (night)"), null, "open mic"), // オープンマイク
        1126590L to Note(0, listOf("mike", "mic", "microphone"), null, "microphone"), // マイク
        1587040L to Note(0, listOf("to say"), null), // 言う
        1004500L to Note(0, listOf("this way"), null), // こっち
        1207240L to Note(0, listOf("enjoyable", "fun"), null, "fun"), // 楽しい
        1316380L to Note(0, listOf("next"), null), // 次
        1530970L to Note(5, listOf("no way"), null), // 無理
        1293850L to Note(0, listOf("best"), null, "the best"), // 最高
        1407980L to Note(0, listOf("probably"), null), // たぶん
        1519290L to Note(0, listOf("busy"), null), // 忙しい
        1524720L to Note(0, listOf("every day"), null), // 毎日
        1559160L to Note(0, listOf("practice"), null), // 練習
        1343950L to Note(0, listOf("to write"), null), // 書く
        1315130L to Note(0, listOf("character (esp. kanji)"), null, "written character"), // 字
        1445690L to Note(0, listOf("to get angry"), null), // 怒る
        1601260L to Note(0, listOf("idiot"), null), // バカ
        1451290L to Note(0, listOf("video (esp. digital)"), null, "video"), // 動画
        1451210L to Note(0, listOf("to move", "to stir", "to shift", "to shake", "to swing"), null, "to move", replaces = true), // 動く
        1402730L to Note(0, listOf("to send"), null), // 送る
        1241880L to Note(3, listOf("to get nervous"), null), // 緊張する
        1519210L to Note(0, listOf("to forget", "to leave carelessly", "to be forgetful of", "to forget about", "to forget (an article)"), null, "to forget"), // 忘れる
        1227370L to Note(0, listOf("a long time (since the last time)"), null, "it's been a while"), // 久しぶり
        1338240L to Note(0, listOf("to leave", "to exit", "to go out", "to come out"), null, "to come out; to leave"), // 出る, first met in 声、出る？; 出かける is "to go out"
        1070320L to Note(0, listOf("stage (platform)"), null, "stage"), // ステージ
        1589600L to Note(0, listOf("to end"), null), // 終わる
        1381820L to Note(0, listOf("quiet"), null), // 静か
        1006670L to Note(0, listOf("there (place relatively near listener)"), "near you", "there"), // そこ
        1315720L to Note(0, listOf("to hold (in one's hand)"), null, "to hold"), // 持つ
        1289370L to Note(1, listOf("next time"), null), // 今度
        1535880L to Note(1, listOf("to return", "to go back"), null, "to go back"), // 戻る
        1538960L to Note(0, listOf("I'm home!"), null), // ただいま
        1357980L to Note(0, listOf("to touch"), null), // 触る
        1008630L to Note(0, listOf("very"), null), // とても
        1465590L to Note(0, listOf("to enter"), null), // 入る
        1923480L to Note(0, listOf("(fictional) character"), "in a story", "character"), // キャラ
        1429700L to Note(0, listOf("to fly"), null), // 飛ぶ
        1536010L to Note(0, listOf("question (e.g. on a test)", "problem"), null, "question (on a test); problem"), // 問題
        1360010L to Note(0, listOf("to sleep (lying down)"), null, "to sleep"), // 寝る
        1009330L to Note(0, listOf("what kind of"), null), // どんな
        1223640L to Note(1, listOf("to wake up"), null), // 起きる
        1291800L to Note(0, listOf("to sit (down)"), null, "to sit down"), // 座る
        1259210L to Note(0, listOf("to show"), null), // 見せる
        1419370L to Note(0, listOf("to play (a stringed or keyboard instrument)"), "an instrument", "to play"), // 弾く
        1088890L to Note(0, listOf("drum", "drums"), null, "drums"), // ドラム
        1576900L to Note(0, listOf("sound"), null, alone = true), // 音, not "fame" (#2118)
        1353320L to Note(0, listOf("skillful"), null, "good at"), // 上手
        1579350L to Note(0, listOf("three"), null), // 三
        1591150L to Note(0, listOf("to be heard"), null), // 聞こえる
        // 一番 is met as 一番のバンド, but most of its uses mean "the most" (一番好き).
        1165970L to Note(0, listOf("number one"), "also: the most"), // 一番
        1012500L to Note(0, listOf("if"), null), // もし
        1346150L to Note(0, listOf("to win"), null), // 勝つ
        1158880L to Note(0, listOf("to differ (from)", "to be different"), null, "to be different"), // 違う
        1254180L to Note(0, listOf("to decide", "to choose", "to determine", "to make up one's mind", "to resolve", "to set one's heart on", "to settle", "to arrange", "to set", "to appoint", "to fix"), null, "to decide; to choose", replaces = true), // 決める, the pane too (#2023)
        1541620L to Note(0, listOf("famous"), null), // 有名
        1562350L to Note(0, listOf("to talk"), null), // 話す
        1395620L to Note(0, listOf("(not) at all"), null), // 全然
        1386840L to Note(0, listOf("absolutely", "definitely"), null, "definitely"), // 絶対
        1188760L to Note(0, listOf("when"), null, alone = true), // いつ, not the dated "normal times" (#2118)
        1539040L to Note(0, listOf("tender", "kind"), null, "kind"), // 優しい
        1213060L to Note(0, listOf("sweat"), null), // 汗
        1430610L to Note(0, listOf("immediately", "at once", "right away"), null, "right away"), // すぐ
        1219510L to Note(0, listOf("happy"), null), // うれしい
        1318610L to Note(0, listOf("myself", "yourself"), null), // 自分
        1598680L to Note(0, listOf("sometimes"), null), // 時々
        1583460L to Note(0, listOf("to draw", "to paint"), null), // 描く
        1577490L to Note(0, listOf("attractive", "good-looking", "stylish", "cool"), null, "cool"), // かっこいい
        1217730L to Note(0, listOf("face"), null), // 顔
        1593480L to Note(0, listOf("scary"), null), // 怖い
        1264540L to Note(3, listOf("words"), null), // 言葉
        1460850L to Note(0, listOf("difficult"), null), // 難しい
        1027180L to Note(0, listOf("air conditioner"), null), // エアコン
        1310730L to Note(0, listOf("to die"), null), // 死ぬ
        1384860L to Note(0, listOf("to break", "to snap", "to be cut"), null, "to break; to be cut"), // 切れる
        2262420L to Note(1, listOf("string (of a shamisen, etc.)"), "of an instrument", "string"), // 弦
        1006380L to Note(0, listOf("continuously", "the whole time"), null, "the whole time"), // ずっと
        1352130L to Note(0, listOf("above"), null), // 上
        1229840L to Note(0, listOf("to cry"), null), // 泣く
        1012620L to Note(0, listOf("(some) more"), null, "more"), // もっと
        1307850L to Note(0, listOf("child"), null), // 子供
        1474820L to Note(0, listOf("clapping hands"), null, "clapping"), // 拍手する
        1556730L to Note(0, listOf("cold (to the touch)"), "to the touch", "cold"), // 冷たい
        1266440L to Note(0, listOf("to call out (to)", "to call"), null, "to call"), // 呼ぶ
        1423310L to Note(0, listOf("inside"), null), // 中
        1236070L to Note(0, listOf("strong"), null), // 強い
        1184140L to Note(0, listOf("below"), null), // 下
        1577200L to Note(0, listOf("cute"), null), // かわいい
        1151260L to Note(0, listOf("bad"), null), // 悪い
        1299400L to Note(0, listOf("magazine"), null), // 雑誌
        1325680L to Note(0, listOf("protagonist", "main character"), null, "main character"), // 主人公
        1594590L to Note(0, listOf("deadline"), null), // 締め切り
        1594870L to Note(0, listOf("publisher"), null), // 出版社
        1117030L to Note(0, listOf("professional"), null), // プロ
        2641300L to Note(0, listOf("smartphone"), null), // スマホ
        1185200L to Note(0, listOf("unskillful"), null, "bad at"), // 下手
        1189360L to Note(1, listOf("which one (esp. of two alternatives)"), "of two", "which one"), // どっち
        1391780L to Note(0, listOf("line"), null), // 線
        1348870L to Note(0, listOf("a little"), null), // 少し
        1404975L to Note(1, listOf("early", "soon"), null), // 早い
        1357600L to Note(0, listOf("color"), null), // 色
        1811920L to Note(0, listOf("cartoonist"), null, "comic artist"), // マンガ家
        1382370L to Note(0, listOf("the old days"), null), // 昔
        1343100L to Note(0, listOf("place"), null), // 所
        1396130L to Note(0, listOf("all"), null), // 全部
        1007310L to Note(0, listOf("so"), null), // だから
        1413940L to Note(0, listOf("important"), null), // 大事
        1360930L to Note(0, listOf("worry"), null), // 心配
        1269320L to Note(3, listOf("more (e.g. five more minutes)"), "as in five more minutes", "more"), // あと
        1502390L to Note(0, listOf("thing"), null), // 物
        1309260L to Note(0, listOf("to recall"), null), // 思い出す
        1254690L to Note(0, listOf("result"), null), // 結果
        1522150L to Note(0, listOf("book"), null), // 本
        1512010L to Note(0, listOf("editor (in publishing, etc.)"), null, "editor"), // 編集者
        1012810L to Note(0, listOf("as expected"), null), // やっぱり
        // Yuki's Song's live-house crowd is お客さん too (#1983): the two the stories use, not the dictionary's eight.
        1001760L to Note(1, listOf("customer", "client", "shopper", "spectator", "audience", "tourist", "sightseer", "passenger"), null, "customer; audience", replaces = true), // お客さん
        // The story's own English, not the dictionary's description (#1983).
        1189760L to Note(1, listOf("work that receives an honorable mention"), null, "honorable mention", replaces = true), // 佳作
        1451150L to Note(0, listOf("to work"), null), // 働く
        1236900L to Note(0, listOf("to teach"), null), // 教える
        1303620L to Note(0, listOf("walk"), null, "a walk"), // 散歩する
        1554310L to Note(0, listOf("cooking"), null), // 料理する
        1270700L to Note(0, listOf("congratulations!"), "casual", "congratulations"), // おめでとう
        1547330L to Note(0, listOf("wanting (to have)"), null, "to want"), // 欲しい
        1542160L to Note(0, listOf("to play (games, sports)"), null, "to play; to hang out"), // 遊ぶ
        1555830L to Note(0, listOf("next (to)"), null, "next to"), // 隣
        1188770L to Note(0, listOf("what time"), null), // 何時
        1578150L to Note(0, listOf("nine"), null), // 九
        2020680L to Note(0, listOf("hour", "o'clock"), null, "o'clock"), // 時
        // The warm-ups' cat and dog (#1775), without the dictionary's "feline" and "canine". Their Latin names, and
        // すいか's, go by Gloss.tidy's rule for every word (#1785). すし's definition would stay by that rule, after
        // its own name in romaji, but every learner knows sushi.
        1467640L to Note(0, listOf("cat (esp. the domestic cat, Felis catus)", "feline"), null, "cat", alone = true, replaces = true), // 猫
        1258330L to Note(0, listOf("dog (Canis (lupus) familiaris)", "canine"), null, "dog", replaces = true, alone = true), // 犬, not "snitch" or "loser" (#2118)
        1595650L to Note(0, listOf("sushi", "range of dishes made with vinegared rice combined with fish, vegetables, egg, etc."), null, "sushi", replaces = true), // 寿司
        1579840L to Note(0, listOf("ten"), null), // 十
        1160790L to Note(0, listOf("one"), null), // 一
        1268990L to Note(0, listOf("afternoon", "p.m."), "after noon", "p.m."), // 午後
        1259140L to Note(0, listOf("to be seen", "to be visible"), null, "to be visible"), // 見える
        1465610L to Note(0, listOf("to put in", "to let in", "to take in", "to bring in", "to insert", "to install (e.g. software)", "to set (a jewel, etc.)", "to ink in (e.g. tattoo)"), null, "to put in; to let in", replaces = true), // 入れる, the pane too (#2023)
        1421630L to Note(0, listOf("embarrassing", "embarrassed"), null, "embarrassed"), // 恥ずかしい
        1153670L to Note(0, listOf("cheap"), null), // 安い
        1484150L to Note(0, listOf("secret"), null), // 秘密
        1585650L to Note(0, listOf("box"), null), // 箱
        1175570L to Note(0, listOf("yen (currency of Japan)"), null, "yen"), // 円
        1584460L to Note(0, listOf("10,000", "ten thousand"), null, "ten thousand"), // 万
        1388740L to Note(0, listOf("thousand"), null, "a thousand"), // 千
        1303440L to Note(0, listOf("leaflet", "flyer"), null, "flyer"), // チラシ
        1444610L to Note(2, listOf("to hand over"), null), // 渡す
        1591430L to Note(0, listOf("feeling"), null), // 気持ち
        1177800L to Note(0, listOf("far"), null), // 遠い
        1441870L to Note(0, listOf("to convey"), null, "to pass on"), // 伝える
        1320830L to Note(0, listOf("as a matter of fact", "by the way", "to tell you the truth", "to be honest", "frankly", "actually"), null, "actually"), // 実は
        1421850L to Note(0, listOf("to put"), null), // 置く
        1454080L to Note(0, listOf("road"), null), // 道
        1326980L to Note(0, listOf("to take"), null), // 取る
        1188270L to Note(0, listOf("something"), null), // 何か
        1582670L to Note(0, listOf("two persons", "two people"), null, "two people"), // 二人
        1589040L to Note(0, listOf("to be late"), null), // 遅れる
        1348910L to Note(0, listOf("few"), null), // 少ない
        2607690L to Note(0, listOf("alright", "all right", "right on", "looking good", "OK", "okay"), "said to get going", "okay"), // よし, apart from 大丈夫's "all right" (#2033)
        1404630L to Note(0, listOf("foot", "paw", "arm (of an octopus, squid, etc.)"), null, "foot; paw", replaces = true), // 足, no octopus arm under Kimura-san's foot (#2033)
        1007720L to Note(1, listOf("perfectly", "properly", "exactly", "orderly", "punctually", "regularly", "safely", "in good condition"), null, "properly", replaces = true), // ちゃんと, the pane too; its chapter pin is the sense's number, so the glosses keep this order (#2033)
        1289590L to Note(0, listOf("to be troubled", "to have difficulty", "to be in a fix", "to be at a loss", "to be stumped", "to be embarrassed"), null, "to be in trouble; to be at a loss", replaces = true), // 困る, the pane too (#2023)
        1591420L to Note(0, listOf("to be decided"), null), // 決まる
        1510640L to Note(0, listOf("strange", "odd", "peculiar", "weird", "curious", "eccentric", "funny", "suspicious", "fishy"), null, "strange", replaces = true), // 変, the pane too (#2033)
        1327120L to Note(1, listOf("to keep (i.e. a promise)"), "a promise", "to keep"), // 守る
        1485470L to Note(0, listOf("airplane"), null), // 飛行機
        1467710L to Note(1, listOf("fever"), null), // 熱
        1432680L to Note(0, listOf("painful"), null), // 痛い
        1583720L to Note(0, listOf("(common) cold"), null, "a cold"), // 風邪
        1490220L to Note(0, listOf("hospital"), null), // 病院
        1538160L to Note(0, listOf("medicine"), null, alone = true), // 薬, not "glaze" (#2118)
        1213400L to Note(0, listOf("sweet-tasting", "sweet"), null, "sweet"), // 甘い
        1599400L to Note(0, listOf("to get better"), null), // 治る
        1604890L to Note(0, listOf("eye"), null), // 目
        1597040L to Note(0, listOf("to stand (up)"), null, "to stand"), // 立つ
        1269410L to Note(0, listOf("back", "behind"), null, "behind"), // 後ろ
        1310620L to Note(0, listOf("to stop (moving)"), "moving", "to stop"), // 止まる
        1228650L to Note(0, listOf("to hurry"), null), // 急ぐ
        1548370L to Note(0, listOf("to request", "to beg", "to ask"), "a favor", "to ask"), // 頼む
        1215260L to Note(0, listOf("to be in time (for)"), null, "to be in time"), // 間に合う
        1172400L to Note(0, listOf("lie"), null), // 嘘
        1238680L to Note(0, listOf("to be surprised"), null), // 驚く
        1246700L to Note(0, listOf("shoe", "shoes"), null, "shoes"), // 靴
        1180570L to Note(3, listOf("beside"), null), // 横
        1535780L to Note(0, listOf("of course"), null), // もちろん
        1399790L to Note(0, listOf("cleaning"), null), // 掃除
        1156800L to Note(0, listOf("meaning"), null), // 意味
        1178940L to Note(0, listOf("dirty"), null), // 汚い
        1546300L to Note(0, listOf("business", "things to do"), null, "things to do"), // 用事
        1005110L to Note(0, listOf("come (on)"), null, "come on"), // さあ
        1390930L to Note(0, listOf("to wash"), null), // 洗う
        1214330L to Note(0, listOf("simple", "easy"), null, "easy"), // 簡単
        1180470L to Note(0, listOf("to push"), null), // 押す
        1169250L to Note(0, listOf("to pull"), null), // 引く
        1335750L to Note(0, listOf("heavy"), null), // 重い
        1252560L to Note(0, listOf("light (i.e. not heavy)"), "not heavy", "light"), // 軽い
        1265070L to Note(0, listOf("old", "aged", "ancient", "antiquated", "antique", "timeworn"), "of things", "old"), // 古い, the pane too (#2033)
        1327720L to Note(0, listOf("letter"), null), // 手紙
        1602710L to Note(0, listOf("parents"), null), // 両親
        1334040L to Note(0, listOf("to live (of humans)", "to reside", "to inhabit", "to dwell", "to abide"), "in a place", "to live"), // 住む, the pane too (#2033)
        1387990L to Note(0, listOf("teacher"), null), // 先生
        1324300L to Note(0, listOf("young"), null), // 若い
        1436130L to Note(0, listOf("garden"), null), // 庭
        1414340L to Note(1, listOf("precious"), null), // 大切
        1589730L to Note(0, listOf("shopping"), null), // 買い物
        1587850L to Note(0, listOf("various"), null), // 色々
        1341670L to Note(0, listOf("preparation", "arrangements", "getting ready"), null, "getting ready"), // 準備
        1350040L to Note(0, listOf("to disappear"), null), // 消える
        1508380L to Note(0, listOf("to line up"), null), // 並ぶ
        1499720L to Note(0, listOf("wind"), null), // 風
        1411160L to Note(0, listOf("to lend"), null), // 貸す
        1329015L to Note(0, listOf("alcohol"), null), // お酒
        1414170L to Note(0, listOf("adult"), null), // 大人
        1116840L to Note(0, listOf("present", "gift"), null, "gift"), // プレゼント
        1449540L to Note(0, listOf("to answer"), null), // 答える
        1154330L to Note(0, listOf("dark"), null), // 暗い
        1203090L to Note(0, listOf("stairs"), null), // 階段
        1159980L to Note(0, listOf("doctor"), null), // 医者
        1598550L to Note(0, listOf("to go out (e.g. on an excursion or outing)"), null, "to go out"), // 出かける
        1577280L to Note(4, listOf("free"), "not busy"), // 暇
        // "usually": 木村さん calls his own wife 妻, and others ask after her as 奥さん (#2033).
        1179330L to Note(0, listOf("wife"), "usually someone else's"), // 奥さん
        1218380L to Note(0, listOf("dangerous"), null), // 危ない
        1390020L to Note(0, listOf("river"), null), // 川
        1171010L to Note(0, listOf("right"), "the side", alone = true), // 右, not "the above (in vertical writing)" (#2118)
        1290800L to Note(0, listOf("left"), "the side", alone = true), // 左, as 右
        1580600L to Note(0, listOf("straight (ahead)"), "ahead", "straight"), // まっすぐ
        1444680L to Note(0, listOf("to cross over"), null, "to cross"), // 渡る
        1103090L to Note(0, listOf("bread"), null), // パン
        1257240L to Note(0, listOf("disliking"), null, "to dislike"), // 嫌い
        1237150L to Note(0, listOf("classroom"), null), // 教室
        1379380L to Note(0, listOf("pupil", "student"), "at school", "student"), // 生徒
        1283500L to Note(0, listOf("senior high school", "high school"), null, "high school"), // 高校
        1330290L to Note(0, listOf("lesson", "class"), "a lesson at school", "class"), // 授業: "lesson" alone read as the app's grammar lessons, "class" alone as クラス (#2033)
        1320760L to Note(0, listOf("question"), null), // 質問する
        1001710L to Note(0, listOf("confections", "sweets"), null, "sweets"), // お菓子
        1420010L to Note(0, listOf("boy"), null), // 男の子
        1477950L to Note(0, listOf("hair (on the head)"), null, "hair"), // 髪
        1254760L to Note(3, listOf("rather", "quite"), null, "quite"), // 結構
        1551790L to Note(0, listOf("splendid", "fine", "handsome", "elegant", "imposing", "prominent", "impressive"), null, "impressive", replaces = true), // 立派, the pane too: "fine" alone reads as "okay" (#2033)
        1376470L to Note(0, listOf("to clear up", "to clear away", "to be sunny"), null, "to be sunny"), // 晴れる
        1534520L to Note(0, listOf("tree"), null), // 木
        1194500L to Note(0, listOf("flower"), null), // 花
        1586420L to Note(0, listOf("warm"), null, alone = true), // 暖かい, not "having enough money" (#2118)
        1222840L to Note(0, listOf("season"), null), // 季節
        1012550L to Note(0, listOf("hello (e.g. on phone)"), "on the phone", "hello"), // もしもし
        1603990L to Note(0, listOf("town"), null), // 町
        1201190L to Note(0, listOf("sea"), null), // 海
        1278410L to Note(0, listOf("spacious"), null), // 広い
        1373860L to Note(0, listOf("the world"), null), // 世界
        1157070L to Note(0, listOf("chair"), null), // 椅子
        1384830L to Note(0, listOf("to cut"), null), // 切る
        1532350L to Note(0, listOf("light", "bright"), null, "bright"), // 明るい
        1500940L to Note(0, listOf("clothes (esp. Western clothes)"), null, "clothes", alone = true), // 服, not a counter for doses (#2118)
        1002430L to Note(0, listOf("tea (esp. green or barley)"), null, "tea"), // お茶
        1370760L to Note(0, listOf("to blow (of the wind)"), null, "to blow"), // 吹く
        2015610L to Note(0, listOf("soon"), null), // もうすぐ
        1378860L to Note(0, listOf("life"), null, "daily life"), // 生活
        1597350L to Note(0, listOf("gradually"), null, alone = true), // 段々, not "stairs" (#2118)
        1323080L to Note(0, listOf("car"), null), // 車
        1537370L to Note(0, listOf("vegetable"), null, alone = true), // 野菜, not its slang sense (#2118)
        1006970L to Note(0, listOf("that", "it"), null, alone = true), // それ, not "then" or the archaic "there" (#2118)
        1066710L to Note(0, listOf("supermarket"), null, alone = true), // スーパー, not "telop" or "superheterodyne" (#2118)
        1172830L to Note(1, listOf("driving (a vehicle)"), null, "driving"), // 運転する
        1352320L to Note(0, listOf("to raise"), null), // 上げる
        1533130L to Note(0, listOf("license"), null), // 免許
        1312350L to Note(0, listOf("examination", "exam"), null, "exam"), // 試験
        1206900L to Note(0, listOf("student (esp. a university student)"), "college", "student"), // 学生
        1359240L to Note(1, listOf("traffic light"), null), // 信号
        1426530L to Note(1, listOf("care", "caution"), null, "caution"), // 注意
        1153930L to Note(0, listOf("safety"), null), // 安全
        1206110L to Note(0, listOf("corner"), null), // 角
        1365980L to Note(0, listOf("to advance (spatially)", "to go forward"), null, "to go forward"), // 進む
        1320140L to Note(0, listOf("failure"), null), // 失敗する
        2269050L to Note(1, listOf("suddenly"), null), // 急に
        1342540L to Note(0, listOf("beginning"), null), // 初め
        1344970L to Note(0, listOf("girl"), null), // 女の子
        1212670L to Note(0, listOf("to get used to"), null), // 慣れる
        1079760L to Note(0, listOf("test (of ability, knowledge, etc.)"), null, "test"), // テスト
        1579470L to Note(0, listOf("four"), null), // 四
        1434180L to Note(0, listOf("low (rank, degree, value, content, quality, etc.)"), null, "low"), // 低い
        1284600L to Note(0, listOf("passing (an exam)"), null), // 合格
        1589500L to Note(1, listOf("to alight (e.g. from bus)", "to get off"), null, "to get off"), // 降りる
        1512610L to Note(0, listOf("convenient"), null), // 便利
        1576760L to Note(0, listOf("yellow"), null), // 黄色
        1427900L to Note(0, listOf("to stick"), null), // 貼る
        1553170L to Note(0, listOf("travel", "trip"), null, "trip"), // 旅行
        1600430L to Note(0, listOf("drink"), null), // 飲み物
        1132570L to Note(0, listOf("meter (unit of length)", "meter"), null, "meter"), // メートル
        1602800L to Note(0, listOf("ship", "boat"), null, "boat"), // 船
        1350110L to Note(1, listOf("to turn off (a light, TV, heater, etc.)"), "a light", "to turn off"), // 消す
        1080510L to Note(0, listOf("television"), null), // テレビ
        1268060L to Note(0, listOf("five"), null), // 五
        1461140L to Note(0, listOf("two"), null), // 二
        1324520L to Note(0, listOf("weak", "frail", "delicate", "tender", "unskilled", "weak (wine)"), null, "weak"), // 弱い
        1426250L to Note(0, listOf("noon"), null), // 昼
        1084810L to Note(0, listOf("toilet"), null), // トイレ
        1313000L to Note(0, listOf("tooth"), null), // 歯
        1582820L to Note(0, listOf("entrance"), null), // 入口
        1416400L to Note(0, listOf("to take off (clothes, shoes, etc.)"), "clothes or shoes", "to take off"), // 脱ぐ
        1269350L to Note(0, listOf("later (on)"), null, "later"), // 後で
        2147990L to Note(2, listOf("height"), null), // 背
        1352570L to Note(0, listOf("to ascend", "to go up", "to climb"), null, "to climb"), // 登る
        1579080L to Note(0, listOf("(approximate) time", "around", "about", "toward"), "as in 子供の頃, childhood", "days"), // 頃: every story use written in kanji is a time in one's life (子供の頃, あの頃, 先生だった頃, ここに来た頃); "around" a time is ごろ, in kana, read as grammar (#2078)
        1249960L to Note(0, listOf("brothers and sisters", "siblings"), null, "siblings"), // 兄弟
        1008190L to Note(0, listOf("dull", "uninteresting", "boring"), null, "boring"), // つまらない
        1597150L to Note(0, listOf("tobacco", "cigarette"), null, "cigarette"), // たばこ
        // 吸う: every foundation use is smoking (たばこを吸う); the sense's third gloss, in plain words.
        1228260L to Note(0, listOf("to breathe in", "to inhale", "to smoke (a cigarette, etc.)"), null, "to smoke"), // 吸う
        1560670L to Note(0, listOf("corridor", "hallway"), null, "hallway"), // 廊下
        1215230L to Note(0, listOf("space (between)"), "between", "space"), // 間
        1514840L to Note(0, listOf("grave"), null), // 墓
        1581930L to Note(0, listOf("younger brother"), null, alone = true), // 弟, as 兄 (#2118)
        1173720L to Note(0, listOf("movie"), null), // 映画
        1538440L to Note(0, listOf("to dance (orig. a hopping dance)"), null, "to dance"), // 踊る
        1468060L to Note(1, listOf("age"), null), // 年
        2839962L to Note(0, listOf("zero"), null), // ゼロ
        1547450L to Note(0, listOf("to dash over oneself (e.g. water)"), null, "to pour water over oneself"), // 浴びる
        1296400L to Note(0, listOf("to be"), "things"), // ある
        1512130L to Note(0, listOf("to return (something)"), null, "to give back"), // 返す
        1316140L to Note(0, listOf("clock", "watch"), null), // 時計
        1123880L to Note(1, listOf("push-button", "button"), null, "button"), // ボタン
    )

    /**
     * Wordings for a sense other than the card's, which a line pins (#888) where the dictionary's English reads
     * wrong in the pane and on the end page: 出る said of a voice (声が出ない) is its "to be produced", shown "to
     * come out (a voice)". Cards never show them, as a card asks [byWord]'s sense.
     */
    val otherSenses: Map<Long, List<Note>> = mapOf(
        1338240L to listOf(Note(12, listOf("to be produced"), "a voice", "to come out")), // 出る
    )
}
