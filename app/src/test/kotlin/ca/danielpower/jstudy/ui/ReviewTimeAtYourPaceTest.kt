package ca.danielpower.jstudy.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.core.SittingPace
import ca.danielpower.jstudy.data.Repository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.ceil

/**
 * Every review time goes by the pace your own answers measure (#1782): Home's review card and its "or" line, the pile and
 * the day's time ([ca.danielpower.jstudy.core.Pace.dueMinutes]) and the sitting's end ([ca.danielpower.jstudy.core.Pace.cardSeconds],
 * [ca.danielpower.jstudy.core.Pace.minutesToday]). The Review tab and the finish page give the same sitting in cards, never minutes.
 */
@RunWith(RobolectricTestRunner::class)
class ReviewTimeAtYourPaceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo = Repository.get(context)
    private val store = repo.store
    private val day = 86_400_000L
    private val today = 20_000 * day + 9 * 3_600_000L

    @Before
    fun fresh() = repo.resetAll()

    /** Review cards for words [ids], due a day before [at]. */
    private fun reviews(ids: LongRange, at: Long) = store.transaction { db ->
        for (w in ids) {
            val id = store.insertNewCard(db, w, Direction.RECOGNITION, 0)
            val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
            store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 3.0, difficulty = 5.0, dueAt = at - day, lastReviewAt = at - 4 * day))
        }
    }

    /** A sitting from [start] to its end, an answer every [seconds], every [wrongEvery]th Wrong. Returns when it ended. */
    private fun sit(start: Long, seconds: Long, wrongEvery: Int): Long {
        val session = repo.session(start)
        val end = repo.endOfToday(start)
        var t = start
        var n = 0
        while (true) {
            val card = session.next(t) ?: session.nextLearningDue?.let { t = maxOf(t, it); session.next(t) } ?: break
            n++
            session.answered(repo.answer(card, correct = n % wrongEvery != 0, now = t).first.card, end)
            t += seconds * 1000
        }
        return t - seconds * 1000
    }

    private fun minutesIn(line: String) = Regex("About\\s(\\d+)\\sminute").find(line.replace(' ', ' '))!!.groupValues[1].toInt()

    @Test
    fun `Home, the pile and the sitting's end all take your measured pace, not the first rates`() {
        // Yesterday's sitting at JWJ Returning Student's pace: 7 s an answer, 1 in 9 Wrong.
        reviews(1L..40L, today - day)
        sit(today - day, 7, 9)
        reviews(101L..160L, today)
        val sitting = repo.sittingPace(today)
        assertTrue("measured ${sitting.cardSeconds} s a card", sitting.cardSeconds in 7.0..7.5)
        val pace = repo.pace(today)
        val steps = repo.cardSteps(today)
        val due = pace.reviewsDue
        assertEquals(steps.words, due)

        // Home's review card and the "or" line under a chapter give the same minutes, and the pile is timed by them too.
        val shown = minutesIn(reviewCardLine(NextUp.Review<Unit>(due, backlog = true, orRead = null), 0, pace, sitting, steps))
        assertEquals(shown, minutesIn(orReviewLine(due, sitting, steps)!!))
        assertEquals(shown, ceil(pace.dueMinutes!!).toInt())
        // The first rates would have said more than a third longer.
        assertTrue(SittingPace.DEFAULT.minutes(null, due, steps) > shown * 1.3)
        // The sitting's end plans its last answers at the same pace.
        assertEquals(sitting.cardSeconds, pace.cardSeconds, 0.0)

        // The sitting itself, at the same 7 s: the day's time it counts (what ends it) is what Home said, within 10%.
        val ended = sit(today + 60_000, 7, 9)
        val took = repo.pace(ended).minutesToday
        val estimate = pace.dueMinutes!!
        assertTrue("estimated $estimate min, took $took", kotlin.math.abs(estimate - took) <= 0.1 * took)
    }

    @Test
    fun `with no answers of your own, every review time is at the first rates`() {
        // A beginner's 10 s a card and 5 s more a Wrong, 1 in 8 missed ([SittingPace.DEFAULT]); each answer of your own
        // then counts against five answers' weight of them ([SittingPace.PRIOR_ANSWERS]).
        reviews(1L..52L, today)
        val sitting = repo.sittingPace(today)
        assertEquals(SittingPace.DEFAULT, sitting)
        val pace = repo.pace(today)
        val steps = repo.cardSteps(today)
        val shown = minutesIn(reviewCardLine(NextUp.Review<Unit>(52, backlog = true, orRead = null), 0, pace, sitting, steps))
        assertEquals(SittingPace.DEFAULT.minutes(null, 52, steps), shown)
        assertEquals(shown, ceil(pace.dueMinutes!!).toInt())
        assertEquals(SittingPace.DEFAULT.cardSeconds, pace.cardSeconds, 0.0)
    }
}
