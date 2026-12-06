package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewBudgetTest {
    private fun fill(room: Int, firstWaiting: Int, firstDone: Int = 0, productionWaiting: Int = 0, productionDone: Int = 0) =
        ReviewBudget.fill(room, firstWaiting, firstDone, productionWaiting, productionDone, ReadLevel.NEW_PRODUCTION_PER_DAY)

    @Test
    fun `the fill takes only what the day's fixed cards leave of the budget`() {
        assertEquals(15, ReviewBudget.room(10))
        assertEquals(0, ReviewBudget.room(40))
        assertEquals(ReviewBudget.Fill(15, 0), fill(15, firstWaiting = 30, productionWaiting = 20))
        // First reviews come before English → Japanese cards, which keep their own cap.
        assertEquals(ReviewBudget.Fill(5, 5), fill(15, firstWaiting = 5, productionWaiting = 20))
        assertEquals(ReviewBudget.Fill(5, 3), fill(15, firstWaiting = 5, productionWaiting = 3))
    }

    @Test
    fun `with no room left the fill waits`() {
        assertEquals(ReviewBudget.Fill(0, 0), fill(0, firstWaiting = 30, productionWaiting = 20))
    }

    @Test
    fun `answering the fill's cards doesn't bring more in`() {
        val start = fill(15, firstWaiting = 30, productionWaiting = 20)
        // Five first reviews answered: five fewer waiting and five fewer offered.
        assertEquals(start.firstReviews - 5, fill(15, firstWaiting = 25, firstDone = 5, productionWaiting = 20).firstReviews)
        val light = fill(15, firstWaiting = 5, productionWaiting = 20)
        assertEquals(ReviewBudget.Fill(4, 5), fill(15, firstWaiting = 4, firstDone = 1, productionWaiting = 20))
        assertEquals(ReviewBudget.Fill(5, light.production - 2), fill(15, firstWaiting = 5, productionWaiting = 18, productionDone = 2))
    }

    @Test
    fun `the forecast carries what a day holds back to the next`() {
        val days = listOf(
            ReviewBudget.Day(reviews = 20, learning = 2, first = 15, production = 10),
            ReviewBudget.Day(reviews = 10),
            ReviewBudget.Day(reviews = 30),
            ReviewBudget.Day(reviews = 5),
        )
        // Day one: 22 fixed, 3 first reviews. Day two: 10 fixed, the other 12 first reviews, 3 English → Japanese.
        // Day three is over the budget on its own; day four takes 5 more English → Japanese cards, the cap.
        assertEquals(listOf(25, 25, 30, 10), ReviewBudget.forecast(days, newPerDay = 20, reviewCap = 200))
    }

    @Test
    fun `the forecast holds story cards to the new-word limit and reviews to the review limit`() {
        val days = listOf(ReviewBudget.Day(reviews = 12, storyProduction = 30), ReviewBudget.Day(reviews = 0))
        assertEquals(listOf(10 + 20, 2 + 10), ReviewBudget.forecast(days, newPerDay = 20, reviewCap = 10))
    }
}
