package ca.danielpower.jstudy.core

/**
 * A day's review budget (#751). Cards that keep their schedule come first: story words' reviews,
 * cards still learning, story words' English → Japanese cards, and every card of a filled word that's
 * an ordinary card now ([FillStatus.ORDINARY]) once it's been answered. The reading level's fill takes
 * what they leave of [PER_DAY], plus [FLOOR] more: its words' first reviews, then new English →
 * Japanese cards of filled words ([ReadLevel.NEW_PRODUCTION_PER_DAY] at most). Story words are never
 * held back, so a day with a fill waiting is about 30 cards, and a heavy reader's more; what the fill
 * can't take waits for the next day. A first review answered Right leaves reviews ([FillStatus.KNOWN]),
 * so the fill brings no repeats: before, its repeats and English → Japanese cards came in outside the
 * budget and ran days past 40 (#793).
 */
object ReviewBudget {
    const val PER_DAY = 25

    /** The fill's cards a day on top of what the budget leaves, so its pile shrinks however much you read. */
    const val FLOOR = 5

    /** What [fixed] cards leave of a day's budget for the fill, with [FLOOR] on top. */
    fun room(fixed: Int): Int = (PER_DAY - fixed).coerceAtLeast(0) + FLOOR

    /**
     * Filled words' new English → Japanese cards a day, [cap], or none while [firstLeft] of the fill's
     * first reviews are still to come, due or not. Each one runs its own ladder for weeks, and taken from
     * the room while first reviews still trickle in, even one a day ran an N5 learner's fourth week past
     * 30 cards with the first reviews piling up behind (#793, `FillLoadTest`).
     */
    fun productionCap(firstLeft: Int, cap: Int = ReadLevel.NEW_PRODUCTION_PER_DAY): Int = if (firstLeft > 0) 0 else cap

    /** The fill's cards offered: first reviews, and new English → Japanese cards. */
    data class Fill(val reviews: Int, val production: Int) {
        val total get() = reviews + production
    }

    /**
     * The fill's cards in today's queue, from the day's [room] (fixed when the day began, so answering
     * doesn't open more), what's already been answered of each today, what's waiting, and the caps:
     * [productionCap] English → Japanese cards and [reviewsLeft] reviews under the review limit.
     * Answering one of them never changes what the other offers.
     */
    fun fill(
        room: Int,
        reviewsWaiting: Int,
        reviewsDone: Int,
        productionWaiting: Int,
        productionDone: Int,
        productionCap: Int,
        reviewsLeft: Int = Int.MAX_VALUE,
    ): Fill {
        val reviews = minOf(reviewsWaiting, (room - reviewsDone).coerceAtLeast(0), reviewsLeft.coerceAtLeast(0))
        val left = room - reviewsDone - reviews - productionDone
        val production = minOf(productionWaiting, left, productionCap - productionDone).coerceAtLeast(0)
        return Fill(reviews, production)
    }

    /** One day of [forecast]: what's due that day and keeps its schedule, and what joins the waiting. */
    data class Day(
        /** Reviews that keep their schedule. */
        val reviews: Int,
        /** Cards still learning, which the review limit doesn't hold back. */
        val learning: Int = 0,
        /** Story words' English → Japanese cards that come due. */
        val storyProduction: Int = 0,
        /** The fill's first reviews that come due. */
        val fill: Int = 0,
        /** The fill's English → Japanese cards that come due. */
        val production: Int = 0,
    )

    /**
     * Cards each of [days] opens with, if each day's cards are all done that day and nothing new
     * comes in: the same rules as the day's queue, with what a day leaves carried to the next. Reviews
     * over [reviewCap] carry too, and story English → Japanese cards over [newPerDay].
     */
    fun forecast(days: List<Day>, newPerDay: Int, reviewCap: Int, productionCap: Int = ReadLevel.NEW_PRODUCTION_PER_DAY): List<Int> {
        var reviewsLeft = 0
        var storyLeft = 0
        var fillLeft = 0
        var productionLeft = 0
        return days.map { day ->
            val reviewsWaiting = reviewsLeft + day.reviews
            val reviews = minOf(reviewsWaiting, reviewCap)
            val storyWaiting = storyLeft + day.storyProduction
            val story = minOf(storyWaiting, newPerDay)
            val fillWaiting = fillLeft + day.fill
            val productionWaiting = productionLeft + day.production
            val fixed = reviews + day.learning + story
            val fill = fill(room(fixed), fillWaiting, 0, productionWaiting, 0, productionCap, reviewCap - reviews)
            reviewsLeft = reviewsWaiting - reviews
            storyLeft = storyWaiting - story
            fillLeft = fillWaiting - fill.reviews
            productionLeft = productionWaiting - fill.production
            fixed + fill.total
        }
    }
}
