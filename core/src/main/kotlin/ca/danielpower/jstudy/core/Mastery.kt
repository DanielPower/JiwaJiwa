package ca.danielpower.jstudy.core

/** How furigana appears on the front of a card. The answer side always shows it. */
enum class FuriganaMode {
    /** Shown, and can be hidden with a tap. */
    SHOWN,

    /** Hidden, and can be shown with a tap. */
    HIDDEN,

    /** Not shown and not available. */
    OFF,
}

/** Where a started word stands, by mastery: each has its own color across the app. */
enum class WordStage(val label: String) {
    SEEN("Seen"),
    KNOWN("Known"),
    MASTERED("Mastered"),
}

/**
 * Mastery is a 0-100 view of a word's FSRS stability: about how many days
 * you can go before your chance of recalling it drops to 90%. A miss on a word
 * you've known for months costs less than a miss on a new one, as in the
 * scheduler, but never more than [afterMiss] takes: the scheduler starts the
 * card over, and the number keeps most of what was earned (#2048).
 */
object MasteryRules {
    const val MAX = 100

    /** Furigana is hidden by default from this mastery; marking a word "Known" sets it. */
    const val HIDE_AT = 40

    /** Furigana is unavailable from this mastery; marking a word "Mastered" sets it. */
    const val OFF_AT = 70

    /**
     * The production (English to Japanese) card unlocks at this mastery, everywhere it's decided: 70, a Japanese →
     * English stability of about 30 days, not known's 40 (#1820, pa70). Recognition comes first in a reading app, and
     * producing a word once it's solid asked fewer misses of both cards than starting it a week in.
     */
    const val PRODUCTION_AT = 70

    fun furigana(mastery: Int): FuriganaMode = when {
        mastery >= OFF_AT -> FuriganaMode.OFF
        mastery >= HIDE_AT -> FuriganaMode.HIDDEN
        else -> FuriganaMode.SHOWN
    }

    /** Seen below [HIDE_AT], known from it, mastered from [OFF_AT]: where furigana hides and goes. */
    fun stage(mastery: Int): WordStage = when {
        mastery >= OFF_AT -> WordStage.MASTERED
        mastery >= HIDE_AT -> WordStage.KNOWN
        else -> WordStage.SEEN
    }

    /**
     * What follows a word's stage: nothing at 0, where "Seen · mastery 0" would read as a contradiction,
     * the scale while it's seen or known, and the bare number once mastered. A known word whose
     * [readingHidden] (its kanji have no furigana or romaji over them now) says so, since that's what
     * reaching known changes in a story.
     */
    fun stageDetail(mastery: Int, readingHidden: Boolean = false): String = when {
        mastery <= 0 -> ""
        stage(mastery) == WordStage.MASTERED -> " · mastery $mastery"
        stage(mastery) == WordStage.KNOWN && readingHidden -> " · mastery $mastery of $MAX · reading hidden"
        else -> " · mastery $mastery of $MAX"
    }

    /** Mastery against stability in days: a week is 40, a month 70, three months 100. */
    private val POINTS = listOf(0 to 1.0, 40 to 7.0, 70 to 30.0, 100 to 90.0)

    /** Mastery for a card with this FSRS [stability] in days; 0 before its first review. */
    fun fromStability(stability: Double?): Int {
        if (stability == null || stability <= POINTS.first().second) return 0
        if (stability >= POINTS.last().second) return MAX
        val (lo, hi) = POINTS.zipWithNext().first { (_, b) -> stability <= b.second }
        val t = (stability - lo.second) / (hi.second - lo.second)
        return kotlin.math.round(lo.first + t * (hi.first - lo.first)).toInt()
    }

    /** The stability in days that gives exactly this [mastery]: the inverse of [fromStability]. */
    fun stabilityFor(mastery: Int): Double {
        val m = mastery.coerceIn(0, MAX)
        val (lo, hi) = POINTS.zipWithNext().first { (_, b) -> m <= b.first }
        val t = (m - lo.first).toDouble() / (hi.first - lo.first)
        return lo.second + t * (hi.second - lo.second)
    }

    /**
     * Mastery after a Wrong on the Japanese → English card, from [before] and the card's new FSRS [stability]: a setback
     * of about a third, never a reset (#2048, Lesson Planner). FSRS's post-lapse stability took a word at 63 to 6; it
     * still schedules the card that way, so it comes back soon, but the number falls only to 42, then 28 on a second
     * miss; a Wrong never unlocks the English → Japanese card, which takes a Right at [PRODUCTION_AT]. A word the reading
     * level filled in, missed at its first answer ([guessed]), falls to what stability says: the level's guess was
     * wrong, not the learner's memory.
     */
    fun afterMiss(before: Int, stability: Double?, guessed: Boolean = false): Int {
        val fresh = fromStability(stability)
        return if (guessed) fresh else maxOf(fresh, kotlin.math.round(before * MISS_KEEPS).toInt())
    }

    /** Mastery after a Right, read or credit: what [stability] says, never lower than [before], so it waits after a miss. */
    fun afterRight(before: Int, stability: Double?): Int = maxOf(fromStability(stability), before)

    /** Share of mastery a Wrong keeps ([afterMiss]). */
    const val MISS_KEEPS = 2.0 / 3.0

    /** Stability in whole days that gives about this [mastery]. */
    fun stabilityDays(mastery: Int): Int = kotlin.math.round(stabilityFor(mastery)).toInt().coerceAtLeast(1)
}

/**
 * A Wrong on a word's Japanese → English card that took its mastery down ([MasteryRules.afterMiss]), on study [day],
 * from [before] to [after] (#2075). Nothing said why the number fell, and a Right never lowers it, so it waits there
 * until stability catches up: the card says so the day of the miss, and the word's page until a Right, while the
 * number is under [before] still.
 */
data class Setback(val day: Long, val before: Int, val after: Int) {
    /** One answer to the word's Japanese → English card, as its review log keeps it, for [of]. */
    data class Answered(val day: Long, val correct: Boolean, val masteryBefore: Int, val masteryAfter: Int)

    /** "Missed today, so it comes back sooner.", or yesterday, or some days ago, on study day [today]. */
    fun line(today: Long): String {
        val missed = when (val ago = today - day) {
            in Long.MIN_VALUE..0L -> "today"
            1L -> "yesterday"
            else -> "$ago days ago"
        }
        return "Missed $missed, so it comes back sooner."
    }

    /** Whether the miss was on study day [today]: only then does the card say so, right after it. */
    fun on(today: Long): Boolean = day >= today

    companion object {
        /**
         * The setback that stands for a word at [mastery], from its Japanese → English [answers] (answers you gave,
         * not reads), newest first: the newest Wrong whose mastery fell, until the first Right after it, and while the
         * word is still under where it stood before it. The number can wait under it for weeks, and an old miss
         * shouldn't follow a word you've got right since (Lesson Planner on PR 2077). Null for a Wrong that took
         * nothing (at 0) too.
         */
        fun of(answers: List<Answered>, mastery: Int): Setback? {
            val miss = answers.indexOfFirst { !it.correct && it.masteryAfter < it.masteryBefore }.takeIf { it >= 0 } ?: return null
            if (answers.take(miss).any { it.correct }) return null
            val log = answers[miss]
            return Setback(log.day, log.masteryBefore, log.masteryAfter).takeIf { mastery < it.before }
        }
    }
}

/** This log as [Setback.of] reads it. */
val ReviewLog.answered: Setback.Answered get() = Setback.Answered(day, correct, masteryBefore, masteryAfter)
