package ca.danielpower.jstudy.core

import kotlin.math.ceil

/**
 * How long a sitting takes you, for Home's "About N minutes" (#927): seconds a kana question takes, seconds
 * a card's answer takes, and how many answers a card due takes, since a card answered Wrong or still
 * learning comes back in the same sitting. Measured from your own recent answers ([measure]); until there
 * are enough, [DEFAULT]. #842's estimate counted each card once at 6 s and was about a third of the real
 * sitting.
 */
data class SittingPace(val kanaSeconds: Double, val cardSeconds: Double, val answersPerCard: Double) {
    /** Seconds for a sitting of [kana] and then [cards] cards due. */
    fun seconds(kana: KanaCounts?, cards: Int): Double =
        (kana?.let { it.asks * kanaSeconds + if (it.bringsSet) SET_PAGES_SECONDS else 0.0 } ?: 0.0) +
            cards * answersPerCard * cardSeconds

    /** [seconds] in whole minutes, rounded up and at least one. */
    fun minutes(kana: KanaCounts?, cards: Int): Int = maxOf(1, ceil(seconds(kana, cards) / 60).toInt())

    companion object {
        /**
         * Until you've answered enough: a kana question with its feedback, about 4 s; a word card read,
         * turned and graded, about 7 s; and 1.6 answers a card, the low end of what JWJ Student's
         * learners gave (1.4 to 2.3 answers a card due, #927).
         */
        val DEFAULT = SittingPace(kanaSeconds = 4.0, cardSeconds = 7.0, answersPerCard = 1.6)

        /** A new set's lesson and intro pages, read before its first question. */
        const val SET_PAGES_SECONDS = 30.0

        /** A gap between two answers longer than this is a break, not an answer's time. */
        const val BREAK_MILLIS = 60_000L

        /** Fewer measured answers than this and the default stands. */
        const val MIN_ANSWERS = 20

        /** How many days back [measure] looks. */
        const val DAYS = 14

        /**
         * Your pace from your recent answers: [kanaAt], when each kana question was answered, and
         * [cards], each card answer as (when, card, study day), both in time order. A question's time is
         * the gap since the answer before it in the same sitting, so it includes reading the card and its
         * feedback; the median, so a pause doesn't count. Each part falls back to [DEFAULT] on its own.
         */
        fun measure(kanaAt: List<Long>, cards: List<CardAnswer>): SittingPace {
            val kana = medianGap(kanaAt)
            val card = medianGap(cards.map { it.at })
            val days = cards.groupBy { it.day }.values
            val perCard = if (cards.size >= MIN_ANSWERS) {
                cards.size.toDouble() / days.sumOf { d -> d.map { it.card }.distinct().size }
            } else {
                null
            }
            return SittingPace(
                kanaSeconds = kana ?: DEFAULT.kanaSeconds,
                cardSeconds = card ?: DEFAULT.cardSeconds,
                answersPerCard = perCard?.coerceIn(1.0, 4.0) ?: DEFAULT.answersPerCard,
            )
        }

        private fun medianGap(times: List<Long>): Double? {
            val gaps = times.zipWithNext { a, b -> b - a }.filter { it in 1..BREAK_MILLIS }.sorted()
            if (gaps.size < MIN_ANSWERS) return null
            val mid = gaps.size / 2
            val ms = if (gaps.size % 2 == 1) gaps[mid].toDouble() else (gaps[mid - 1] + gaps[mid]) / 2.0
            return ms / 1000
        }
    }
}

/** A card answered: when, which card, and on which study day. */
data class CardAnswer(val at: Long, val card: Long, val day: Long)
