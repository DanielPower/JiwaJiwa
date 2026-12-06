package ca.danielpower.jstudy.data

import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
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
 * A day's review budget (#751): the level fill's first reviews and English → Japanese cards take only
 * what story words leave of it, and the Review tab's "tomorrow" is tomorrow's queue, new cards too (#752).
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
        assertEquals(ReviewBudget.PER_DAY, summary.reviews)
        assertEquals(ReviewBudget.PER_DAY, repo.session(morning(0)).reviewRemaining)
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
        assertEquals(ReviewBudget.PER_DAY - 8, repo.cardsDue(now))
        assertEquals(ReviewBudget.PER_DAY - 8, repo.session(now).reviewRemaining)
    }

    @Test
    fun aDayFullOfStoryReviewsPausesTheFillAndALighterOneResumesIt() {
        fill(40)
        storyReviews(30, day = 0)
        // Over the budget on story reviews alone: they all come, the fill waits, and isn't overdue.
        assertEquals(30, repo.cardsDue(morning(0)))
        studyAll(morning(0), allRight = true)
        // Tomorrow has no story reviews, so the fill picks up again, its English → Japanese cards behind it.
        assertEquals(ReviewBudget.PER_DAY, repo.summary(morning(0)).comingUp.first())
        assertEquals(ReviewBudget.PER_DAY, repo.cardsDue(morning(1)))
    }

    @Test
    fun englishToJapaneseCardsOfTheFillComeWithinTheBudgetAndTheirOwnCap() {
        fill(10)
        // Day 0: ten first reviews, each answered right, unlocks its English → Japanese card for tomorrow.
        assertEquals(10, repo.cardsDue(morning(0)))
        studyAll(morning(0), allRight = true)
        val tomorrow = repo.summary(morning(0)).comingUp.first()
        val queue = repo.summary(morning(1))
        assertEquals(tomorrow, repo.cardsDue(morning(1)))
        assertTrue(queue.newCards in 1..ReadLevel.NEW_PRODUCTION_PER_DAY)
    }

    /** A morning's queue: all its cards, and how many are the level fill's. */
    private data class Morning(val cards: Int, val fill: Int)

    /**
     * A fresh N5 learner, simulated over [days]: the level's 500 words trickle in over 40 days, each
     * day's chapters bring [storyPerDay] new story words, every card is done and every ninth answer
     * is Wrong. Each morning must open with what the evening before forecast.
     */
    private fun simulate(days: Int, storyPerDay: Int): List<Morning> {
        fill(500) { i -> 1 + i * 40 / 500 }
        val filled = 1_000L until nextWord
        return (0 until days).map { day ->
            val morning = morning(day)
            val session = repo.session(morning)
            val cards = generateSequence { session.next(morning)?.also { session.drop(it.id) } }.toList()
            val opens = Morning(cards.size, cards.count { it.wordId in filled && (it.state == CardState.NEW || it.reps == 0) })
            assertEquals(opens.cards, repo.cardsDue(morning))
            studyAll(morning)
            storyWords(storyPerDay, morning + 3_600_000L)
            studyAll(morning + 3_600_000L)
            val forecast = repo.summary(morning + 12 * 3_600_000L).comingUp.first()
            assertEquals("day ${day + 1} opens as day $day forecast", forecast, repo.cardsDue(morning(day + 1)))
            opens
        }
    }

    @Test
    fun aMonthOfStudyStaysNearTheBudgetAndEachMorningIsAsForecast() {
        val opens = simulate(28, storyPerDay = 3)
        // The fill never takes a day over the budget.
        for ((day, m) in opens.withIndex()) assertTrue("day $day: $opens", m.fill == 0 || m.cards <= ReviewBudget.PER_DAY)
        // From the second week, days open near the budget, and don't keep rising.
        val weeks = opens.chunked(7).map { week -> week.sumOf { it.cards } / 7.0 }
        for (week in 1..3) assertTrue("week ${week + 1}: $opens", weeks[week] in 23.0..28.0)
        assertTrue("$opens", weeks[3] <= weeks[1] + 2)
    }

    @Test
    fun aHeavyReaderGoesOverOnStoryWordsAloneAndTheFillWaits() {
        val opens = simulate(28, storyPerDay = 8)
        for ((day, m) in opens.withIndex()) assertTrue("day $day: $opens", m.fill == 0 || m.cards <= ReviewBudget.PER_DAY)
        assertTrue("$opens", opens.drop(14).all { it.cards > ReviewBudget.PER_DAY && it.fill == 0 })
    }
}
