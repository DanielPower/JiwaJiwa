package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.FillStatus
import ca.danielpower.jstudy.core.Fsrs
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.core.ReviewBudget
import ca.danielpower.jstudy.core.Reviewer
import ca.danielpower.jstudy.core.WordProgress
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A day's review budget (#751): the level fill's first reviews take what story words leave of it, plus a
 * floor, and a first review answered Right leaves reviews (#793); the Review tab's "tomorrow" is
 * tomorrow's queue, new cards too (#752).
 */
@RunWith(RobolectricTestRunner::class)
class ReviewBudgetTest {
    // Seeded: the month's simulation shuffles sittings and fuzzes intervals, and about one run in 30 of an
    // unseeded one ended its fourth week over the bound below, failing on no change at all. Seed 5's month
    // is a typical one (its fourth week averages 26, the median over seeds 0 to 29), a card a day inside it.
    private val fixture = RepositoryFixture(random = Random(5))
    private val repo = fixture.repo
    private val store = fixture.store
    private val clock get() = repo.clock()
    private val start = 20_000L

    /** Ten in the morning of the study day [day] days on. */
    private fun morning(day: Int) = clock.startOf(start + day) + 6 * 3_600_000L

    private var nextWord = 1_000L

    /** [count] words the reading level filled in today, their first reviews [firstDue] days on. */
    private fun fill(count: Int, firstDue: (Int) -> Int = { 0 }) {
        val reviewer = Reviewer(Fsrs(), clock)
        store.transaction { db ->
            repeat(count) { i ->
                val word = nextWord++
                val id = store.insertNewCard(db, word, Direction.RECOGNITION, 0)
                val known = reviewer.markKnownFor(store.card(id)!!, WordProgress(word), 15, firstDue(i), morning(0) - 86_400_000L)
                store.updateCard(db, known.card)
                store.saveProgress(db, known.progress)
            }
        }
        // Filled as setup does now, so the one-off spread of older fills leaves these alone.
        store.setValues(mapOf("level_spread" to "1"))
    }

    /** [count] story words in review, due at the start of [day]. */
    private fun storyReviews(count: Int, day: Int) {
        store.transaction { db ->
            repeat(count) {
                val id = store.insertNewCard(db, nextWord++, Direction.RECOGNITION, 0)
                store.updateCard(db, store.card(id)!!.copy(state = CardState.REVIEW, stability = 5.0, difficulty = 5.0, reps = 3, dueAt = clock.startOf(start + day), lastReviewAt = clock.startOf(start + day - 5), introducedDay = start - 10))
            }
        }
    }

    /** [count] story words met in a chapter now: learning, as finishing a chapter starts them. */
    private fun storyWords(count: Int, now: Long) {
        val reviewer = Reviewer(Fsrs(), clock)
        store.transaction { db ->
            repeat(count) {
                val id = store.insertNewCard(db, nextWord++, Direction.RECOGNITION, 0)
                store.updateCard(db, reviewer.introduce(store.card(id)!!, now))
            }
        }
    }

    private var answers = 0

    /** Do every card the day has, from [from], with every ninth answer Wrong unless [allRight]. */
    private fun studyAll(from: Long, allRight: Boolean = false) {
        val end = repo.endOfToday(from)
        val session = repo.session(from)
        var now = from
        while (true) {
            val card = session.next(now) ?: session.nextLearningDue?.takeIf { it < end }?.let { now = maxOf(now, it); session.next(now) } ?: break
            val (answer, _) = repo.answer(card, correct = allRight || ++answers % 9 != 0, now = now)
            session.answered(answer.card, end)
            now += 10_000
        }
    }

    @Test
    fun theFillTakesWhatStoryReviewsLeaveOfTheBudget() {
        fill(40)
        storyReviews(10, day = 0)
        val summary = repo.summary(morning(0))
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, summary.reviews)
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, repo.session(morning(0)).reviewRemaining)
    }

    @Test
    fun withNoStoryReviewsTheFillHasTheWholeBudgetAndItsFloor() {
        fill(100)
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, repo.cardsDue(morning(0)))
        studyAll(morning(0), allRight = true)
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, repo.summary(morning(0)).comingUp.first())
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, repo.cardsDue(morning(1)))
    }

    @Test
    fun answeringTheFillDoesNotBringMoreIn() {
        fill(40)
        storyReviews(10, day = 0)
        val session = repo.session(morning(0))
        val end = repo.endOfToday(morning(0))
        var now = morning(0)
        repeat(8) {
            val card = session.next(now)!!
            session.answered(repo.answer(card, correct = true, now = now).first.card, end)
            now += 10_000
        }
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR - 8, repo.cardsDue(now))
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR - 8, repo.session(now).reviewRemaining)
    }

    @Test
    fun aDayFullOfStoryReviewsStillGivesTheFillItsFloor() {
        fill(40)
        storyReviews(30, day = 0)
        // Over the budget on story reviews alone: they all come, and the fill still has its floor.
        assertEquals(30 + ReviewBudget.FLOOR, repo.cardsDue(morning(0)))
        studyAll(morning(0), allRight = true)
        // Tomorrow has no story reviews, so the fill takes the whole budget again.
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, repo.summary(morning(0)).comingUp.first())
        assertEquals(ReviewBudget.PER_DAY + ReviewBudget.FLOOR, repo.cardsDue(morning(1)))
    }

    @Test
    fun theFillsWordsAnsweredRightLeaveReviewsWithNoEnglishToJapaneseCards() {
        fill(10)
        // Day 0: ten first reviews, each answered right: known, and out of reviews (#793).
        assertEquals(10, repo.cardsDue(morning(0)))
        studyAll(morning(0), allRight = true)
        assertEquals(0, repo.summary(morning(0)).comingUp.first())
        for (day in listOf(1, 30, 60, 120)) assertEquals("day $day", 0, repo.cardsDue(morning(day)))
        assertEquals(10, store.filledWords(FillStatus.KNOWN).size)
        assertEquals(0, store.count("SELECT COUNT(*) FROM card WHERE direction = ?", Direction.PRODUCTION.value))
    }

    @Test
    fun aFilledWordMissedOnItsFirstReviewLeavesTheFillForLearning() {
        fill(3)
        val card = repo.session(morning(0)).next(morning(0))!!
        val (answer, _) = repo.answer(card, correct = false, now = morning(0))
        assertEquals(CardState.RELEARNING, answer.card.state)
        assertTrue(answer.card.dueAt < morning(0) + 3_600_000L)
        // An ordinary card now: the budget doesn't hold it back, and it isn't on the trickle any more.
        assertEquals(0, store.count("SELECT COUNT(*) FROM card WHERE id = ? AND ${ProgressStore.FILL_FIRST}", card.id))
        assertEquals(FillStatus.ORDINARY, store.fillStatus(card.wordId))
    }

    /** A morning's queue: all its cards, how many are the level fill's, and the fill's reviews left due after the day. */
    private data class Morning(val cards: Int, val fill: Int, val pile: Int = 0) {
        /** Whether the fill took no more than what the day's other cards leave it ([ReviewBudget.room]). */
        val withinBudget get() = fill <= ReviewBudget.room(cards - fill)
    }

    /** The fill's first reviews due before [end] and not done. */
    private fun pile(end: Long) = store.count(
        "SELECT COUNT(*) FROM card WHERE state = ? AND due_at < ? AND ${ProgressStore.FILL_FIRST}",
        CardState.REVIEW.value,
        end,
    )

    /**
     * A fresh N5 learner, simulated over [days]: the level's [words] words trickle in as a fill spreads them ([ReadLevel.firstDays]), each
     * day's chapters bring [storyPerDay] new story words, every card is done and every ninth answer
     * is Wrong. Each morning must open with what the evening before forecast.
     */
    private fun simulate(days: Int, storyPerDay: Int, words: Int = 500): List<Morning> {
        val firstDays = ReadLevel.firstDays((0L until words).associateWith { 15 })
        fill(words) { i -> firstDays.getValue(i.toLong()) }
        val filled = 1_000L until nextWord
        return (0 until days).map { day ->
            val morning = morning(day)
            val session = repo.session(morning)
            val cards = generateSequence { session.next(morning)?.also { session.drop(it.id) } }.toList()
            val fillCards = cards.count { it.wordId in filled && it.direction == Direction.RECOGNITION && it.state == CardState.REVIEW && store.fillStatus(it.wordId) == null }
            assertEquals(cards.size, repo.cardsDue(morning))
            studyAll(morning)
            storyWords(storyPerDay, morning + 3_600_000L)
            studyAll(morning + 3_600_000L)
            val opens = Morning(cards.size, fillCards, pile(repo.endOfToday(morning)))
            val forecast = repo.summary(morning + 12 * 3_600_000L).comingUp.first()
            assertEquals("day ${day + 1} opens as day $day forecast", forecast, repo.cardsDue(morning(day + 1)))
            opens
        }
    }

    @Test
    fun aMonthOfStudyStaysNearTheBudgetAndThePileStopsGrowing() {
        // An N5 fill, as in #793's run, and the two new words a day its three chapters brought.
        val opens = simulate(28, storyPerDay = 2, words = 800)
        for ((day, m) in opens.withIndex()) assertTrue("day $day: $opens", m.withinBudget)
        // Days open at about 30, and don't keep rising.
        for ((day, m) in opens.withIndex()) assertTrue("day $day: $opens", m.cards <= ReviewBudget.PER_DAY + ReviewBudget.FLOOR || m.fill <= ReviewBudget.FLOOR)
        // The fill's held-back reviews don't pile up for the first three weeks (#793; they grew about 7 a
        // day from the first week before), and only start to as story cards near 25 a day, in the fourth.
        val piles = opens.map { it.pile }
        assertTrue("$piles", piles.take(21).max() <= 2 * ReviewBudget.FLOOR)
        assertTrue("$piles", piles.last() <= 30)
    }

    @Test
    fun aHeavyReaderGoesOverOnStoryWordsAndTheFillStillHasItsFloor() {
        val opens = simulate(28, storyPerDay = 8)
        for ((day, m) in opens.withIndex()) assertTrue("day $day: $opens", m.withinBudget)
        // Past the budget on story cards, the fill still takes its floor while it has a pile.
        val heavy = opens.drop(14).filter { it.cards - it.fill >= ReviewBudget.PER_DAY }
        assertTrue("$opens", heavy.isNotEmpty())
        assertTrue("$opens", heavy.all { it.fill >= ReviewBudget.FLOOR || it.pile == 0 })
    }
}
