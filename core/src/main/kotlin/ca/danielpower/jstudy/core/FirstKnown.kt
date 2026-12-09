package ca.danielpower.jstudy.core

/** A logged change that took [wordId] across [MasteryRules.HIDE_AT], and how its card was started. */
data class KnownCrossing(val wordId: Long, val day: Long, val kind: LogKind, val source: StartSource)

/**
 * A learner's first known words usually arrive during a review sitting, so the done screen says so,
 * once (#1433).
 */
sealed interface FirstKnown {
    /** No review has made a word known yet: ask again after another sitting. */
    data object NotYet : FirstKnown

    /** Known words aren't news to this learner, so there's never anything to say. */
    data object Passed : FirstKnown

    /** Say it now: [wordIds], in the order they became known. */
    data class Say(val wordIds: List<Long>) : FirstKnown

    companion object {
        /** First known words older than this many days, counting today, aren't news: an update shouldn't announce them. */
        const val DAYS = 7

        /** The most words the line names. */
        const val NAMED = 3

        /**
         * [crossings] oldest first; [knownNow] says whether a word is still known. A reading level or an
         * import starts a learner with known words, so theirs are never the first. A word marked known by
         * hand isn't one reading or reviews taught, so it's left out. Reading alone waits for an answer to
         * take a word across, as this is said on the reviews' own screen.
         */
        fun of(crossings: List<KnownCrossing>, knownNow: (Long) -> Boolean, today: Long): FirstKnown {
            if (crossings.any { it.kind == LogKind.KNOWN && (it.source == StartSource.LEVEL || it.source == StartSource.IMPORT) }) return Passed
            val learned = crossings.filter { it.kind != LogKind.KNOWN }
            if (learned.isEmpty()) return NotYet
            if (learned.first().day <= today - DAYS) return Passed
            val still = learned.filter { knownNow(it.wordId) }
            if (still.none { it.kind == LogKind.ANSWER }) return NotYet
            return Say(still.map { it.wordId }.distinct())
        }

        /** "Your first 5 words are known: 猫, 犬, 見る and 2 more." [names] are the first [NAMED] of [count], or all of them. */
        fun line(names: List<String>, count: Int): String {
            val start = if (count == 1) "Your first word is known" else "Your first $count words are known"
            val more = count - names.size
            val listed = when {
                names.isEmpty() -> return "$start."
                more > 0 -> names.joinToString(", ") + " and $more more"
                names.size == 1 -> names.single()
                else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
            }
            return "$start: $listed."
        }
    }
}
