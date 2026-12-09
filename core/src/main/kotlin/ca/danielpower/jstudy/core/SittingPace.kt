package ca.danielpower.jstudy.core

import kotlin.math.ceil

/**
 * How long a sitting takes you, for Home's "About N minutes" (#927, #1114): seconds a kana question
 * takes, seconds a card's answer takes, and how often you miss each. A sitting asks more than it shows:
 * a word started yesterday is answered at each of its learning steps, and every miss brings a retry
 * ([cardAnswers], [kanaAnswers]), so "12 words" is about 29 answers. Measured from your own recent
 * answers ([measure]); until there are enough, [DEFAULT].
 */
data class SittingPace(
    val kanaSeconds: Double,
    val cardSeconds: Double,
    /** Share of kana answers that are wrong. */
    val kanaMisses: Double,
    /** Share of card answers that are Wrong. */
    val cardMisses: Double,
) {
    /** Seconds for a sitting of [kana] and then [cards] cards due, as they stand in their learning steps. */
    fun seconds(kana: KanaCounts?, cards: CardsDue): Double = kanaSeconds(kana) + cardAnswers(cards) * cardSeconds

    /**
     * Seconds for a sitting of [kana] and then [words] cards due, when only their count is known: each
     * answered as often as [cards]' share says, else as a card past its learning steps.
     */
    fun seconds(kana: KanaCounts?, words: Int, cards: CardsDue = CardsDue()): Double {
        val perWord = if (cards.words > 0) cardAnswers(cards) / cards.words else settled(cardMisses)
        return kanaSeconds(kana) + words * perWord * cardSeconds
    }

    /** [seconds] in whole minutes, rounded up and at least one. */
    fun minutes(kana: KanaCounts?, words: Int, cards: CardsDue = CardsDue()): Int =
        maxOf(1, ceil(seconds(kana, words, cards) / 60).toInt())

    private fun kanaSeconds(kana: KanaCounts?): Double = kana?.let {
        val asks = kanaAnswers(it)
        val away = it.awayHeld * newKana(kanaMisses)
        asks * kanaSeconds + asks * kanaMisses * MISS_SECONDS + it.setPages * SET_PAGES_SECONDS +
            awayOpens(it) * (away * kanaSeconds + away * kanaMisses * MISS_SECONDS + it.awaySets * SET_PAGES_SECONDS)
    } ?: 0.0

    /**
     * How likely a break's held sets open in this sitting (#1251): its checks bring most of the break's kana back
     * right first time ([KanaCounts.awaySlack] misses at most of [KanaCounts.awayChecks]), at your miss rate.
     */
    fun awayOpens(kana: KanaCounts): Double {
        if (kana.awayHeld == 0 || kana.awaySlack < 0) return 0.0
        val n = kana.awayChecks
        val p = kanaMisses
        var term = Math.pow(1 - p, n.toDouble())
        var sum = 0.0
        for (k in 0..minOf(kana.awaySlack, n)) {
            sum += term
            term *= (n - k).toDouble() / (k + 1) * p / (1 - p)
        }
        return sum.coerceAtMost(1.0)
    }

    /**
     * About how many questions [kana] takes with your misses: a check is asked again until it's right, and a
     * new kana needs [KanaRules.FIRST_RIGHTS] rights, a miss putting it back to at least [KanaRules.AFTER_MISS]
     * ([KanaSession.answer]).
     */
    fun kanaAnswers(kana: KanaCounts): Double =
        kana.check * settled(kanaMisses) + (kana.new + kana.held) * newKana(kanaMisses)

    /**
     * About how many answers [cards] take with your misses, each card through every learning step it has
     * left in the sitting ([Fsrs]: a new or first-step card twice, Wrong sending it back to the first step;
     * one past its steps once, Wrong adding its relearning step).
     */
    fun cardAnswers(cards: CardsDue): Double =
        cards.fresh * stepsLeft(0, cardMisses) + cards.stepped * stepsLeft(1, cardMisses) + cards.settled * settled(cardMisses)

    companion object {
        /**
         * Until you've answered enough: a kana question with its feedback, about 4 s; a word card read,
         * turned and graded, about 7 s; and 1 in 8 answers missed, JWJ Student's week (#1114), a little
         * under the 1 in 10 a card past its steps is missed at 90% retention.
         */
        val DEFAULT = SittingPace(kanaSeconds = 4.0, cardSeconds = 7.0, kanaMisses = 0.125, cardMisses = 0.125)

        /** A new set's lesson and intro pages, read before its first question: each of the day's sets has its own (#1147). */
        const val SET_PAGES_SECONDS = 30.0

        /** Reading a missed kana's right answer, on top of the question's own time. */
        const val MISS_SECONDS = 5.0

        /** A gap between two answers longer than this is a break, not an answer's time. */
        const val BREAK_MILLIS = 60_000L

        /** Fewer measured answers than this and the default stands. */
        const val MIN_ANSWERS = 20

        /** How many days back [measure] looks. */
        const val DAYS = 14

        /** The learning steps a new card goes through ([Reviewer]'s scheduler). */
        private val LEARNING_STEPS = Fsrs().learningStepsMinutes.size

        /**
         * Your pace from your recent answers: [kana] and [cards], both in time order. A question's time is
         * the gap since the answer before it in the same sitting, so it includes reading the card and its
         * feedback; the median, so a pause doesn't count. Each part falls back to [DEFAULT] on its own.
         */
        fun measure(kana: List<KanaAnswer>, cards: List<CardAnswer>): SittingPace = SittingPace(
            kanaSeconds = medianGap(kana.map { it.at }) ?: DEFAULT.kanaSeconds,
            cardSeconds = medianGap(cards.map { it.at }) ?: DEFAULT.cardSeconds,
            kanaMisses = missRate(kana.map { it.correct }) ?: DEFAULT.kanaMisses,
            cardMisses = missRate(cards.map { it.correct }) ?: DEFAULT.cardMisses,
        )

        private fun medianGap(times: List<Long>): Double? {
            val gaps = times.zipWithNext { a, b -> b - a }.filter { it in 1..BREAK_MILLIS }.sorted()
            if (gaps.size < MIN_ANSWERS) return null
            val mid = gaps.size / 2
            val ms = if (gaps.size % 2 == 1) gaps[mid].toDouble() else (gaps[mid - 1] + gaps[mid]) / 2.0
            return ms / 1000
        }

        /** Share missed, kept under one in two so a bad day can't make the estimate run away. */
        private fun missRate(correct: List<Boolean>): Double? =
            if (correct.size < MIN_ANSWERS) null else (correct.count { !it }.toDouble() / correct.size).coerceAtMost(0.5)

        /**
         * Answers until a question is right once, missing [p] of them. A card past its steps missed goes
         * to its one relearning step, which is the same.
         */
        private fun settled(p: Double) = 1 / (1 - p)

        /**
         * Answers a card at learning step [step] takes to leave its steps, missing [p]: Right moves it on a
         * step, Wrong back to the first ([Fsrs]).
         */
        private fun stepsLeft(step: Int, p: Double): Double {
            // E(s) = 1 + p E(0) + (1 - p) E(s + 1) and E(n) = 0, written as a(s) + b(s) E(0) from the last step back.
            val a = DoubleArray(LEARNING_STEPS + 1)
            val b = DoubleArray(LEARNING_STEPS + 1)
            for (s in LEARNING_STEPS - 1 downTo 0) {
                a[s] = 1 + (1 - p) * a[s + 1]
                b[s] = p + (1 - p) * b[s + 1]
            }
            val s = step.coerceIn(0, LEARNING_STEPS)
            return a[s] + b[s] * a[0] / (1 - b[0])
        }

        /**
         * Questions a new kana takes, missing [p]: [KanaRules.FIRST_RIGHTS] rights, a miss leaving at least
         * [KanaRules.AFTER_MISS] to go.
         */
        private fun newKana(p: Double): Double {
            // Up to AFTER_MISS: E(n) = 1 + p E(A) + (1 - p) E(n - 1), as a(n) + b(n) E(A).
            var a = 0.0
            var b = 0.0
            repeat(KanaRules.AFTER_MISS) {
                a = 1 + (1 - p) * a
                b = p + (1 - p) * b
            }
            var e = a / (1 - b)
            // Past it a miss changes nothing: one more question each time.
            repeat(KanaRules.FIRST_RIGHTS - KanaRules.AFTER_MISS) { e += 1 / (1 - p) }
            return e
        }
    }
}

/**
 * The word cards a sitting opens with, by where each is in its learning steps: [fresh] (new, or at the first
 * step: a word a chapter started yesterday), [stepped] (past the first step) and [settled] (past its steps,
 * or relearning: one Right and it's done).
 */
data class CardsDue(val fresh: Int = 0, val stepped: Int = 0, val settled: Int = 0) {
    val words get() = fresh + stepped + settled
}

/** A kana question answered: when, and whether right. */
data class KanaAnswer(val at: Long, val correct: Boolean)

/** A card answered: when, and whether Right. */
data class CardAnswer(val at: Long, val correct: Boolean)
