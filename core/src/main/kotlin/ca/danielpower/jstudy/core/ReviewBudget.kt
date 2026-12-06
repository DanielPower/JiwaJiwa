package ca.danielpower.jstudy.core

/**
 * A day's review budget (#751). Cards that keep their schedule come first: story words' reviews,
 * cards still learning, a filled word answered before, story words' English → Japanese cards. The
 * reading level's fill takes only what they leave of [PER_DAY]: its first reviews, then its English
 * → Japanese cards ([ReadLevel.NEW_PRODUCTION_PER_DAY] at most). With nothing left the fill waits
 * for a lighter day, so it runs on as long as it needs, but story words are never held back: a heavy
 * reader can still go over.
 */
object ReviewBudget {
    const val PER_DAY = 25

    /** What [fixed] cards leave of a day's budget for the fill. */
    fun room(fixed: Int): Int = (PER_DAY - fixed).coerceAtLeast(0)

    /** The fill's cards offered: first reviews and English → Japanese cards. */
    data class Fill(val firstReviews: Int, val production: Int) {
        val total get() = firstReviews + production
    }

    /**
     * The fill's cards in today's queue, from the day's [room] (fixed when the day began, so answering
     * doesn't open more), what's already been answered of each today, what's waiting, and the caps:
     * [productionCap] English → Japanese cards and [reviewsLeft] reviews under the review limit.
     * Answering one of them never changes what the other offers.
     */
    fun fill(
        room: Int,
        firstWaiting: Int,
        firstDone: Int,
        productionWaiting: Int,
        productionDone: Int,
        productionCap: Int,
        reviewsLeft: Int = Int.MAX_VALUE,
    ): Fill {
        val first = minOf(firstWaiting, (room - firstDone).coerceAtLeast(0), reviewsLeft.coerceAtLeast(0))
        val left = room - firstDone - first - productionDone
        val production = minOf(productionWaiting, left, productionCap - productionDone).coerceAtLeast(0)
        return Fill(first, production)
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
        val first: Int = 0,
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
        var firstLeft = 0
        var productionLeft = 0
        return days.map { day ->
            val reviewsWaiting = reviewsLeft + day.reviews
            val reviews = minOf(reviewsWaiting, reviewCap)
            val storyWaiting = storyLeft + day.storyProduction
            val story = minOf(storyWaiting, newPerDay)
            val firstWaiting = firstLeft + day.first
            val productionWaiting = productionLeft + day.production
            val fixed = reviews + day.learning + story
            val fill = fill(room(fixed), firstWaiting, 0, productionWaiting, 0, productionCap, reviewCap - reviews)
            reviewsLeft = reviewsWaiting - reviews
            storyLeft = storyWaiting - story
            firstLeft = firstWaiting - fill.firstReviews
            productionLeft = productionWaiting - fill.production
            fixed + fill.total
        }
    }
}
