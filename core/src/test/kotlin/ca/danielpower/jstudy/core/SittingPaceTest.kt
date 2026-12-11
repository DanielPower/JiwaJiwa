package ca.danielpower.jstudy.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SittingPaceTest {
    private val kana = KanaCounts(new = 0, check = 40, clear = 0, total = 105)

    @Test
    fun `cards the sitting takes ahead add their answers to the time, not to the words`() {
        val sure = SittingPace.DEFAULT.copy(cardSeconds = 60.0, cardMisses = 0.0, newWordMisses = 0.0)
        val due = CardsDue(fresh = 2, settled = 3)
        val both = due.copy(ahead = CardsDue(fresh = 1, stepped = 1))
        assertEquals(5, both.words)
        // 2 × 2 + 3 answers due, then 2 + 1 ahead.
        assertEquals(7, sure.minutes(null, due.words, due))
        assertEquals(10, sure.minutes(null, both.words, both))
    }

    @Test
    fun `a sitting with no cards due never starts on the ones coming due`() {
        val sure = SittingPace.DEFAULT.copy(cardSeconds = 60.0, cardMisses = 0.0, newWordMisses = 0.0)
        assertEquals(0.0, sure.seconds(null, 0, CardsDue(ahead = CardsDue(fresh = 4))))
    }

    @Test
    fun `with too few answers to go by, the default pace counts misses and each card's learning steps`() {
        val pace = SittingPace.measure(emptyList(), emptyList())
        assertEquals(SittingPace.DEFAULT, pace)
        // JWJ Student's slow day 14 (#927): 40 checks and 98 cards past their steps. Each asked 8/7 times at
        // 1 in 8 missed, 5 s more to read a miss: 40 × 8/7 × (4 s + 5 s / 8) + 98 × 8/7 × (10 s + 5 s / 8) = 1401 s.
        assertEquals(24, pace.minutes(kana, 98, CardsDue(settled = 98)))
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
        val perfect = pace.copy(kanaMisses = 0.0, cardMisses = 0.0, newWordMisses = 0.0)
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
    fun `your own pace is the mean gap between answers in a sitting, breaks and set pages left out, and your misses`() {
        // 30 kana answers 3 s apart, then an hour's break, then 30 more 5 s apart; 6 of the 60 missed. The 11th is
        // a new kana's first answer, its 3 s gap its set's pages, which aren't counted.
        val kanaAt = (0 until 30).map { it * 3_000L } + (0 until 30).map { 3_600_000L + it * 5_000L }
        val kana = kanaAt.mapIndexed { i, at -> KanaAnswer(at, i % 10 != 0, first = i == 10) }
        // 40 card answers, three 8 s and a slow 20 s in every four, 10 of them Wrong: the median gap is 8 s.
        var t = 0L
        val cards = (0 until 40).map { CardAnswer(at = t, correct = it % 4 != 0).also { _ -> t += if (it % 4 == 3) 20_000 else 8_000 } }
        val pace = SittingPace.measure(kana, cards)
        // Each part starts from the default, worth 5 answers: (5 × 4.625 + 28 × 3 + 29 × 5) / 62 and so on.
        assertEquals((5 * 4.625 + 28 * 3 + 29 * 5) / 62, pace.kanaSeconds, 0.001)
        assertEquals((5 * 10.625 + 9 * 20 + 30 * 8) / 44, pace.cardSeconds, 0.001)
        assertEquals((5 * 0.125 + 6) / 65, pace.kanaMisses, 0.001)
        assertEquals((5 * 0.125 + 10) / 45, pace.cardMisses, 0.001)
        // The slow answers count: over 10 s a card, where the median said 8.
        assertTrue(pace.cardSeconds > 10.0)
        // With no answers it's the default, and a few only lean towards yours.
        assertEquals(SittingPace.DEFAULT, SittingPace.measure(emptyList(), emptyList()))
        val few = SittingPace.measure(kana.take(5), cards.take(5))
        assertEquals((5 * 4.625 + 4 * 3) / 9, few.kanaSeconds, 0.001)
        assertEquals((5 * 10.625 + 3 * 8 + 20) / 9, few.cardSeconds, 0.001)
    }

    @Test
    fun `a word just met is missed at its own rate until its first Right, apart from everything else`() {
        // JWJ Returning Student's learner (#1782): 7 s an answer; a word just met Wrong twice, then Right twice; a review
        // Wrong 1 in 8. A word's first step is its answers until a Right; the Right that takes it on, and its English →
        // Japanese card's steps, are counted with the reviews.
        val log = ArrayList<LoggedAnswer>()
        var t = 0L
        fun answer(card: Long, correct: Boolean, before: CardState, recognition: Boolean = true) {
            log += LoggedAnswer(card, t, correct, before, recognition)
            t += 7_000
        }
        for (w in 0L until 100L) {
            for (correct in listOf(false, false, true, true)) answer(w, correct, CardState.LEARNING)
            for (i in 0 until 8) answer(1_000 + w * 8 + i, i != 0, CardState.REVIEW)
            // A known word's new English → Japanese card, Right at both steps.
            answer(5_000 + w, true, CardState.NEW, recognition = false)
            answer(5_000 + w, true, CardState.LEARNING, recognition = false)
        }
        val cards = CardAnswer.of(log)
        assertEquals(300, cards.count { it.newWord })
        val pace = SittingPace.measure(emptyList(), cards)
        assertEquals(7.0, pace.cardSeconds, 0.1)
        // Each leans on the other's misses, worth five answers.
        assertEquals((5 * (5 * 0.125 + 100) / 1105 + 200) / 305, pace.newWordMisses, 0.001)
        assertEquals((5 * (5 * 0.125 + 200) / 305 + 100) / 1105, pace.cardMisses, 0.001)
        // A review is one answer and a bit, not the 1.27 that 21% Wrong over all of them made it.
        assertEquals(1.10, pace.cardAnswers(CardsDue(settled = 1)), 0.01)
        val blended = SittingPace.measure(emptyList(), cards.map { it.copy(newWord = false) }).let { it.copy(newWordMisses = it.cardMisses) }
        assertEquals(1.27, blended.cardAnswers(CardsDue(settled = 1)), 0.01)
        // A word just met takes its four answers and a little for a miss after its first Right, where 21% Wrong at every
        // step said 2.9; a known word's English → Japanese card takes two and a little, as a review's misses say.
        assertEquals(4.3, pace.cardAnswers(CardsDue(fresh = 1)), 0.05)
        assertEquals(2.9, blended.cardAnswers(CardsDue(fresh = 1)), 0.1)
        assertEquals(2.3, pace.cardAnswers(CardsDue(fresh = 1, knownFresh = 1)), 0.05)
        // With both rates the same, a word just met is counted as it always was.
        val same = pace.copy(newWordMisses = pace.cardMisses)
        assertEquals(same.cardAnswers(CardsDue(fresh = 1, knownFresh = 1)), same.cardAnswers(CardsDue(fresh = 1)), 1e-9)
    }

    @Test
    fun `a new English to Japanese card takes one answer and its misses' steps, as one Right takes it to review`() {
        // #1820: Reviewer.seeded. Missed, it goes through the steps as one in them does.
        val pace = SittingPace.DEFAULT
        val steps = pace.cardAnswers(CardsDue(fresh = 1, knownFresh = 1))
        assertEquals(1 + 0.125 * steps, pace.cardAnswers(CardsDue(fresh = 1, knownFresh = 1, knownNew = 1)), 1e-9)
        assertEquals(1.31, pace.cardAnswers(CardsDue(fresh = 1, knownFresh = 1, knownNew = 1)), 0.01)
    }

    @Test
    fun `JWJ Returning Student's mornings come within 10% of what their cards take, where Home said 1·3 to 1·4 times it`() {
        // #1782, from the Student's save (v0.1.990 to 993, days 9 to 14, 7 s an answer): each morning's due count on Home
        // and its minutes there; of those, the reviews and relearning and the words met yesterday still in their steps,
        // rebuilt from the review log; the rest new English → Japanese cards of known words. Over the two weeks a review
        // took 1.143 answers, a word just met 4.38 and a known word's English → Japanese card 2.53, and the Student
        // missed 2 in 3 of a word just met's answers at its first step and 12.2% of the rest.
        data class Morning(val day: Int, val home: Int, val minutes: Int, val settled: Int, val met: Int)
        val mornings = listOf(
            Morning(9, home = 89, minutes = 20, settled = 78, met = 8),
            Morning(10, home = 89, minutes = 20, settled = 75, met = 0),
            Morning(11, home = 86, minutes = 19, settled = 74, met = 0),
            Morning(12, home = 92, minutes = 19, settled = 83, met = 0),
            Morning(13, home = 97, minutes = 20, settled = 82, met = 2),
            Morning(14, home = 93, minutes = 19, settled = 80, met = 0),
        )
        val measured = SittingPace(kanaSeconds = 4.625, cardSeconds = 7.0, kanaMisses = 0.125, cardMisses = 0.122, newWordMisses = 0.663)
        for (m in mornings) {
            val known = m.home - m.settled - m.met
            val due = CardsDue(fresh = m.met + known, settled = m.settled, knownFresh = known)
            val take = (m.settled * 1.143 + m.met * 4.38 + known * 2.53) * 7.0 / 60
            val now = measured.seconds(null, due.words, due) / 60
            assertTrue(m.minutes > 1.25 * take, "day ${m.day}: Home said ${m.minutes} min for $take")
            assertTrue(abs(now - take) <= 0.1 * take, "day ${m.day}: estimated $now min, the cards take $take")
        }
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
        // The learner's own pace once measured: JWJ Student's 4 s a kana (5 s more when missed), 10 s a card, 1 in 8 missed.
        val pace = SittingPace(kanaSeconds = 4.0 + 0.125 * 5, cardSeconds = 10.0, kanaMisses = 0.125, cardMisses = 0.125)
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
            val old = (kana.new * 3 + kana.check) * 4.0 + 30.0 + words * 1.6 * 7.0
            before += kotlin.math.ceil(old / 60).toInt()
            after += Suggest.sittingMinutes(kana, words, pace, due)
            fresh += Suggest.sittingMinutes(kana, words, due = due)
            real += sitting.seconds / 60
        }
        // Home said 3, 6, 5, 7, 7, 7 on JWJ Student's week; the old sum here, with each day's set counted, a minute more.
        assertEquals(listOf(4, 7, 5, 8, 7, 8), before)
        assertEquals(listOf(5, 11, 8, 11, 10, 11), after, "sittings took $real minutes")
        // A new learner, with no answers of their own yet: the default pace, a beginner's 10 s a card (#1321).
        assertEquals(listOf(5, 11, 8, 11, 10, 11), fresh)
    }

    /**
     * A morning of JWJ Student's 21 days from zero (#1321, `reports/week/week4-from-zero.md`, build 8765cf6e), as the
     * app logged it: the kana to check, the day's new kana and their sets, the words due by where they stood in their
     * learning steps, the questions the sitting then asked, what Home said, and the seconds the Student's time model
     * gives the sitting (4 s a kana, 9 s missed; 60 s a set's pages; 10 s a card, 15 s Wrong; a skipped sound
     * question, 4 s). Day 1 is Warm-up 1's vowels, which Home gives no time; day 2 the checks before Warm-up 4.
     */
    private class Logged(
        val day: Int, val check: Int, val new: Int, val sets: Int, val fresh: Int, val settled: Int,
        val kanaAsked: Int, val cardAnswers: Int, val home: Int?, val took: Int,
    ) {
        val kana get() = KanaCounts(new = new, check = check, clear = 0, total = 214, sets = sets)
        val due get() = CardsDue(fresh = fresh, settled = settled)
    }

    private val week4 = listOf(
        Logged(1, check = 0, new = 5, sets = 1, fresh = 0, settled = 0, kanaAsked = 19, cardAnswers = 0, home = null, took = 150),
        Logged(2, check = 15, new = 5, sets = 1, fresh = 0, settled = 0, kanaAsked = 37, cardAnswers = 0, home = 3, took = 237),
        Logged(3, check = 25, new = 5, sets = 1, fresh = 16, settled = 0, kanaAsked = 47, cardAnswers = 38, home = 8, took = 682),
        Logged(4, check = 29, new = 8, sets = 2, fresh = 7, settled = 4, kanaAsked = 63, cardAnswers = 22, home = 7, took = 655),
        Logged(5, check = 30, new = 8, sets = 2, fresh = 7, settled = 15, kanaAsked = 64, cardAnswers = 34, home = 9, took = 784),
        Logged(6, check = 32, new = 1, sets = 1, fresh = 16, settled = 12, kanaAsked = 41, cardAnswers = 54, home = 9, took = 828),
        Logged(7, check = 27, new = 5, sets = 1, fresh = 9, settled = 15, kanaAsked = 49, cardAnswers = 39, home = 8, took = 705),
        Logged(8, check = 23, new = 5, sets = 1, fresh = 15, settled = 20, kanaAsked = 46, cardAnswers = 57, home = 10, took = 883),
        Logged(9, check = 20, new = 8, sets = 2, fresh = 7, settled = 16, kanaAsked = 51, cardAnswers = 35, home = 8, took = 732),
        Logged(10, check = 26, new = 5, sets = 1, fresh = 9, settled = 17, kanaAsked = 47, cardAnswers = 41, home = 8, took = 722),
        Logged(11, check = 35, new = 8, sets = 2, fresh = 14, settled = 17, kanaAsked = 70, cardAnswers = 52, home = 12, took = 1003),
        Logged(12, check = 35, new = 5, sets = 1, fresh = 5, settled = 20, kanaAsked = 58, cardAnswers = 34, home = 8, took = 691),
        Logged(13, check = 31, new = 6, sets = 2, fresh = 8, settled = 21, kanaAsked = 57, cardAnswers = 44, home = 10, took = 857),
        Logged(14, check = 37, new = 5, sets = 1, fresh = 11, settled = 17, kanaAsked = 61, cardAnswers = 43, home = 10, took = 803),
        Logged(15, check = 37, new = 5, sets = 1, fresh = 7, settled = 18, kanaAsked = 59, cardAnswers = 39, home = 9, took = 750),
        Logged(16, check = 26, new = 5, sets = 1, fresh = 8, settled = 27, kanaAsked = 47, cardAnswers = 50, home = 10, took = 812),
        Logged(17, check = 29, new = 6, sets = 2, fresh = 8, settled = 29, kanaAsked = 54, cardAnswers = 52, home = 11, took = 930),
        Logged(18, check = 40, new = 6, sets = 1, fresh = 7, settled = 25, kanaAsked = 67, cardAnswers = 44, home = 10, took = 837),
        Logged(19, check = 42, new = 5, sets = 1, fresh = 10, settled = 28, kanaAsked = 65, cardAnswers = 55, home = 11, took = 949),
        Logged(20, check = 40, new = 6, sets = 1, fresh = 8, settled = 27, kanaAsked = 68, cardAnswers = 49, home = 10, took = 901),
        Logged(21, check = 40, new = 5, sets = 1, fresh = 5, settled = 33, kanaAsked = 64, cardAnswers = 49, home = 10, took = 880),
    )

    /** Answers timed as JWJ Student's model times them: [n] of them, every 8th missed, [seconds] each and 5 s more missed. */
    private fun timed(n: Int, seconds: Double): List<Pair<Long, Boolean>> {
        var t = 0L
        return (1..n).map { i ->
            val right = i % 8 != 0
            t += ((seconds + if (right) 0.0 else SittingPace.MISS_SECONDS) * 1000).toLong()
            t to right
        }
    }

    @Test
    fun `each morning of JWJ Student's 21 days asked as many questions as Home's estimate counts`() {
        // The 1.45 times (#1321) isn't questions left out: the checks' repeats after a miss, each new kana's three
        // rights and each card's learning steps are all counted, and come within a few of what was asked.
        val pace = SittingPace.DEFAULT
        for (m in week4) {
            val kana = pace.kanaAnswers(m.kana)
            val cards = pace.cardAnswers(m.due)
            assertTrue(abs(kana - m.kanaAsked) <= maxOf(2.0, 0.05 * m.kanaAsked), "day ${m.day}: $kana kana questions counted, ${m.kanaAsked} asked")
            assertTrue(abs(cards - m.cardAnswers) <= maxOf(2.0, 0.1 * m.cardAnswers), "day ${m.day}: $cards card answers counted, ${m.cardAnswers} given")
        }
    }

    @Test
    fun `at JWJ Student's own pace, Home's estimate of each morning is within 15% of it, from day 1`() {
        // Day 1, with no answers yet, is the default pace; after it, the pace the Student's answers would measure.
        val kanaLog = timed(54, 4.0).map { (at, right) -> KanaAnswer(at, right) }
        val cardLog = timed(38, 10.0).map { (at, right) -> CardAnswer(at, right) }
        val measured = SittingPace.measure(kanaLog, cardLog)
        assertEquals(4.625, measured.kanaSeconds, 0.1)
        assertEquals(10.625, measured.cardSeconds, 0.1)
        val ratios = week4.map { m ->
            val pace = if (m.day == 1) SittingPace.DEFAULT else measured
            val estimate = pace.seconds(m.kana, m.due.words, m.due)
            assertTrue(abs(estimate - m.took) <= 0.15 * m.took, "day ${m.day}: estimated ${estimate.toInt()} s, took ${m.took} s")
            // Home's minutes are rounded up, so they're never under it by more than the rounding.
            assertTrue(Suggest.sittingMinutes(m.kana, m.due.words, pace, m.due) * 60 >= 0.9 * m.took, "day ${m.day}")
            m.took / estimate
        }
        // The first week (days 1 to 7) took 0.94 to 1.05 of the estimate. Home said 1.3 to 1.6 times less, timed on
        // the scenario's own taps (2.8 s a kana question, 6.9 s a card), and set pages at 30 s.
        assertTrue(ratios.take(7).all { it in 0.9..1.1 }, "days 1 to 7: $ratios")
        assertTrue(week4.drop(1).all { it.home!! * 60 < 0.8 * it.took })
    }

    @Test
    fun `"N kana to check" is how many kana the sitting checks, its questions counted apart`() {
        // JWJ Student's day 11: "35 kana to check, 8 new", and 70 questions. Each check is asked again after a miss,
        // and a new kana until it's right three times: the questions are the estimate's, the kana Home's count.
        val day = first + 10
        val now = at(day, 9)
        val toLearn = KanaState(KanaKnown.NONE, emptyMap()).toLearn.filter { KanaCourse.unit(it)?.mark == false }
        val checks = toLearn.take(35)
        val state = KanaState(
            KanaKnown.NONE,
            checks.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 3, lastDay = day - 1, lastMillis = 1500) },
        )
        val counts = state.counts(day, now)
        // Two sets, as on day 11: the sitting goes on from the first to the second.
        val set = state.todaysSets(day).flatMap { it.kana }
        assertEquals(35, counts.check)
        assertEquals(2, counts.sets)
        assertEquals(set.size, counts.new)
        val session = KanaSession(state, day, now, set.mapNotNull { KanaCourse.unit(it) }, random = Random(11))
        var asked = 0
        while (true) {
            val q = session.next() ?: break
            val wrong = ++asked % 8 == 0
            session.answer(q, if (wrong) q.options.first { it != q.answer } else q.answer, 1500, now)
        }
        assertEquals(counts.check, session.practised.count { it !in set })
        assertEquals(counts.new, session.practised.count { it in set })
        assertTrue(abs(asked - SittingPace.DEFAULT.kanaAnswers(counts)) <= 0.1 * asked, "$asked asked")
        assertTrue(asked > counts.check + counts.new * KanaRules.FIRST_RIGHTS)
    }

    /**
     * A learner whose answers take as long as people's do (#1321): most near a typical time, a few much slower,
     * as response times go (log-normal). The scenario runs can't show it: their taps take the same time each.
     */
    private class Learner(seed: Int, val kanaMedian: Double, val cardMedian: Double, val spread: Double) {
        val random = Random(seed)

        fun seconds(median: Double): Double {
            // Box-Muller: a standard normal from two uniforms.
            val z = sqrt(-2 * ln(1 - random.nextDouble())) * cos(2 * PI * random.nextDouble())
            return median * exp(spread * z)
        }

        fun misses() = random.nextDouble() < 0.125
    }

    /** What the pace said before #1321: the median gap after 20 answers, with 5 s more for a missed kana. */
    private fun medianPace(kana: List<KanaAnswer>, cards: List<CardAnswer>): SittingPace {
        fun median(times: List<Long>, default: Double): Double {
            val gaps = times.zipWithNext { a, b -> b - a }.filter { it in 1..SittingPace.BREAK_MILLIS }.sorted()
            if (gaps.size < 20) return default
            return (gaps[(gaps.size - 1) / 2] + gaps[gaps.size / 2]) / 2000.0
        }
        val measured = SittingPace.measure(kana, cards)
        return measured.copy(
            kanaSeconds = median(kana.map { it.at }, 4.0) + measured.kanaMisses * SittingPace.MISS_SECONDS,
            cardSeconds = median(cards.map { it.at }, 7.0),
        )
    }

    /** Seconds Home estimated each morning, with the pace as it is and as it was, and seconds the sittings took. */
    private class Estimates(var now: Double = 0.0, var before: Double = 0.0, var spent: Double = 0.0)

    /**
     * A week from zero sat through by [learner] with the app's kana session and card scheduler, answer by answer:
     * day 1 the vowels alone, then the week above. Each morning is estimated from the answers of the days before
     * it; counted from the day after the first with cards, when both parts are measured, into [into].
     */
    private fun sitWeek(learner: Learner, seed: Int, into: Estimates) {
        val days = listOf(Morning(0, "あ", 0, 0)) + week
        val kanaLog = ArrayList<KanaAnswer>()
        val cardLog = ArrayList<CardAnswer>()
        val met = HashSet<String>()
        for ((n, m) in days.withIndex()) {
            val day = first + n + 1
            val due = CardsDue(fresh = m.fresh, settled = m.settled)
            val set = KanaCourse.sets.first { m.set in it.kana }.kana.map { KanaCourse.unit(it)!! }
            // Checks from the kana before the set in the chart, so the set is new.
            val toLearn = KanaState(KanaKnown.NONE, emptyMap()).toLearn.filter { KanaCourse.unit(it)?.mark == false }
            val checks = toLearn.take(toLearn.indexOf(set.first().text)).take(m.checks)
            val counts = KanaCounts(new = set.size, check = checks.size, clear = 0, total = 105)
            val estimate = SittingPace.measure(kanaLog, cardLog).seconds(counts, due.words, due)
            val before = medianPace(kanaLog, cardLog).seconds(counts, due.words, due)

            var t = at(day, 8)
            var spent = 0.0
            fun spend(seconds: Double) {
                spent += seconds
                t += (seconds * 1000).toLong()
            }
            val state = KanaState(
                KanaKnown.NONE,
                checks.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day - 3, lastDay = day - 1, lastMillis = 1500) },
            )
            val kana = KanaSession(state, day, t, set, random = Random(seed * 10 + n))
            while (true) {
                val q = kana.next() ?: break
                // A set's lesson and intro pages come before its first question. They aren't what's measured here,
                // so they take as long as the estimate says.
                val ofSet = set.any { it.text == q.answer }
                if (ofSet && set.none { it.text in met }) spend(SittingPace.SET_PAGES_SECONDS)
                val wrong = learner.misses()
                spend(learner.seconds(learner.kanaMedian) + if (wrong) SittingPace.MISS_SECONDS else 0.0)
                val choice = if (wrong) q.options.first { it != q.answer } else q.answer
                kanaLog += KanaAnswer(t, !wrong, first = ofSet && q.answer !in met)
                met += q.answer
                kana.answer(q, choice, 1500, t)
            }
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
            while (!session.isEmpty()) {
                // A card left for its next learning step waits, and the wait isn't the sitting's time (#1291).
                val card = session.next(t) ?: session.nextLearningDue?.let { t = it; session.next(t)!! } ?: break
                spend(learner.seconds(learner.cardMedian))
                val right = !learner.misses()
                cardLog += CardAnswer(t, right)
                val a = reviewer.answer(card, progress.getOrPut(card.wordId) { WordProgress(card.wordId) }, right, t)
                progress[card.wordId] = a.progress
                session.answered(a.card, end)
            }
            if (n >= 3) {
                into.now += estimate
                into.before += before
                into.spent += spent
            }
        }
    }

    @Test
    fun `measured from a learner's own answers, Home's estimate of a week's sittings is within 7% of them`() {
        // Typical, quick and steady, and slow with a long tail: the wider people's times spread, the more the
        // median, which the slow answers fall out of, left out.
        for ((spread, kana, card) in listOf(Triple(0.4, 2.5, 6.0), Triple(0.6, 3.5, 8.0), Triple(0.8, 5.0, 12.0))) {
            val e = Estimates()
            // One sitting is too short to judge by: its answers' own times vary by a fifth or so either way. Over ten
            // weeks each, the mean says 1.06, 1.03 and 0.96 of the time taken, the median 1.00, 0.93 and 0.82; what
            // the mean still misses is answers over a minute, left out as breaks. The quick learner's first days
            // lean on a beginner's 10 s a card (#1321), which their own answers soon outweigh.
            for (seed in 1..10) sitWeek(Learner(seed, kana, card, spread), seed, e)
            val now = e.now / e.spent
            val before = e.before / e.spent
            assertTrue(abs(now - 1) <= 0.07, "spread $spread: estimated ${"%.2f".format(now)} of the time taken")
            assertTrue(before < now, "spread $spread: the median said ${"%.2f".format(before)}, the mean ${"%.2f".format(now)}")
        }
    }
}
