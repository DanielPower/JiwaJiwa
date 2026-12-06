package ca.danielpower.jstudy.core

import kotlin.test.Test
import kotlin.test.assertEquals

class ReviewBudgetTest {
    private fun fill(room: Int, reviewsWaiting: Int, reviewsDone: Int = 0, productionWaiting: Int = 0, productionDone: Int = 0) =
        ReviewBudget.fill(room, reviewsWaiting, reviewsDone, productionWaiting, productionDone, ReadLevel.NEW_PRODUCTION_PER_DAY)

    @Test
    fun `the fill takes what the day's fixed cards leave of the budget, and its floor`() {
        assertEquals(15 + ReviewBudget.FLOOR, ReviewBudget.room(10))
        assertEquals(ReviewBudget.FLOOR, ReviewBudget.room(25))
        assertEquals(ReviewBudget.Fill(15, 0), fill(15, reviewsWaiting = 30, productionWaiting = 20))
        // Reviews come before English → Japanese cards, which keep their own cap.
        assertEquals(ReviewBudget.Fill(5, 5), fill(15, reviewsWaiting = 5, productionWaiting = 20))
        assertEquals(ReviewBudget.Fill(5, 3), fill(15, reviewsWaiting = 5, productionWaiting = 3))
    }

    @Test
    fun `story cards over the budget still leave the fill its floor`() {
        assertEquals(ReviewBudget.FLOOR, ReviewBudget.room(40))
        assertEquals(ReviewBudget.Fill(ReviewBudget.FLOOR, 0), fill(ReviewBudget.room(40), reviewsWaiting = 30, productionWaiting = 20))
        // With few reviews waiting, the rest of the floor goes to English → Japanese cards.
        assertEquals(ReviewBudget.Fill(2, 3), fill(ReviewBudget.room(40), reviewsWaiting = 2, productionWaiting = 20))
    }

    @Test
    fun `with no story reviews the fill has the whole budget and its floor`() {
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, ReviewBudget.room(0))
        val days = List(3) { ReviewBudget.Day(reviews = 0, fill = if (it == 0) 100 else 0) }
        assertEquals(List(3) { ReviewBudget.PER_DAY + ReviewBudget.FLOOR }, ReviewBudget.forecast(days, newPerDay = 20, reviewCap = 200))
    }

    @Test
    fun `a heavy reader's days are their story cards and the fill's floor`() {
        // 30 story reviews a day and a pile of the fill's reviews: the fill still takes its floor each day.
        val days = List(5) { ReviewBudget.Day(reviews = 30, fill = if (it == 0) 100 else 0) }
        assertEquals(List(5) { 30 + ReviewBudget.FLOOR }, ReviewBudget.forecast(days, newPerDay = 20, reviewCap = 200))
    }

    @Test
    fun `filled words' English to Japanese cards wait until the fill's first reviews are all in`() {
        assertEquals(0, ReviewBudget.productionCap(firstLeft = 1))
        assertEquals(ReadLevel.NEW_PRODUCTION_PER_DAY, ReviewBudget.productionCap(firstLeft = 0))
        assertEquals(ReviewBudget.Fill(5, 0), ReviewBudget.fill(15, 5, 0, 20, 0, ReviewBudget.productionCap(firstLeft = 40)))
    }

    @Test
    fun `answering the fill's cards doesn't bring more in`() {
        val start = fill(15, reviewsWaiting = 30, productionWaiting = 20)
        // Five reviews answered: five fewer waiting and five fewer offered.
        assertEquals(start.reviews - 5, fill(15, reviewsWaiting = 25, reviewsDone = 5, productionWaiting = 20).reviews)
        val light = fill(15, reviewsWaiting = 5, productionWaiting = 20)
        assertEquals(ReviewBudget.Fill(4, 5), fill(15, reviewsWaiting = 4, reviewsDone = 1, productionWaiting = 20))
        assertEquals(ReviewBudget.Fill(5, light.production - 2), fill(15, reviewsWaiting = 5, productionWaiting = 18, productionDone = 2))
    }

    @Test
    fun `the forecast carries what a day holds back to the next`() {
        val days = listOf(
            ReviewBudget.Day(reviews = 20, learning = 2, fill = 15, production = 10),
            ReviewBudget.Day(reviews = 10),
            ReviewBudget.Day(reviews = 30),
            ReviewBudget.Day(reviews = 5),
        )
        // Day one: 22 fixed, 3 + 5 of the fill's reviews. Day two: 10 fixed, the other 7 reviews, 5 English → Japanese.
        // Day three is over the budget on its own, with the floor's 5 English → Japanese cards on top.
        assertEquals(listOf(30, 22, 35, 5), ReviewBudget.forecast(days, newPerDay = 20, reviewCap = 200))
    }

    @Test
    fun `the forecast holds story cards to the new-word limit and reviews to the review limit`() {
        val days = listOf(ReviewBudget.Day(reviews = 12, storyProduction = 30), ReviewBudget.Day(reviews = 0))
        assertEquals(listOf(10 + 20, 2 + 10), ReviewBudget.forecast(days, newPerDay = 20, reviewCap = 10))
    }
}
