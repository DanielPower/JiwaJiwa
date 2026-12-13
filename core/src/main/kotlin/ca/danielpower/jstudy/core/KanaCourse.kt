package ca.danielpower.jstudy.core

enum class Script { HIRAGANA, KATAKANA }

/** Which kana you could already read when you started (setup's Kana page), so they're never taught. */
enum class KanaKnown(val value: String) {
    BOTH("both"),
    HIRAGANA("hiragana"),
    NONE("none"),
    ;

    fun covers(script: Script) = when (this) {
        BOTH -> true
        HIRAGANA -> script == Script.HIRAGANA
        NONE -> false
    }

    /** What setup says they'll get, or null with nothing to learn. A hiragana reader has only katakana to come (#1431). */
    val plan: KanaPlan? get() = when (this) {
        BOTH -> null
        // Katakana's days are 5 to 8 kana, as its rows fill them (KanaDrillTest).
        HIRAGANA -> KanaPlan("You'll learn katakana, about 5 to ${KanaRules.NEW_PER_DAY} new kana a day. $ROMAJI_LINE", "ユキ")
        // What a daily learner gets, not the allowances (#1554): three warm-ups' rows, then the other two, which
        // is under day two's allowance, then whole rows up to the day's most, some days only one kana (KanaDrillTest).
        NONE -> KanaPlan(
            "You'll learn about ${KanaRules.allowance(0)} new kana on the first day, about 10 on the second, " +
                "then up to about ${KanaRules.NEW_PER_DAY} a day. $ROMAJI_LINE",
            "ついに",
        )
    }

    companion object {
        /** Unset is both: installs from before kana came back already read them. */
        fun of(value: String?) = entries.firstOrNull { it.value == value } ?: BOTH
    }
}

/** Setup's [line] on the kana to come, and a word of them ([example]) to show romaji coming off. */
data class KanaPlan(val line: String, val example: String)

private const val ROMAJI_LINE = "Until you've practiced a kana, stories write its sound above it in English letters, called romaji."

/**
 * One kana as it's taught and read: a single character, a combination such
 * as きゃ, or a mark such as っ and ー, whose sound depends on its neighbours.
 */
data class KanaUnit(
    val text: String,
    val script: Script,
    /** How it's read, in Hepburn romaji. For a mark, what it does. */
    val romaji: String,
    val mark: Boolean = false,
    val note: String? = null,
)

/**
 * A page before a set, on what's new in it, shown once as the set comes in:
 * the vowels before the first row, ゛ before the first voiced row, and so on,
 * in the course's order. Saved by name, so the order can change.
 */
enum class KanaLesson {
    VOWELS, SMALL_TSU, DAKUTEN, HANDAKUTEN, SMALL_YA, KATAKANA, LONG_VOWEL, BORROWED;

    /**
     * Whether the page says all its set's intro would, so it goes straight on
     * to practice: the vowels' and the borrowed sounds' rows, which the page
     * lists itself, only the day's (#1689), and っ and ー, whose intro would only
     * say again what the page just did (#1669; #1599 cut it to the row).
     * The app's `KanaStep.Lesson.goesToPractice` also checks that day's intro has no news of its own.
     */
    val isSetIntro: Boolean get() = this == VOWELS || this == SMALL_TSU || this == LONG_VOWEL || this == BORROWED
}

/** Kana learned together: a row of the chart, or two rows of combinations, after its [lesson] if it has one. */
data class KanaSet(val kana: List<String>, val script: Script, val lesson: KanaLesson? = null)

/** Every kana unit, how a text splits into them, and the course that teaches them. */
object KanaCourse {
    /** The chart's rows: the vowels, then a consonant before each. */
    private val basic = listOf(
        listOf("あ" to "a", "い" to "i", "う" to "u", "え" to "e", "お" to "o"),
        listOf("か" to "ka", "き" to "ki", "く" to "ku", "け" to "ke", "こ" to "ko"),
        listOf("さ" to "sa", "し" to "shi", "す" to "su", "せ" to "se", "そ" to "so"),
        listOf("た" to "ta", "ち" to "chi", "つ" to "tsu", "て" to "te", "と" to "to"),
        listOf("な" to "na", "に" to "ni", "ぬ" to "nu", "ね" to "ne", "の" to "no"),
        listOf("は" to "ha", "ひ" to "hi", "ふ" to "fu", "へ" to "he", "ほ" to "ho"),
        listOf("ま" to "ma", "み" to "mi", "む" to "mu", "め" to "me", "も" to "mo"),
        listOf("や" to "ya", "ゆ" to "yu", "よ" to "yo"),
        listOf("ら" to "ra", "り" to "ri", "る" to "ru", "れ" to "re", "ろ" to "ro"),
        listOf("わ" to "wa", "を" to "o", "ん" to "n"),
    )

    /** The rows that take ゛, then the one that takes ゜. */
    private val voiced = listOf(
        listOf("が" to "ga", "ぎ" to "gi", "ぐ" to "gu", "げ" to "ge", "ご" to "go"),
        listOf("ざ" to "za", "じ" to "ji", "ず" to "zu", "ぜ" to "ze", "ぞ" to "zo"),
        listOf("だ" to "da", "ぢ" to "ji", "づ" to "zu", "で" to "de", "ど" to "do"),
        listOf("ば" to "ba", "び" to "bi", "ぶ" to "bu", "べ" to "be", "ぼ" to "bo"),
        listOf("ぱ" to "pa", "ぴ" to "pi", "ぷ" to "pu", "ぺ" to "pe", "ぽ" to "po"),
    )

    /** Each kana that ends in i, with small ゃ ゅ ょ. */
    private val combined = listOf(
        listOf("きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo"),
        listOf("しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho"),
        listOf("ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho"),
        listOf("にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo"),
        listOf("ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo"),
        listOf("みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo"),
        listOf("りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo"),
        listOf("ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo"),
        listOf("じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo"),
        listOf("びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo"),
        listOf("ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo"),
    )

    /**
     * [combined] in the order they're taught: じゃ, the stories' most common, moves up beside ちゃ, which sounds
     * alike, so it reads as kana from day 20 instead of 26 (#1959).
     */
    private val combinedCourse = listOf(0, 1, 2, 8, 3, 4, 5, 6, 7, 9, 10).map { combined[it] }

    /** Katakana spellings for sounds Japanese borrowed, with no hiragana twin, a set a row. */
    private val loanSounds = listOf(
        listOf("ファ" to "fa", "フィ" to "fi", "フェ" to "fe", "フォ" to "fo", "ヴ" to "vu"),
        listOf("ティ" to "ti", "ディ" to "di", "トゥ" to "tu", "ドゥ" to "du"),
        listOf("シェ" to "she", "チェ" to "che", "ジェ" to "je", "ウィ" to "wi", "ウェ" to "we", "ウォ" to "wo"),
    )

    private val borrowed = loanSounds.flatten().map { it.first }.toSet()

    /**
     * Katakana's plain rows by their place in [basic], in the order they're taught: the vowels, the k and y
     * rows, the r and w rows, the s row, then t, m, h and n. Each day's two short rows fit in one day's eight.
     */
    private val KATAKANA_ROWS = listOf(0, 1, 7, 8, 9, 2, 3, 6, 5, 4)

    private val notes = mapOf(
        "ぢ" to "Sounds like じ. Rare: mostly in words like はなぢ.",
        "づ" to "Sounds like ず. Rare: mostly in words like つづく.",
        "を" to "Said \"o\". Only used to mark an object.",
        "ん" to "Said \"n\", or \"m\" before b, m and p.",
        // Their examples use only kana taught by the h row, each with its romaji and English (#609).
        "は" to "Said \"wa\" when it marks the topic: あなたは (anata wa), “as for you”.",
        "へ" to "Said \"e\" when it means \"to\": いえへ (ie e), “to the house”.",
        // A mark's example is a practice word (#285). Only ッ has one, as it has no lesson (#1599).
        "ッ" to "アレックス is arekkusu.",
        // ユ's set brings キ, so the first person a learner meets reads as kana (#1915).
        "ユ" to "ユキ, Yuki's name, is yuki.",
        "ヲ" to "Said \"o\". Hardly ever seen.",
        "ヂ" to "Sounds like ジ. Very rare.",
        "ヅ" to "Sounds like ズ. Very rare.",
    )

    /**
     * The course, in order: hiragana's rows, then っ, which isn't a row and
     * is in so many words that it shouldn't wait behind the combinations
     * (#1146); then its ゛ and ゜ rows, so a voiced kana is learned as a plain
     * one with a mark, not a new shape; then its combinations, two rows a
     * set. Then katakana's rows, in the order the stories need them, with
     * ッ after the s row and ー, after its lesson, after the m row; then its
     * ゛ and ゜ rows, combinations and spellings for borrowed sounds. Each new
     * idea comes after a lesson; ッ needs none, as it works just as っ does. A
     * day brings in whole sets, up to [KanaRules.NEW_PER_DAY] kana
     * ([KanaState.todaysSets]).
     *
     * This is the order within each script, not between them: once
     * [plainHiragana] is learned, katakana and the rest of hiragana take
     * turns, a day each (#1279, [KanaState.scriptOn]).
     */
    val sets: List<KanaSet> = buildList {
        fun hiragana(kana: List<Pair<String, String>>, lesson: KanaLesson? = null) = add(KanaSet(kana.map { it.first }, Script.HIRAGANA, lesson))
        fun katakana(kana: List<Pair<String, String>>, lesson: KanaLesson? = null) =
            add(KanaSet(kana.map { Kana.toKatakana(it.first) }, Script.KATAKANA, lesson))
        basic.forEachIndexed { i, row -> hiragana(row, if (i == 0) KanaLesson.VOWELS else null) }
        add(KanaSet(listOf("っ"), Script.HIRAGANA, KanaLesson.SMALL_TSU))
        voiced.forEachIndexed { i, row -> hiragana(row, if (i == 0) KanaLesson.DAKUTEN else if (i == voiced.lastIndex) KanaLesson.HANDAKUTEN else null) }
        combinedCourse.chunked(2).forEachIndexed { i, rows -> hiragana(rows.flatten(), if (i == 0) KanaLesson.SMALL_YA else null) }
        // Katakana's rows come in the order the stories need them (#1374), so their names and words read as kana
        // soon after katakana starts: ユキ with the k and y rows, アレックス once the r, w and s rows bring ッ, ケンタ
        // with the t row, ラーメン once the m row brings ー, then ミホ and コーヒー with the h row.
        for (row in KATAKANA_ROWS) {
            katakana(basic[row], if (row == 0) KanaLesson.KATAKANA else null)
            if (row == 2) add(KanaSet(listOf("ッ"), Script.KATAKANA))
            if (row == 6) add(KanaSet(listOf("ー"), Script.KATAKANA, KanaLesson.LONG_VOWEL))
        }
        // ゲーム and ゴミ, then コンビニ, ボン and ビール.
        for (row in listOf(0, 3, 2, 1, 4)) katakana(voiced[row])
        combinedCourse.chunked(2).forEach { katakana(it.flatten()) }
        loanSounds.forEachIndexed { i, row -> add(KanaSet(row.map { it.first }, Script.KATAKANA, if (i == 0) KanaLesson.BORROWED else null)) }
    }

    /** Hiragana's plain rows and っ, all learned before katakana starts (#1279). */
    val plainHiragana: Set<String> = (basic.flatten().map { it.first } + "っ").toSet()

    /** Every hiragana the course teaches: its plain rows, っ, ゛ and ゜ rows and combinations. */
    val hiragana: Set<String> by lazy { sets.filter { it.script == Script.HIRAGANA }.flatMapTo(HashSet()) { it.kana } }

    /** Every unit: hiragana, then katakana, each in the chart's order (the course's, [sets], differs for katakana and for hiragana's combinations). */
    val units: List<KanaUnit> = buildList {
        for (script in Script.entries) {
            for (group in listOf(basic, voiced, combined)) {
                for ((hiragana, romaji) in group.flatten()) {
                    val text = if (script == Script.HIRAGANA) hiragana else Kana.toKatakana(hiragana)
                    add(KanaUnit(text, script, romaji, note = notes[text]))
                }
                if (script == Script.HIRAGANA && group === basic) add(KanaUnit("っ", script, "small tsu", mark = true))
            }
            if (script == Script.KATAKANA) {
                add(KanaUnit("ッ", script, "small tsu", mark = true, note = notes["ッ"]))
                add(KanaUnit("ー", script, "long vowel", mark = true))
                for ((text, romaji) in loanSounds.flatten()) add(KanaUnit(text, script, romaji))
            }
        }
    }

    private val byText = units.associateBy { it.text }

    /**
     * How many of the chart's columns [text]'s row has: three for two kana (the combinations, きゃ きゅ きょ, and
     * borrowed sounds, ファ フィ), which at five a row wrapped at large text (#2071), else five.
     */
    fun chartColumns(text: String): Int = if (text.length == 2) 3 else 5

    /**
     * Each kana's example word, with its meaning, all picked by hand: common
     * and short, using only kana from its own set or the sets before it, so
     * it can be read when the set is new. A kana without one shows none: a
     * plain katakana (the katakana lesson pairs each with its hiragana), a
     * sound with no everyday word, one with a note of its own (ぢ, ッ), or a mark
     * whose lesson has its words (っ, ー).
     */
    val examples: Map<String, Pair<String, String>> = mapOf(
        "あ" to ("あお" to "blue"), "い" to ("いえ" to "house"), "う" to ("うえ" to "above"), "え" to ("え" to "picture"), "お" to ("おおい" to "many"),
        "か" to ("かお" to "face"), "き" to ("き" to "tree"), "く" to ("いく" to "go"), "け" to ("いけ" to "pond"), "こ" to ("ここ" to "here"),
        "さ" to ("かさ" to "umbrella"), "し" to ("あし" to "foot"), "す" to ("すし" to "sushi"), "せ" to ("せき" to "seat"), "そ" to ("そこ" to "there"),
        "た" to ("たこ" to "octopus"), "ち" to ("くち" to "mouth"), "つ" to ("つくえ" to "desk"), "て" to ("て" to "hand"), "と" to ("そと" to "outside"),
        "な" to ("なつ" to "summer"), "に" to ("にく" to "meat"), "ぬ" to ("いぬ" to "dog"), "ね" to ("ねこ" to "cat"), "の" to ("きのこ" to "mushroom"),
        "は" to ("はな" to "flower"), "ひ" to ("ひと" to "person"), "ふ" to ("ふね" to "boat"), "へ" to ("へそ" to "belly button"), "ほ" to ("ほし" to "star"),
        "ま" to ("いま" to "now"), "み" to ("みみ" to "ear"), "む" to ("むし" to "bug"), "め" to ("あめ" to "rain"), "も" to ("もも" to "peach"),
        "や" to ("やま" to "mountain"), "ゆ" to ("ゆき" to "snow"), "よ" to ("よむ" to "read"),
        "ら" to ("そら" to "sky"), "り" to ("とり" to "bird"), "る" to ("よる" to "night"), "れ" to ("これ" to "this"), "ろ" to ("いろ" to "color"),
        "わ" to ("わたし" to "I"), "を" to ("を" to "marks the object (said o)"), "ん" to ("ほん" to "book"),
        // ア イ ウ エ オ alone spell hardly a word, so none of the set has one; nor do ヤ and ル, early in the
        // course (#1374), with no common word of the rows before them.
        "カ" to ("カカオ" to "cacao"), "キ" to ("キウイ" to "kiwi"), "ケ" to ("ケア" to "care"), "コ" to ("ココア" to "cocoa"),
        "ス" to ("アイス" to "ice cream"),
        "タ" to ("タコス" to "tacos"), "テ" to ("テキスト" to "textbook"), "ト" to ("テスト" to "test"),
        "ナ" to ("ナイス" to "nice"), "ニ" to ("テニス" to "tennis"), "ネ" to ("ネクタイ" to "necktie"),
        "ハ" to ("ハム" to "ham"), "フ" to ("マフラー" to "scarf"), "ヘ" to ("ヘア" to "hair"), "ホ" to ("ホテル" to "hotel"),
        "マ" to ("マイク" to "mic"), "ミ" to ("ミス" to "mistake"), "ム" to ("タイム" to "time"), "メ" to ("メモ" to "memo"), "モ" to ("モカ" to "mocha"),
        "ラ" to ("コアラ" to "koala"), "リ" to ("クリア" to "clear"), "レ" to ("レア" to "rare"), "ロ" to ("アロエ" to "aloe"),
        "ワ" to ("ワイン" to "wine"), "ン" to ("エアコン" to "air conditioner"),
        "ヒ" to ("コーヒー" to "coffee"),
        // The ゛ rows (#1552): words the stories use, glossed as they use them, as the dictionary's first sense
        // gave すごい as "terrible". No story word with デ or ゾ can be read when they're new.
        "が" to ("ありがとう" to "thank you"), "ぎ" to ("つぎ" to "next"), "ぐ" to ("すぐ" to "right away"),
        "げ" to ("げんき" to "well"), "ご" to ("すごい" to "amazing"),
        "ざ" to ("ありがとうございます" to "thank you (polite)"), "じ" to ("はじめまして" to "nice to meet you"), "ず" to ("みず" to "water"),
        "ぜ" to ("ぜんぜん" to "not at all"), "ぞ" to ("かぞく" to "family"),
        "だ" to ("まだ" to "still"), "で" to ("でも" to "but"), "ど" to ("どこ" to "where"),
        "ば" to ("がんばる" to "do your best"), "び" to ("はなび" to "fireworks"), "ぶ" to ("たぶん" to "probably"),
        "べ" to ("たべる" to "eat"), "ぼ" to ("ぼく" to "I (male)"),
        "ガ" to ("マンガ" to "manga"), "ギ" to ("ギター" to "guitar"), "グ" to ("グレー" to "gray"),
        "ゲ" to ("ゲーム" to "game"), "ゴ" to ("ゴミ" to "trash"),
        "バ" to ("バイト" to "part-time job"), "ビ" to ("ビル" to "building"), "ブ" to ("ライブ" to "gig"),
        "ベ" to ("ベース" to "bass"), "ボ" to ("ボタン" to "button"),
        "ダ" to ("カナダ" to "Canada"), "デ" to ("デート" to "date"), "ド" to ("ドア" to "door"),
        // ザ's word would be ヤクザ; デザート is readable once ザ comes after ダ (#1374).
        "ザ" to ("デザート" to "dessert"), "ジ" to ("ステージ" to "stage"), "ズ" to ("ズボン" to "pants"),
        "ゼ" to ("ゼロ" to "zero"), "ゾ" to ("ゾウ" to "elephant"),
        // From the ゜ rows on (#1448): words a beginner meets, most of them in the stories, as the dictionary's
        // pick for a rare sound was a mimetic word (きょとん, ごにょごにょ). A sound with no everyday word (にょ,
        // ヒュ) has none, and its intro gives just how it's built.
        "ぱ" to ("しんぱい" to "worry"), "ぴ" to ("えんぴつ" to "pencil"), "ぷ" to ("きっぷ" to "ticket"),
        "ぺ" to ("ぺこぺこ" to "starving"), "ぽ" to ("さんぽ" to "walk"),
        "きゃ" to ("おきゃくさん" to "customer"), "きゅ" to ("きゅう" to "nine"), "きょ" to ("きょう" to "today"),
        "しゃ" to ("しゃしん" to "photo"), "しゅ" to ("しゅうまつ" to "weekend"), "しょ" to ("いっしょに" to "together"),
        "ちゃ" to ("おちゃ" to "tea"), "ちゅ" to ("とちゅう" to "on the way"), "ちょ" to ("ちょっと" to "a little"),
        "にゅ" to ("にゅうがく" to "starting school"),
        "ひゃ" to ("ひゃく" to "hundred"), "みょ" to ("みょうじ" to "surname"),
        "りゅ" to ("りゅうがく" to "studying abroad"), "りょ" to ("りょうり" to "cooking"),
        "ぎゃ" to ("ぎゃく" to "opposite"), "ぎゅ" to ("ぎゅうにゅう" to "milk"), "ぎょ" to ("にんぎょう" to "doll"),
        "じゃ" to ("じゃあ" to "well then"), "じゅ" to ("じゅう" to "ten"), "じょ" to ("だいじょうぶ" to "all right"),
        "びゃ" to ("さんびゃく" to "three hundred"), "びょ" to ("びょういん" to "hospital"),
        "ぴゃ" to ("はっぴゃく" to "eight hundred"),
        "パ" to ("パン" to "bread"), "ピ" to ("ピアノ" to "piano"), "プ" to ("プレゼント" to "present"),
        "ペ" to ("ペン" to "pen"), "ポ" to ("ポスター" to "poster"),
        "キャ" to ("キャラ" to "character"), "キュ" to ("バーベキュー" to "barbecue"),
        "シャ" to ("シャツ" to "shirt"), "シュ" to ("シューズ" to "shoes"), "ショ" to ("マンション" to "apartment building"),
        "チャ" to ("チャンス" to "chance"), "チュ" to ("シチュー" to "stew"), "チョ" to ("チョコ" to "chocolate"),
        "ニュ" to ("ニュース" to "news"),
        "ミュ" to ("ミュージシャン" to "musician"),
        "リュ" to ("リュック" to "backpack"),
        "ギャ" to ("ギャラリー" to "gallery"), "ギュ" to ("レギュラー" to "regular"), "ギョ" to ("ギョーザ" to "gyoza"),
        "ジャ" to ("ジャム" to "jam"), "ジュ" to ("ジュース" to "juice"), "ジョ" to ("ジョーク" to "joke"),
        "ビュ" to ("デビュー" to "debut"),
        "ピュ" to ("コンピューター" to "computer"),
        "ファ" to ("ファン" to "fan (of a band or team)"), "フィ" to ("オフィス" to "office"), "フェ" to ("カフェ" to "café"), "フォ" to ("フォーク" to "fork"),
        "ティ" to ("パーティー" to "party"), "ディ" to ("ディナー" to "dinner"), "トゥ" to ("タトゥー" to "tattoo"),
        "シェ" to ("シェアハウス" to "share house"), "チェ" to ("チェック" to "check"), "ジェ" to ("プロジェクト" to "project"),
        "ウィ" to ("ハロウィン" to "Halloween"), "ウェ" to ("ウェブ" to "web"), "ウォ" to ("ウォーキング" to "walking"),
    )

    /** The example words made of more than one word, by their words (#1573). */
    private val phrases: Map<String, List<String>> = mapOf("ありがとうございます" to listOf("ありがとう", "ございます"))

    fun unit(text: String): KanaUnit? = byText[text]

    /** The course's first sets, which the kana prologue teaches before the stories, a set a warm-up. */
    const val PROLOGUE_SETS = 5

    /**
     * The set kana warm-up [n] teaches: warm-up n (counting from 1) teaches the course's nth set, the
     * vowels then a row at a time. Null past the prologue's [PROLOGUE_SETS].
     */
    fun warmUpSet(n: Int): KanaSet? = sets.getOrNull(n - 1)?.takeIf { n <= PROLOGUE_SETS }

    /** What a learner reads before the stories: the vowels and the か, さ, た and な rows. */
    val prologue: Set<String> by lazy { (1..PROLOGUE_SETS).flatMap { warmUpSet(it)!!.kana }.toSet() }

    /** The course's kana in [text], each once, in order: names and speaker labels too, but not furigana. */
    fun inText(text: String): List<String> = segments(text).filter { unit(it) != null }.distinct()

    /**
     * An example word's line in [text]'s intro: "in あお (ao), “blue”". The
     * romaji lets a word with kana not learned yet be read; a word that's
     * the kana alone (え) has its sound beside it already. A word spelled in
     * kanji gives its reading too: "in 駅 (えき, eki)", and a name just itself: "in アレックス (arekkusu)".
     * A phrase's romaji has its words apart ("arigatou gozaimasu"), and its kana a zero-width space between
     * them, the one place a narrow line may break it.
     */
    fun exampleLine(text: String, word: String, reading: String, meaning: String): String {
        val sound = (phrases[reading] ?: listOf(reading)).joinToString(" ") { Romaji.of(it) }
        val written = phrases[word]?.joinToString("\u200B") ?: word
        val shown = when {
            word == text -> word
            word == reading -> "$written ($sound)"
            else -> "$written ($reading, $sound)"
        }
        // A name (アレックス) has no meaning to give.
        return when {
            meaning.isEmpty() -> "in $shown"
            else -> "in $shown, “$meaning”"
        }
    }

    /**
     * [text] split into kana units, longest first so きょう is きょ and う,
     * with anything else (kanji, punctuation, a lone small ぁ) as its own
     * one-character piece.
     */
    fun segments(text: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            if (i + 1 < text.length && text.substring(i, i + 2) in byText) {
                out.add(text.substring(i, i + 2))
                i += 2
            } else {
                out.add(text.substring(i, i + 1))
                i++
            }
        }
        return out
    }

    /** The units it takes to read [text]. */
    fun unitsIn(text: String): List<KanaUnit> = segments(text).mapNotNull { byText[it] }

    /**
     * Whether [text] has a kana in [set], a combination (きゃ) counting as itself: the one test of
     * whether a word gets romaji, with [KanaState.unread] or [KanaState.unclear] as [set].
     */
    fun anyIn(text: String, set: Set<String>): Boolean = unitsIn(text).any { it.text in set }

    /** The kana [text] is built on: か for が, は for ぱ, き for きゃ, ぎ for ぎゃ, フ for ファ; null for one that isn't. */
    fun base(text: String): String? {
        val unit = byText[text] ?: return null
        if (unit.mark) return null
        return if (text.length == 2) text.substring(0, 1) else KanaLooks.dakuten(text)
    }

    /**
     * How a voiced or combined kana is built, in a line for its intro:
     * "フ with ゛ · fu → bu", "き + small ゃ · kya". Null for the rest.
     */
    fun built(text: String): String? {
        val unit = byText[text] ?: return null
        val base = base(text)?.let { byText[it] } ?: return null
        if (text.length == 2) return "${base.text} + small ${text.substring(1)} · ${unit.romaji}"
        return "${base.text} with ${mark(text)} · ${base.romaji} → ${unit.romaji}"
    }

    /** Whether [text] is one kana with ゛ (だ, ガ), not ゜ or a combination. */
    fun voiced(text: String): Boolean =
        text.length == 1 && base(text) != null && java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).endsWith("\u3099")

    /** ゜ for a kana that has one (ぱ), else ゛. */
    private fun mark(text: String) =
        if (java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).endsWith("\u309A")) "゜" else "゛"

    /**
     * A set's first line on its intro: its row and the rule the row follows,
     * worked out from the chart, so a kana that bends it is named: "The k
     * row: k + each vowel.", "The s row: s + each vowel, except し, said
     * shi.", "The k row with ゛: k becomes g.", "き and し with small ゃ ゅ ょ."
     * Empty for a mark's set (っ, ッ, ー): っ and ー have just had their lesson,
     * and ッ's row says what it does (#1599).
     */
    fun introLine(set: KanaSet): String {
        val units = set.kana.mapNotNull { byText[it] }
        if (units.all { it.mark }) return ""
        val first = units.first()
        val base = base(first.text)?.let { byText[it] }
        val line = when {
            units.any { it.text in borrowed } -> "Sounds from other languages"
            first.text.length == 2 ->
                "${units.map { it.text.substring(0, 1) }.distinct().joinToString(" and ")} with small ${units.map { it.text.substring(1) }.distinct().joinToString(" ")}"
            base != null -> {
                val from = base.romaji.dropLast(1)
                val to = first.romaji.dropLast(1)
                "The $from row with ${mark(first.text)}: $from becomes $to" + except(units.filter { it.romaji != to + byText.getValue(base(it.text)!!).romaji.last() })
            }
            first.romaji.length == 1 -> "The five vowels"
            else -> {
                val consonant = first.romaji.dropLast(1)
                val n = units.find { it.romaji == "n" }
                val row = units.filter { it != n }
                val odd = except(row.filter { it.romaji != consonant + it.romaji.last() })
                when {
                    n != null -> "The $consonant row, which keeps only ${row.joinToString(" and ") { it.text }}, then ${n.text}"
                    row.size == 5 -> "The $consonant row: $consonant + each vowel$odd"
                    else -> "The $consonant row: $consonant + ${row.map { it.romaji.last() }.let { v -> v.dropLast(1).joinToString(", ") + " and " + v.last() }}$odd"
                }
            }
        }
        return "$line. Tap one to hear it."
    }

    /**
     * A set's name, for a card that names the set rather than just "Kana" (#1327): "Katakana · the vowels",
     * "Hiragana · the k row with ゛", "Hiragana · combinations".
     */
    fun setName(set: KanaSet): String {
        val script = if (set.script == Script.KATAKANA) "Katakana" else "Hiragana"
        val units = set.kana.mapNotNull { byText[it] }
        val first = units.firstOrNull() ?: return script
        val what = when {
            units.all { it.mark } -> units.joinToString(" and ") { if (it.text == "ー") "ー" else "small ${it.text}" }
            units.any { it.text in borrowed } -> "borrowed sounds"
            first.text.length == 2 -> "combinations"
            base(first.text) != null -> "the ${byText.getValue(base(first.text)!!).romaji.dropLast(1)} row with ${mark(first.text)}"
            first.romaji in listOf("a", "i", "u", "e", "o") -> "the vowels"
            // ん and を travel in わ's set, which starts with わ, so a row's first kana always has a consonant.
            else -> "the ${first.romaji.dropLast(1)} row"
        }
        return "$script · $what"
    }

    /** ", except し, said shi", for the kana in a row that don't follow it. */
    private fun except(odd: List<KanaUnit>) =
        if (odd.isEmpty()) "" else ", except " + odd.joinToString(", and ") { "${it.text}, said ${it.romaji}" }
}

/**
 * A kana easy to take for [like], met already or in the same set, and how to tell them apart; or a katakana
 * beside the hiragana it looks like and sounds the same as ([sameSound]), which is a help to it.
 */
data class KanaLookNote(val kana: String, val like: List<String>, val tell: String) {
    /** A katakana beside its own hiragana (カ and か): not a mix-up, as both say ka, nor a wrong answer for it. */
    val sameSound: Boolean get() = like.all { it != kana && Kana.toHiragana(kana) == it }
}

/** Kana that are easy to mistake for each other, for choosing wrong answers, and the worst of them pointed out as they come in. */
object KanaLooks {
    /**
     * The worst lookalikes, each told apart on the intro of the set that
     * brings in the later one, whatever row the other is in (Daniel,
     * 2026-10-20: ぬ and め differ only in a loop, ね and れ, る and ろ).
     */
    private val notes = listOf(
        KanaLookNote("お", listOf("あ"), "お has a short stroke at the top right; あ doesn't."),
        KanaLookNote("さ", listOf("き"), "き has two crossbars; さ has one."),
        KanaLookNote("ち", listOf("さ"), "Their curves face opposite ways: さ's opens to the right, ち's to the left."),
        KanaLookNote("め", listOf("ぬ"), "ぬ ends in a loop; め doesn't."),
        KanaLookNote("り", listOf("い"), "In い, the left stroke is the longer; in り, the right one."),
        KanaLookNote("れ", listOf("ね"), "ね ends in a loop; れ kicks out to the right."),
        KanaLookNote("ろ", listOf("る"), "る ends in a loop; ろ doesn't."),
        KanaLookNote("わ", listOf("ね", "れ"), "ね ends in a loop, れ kicks out, and わ curves round."),
        // Katakana, in the order they're taught (#1375): the ones a katakana is easy to take for, and the
        // hiragana it looks like and sounds the same as, which helps rather than trips ([KanaLookNote.sameSound]).
        KanaLookNote("カ", listOf("か"), "Both ka: カ is か without its last stroke."),
        KanaLookNote("キ", listOf("き"), "Both ki: キ is き without the curve at the bottom."),
        KanaLookNote("ケ", listOf("け"), "Both ke: ケ is け with sharper, slanted strokes."),
        KanaLookNote("ケ", listOf("ク"), "ク's top bends down at its end; ケ's runs straight, with a stroke falling from its middle."),
        KanaLookNote("ヤ", listOf("や"), "Both ya: ヤ is や without its short middle stroke."),
        KanaLookNote("ユ", listOf("コ"), "ユ's bottom line runs out past its side; コ's stops at the corner."),
        KanaLookNote("リ", listOf("り"), "Both ri, and nearly the same shape: リ's strokes are straighter."),
        KanaLookNote("レ", listOf("ル"), "レ is one stroke; ル adds a stroke on the left."),
        KanaLookNote("ワ", listOf("ウ"), "ウ has a short stroke on top; ワ doesn't."),
        KanaLookNote("セ", listOf("せ"), "Both se: セ is せ with one stroke fewer."),
        KanaLookNote("ソ", listOf("ン"), "ソ's long stroke sweeps down from the top; ン's sweeps up from the bottom."),
        KanaLookNote("タ", listOf("ク"), "タ is ク with one more stroke, across the middle."),
        KanaLookNote("ツ", listOf("シ"), "ツ's short strokes sit on top, and its long one sweeps down; シ's sit on the left, and its long one sweeps up."),
        KanaLookNote("テ", listOf("チ"), "チ starts with a short slanted stroke; テ, with two flat lines."),
        KanaLookNote("マ", listOf("ア"), "ア ends in a long stroke down to the left; マ, in a short tick to the right."),
        KanaLookNote("モ", listOf("も"), "Both mo: モ's down stroke starts at its top bar; も's starts above it."),
        KanaLookNote("フ", listOf("ウ", "ワ"), "フ is one stroke; ワ adds a short one on the left, and ウ one on top too."),
        KanaLookNote("ヘ", listOf("へ"), "Both he, and the same shape."),
        KanaLookNote("ヌ", listOf("ス"), "ヌ's short stroke cuts across the long one; ス's grows out of it."),
        KanaLookNote("ニ", listOf("に"), "Both ni: ニ is に without its left stroke."),
        KanaLookNote("ベ", listOf("べ"), "Both be, and the same shape."),
        KanaLookNote("ペ", listOf("ぺ"), "Both pe, and the same shape."),
    )

    /** The notes for the new kana in [texts], in their order. */
    fun notesFor(texts: List<String>): List<KanaLookNote> = notes.filter { it.kana in texts }.sortedBy { texts.indexOf(it.kana) }

    private val groups = listOf(
        "さちき", "ぬめの", "ねれわ", "ぬね", "るろ", "はほけ", "いり", "こにた", "あおめ", "うつら", "しつ", "そて", "くへ",
        "まも", "ゆよ", "んそ", "みよ", "なた", "ふう",
        "シツソン", "ソンリノ", "クケタワ", "フヌス", "ウワラフ", "コユロ", "アマヤ", "チテナ", "セヒ", "ノメ", "オホ",
        "エニコ", "ルレ", "ヲラヨ", "キチモ", "ハル", "ヘハ", "ヨユ", "ミシ",
    )

    private val alikeOf: Map<String, Set<String>> = buildMap<String, MutableSet<String>> {
        for (group in groups) for (a in group) for (b in group) if (a != b) getOrPut(a.toString()) { mutableSetOf() }.add(b.toString())
    }

    /**
     * Whether [a] and [b] are easy to mix up: a lookalike pair, a kana and
     * itself with ゛ or ゜ (は and ば), the two marked forms (ば and ぱ), or
     * two combinations whose kana are alike that way (しゃ and じゃ, きゅ and きょ).
     */
    fun alike(a: String, b: String): Boolean {
        if (a == b) return false
        if (a.length == 2 && b.length == 2) return sameOrAlike(a.substring(0, 1), b.substring(0, 1)) && sameOrAlike(full(a[1]), full(b[1]))
        return single(a, b)
    }

    private fun single(a: String, b: String): Boolean {
        val baseA = dakuten(a)
        val baseB = dakuten(b)
        return alikeOf[a]?.contains(b) == true || baseA == b || baseB == a || (baseA != null && baseA == baseB)
    }

    private fun sameOrAlike(a: String, b: String) = a == b || single(a, b)

    /** A small kana's full size (ゅ is ゆ), for comparing combinations. */
    private fun full(c: Char): String = (SMALL.indexOf(c).takeIf { it >= 0 }?.let { FULL[it] } ?: c).toString()

    private const val SMALL = "ぁぃぅぇぉゃゅょァィゥェォャュョ"
    private const val FULL = "あいうえおやゆよアイウエオヤユヨ"

    fun lookalikes(text: String): Set<String> = alikeOf[text].orEmpty()

    /** か for が, は for ぱ: the kana without its voicing marks, if it has them. */
    fun dakuten(text: String): String? {
        if (text.length != 1) return null
        val decomposed = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        return decomposed.takeIf { it.length > 1 }?.substring(0, 1)
    }
}
