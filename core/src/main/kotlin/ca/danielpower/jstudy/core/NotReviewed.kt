package ca.danielpower.jstudy.core

/**
 * Words the stories never make cards of (#1116, Lesson Planner): interjections of one kana, あ, え, お and
 * む, laughter, ははは (#1211), and the cry やった！, "hooray" (#1603), which teach nothing a learner can't get
 * from the line and cost reviews in the first week: the cry is learned on sight, and it's spelled as やる's
 * past, which the learner already has. They stay tappable in the reader with their gloss, but a chapter doesn't count them as
 * new, finishing one doesn't start them, the reading level doesn't fill them in and the N5 gate doesn't
 * count them. Interjections that mean something (うん, ええ, いいえ, まあ, えーと, and ん "yeah") stay cards.
 *
 * A list by JMdict id rather than a rule on part of speech, so it's the same at build time and in the app
 * without reading the dictionary; `NotReviewedTest` checks each is a one-kana interjection, a laugh or a cry,
 * and that [LEVELS] matches the dictionary's.
 */
object NotReviewed {
    val IDS: Set<Long> = setOf(
        2394370, // あ "ah; oh" (and あっ)
        2122310, // え "eh?; what?"
        2089690, // お "oh!"
        2406530, // む "unh; oof"
        2826615, // ははは "ha ha ha (laughter)"
        2016840, // やった "hooray; yay"
    )

    /** The JLPT level of each of [IDS] that's on a list (あ is N5). */
    val LEVELS: Map<Long, Int> = mapOf(2394370L to 5)

    fun has(id: Long?) = id != null && id in IDS

    /**
     * The words there are to learn at each JLPT level, from the dictionary's [counts] of every word on
     * its list: what a reading level fills in, so setup's number is Home's (#1220), without these or the
     * entries learned as another ([LearnedAs.LEVELS]). It needs no dictionary, as setup shows it while
     * that's still unpacking.
     */
    fun counted(counts: Map<Int, Int>): Map<Int, Int> =
        counts.mapValues { (level, n) -> n - (LEVELS.values + LearnedAs.LEVELS.values).count { it == level } }
}
