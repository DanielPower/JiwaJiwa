package ca.danielpower.jstudy.core

/**
 * Words the stories never make cards of (#1116, Lesson Planner): interjections of one kana, あ, え, お and
 * む, and laughter, ははは (#1211), which teach nothing a learner can't get from the line and cost reviews
 * in the first week. They stay tappable in the reader with their gloss, but a chapter doesn't count them as
 * new, finishing one doesn't start them, the reading level doesn't fill them in and the N5 gate doesn't
 * count them. Interjections that mean something (うん, ええ, いいえ, まあ, えーと, and ん "yeah") stay cards.
 *
 * A list by JMdict id rather than a rule on part of speech, so it's the same at build time and in the app
 * without reading the dictionary; `NotReviewedTest` checks each is a one-kana interjection or a laugh.
 */
object NotReviewed {
    val IDS: Set<Long> = setOf(
        2394370, // あ "ah; oh" (and あっ)
        2122310, // え "eh?; what?"
        2089690, // お "oh!"
        2406530, // む "unh; oof"
        2826615, // ははは "ha ha ha (laughter)"
    )

    fun has(id: Long?) = id != null && id in IDS
}
