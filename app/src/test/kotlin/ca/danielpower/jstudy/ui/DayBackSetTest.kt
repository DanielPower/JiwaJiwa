package ca.danielpower.jstudy.ui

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
 * 23.2 modelled minutes of 20.
 */
@RunWith(RobolectricTestRunner::class)
class DayBackSetTest {
    private val day = 86_400_000L
    private val first = 20_000 * day + 15 * 3_600_000L

    /** Hiragana's vowels and k, s, t and n rows: 25 kana, met on the first day. */
    private val met = KanaCourse.sets.flatMap { it.kana }.filter { KanaCourse.unit(it)!!.script == Script.HIRAGANA }.take(25)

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
     * The learner back after five missed days: the chapter's kana checked this morning, the chapter read, then [due]
     * reviews due. With [dayMinutes] null, the day's time is set to just what the checks and reviews take after the
     * reading, so a set on top of them doesn't fit.
     */
    private fun back(due: Int, dayMinutes: Int?): Pair<RepositoryFixture, Long> {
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
            repo.saveSettings(repo.settings().copy(dayMinutes = ceil(d.pace.minutesToday + rest / 60).toInt()))
        }
        return fixture to now
    }

    /** Home's card, the sitting's set, and the modelled day, for the learner at [now]. */
    private fun check(repo: Repository, now: Long, label: String): Int {
        val d = repo.dashboard(now)
        val kana = d.kana ?: error("$label: no kana on Home")
        val first = Suggest.kanaFirst(d.next, d.daysAway, d.pace)
        val card = kanaCard(kana, first, d.sittingPace, d.cardsDue, d.warmUpsDone, Suggest.welcomeBackLine(d.pace))
        // What the sitting will teach: the day's set now, or once the checks are answered.
        val today = repo.clock().dayOf(now)
        val after = answerKana(repo, now)
        val taught = repo.kanaAsked(after).todaysSets(today).sumOf { s -> s.kana.count { repo.kanaState().stage(it) == KanaStage.NEW } } +
            kana.new + kana.held
        // Home's card names it, and says nothing new when nothing comes.
        val text = "${card.title} · ${card.sub}"
        if (taught > 0) assertTrue("$label: the sitting teaches $taught new kana, the card says \"$text\"", text.contains("$taught new") || text.contains("$taught new"))
        else assertTrue("$label: nothing new comes, the card says \"$text\"", !text.contains(" new"))
        // The day as modelled: what's spent, the checks, the set whole, and the reviews after them.
        val sets = if (taught > 0) maxOf(1, kana.sets + kana.awaySets) else 0
        val seconds = d.pace.minutesToday * 60 +
            d.sittingPace.seconds(kana.copy(new = 0, held = 0, sets = 0, awayHeld = 0, awaySets = 0), first.reviews, d.cardsDue) +
            d.sittingPace.newKanaSeconds(taught, sets)
        assertTrue("$label: the day takes ${seconds / 60} minutes of ${d.pace.dayMinutes}", seconds <= d.pace.dayMinutes * 60)
        return taught
    }

    @Test
    fun `with reviews due that leave no room for a set, it waits for tomorrow and Home names none`() {
        val (fixture, now) = back(due = 45, dayMinutes = null)
        assertEquals(0, check(fixture.repo, now, "45 reviews due"))
    }

    @Test
    fun `with room for the set after the reviews, Home's card names it and the sitting teaches it`() {
        val (fixture, now) = back(due = 5, dayMinutes = 20)
        assertTrue(check(fixture.repo, now, "5 reviews due") > 0)
    }
}
