package ca.danielpower.jstudy.core

import kotlin.math.ceil

/**
 * How long a sitting takes you, for Home's "About N minutes" (#927, #1114): seconds a kana question
 * takes, seconds a card's answer takes, and how often you miss each. A sitting asks more than it shows:
 * a word started yesterday is answered at each of its learning steps, and every miss brings a retry
 * ([cardAnswers], [kanaAnswers]), so "12 words" is about 29 answers. Measured from your own recent
 * answers ([measure]), leaning on [DEFAULT] while there are few.
 */
data class SittingPace(
    /** Seconds a kana question takes on average, reading a miss's right answer included. */
    val kanaSeconds: Double,
    /** Seconds a card answer takes on average: the front, the answer and the grade. */
    val cardSeconds: Double,
    /** Share of kana answers that are wrong. */
    val kanaMisses: Double,
    /** Share of card answers that are Wrong, but for a word just met ([newWordMisses]). */
    val cardMisses: Double,
    /**
     * Share of answers that are Wrong to a word just met, before it's had a Right: its Japanese → English card at its first
     * learning step (#1782). Apart from [cardMisses], as a word met in yesterday's or today's chapter is missed far more
     * often until you've got it once, and then as one you know; an English → Japanese card unlocks only once its word is
     * known. JWJ Returning Student missed 2 in 3 of the first and 1 in 8 of the rest, and at the 29% of both together
     * Home counted each review as 1.4 answers where it took 1.14, and said 19 or 20 minutes for the 14 or so its
     * morning's cards took.
     */
    val newWordMisses: Double = cardMisses,
) {
    /** Seconds for a sitting of [kana] and then [cards] cards due, as they stand in their learning steps. */
    fun seconds(kana: KanaCounts?, cards: CardsDue): Double = kanaSeconds(kana) + cardAnswers(cards) * cardSeconds

    /**
     * Seconds for a sitting of [kana] and then [words] cards due, when only their count is known: each
     * answered as often as [cards]' share says, else as a card past its learning steps. A sitting that
     * gets to cards takes the ones coming due too ([CardsDue.ahead], #1635), so they're counted on top;
     * with no [words] it never starts on cards, and they're left out.
     */
    fun seconds(kana: KanaCounts?, words: Int, cards: CardsDue = CardsDue()): Double {
        val perWord = if (cards.words > 0) cardAnswers(cards) / cards.words else settled(cardMisses)
        val ahead = if (words > 0) cards.ahead?.let(::cardAnswers) ?: 0.0 else 0.0
        return kanaSeconds(kana) + (words * perWord + ahead) * cardSeconds
    }

    /**
     * Seconds a day's study took at these rates: [kanaAnswers] kana questions, [cardAnswers] word-card answers,
     * [sets] new kana sets' pages, the same rates as a sitting's estimate ([seconds]), and [readWords] counted words
     * read in the chapters finished ([READ_SECONDS_PER_WORD]), for the day's stop ([Pace.reviewsTookDay], #1655). A
     * miss is in each answer's mean time already.
     */
    fun spent(kanaAnswers: Int, cardAnswers: Int, sets: Int = 0, readWords: Int = 0): Double =
        kanaAnswers * kanaSeconds + cardAnswers * cardSeconds + sets * SET_PAGES_SECONDS + readWords * READ_SECONDS_PER_WORD

    /**
     * Seconds today's study took as you spent it (#1694), for the day's stop ([Pace.reviewsTookDay]): today's [kana]
     * and [cards] answers each by the gap since the one before, capped ([StudyTime.answers]), at these rates where
     * there's no gap to go by; [sets] new kana sets' pages, which aren't timed; and the reading the reader timed
     * ([read]). A chapter finished today with none of it timed ([untimed]) is counted at your reading pace
     * ([readPace]), else at [READ_SECONDS_PER_WORD].
     */
    fun spentToday(
        kana: List<KanaAnswer>,
        cards: List<CardAnswer>,
        sets: Int,
        read: ReadToday,
        untimed: List<ChapterLength> = emptyList(),
        readPace: ReadingPace = ReadingPace(),
    ): Double {
        val perChar = readPace.secondsPerChar
        return StudyTime.answers(kana.map { it.at }, StudyTime.KANA_CAP_MILLIS, kanaSeconds, kana.map { it.first }) +
            StudyTime.answers(cards.map { it.at }, StudyTime.CARD_CAP_MILLIS, cardSeconds) +
            sets * SET_PAGES_SECONDS + read.millis / 1000.0 +
            untimed.sumOf { c -> perChar?.let { c.chars * it } ?: (c.words * READ_SECONDS_PER_WORD) }
    }

    /** [seconds] in whole minutes, rounded up and at least one. */
    fun minutes(kana: KanaCounts?, words: Int, cards: CardsDue = CardsDue()): Int =
        maxOf(1, ceil(seconds(kana, words, cards) / 60).toInt())

    private fun kanaSeconds(kana: KanaCounts?): Double = kana?.let {
        val away = it.awayHeld * newKana(kanaMisses)
        kanaAnswers(it) * kanaSeconds + it.setPages * SET_PAGES_SECONDS +
            awayOpens(it) * (away * kanaSeconds + it.awaySets * SET_PAGES_SECONDS)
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

    /** Seconds a kana check takes with your misses: asked again until it's right. */
    val checkSeconds: Double get() = settled(kanaMisses) * kanaSeconds

    /** Seconds [kana] new kana in [sets] sets take: their pages, then each kana's rights with your misses. */
    fun newKanaSeconds(kana: Int, sets: Int): Double = sets * SET_PAGES_SECONDS + kana * newKana(kanaMisses) * kanaSeconds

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
     * one past its steps once, Wrong adding its relearning step), missed at [cardMisses]. A word just met is missed at
     * [newWordMisses] at its first step, until a Right, and from then on as any other card (#1782): JWJ Returning
     * Student's took 4.4 answers each, missing 2 in 3 at the first step and 1 in 8 after; this says 4.5, where 29% at
     * every step said 3.4.
     */
    fun cardAnswers(cards: CardsDue): Double =
        (cards.fresh - cards.knownFresh) * stepsLeft(0, newWordMisses, cardMisses) +
            (cards.knownFresh - cards.knownNew) * stepsLeft(0, cardMisses, cardMisses) +
            // A new English → Japanese card is done in one Right (Reviewer.seeded, #1820); a miss sends it through the steps.
            cards.knownNew * (1 + cardMisses * stepsLeft(0, cardMisses, cardMisses)) +
            (cards.stepped - cards.knownStepped) * stepsLeft(1, newWordMisses, cardMisses) + cards.knownStepped * stepsLeft(1, cardMisses, cardMisses) +
            cards.settled * settled(cardMisses)

    companion object {
        /**
         * Before your own answers: a kana question with its feedback, about 4 s, and a word card read, turned and
         * graded, about 10 s, each [MISS_SECONDS] more to read a missed one's answer; and 1 in 8 answers missed,
         * a little under the 1 in 10 a card past its steps is missed at 90% retention. JWJ Student's time for a
         * beginner (#1114, #1321). Cards were 7 s, the scenario runs' own taps, and a first sitting of cards,
         * before any card answer of your own, came out a third short.
         */
        val DEFAULT = SittingPace(
            kanaSeconds = 4.0 + 0.125 * MISS_SECONDS,
            cardSeconds = 10.0 + 0.125 * MISS_SECONDS,
            kanaMisses = 0.125,
            cardMisses = 0.125,
            newWordMisses = 0.125,
        )

        /**
         * A new set's lesson and intro pages, read before its first question: each of the day's sets has its own
         * (#1147). New shapes, a rule and a lookalike box take a beginner about a minute (JWJ Student, #1321); at
         * 30 s, a day of two sets came out a minute short. Not measured: the pages can come before the day's
         * checks, so the gap before a set's first answer isn't theirs.
         */
        const val SET_PAGES_SECONDS = 60.0

        /**
         * Seconds a counted word of a chapter takes a beginner to read, its pages, lookups and English included: only for a
         * chapter finished with none of it timed by the reader (#1655, #1694), before your own pages say how fast you read
         * ([ReadingPace]). JWJ Student's modelled reading (1.2 s a character and 10 s a page) came to 9.6 s a word over
         * days 22 to 30, The Share House 17 to Summer to Snow 9.
         */
        const val READ_SECONDS_PER_WORD = 9.0

        /** Reading a missed kana's right answer, on top of the question's own time. */
        const val MISS_SECONDS = 5.0

        /** A gap between two answers longer than this is a break, not an answer's time. */
        const val BREAK_MILLIS = 60_000L

        /**
         * How many answers' weight [DEFAULT] keeps in [measure] (#1321): your pace counts from your first
         * answers, one slow one can't double the estimate, and by 30 answers (a first day of cards) it's six
         * sevenths yours.
         */
        const val PRIOR_ANSWERS = 5

        /** How many days back [measure] looks. */
        const val DAYS = 14

        /** The learning steps a new card goes through ([Reviewer]'s scheduler). */
        private val LEARNING_STEPS = Fsrs().learningStepsMinutes.size

        /**
         * Your pace from your recent answers: [kana] and [cards], both in time order, a just-met word's misses at its
         * first step counted apart ([CardAnswer.newWord], [newWordMisses]). A question's time is
         * the gap since the answer before it in the same sitting, so it includes reading the card and its
         * feedback, a miss's too. A sitting's time is the sum of its answers', so the mean gap, not the
         * median: answer times lean long, and the median left out the slow ones (#1321). A break (a card's gap
         * over [StudyTime.CARD_CAP_MILLIS], a kana's over [StudyTime.KANA_CAP_MILLIS]) isn't an answer's time, nor is the gap before a kana's first answer, which holds
         * its set's pages ([SET_PAGES_SECONDS]). Each part starts from [DEFAULT], worth [PRIOR_ANSWERS].
         */
        fun measure(kana: List<KanaAnswer>, cards: List<CardAnswer>): SittingPace {
            // Each of the two card rates starts from your misses on the other kind, so a few answers of one lean on yours,
            // not on the first rates, and with none of a word just met it's your one rate, as before (#1782).
            val (met, rest) = cards.partition { it.newWord }.let { (m, r) -> m.map { it.correct } to r.map { it.correct } }
            return SittingPace(
                kanaSeconds = meanGap(kana.map { it.at }, kana.map { it.first }, DEFAULT.kanaSeconds, StudyTime.KANA_CAP_MILLIS),
                cardSeconds = meanGap(cards.map { it.at }, cards.map { false }, DEFAULT.cardSeconds, StudyTime.CARD_CAP_MILLIS),
                kanaMisses = missRate(kana.map { it.correct }, DEFAULT.kanaMisses),
                cardMisses = missRate(rest, missRate(met, DEFAULT.cardMisses)),
                newWordMisses = missRate(met, missRate(rest, DEFAULT.newWordMisses), NEW_WORD_MAX_MISSES),
            )
        }

        private fun meanGap(times: List<Long>, skip: List<Boolean>, prior: Double, cap: Long): Double {
            val gaps = times.indices.drop(1).filter { !skip[it] }.map { times[it] - times[it - 1] }.filter { it in 1..cap }
            return (PRIOR_ANSWERS * prior + gaps.sum() / 1000.0) / (PRIOR_ANSWERS + gaps.size)
        }

        /** Share missed, kept under [max], one in two unless said, so a bad day can't make the estimate run away. */
        private fun missRate(correct: List<Boolean>, prior: Double, max: Double = 0.5): Double =
            ((PRIOR_ANSWERS * prior + correct.count { !it }) / (PRIOR_ANSWERS + correct.size)).coerceAtMost(max)

        /**
         * A word just met is often missed more than once before its first Right (JWJ Returning Student: 2 in 3 of those
         * answers, #1782), so [newWordMisses] may go to three in four: four tries a word at most, on average.
         */
        const val NEW_WORD_MAX_MISSES = 0.75

        /**
         * Answers until a question is right once, missing [p] of them. A card past its steps missed goes
         * to its one relearning step, which is the same.
         */
        private fun settled(p: Double) = 1 / (1 - p)

        /**
         * Answers a card at learning step [step] takes to leave its steps, missing [first] at the first step and [rest]
         * at the others: Right moves it on a step, Wrong back to the first ([Fsrs]).
         */
        private fun stepsLeft(step: Int, first: Double, rest: Double): Double {
            // E(s) = 1 + p E(0) + (1 - p) E(s + 1) and E(n) = 0, written as a(s) + b(s) E(0) from the last step back.
            val a = DoubleArray(LEARNING_STEPS + 1)
            val b = DoubleArray(LEARNING_STEPS + 1)
            for (s in LEARNING_STEPS - 1 downTo 0) {
                val p = if (s == 0) first else rest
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
 * The word cards due, by where each is in its learning steps: [fresh] (new, or at the first
 * step: a word a chapter started yesterday), [stepped] (past the first step) and [settled] (past its steps,
 * or relearning: one Right and it's done). [ahead] are the learning cards not due yet that a sitting takes
 * as well, later today too (#1705): they're in its time but not in [words], the due count (#1297). Of [fresh] and
 * [stepped], [knownFresh] and [knownStepped] are English → Japanese cards, a known word's, missed as a review is (#1782),
 * and of [knownFresh], [knownNew] are new ones, which one Right takes to review (#1820).
 */
data class CardsDue(
    val fresh: Int = 0,
    val stepped: Int = 0,
    val settled: Int = 0,
    val ahead: CardsDue? = null,
    val knownFresh: Int = 0,
    val knownStepped: Int = 0,
    val knownNew: Int = 0,
) {
    val words get() = fresh + stepped + settled
}

/** A kana question answered: when, whether right, and whether it was that kana's first answer ever. */
data class KanaAnswer(val at: Long, val correct: Boolean, val first: Boolean = false)

/**
 * A card answered: when, whether Right, and whether it was a word just met at its first step ([newWord]: its Japanese →
 * English card new or learning, with no Right since its last Wrong), whose misses [SittingPace.measure] counts apart.
 */
data class CardAnswer(val at: Long, val correct: Boolean, val newWord: Boolean = false) {
    companion object {
        /**
         * [log]'s answers in time order, each a just-met word's at its first step when it's a Japanese → English card in its
         * learning steps whose answer before it in [log], if any, was Wrong or outside its steps: a Right moves it on a step.
         */
        fun of(log: List<LoggedAnswer>): List<CardAnswer> {
            val rightInSteps = HashSet<Long>()
            return log.map { a ->
                val inSteps = a.recognition && (a.before == CardState.NEW || a.before == CardState.LEARNING)
                val first = inSteps && a.card !in rightInSteps
                if (inSteps && a.correct) rightInSteps += a.card else rightInSteps -= a.card
                CardAnswer(a.at, a.correct, first)
            }
        }
    }
}

/** A card answer as the review log has it: which [card], when, whether Right, its state [before], and whether Japanese → English. */
data class LoggedAnswer(val card: Long, val at: Long, val correct: Boolean, val before: CardState, val recognition: Boolean)

/** A chapter's length, for estimating one read without the reader's timing: its counted [words] and its [chars]. */
data class ChapterLength(val words: Int, val chars: Int)
