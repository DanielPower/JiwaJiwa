package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.AfterSitting
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.Script
import ca.danielpower.jstudy.core.Suggest
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.ceil

/**
 * The day back after a break, once its chapter is read (#2088): a new kana set comes only when the whole sitting fits the
 * day's time, the word reviews it goes on to included, and Home's card names any set the sitting will teach. JWJ
 * Returning Student, 5 days back with 45 word reviews due and 22 kana to check, was given "Kana, then 47 word cards ·
 * 22 kana to check · About 16 minutes", and the sitting brought in 7 new katakana the card never named: the day ended at
 * 23.2 modelled minutes of 20. Then (#2134) with room for one of the day's two sets, Home named both, 7 new, and the
 * sitting taught the first set's 3: the day's sets now come whole or wait whole for tomorrow, and Home says which.
 */
@RunWith(RobolectricTestRunner::class)
class DayBackSetTest {
    private val day = 86_400_000L
    private val first = 20_000 * day + 15 * 3_600_000L

    /** Hiragana's vowels and k, s, t, n and h rows: 30 kana, met on the first day, so today's sets are ま's row and や's. */
    private val met = KanaCourse.sets.flatMap { it.kana }.filter { KanaCourse.unit(it)!!.script == Script.HIRAGANA }.take(30)

    private fun practise(repo: Repository) {
        val on = repo.clock().dayOf(first)
        for (k in met) repo.store.saveKana(KanaProgress(k, KanaStage.LEARNING, introducedDay = on, lastDay = on, lastMillis = 900), first, on, true, 900)
    }

    /** [n] word reviews due today. */
    private fun reviews(fixture: RepositoryFixture, n: Int, now: Long) {
        val store = fixture.store
        val clock = fixture.repo.clock()
        store.transaction { db ->
            for (i in 0 until n) {
                val id = store.insertNewCard(db, 200L + i, Direction.RECOGNITION, 0)
                val card = store.cards("id = ?", arrayOf(id.toString()), "id").single()
                store.updateCard(db, card.copy(state = CardState.REVIEW, step = null, stability = 5.0, difficulty = 5.0, dueAt = clock.startOf(clock.dayOf(now)), lastReviewAt = now - 6 * day))
            }
        }
    }

    /** Answers every kana the sitting started at [at] asks, right and quickly, 5 s apart; the time after the last. */
    private fun answerKana(repo: Repository, at: Long): Long {
        val session = repo.kanaSession(at)
        var t = at
        while (true) {
            val q = session.next() ?: break
            t += 5_000
            repo.saveKana(session.answer(q, q.answer, 900, t), t, 900)
        }
        return t
    }

    /**
     * Runs a sitting as the app does from Home's card at [at] (`KanaPractice`): its checks and set, then on to the next of
     * today's sets while [KanaState.afterSitting] says so, every answer right and quick, 5 s apart. The new kana it taught.
     */
    private fun sit(repo: Repository, at: Long): Int {
        val today = repo.clock().dayOf(at)
        val before = repo.kanaState().newOn(today)
        var t = at
        var goingOn = false
        while (true) {
            val session = repo.kanaSession(t, more = goingOn)
            val plan = repo.kanaAsked(t).sittingPlan(today, t, goingOn, true, warmUp = false, goingOn = goingOn, opensSet = session.newSet.isNotEmpty())
            while (true) {
                val q = session.next() ?: break
                t += 5_000
                val fresh = session.newSet.any { it.text == q.unit.text }
                repo.saveKana(session.answer(q, q.answer, 900, t), t, 900)
                if (fresh) repo.kanaSetStarted(t)
            }
            if (repo.kanaAsked(t).afterSitting(plan, today, t, session.practised) != AfterSitting.GoOn) break
            goingOn = true
        }
        return repo.kanaState().newOn(today) - before
    }

    /**
     * The learner back after five missed days: the chapter's kana checked this morning, the chapter read, then [due]
     * reviews due. With [dayMinutes] null, the day's time is set to just what the checks and reviews take after the
     * reading and a set of [setKana] new kana more, rounded up to the minute: with none, a set on top of them doesn't fit.
     */
    internal fun back(due: Int, dayMinutes: Int?, setKana: Int = 0): Pair<RepositoryFixture, Long> {
        val fixture = RepositoryFixture()
        val repo = fixture.repo
        repo.setKanaKnown(KanaKnown.NONE)
        practise(repo)
        val morning = first + 6 * day
        val t = answerKana(repo, morning)
        repo.finishChapter(fixture.saved("alpha/one"), t + 60_000, emptySet(), emptySet())
        reviews(fixture, due, morning)
        val now = t + 120_000
        if (dayMinutes != null) {
            repo.saveSettings(repo.settings().copy(dayMinutes = dayMinutes))
        } else {
            val d = repo.dashboard(now)
            val kana = d.kana!!.copy(awayHeld = 0, awaySets = 0)
            val rest = d.sittingPace.seconds(kana, Suggest.kanaFirst(d.next, d.daysAway, d.pace).reviews, d.cardsDue)
            repo.saveSettings(repo.settings().copy(dayMinutes = ceil(d.pace.minutesToday + (rest + if (setKana > 0) d.sittingPace.newKanaSeconds(setKana, 1) else 0.0) / 60).toInt()))
        }
        return fixture to now
    }

    /**
     * Home's card, then the sitting it starts, for the learner at [now]: the card names the new kana the sitting teaches,
     * or with today's sets left untaught says they come tomorrow; and the day as modelled stays within its time.
     */
    private fun check(repo: Repository, now: Long, label: String): Int {
        val d = repo.dashboard(now)
        val kana = d.kana ?: error("$label: no kana on Home")
        val first = Suggest.kanaFirst(d.next, d.daysAway, d.pace)
        val card = kanaCard(kana, first, d.sittingPace, d.cardsDue, d.warmUpsDone, Suggest.welcomeBackLine(d.pace))
        val today = repo.clock().dayOf(now)
        val text = "${card.title} · ${card.sub}"
        val named = Regex("""(\d+)[\u00A0 ]new""").find(text)?.groupValues?.get(1)?.toInt() ?: 0
        val taught = sit(repo, now)
        assertEquals("$label: the card says \"$text\"", taught, named)
        // Nothing taught with sets left today: the card said they come tomorrow.
        val left = repo.kanaState().nextSet(today).orEmpty().isNotEmpty()
        assertEquals("$label: the card says \"$text\"", taught == 0 && left, text.contains(NEW_KANA_TOMORROW))
        // A set taught fits the day as modelled: what's spent, the checks, the sets whole, and the reviews after them. With
        // none, the reviews alone may outlast it, and the day's end stops them (#1412).
        if (taught == 0) return 0
        val sets = maxOf(1, kana.sets + kana.awaySets)
        val seconds = d.pace.minutesToday * 60 +
            d.sittingPace.seconds(kana.copy(new = 0, held = 0, sets = 0, awayHeld = 0, awaySets = 0), first.reviews, d.cardsDue) +
            d.sittingPace.newKanaSeconds(taught, sets)
        assertTrue("$label: the day takes ${seconds / 60} minutes of ${d.pace.dayMinutes}", seconds <= d.pace.dayMinutes * 60)
        return taught
    }

    @Test
    fun `with reviews due that leave no room for a set, it waits for tomorrow and Home says so`() {
        val (fixture, now) = back(due = 45, dayMinutes = null)
        assertEquals(0, check(fixture.repo, now, "45 reviews due"))
    }

    @Test
    fun `with room for one of the day's two sets, neither comes today and Home says they come tomorrow`() {
        // #2134: Home named both sets' 8, and the sitting taught ま's 5 alone, with nothing said of the rest.
        val (fixture, now) = back(due = 45, dayMinutes = null, setKana = 5)
        assertEquals(0, check(fixture.repo, now, "45 reviews due, room for one set"))
    }

    @Test
    fun `with many reviews due in a 20-minute day, Home's count is what the sitting teaches`() {
        val (fixture, now) = back(due = 89, dayMinutes = 20)
        check(fixture.repo, now, "89 reviews due")
    }

    @Test
    fun `with room for the sets after the reviews, Home's card names them and the sitting teaches them all`() {
        val (fixture, now) = back(due = 5, dayMinutes = 20)
        assertEquals(8, check(fixture.repo, now, "5 reviews due"))
    }
}
