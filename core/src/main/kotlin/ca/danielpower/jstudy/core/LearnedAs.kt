package ca.danielpower.jstudy.core

/**
 * Words the reader reads whole for their own meaning that a learner learns as another entry (#1362).
 * The dictionary has 一緒に ("together (with)") as an entry apart from 一緒 ("(doing) together"), and the
 * reader reads it whole so a tap shows its meaning (#855), but it's one word to learn: the stories use
 * both (一緒に行こう, 一緒だね), and two entries made two new words and two cards. A changed form (お願いした,
 * from お願いする) is its own word, not one of these.
 *
 * So are two entries that are one word in two readings (#1442): 良い is いい, whose changed forms it gives
 * (よかった), and the dictionary's なん is 何. Their cards asked the same English. So are 風呂 and お風呂 (#1564),
 * one word with and without its polite お.
 *
 * A use of one of these is read as written and
 * its pane shows its own entry's meanings ([ReadingWord.entry]), but its word, what a chapter counts as
 * new and what finishing it starts as a card, is the one it's learned as.
 *
 * A list by JMdict id, so it's the same at build time and in the app; `LearnedAsTest` checks each.
 * The words a chapter adds and the cards it makes go by it at build time; the app only keeps these
 * entries out of the reading level's fill and the counts, as it does [NotReviewed]'s.
 */
object LearnedAs {
    /**
     * The entry a use is learned as: [id], written [spelling] as the stories write it, which the end page and the card
     * head it with, or [kana] where the use is written in kana (ひとりで is ひとり's). Its changed forms are
     * learned as it too when it [conjugates]: よかった, which the dictionary reads as 良い's.
     */
    data class Word(val id: Long, val spelling: String, val kana: String = spelling, val conjugates: Boolean = false) {
        /** Its dictionary form for a use written [surface]: [kana] for one written in kana, so a card heads it as met. */
        fun spelledLike(surface: String) = if (Kana.isKana(surface)) kana else spelling
    }

    // The card is the form the stories use most, so its face is what the learner reads (Lesson Planner, #1362).
    // Not お願い (お願いをした, "made a wish") or 急 (急な坂, "steep"): the stories use them for meanings お願いします
    // ("please") and 急に ("suddenly") don't have. Nor こんな and こんなに, which do different jobs.
    val WORDS: Map<Long, Word> = mapOf(
        1163400L to Word(1163420, "一緒に", "いっしょに"), // 一緒 (一緒だね), learned as 一緒に "together (with)"
        1430620L to Word(1430610, "すぐ"), // すぐに "immediately", learned as すぐ
        1163700L to Word(1576150, "一人", "ひとり"), // 一人で "alone", learned as 一人, which counting teaches too (一人, 二人)
        1523060L to Word(1611580, "本当に", "ほんとうに"), // 本当 (本当？), learned as 本当に "really; truly"
        2133750L to Word(2846370, "よろしく"), // よろしくお願いします, learned as よろしく
        1605820L to Word(2820690, "いい", conjugates = true), // 良い (良い一日, よかった), learned as いい
        2846738L to Word(1577100, "何", "なに"), // 何 read なん (何人も), learned as 何
        1500100L to Word(2220600, "お風呂", "おふろ"), // 風呂 (風呂、空いたよ), learned as お風呂, the stories' usual word (#1564)
        1400150L to Word(1404975, "早い", "はやい"), // 早く (早く起きた), learned as 早い "early; soon", whose adverb form it is (#1566)
    )

    /** The JLPT level of each of [WORDS]' own entries: what the reading level would otherwise fill in. */
    val LEVELS: Map<Long, Int> = mapOf(1163400L to 5, 1430620L to 5, 1163700L to 5, 1523060L to 5, 2133750L to 5, 1605820L to 5, 2846738L to 5, 1500100L to 5, 1400150L to 5)

    /** Whether [id] is an entry learned as another, so never a card or a word to fill in of its own. */
    fun has(id: Long?) = id != null && id in WORDS
}
