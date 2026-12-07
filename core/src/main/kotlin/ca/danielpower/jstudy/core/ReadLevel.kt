package ca.danielpower.jstudy.core

import kotlin.math.ceil

/**
 * The JLPT level you can already read, chosen at setup or in Settings.
 * Its words, and those of every easier level, start as known instead of
 * new: the level itself with furigana behind a tap, since some of its
 * words won't be known, and the easier ones further out the easier they
 * are. Reviews then check the guesses. Grammar topics of the level and
 * easier count as met, so their chapters open the way their words do.
 */
object ReadLevel {
    /** No level: every word starts new. Levels are 5 (N5) to 1 (N1). */
    const val NONE = 0

    /**
     * First reviews from filling in a level come at most about this many a day, over at least [SPREAD_MIN]
     * days. 10, not 15 (#793): with a reader's story cards, 15 a day came due faster than the daily
     * review budget ([ReviewBudget]) could take them, and the rest piled up behind it.
     */
    const val FIRST_REVIEWS_PER_DAY = 10
    const val SPREAD_MIN = 30

    /**
     * New English → Japanese cards a day for filled-in words, a cap of their own (#400): at the
     * general new-word rate they doubled a new learner's first weeks, which setup says come "now and then".
     * Only a filled word that's an ordinary card has one ([FillStatus.ORDINARY]), and it waits on the
     * daily budget too ([ReviewBudget]): three chapters a day bring in about six (#793).
     */
    const val NEW_PRODUCTION_PER_DAY = 5

    /** Mastery for words of the level you read at: known, furigana on tap, back within about two weeks. */
    const val AT_LEVEL = 50

    /**
     * The stability in days a word of [wordLevel] starts at for someone who
     * reads at [readLevel], or null when it isn't filled in: a level of
     * NONE, a word harder than it, or a word not on the JLPT lists.
     */
    fun stabilityDays(readLevel: Int, wordLevel: Int): Int? {
        if (readLevel !in 1..5 || wordLevel !in readLevel..5) return null
        return when (wordLevel - readLevel) {
            0 -> MasteryRules.stabilityDays(AT_LEVEL)
            1 -> MasteryRules.stabilityDays(MasteryRules.OFF_AT)
            2 -> 90
            else -> 365
        }
    }

    /**
     * Whether someone who reads at [readLevel] knows a grammar topic made of
     * [points] already: every point is at that level or easier. A point the
     * reader doesn't know of counts as harder.
     */
    fun knowsGrammar(readLevel: Int, points: List<String>): Boolean =
        readLevel in 1..5 && points.isNotEmpty() && points.all { (grammarPoint(it)?.level ?: 0) >= readLevel }

    /** The grammar points you've met, and the ids of the topics a level fill has covered ([grammarMet]). */
    data class GrammarFill(val seen: Set<String>, val covered: Set<String>)

    /**
     * Meet the grammar of [readLevel] as a fill does: each topic of [topics] (points by topic id) the
     * level knows that isn't in [covered] has its points added to [seen], and every topic the level
     * knows joins [covered]. A topic the stories add later is met once, as setup would have met it
     * (#362), but one covered before stays as you left it, so it isn't met again after a reset, as a
     * word the catch-up filled isn't (#318). With no record ([covered] null), every topic is new to it.
     * Only ever adds: nothing seen is dropped.
     */
    fun grammarMet(readLevel: Int, topics: Map<String, List<String>>, seen: Set<String>, covered: Set<String>?): GrammarFill {
        val known = topics.filterValues { knowsGrammar(readLevel, it) }
        val fresh = known.filterKeys { covered == null || it !in covered }
        return GrammarFill(seen + fresh.values.flatten(), covered.orEmpty() + known.keys)
    }

    /** The words a fill at [readLevel] covers, of [levels] (each word's JLPT level). */
    fun covered(readLevel: Int, levels: Map<Long, Int>): Set<Long> =
        levels.filter { (_, jlpt) -> stabilityDays(readLevel, jlpt) != null }.keys

    /**
     * Words that joined the lists of [readLevel] and easier since the last fill covered [recorded], each
     * with the stability it starts at, as the fill gives it (#318). A store from before fills were
     * recorded passes null, and every word counts as new to it. Words in [started] (a card of any kind:
     * learning, known, suspended, failed) keep what they have.
     */
    fun added(readLevel: Int, levels: Map<Long, Int>, recorded: Set<Long>?, started: Set<Long>): Map<Long, Int> =
        levels.mapNotNull { (id, jlpt) ->
            val days = stabilityDays(readLevel, jlpt) ?: return@mapNotNull null
            if (recorded?.contains(id) == true || id in started) null else id to days
        }.toMap()

    /**
     * Story words that joined the lists of [readLevel] and easier since the last fill covered [recorded],
     * each with the stability the fill gives it, by [story]'s mastery for each word a story started
     * (not suspended). The lists left out counters and number words (人 にん, 九月), so a level entrant
     * met them as new and has cards for them (#1216): the catch-up marks them known, as the fill would
     * have, keeping their reviews. One already at the fill's mastery or above keeps its own, and with no
     * record ([recorded] null) nothing is taken over, as every word would seem to have joined.
     */
    fun takenOver(readLevel: Int, levels: Map<Long, Int>, recorded: Set<Long>?, story: Map<Long, Int>): Map<Long, Int> {
        if (recorded == null) return emptyMap()
        return story.mapNotNull { (id, mastery) ->
            val days = levels[id]?.let { stabilityDays(readLevel, it) } ?: return@mapNotNull null
            if (id in recorded || mastery >= MasteryRules.fromStability(days.toDouble())) null else id to days
        }.toMap()
    }

    /**
     * The day, counted from the fill, of each filled-in word's first review, from its stability
     * in [days] by word id: a light trickle, as setup promises (#325). The batch spreads evenly
     * at most [FIRST_REVIEWS_PER_DAY] a day, over at least [SPREAD_MIN] days and never less than
     * the longest stability, so an N1 fill takes about two years (N5 about ten weeks). Words of the
     * level you read at come first, as the shortest stability, then the easier levels, each by
     * [ranks] (frequency, most used first; unranked last), then by id, so it's the same every time.
     */
    fun firstDays(days: Map<Long, Int>, ranks: Map<Long, Int> = emptyMap()): Map<Long, Int> {
        if (days.isEmpty()) return emptyMap()
        val window = maxOf(SPREAD_MIN, ceil(days.size.toDouble() / FIRST_REVIEWS_PER_DAY).toInt(), days.values.max())
        return days.keys.sortedWith(compareBy({ days.getValue(it) }, { ranks[it] ?: Int.MAX_VALUE }, { it }))
            .mapIndexed { i, id -> id to 1 + (i.toLong() * window / days.size).toInt() }
            .toMap()
    }
}
