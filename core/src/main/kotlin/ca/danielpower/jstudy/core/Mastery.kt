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
 * you can go before your chance of recalling it drops to 90%. It isn't
 * scored separately, so a miss on a word you've known for months costs less
 * than a miss on a new one, just as it does in the scheduler.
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

    /** Stability in whole days that gives about this [mastery]. */
    fun stabilityDays(mastery: Int): Int = kotlin.math.round(stabilityFor(mastery)).toInt().coerceAtLeast(1)
}
