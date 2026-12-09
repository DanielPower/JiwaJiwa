package ca.danielpower.jstudy.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SittingPaceTest {
    private val kana = KanaCounts(new = 0, check = 40, clear = 0, total = 105)

    @Test
    fun `with too few answers to go by, the default pace counts misses and each card's learning steps`() {
        val pace = SittingPace.measure(emptyList(), emptyList())
        assertEquals(SittingPace.DEFAULT, pace)
        // JWJ Student's slow day 14 (#927): 40 checks and 98 cards past their steps. Each asked 8/7 times at
        // 1 in 8 missed: 40 × 8/7 × (4 s + 5 s / 8) + 98 × 8/7 × 7 s = 995 s.
        assertEquals(17, pace.minutes(kana, 98, CardsDue(settled = 98)))
    }

    @Test
    fun `a word started yesterday takes about 2·4 answers and a review about 1·1, with 1 in 8 missed`() {
        val pace = SittingPace.DEFAULT
        // Twice through its two learning steps, a Wrong sending it back to the first: (2 - p) / (1 - p)².
        assertEquals(2.449, pace.cardAnswers(CardsDue(fresh = 1)), 0.001)
        assertEquals(1.306, pace.cardAnswers(CardsDue(stepped = 1)), 0.001)
        assertEquals(1.143, pace.cardAnswers(CardsDue(settled = 1)), 0.001)
        // JWJ Student's day 3 (#1114): 12 words from yesterday were 29 answers.
        assertEquals(29.4, pace.cardAnswers(CardsDue(fresh = 12)), 0.1)
        // A new kana needs 3 rights, a miss leaving at least 2 to go; a check 1.
        assertEquals(3.592, pace.kanaAnswers(KanaCounts(new = 1, check = 0, clear = 0, total = 105)), 0.001)
        assertEquals(1.143, pace.kanaAnswers(KanaCounts(new = 0, check = 1, clear = 0, total = 105)), 0.001)
        // Missing nothing, each is asked just as often as it needs.
        val perfect = pace.copy(kanaMisses = 0.0, cardMisses = 0.0)
        assertEquals(2.0 + 1 + 1, perfect.cardAnswers(CardsDue(1, 1, 1)))
        assertEquals(5 * 3.0 + 4, perfect.kanaAnswers(KanaCounts(new = 5, check = 4, clear = 0, total = 105)))
    }

    @Test
    fun `each of the day's sets adds its own lesson and intro pages`() {
        val pace = SittingPace.DEFAULT
        val one = KanaCounts(new = 5, check = 0, clear = 0, total = 105, sets = 1)
        // ま and や come together (#1146): two sets' pages to read, not one (#1147).
        val paired = KanaCounts(new = 8, check = 0, clear = 0, total = 105, sets = 2)
        assertEquals(pace.seconds(paired.copy(sets = 1), 0) + SittingPace.SET_PAGES_SECONDS, pace.seconds(paired, 0), 0.001)
        assertEquals(pace.kanaAnswers(one) * 4.625 + SittingPace.SET_PAGES_SECONDS, pace.seconds(one, 0), 0.001)
        // Counts from before sets were counted still read a set's pages, and checks alone none.
        assertEquals(pace.seconds(one, 0), pace.seconds(one.copy(sets = 0), 0), 0.001)
        assertEquals(0, KanaCounts(new = 0, check = 4, clear = 0, total = 105, sets = 0).setPages)
    }

    @Test
    fun `the words on Home take as many answers each as the sitting's cards do`() {
        val pace = SittingPace.DEFAULT
        val due = CardsDue(fresh = 12)
        assertEquals(pace.seconds(null, due), pace.seconds(null, 12, due), 0.001)
        // With no split known, each counts as a review.
        assertEquals(pace.seconds(null, CardsDue(settled = 6)), pace.seconds(null, 6), 0.001)
    }

    @Test
    fun `your own pace is the median gap between answers in a sitting, with breaks left out, and your misses`() {
        // 30 kana answers 3 s apart, then an hour's break, then 30 more 5 s apart; 6 of the 60 missed.
        val kanaAt = (0 until 30).map { it * 3_000L } + (0 until 30).map { 3_600_000L + it * 5_000L }
        val kana = kanaAt.mapIndexed { i, at -> KanaAnswer(at, i % 10 != 0) }
        // 40 card answers 10 s apart, 10 of them Wrong.
        val cards = (0 until 40).map { CardAnswer(at = it * 10_000L, correct = it % 4 != 0) }
        val pace = SittingPace.measure(kana, cards)
        assertEquals(SittingPace(kanaSeconds = 4.0, cardSeconds = 10.0, kanaMisses = 0.1, cardMisses = 0.25), pace)
        // Under 20 answers, each part keeps the default.
        val few = SittingPace.measure(kana.take(10), cards.take(10))
        assertEquals(SittingPace.DEFAULT, few)
    }

    @Test
    fun `a new set adds its asks and its pages, held back or not`() {
        val pace = SittingPace.DEFAULT
        val held = kana.copy(held = 5)
        val asks = 40 * 8.0 / 7 + 5 * 3.592
        assertEquals(asks * 4.0 + asks * 0.125 * SittingPace.MISS_SECONDS + SittingPace.SET_PAGES_SECONDS, pace.seconds(held, 0), 0.05)
        assertEquals(pace.seconds(held, 0), pace.seconds(kana.copy(new = 5), 0))
    }

    /**
     * JWJ Student's week from zero (#1114, main 1193046a), days 2 to 7: kana due each morning, the day's set
     * (a row of the chart), and the words due, by those met the day before and the rest. Home said 3, 6, 5, 7,
     * 7 and 7 minutes.
     */
    private class Morning(val checks: Int, val set: String, val fresh: Int, val settled: Int)

    private val week = listOf(
        Morning(25, "は", 0, 0),
        Morning(34, "ま", 12, 0),
        Morning(41, "や", 3, 3),
        Morning(40, "ら", 7, 10),
        Morning(39, "わ", 3, 14),
        // The が row, after small っ came to follow the わ row (#1146).
        Morning(37, "が", 6, 12),
    )

    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone)
    private val first = LocalDate.parse("2026-12-07").toEpochDay()

    private fun at(day: Long, hour: Int) = LocalDate.ofEpochDay(day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    /** A sitting as it really goes: the app's kana session and card scheduler, every 8th answer of each wrong. */
    private class Sitting(var kanaAsks: Int = 0, var kanaMissed: Int = 0, var cardAnswers: Int = 0, var pages: Boolean = false) {
        /** JWJ Student's time model: 4 s a kana (9 s missed), 60 s for a set's pages, 10 s a card answer. */
        val seconds get() = kanaAsks * 4.0 + kanaMissed * 5.0 + (if (pages) 60.0 else 0.0) + cardAnswers * 10.0
    }

    private fun sit(n: Int, m: Morning): Pair<Sitting, KanaCounts> {
        val day = first + n
        val now = at(day, 8)
        val out = Sitting(pages = true)
        // Kana: the day's set, and as many to check as there were, met on earlier days.
        val set = KanaCourse.sets.first { m.set in it.kana }.kana.map { KanaCourse.unit(it)!! }
        val checks = KanaState(KanaKnown.NONE, emptyMap()).toLearn
            .filter { t -> set.none { it.text == t } && KanaCourse.unit(t)?.mark == false }
            .take(m.checks)
        val state = KanaState(
            KanaKnown.NONE,
            checks.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 3, lastDay = day - 1, lastMillis = 1500) },
        )
        assertEquals(m.checks, state.due(day, now).size)
        val kana = KanaSession(state, day, now, set, random = Random(n))
        while (true) {
            val q = kana.next() ?: break
            val wrong = ++out.kanaAsks % 8 == 0
            if (wrong) out.kanaMissed++
            val choice = if (wrong) q.options.first { it != q.answer } else q.answer
            kana.answer(q, choice, 1500, now)
        }
        // Cards: yesterday's new words, still at their first step, and reviews, through the sitting's steps.
        val reviewer = Reviewer(Fsrs(), clock)
        val yesterday = at(day - 1, 18)
        val fresh = (0 until m.fresh).map { reviewer.introduce(Card(it.toLong(), it.toLong(), Direction.RECOGNITION), yesterday) }
        val reviews = (0 until m.settled).map {
            val id = 100L + it
            Card(id, id, Direction.RECOGNITION, CardState.REVIEW, stability = 3.0, difficulty = 5.0, dueAt = clock.startOf(day), lastReviewAt = at(day - 3, 9))
        }
        val progress = HashMap<Long, WordProgress>()
        val session = StudySession(reviews, emptyList(), fresh)
        val end = clock.startOf(day + 1)
        var t = now + 600_000
        while (!session.isEmpty()) {
            // A card answered Right as the last one is left for a later sitting (#1291), which ends this one.
            val card = session.next(t) ?: session.nextLearningDue?.let { t = it; session.next(t)!! } ?: break
            val wrong = ++out.cardAnswers % 8 == 0
            val a = reviewer.answer(card, progress.getOrPut(card.wordId) { WordProgress(card.wordId) }, !wrong, t)
            progress[card.wordId] = a.progress
            session.answered(a.card, end)
            t += 10_000
        }
        return out to KanaCounts(new = set.size, check = m.checks, clear = 0, total = 105)
    }

    @Test
    fun `Home's estimate for a beginner's first week is within 15% of the sitting, misses and repeats included`() {
        // The learner's own pace once measured: JWJ Student's 4 s a kana, 10 s a card, 1 in 8 missed.
        val pace = SittingPace(kanaSeconds = 4.0, cardSeconds = 10.0, kanaMisses = 0.125, cardMisses = 0.125)
        val before = ArrayList<Int>()
        val after = ArrayList<Int>()
        val fresh = ArrayList<Int>()
        val real = ArrayList<Double>()
        for ((i, m) in week.withIndex()) {
            val (sitting, kana) = sit(i + 2, m)
            val due = CardsDue(fresh = m.fresh, settled = m.settled)
            val words = due.words
            val estimate = pace.seconds(kana, words, due)
            assertTrue(abs(estimate - sitting.seconds) <= 0.15 * sitting.seconds, "day ${i + 2}: estimated $estimate s, sitting ${sitting.seconds} s")
            val answers = pace.kanaAnswers(kana) + pace.cardAnswers(due)
            val asked = sitting.kanaAsks + sitting.cardAnswers
            assertTrue(abs(answers - asked) <= 0.15 * asked, "day ${i + 2}: estimated $answers answers, asked $asked")
            // Before #1114: no misses, each card 1.6 times at the default pace.
            val old = (kana.new * 3 + kana.check) * 4.0 + SittingPace.SET_PAGES_SECONDS + words * 1.6 * 7.0
            before += kotlin.math.ceil(old / 60).toInt()
            after += Suggest.sittingMinutes(kana, words, pace, due)
            fresh += Suggest.sittingMinutes(kana, words, due = due)
            real += sitting.seconds / 60
        }
        // Home said 3, 6, 5, 7, 7, 7 on JWJ Student's week; the old sum here, with each day's set counted, a minute more.
        assertEquals(listOf(4, 7, 5, 8, 7, 8), before)
        assertEquals(listOf(5, 10, 7, 11, 9, 10), after, "sittings took $real minutes")
        // A new learner, with no answers of their own yet: the default pace, 7 s a card.
        assertEquals(listOf(5, 9, 7, 9, 8, 9), fresh)
    }
}
