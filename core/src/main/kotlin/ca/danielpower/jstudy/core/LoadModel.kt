package ca.danielpower.jstudy.core

/**
 * MODEL BRANCH ONLY, never merged: switches for the review-load options the walk models (#review-load). Each
 * defaults to today's behaviour.
 */
object LoadModel {
    /** Option 1: the English → Japanese card also waits for this many study days with a Right on the recognition card. */
    var productionRights = 0

    /** Days with a Right on recognition card [cardId] before [today], and today if [rightNow] or already. Set by the walk. */
    var rightDays: (cardId: Long, today: Long, rightNow: Boolean) -> Int = { _, _, _ -> Int.MAX_VALUE }

    /** Option 2: a read's share of a Right answer's stability gain. */
    var readShare = Reviewer.READ_SHARE

    /** Option 2: a read also counts for a review card due within this many days from today (0: only when due). */
    var readWithinDays = 0

    /** Option 3: misses at a story word's first learning step, before its first Right, don't grade its card. */
    var ungradedIntro = false

    /** Option 3b: a story word's first review interval after its learning steps is at least this many days. */
    var firstIntervalFloor = 0

    /** Option 5: an English → Japanese Right also counts as a Right on the word's Japanese → English card. */
    var productionReviews = false

    /** Option 3c: a new English → Japanese card starts in review at this share of the recognition card's stability (0: new). */
    var productionSeed = 0.0

    fun reset() {
        productionSeed = 0.0
        productionReviews = false
        productionRights = 0
        rightDays = { _, _, _ -> Int.MAX_VALUE }
        readShare = Reviewer.READ_SHARE
        readWithinDays = 0
        ungradedIntro = false
        firstIntervalFloor = 0
    }
}
