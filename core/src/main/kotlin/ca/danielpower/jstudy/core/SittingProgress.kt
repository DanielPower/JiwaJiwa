package ca.danielpower.jstudy.core

/**
 * One progress cue for a sitting of practice, across its kana and the word cards that follow (#1118):
 * "12 of about 50" and a line. The total is the answers given plus the fewest still to give, so a
 * miss makes it grow, and it says "about". The line never goes back: a miss holds it where it is.
 */
class SittingProgress {
    var answered = 0
        private set
    private var shown = 0f
    private var quarterSaid = 0

    /** A new sitting, from nothing answered. */
    fun start() {
        answered = 0
        shown = 0f
        quarterSaid = 0
    }

    fun answer() {
        answered++
    }

    /** An answer undone: the count goes back one, the line stays. */
    fun unanswer() {
        if (answered > 0) answered--
    }

    /** Where the sitting is with at least [left] answers still to give. */
    fun at(left: Int): SittingCue {
        val total = answered + left.coerceAtLeast(0)
        val done = if (total == 0) 1f else answered.toFloat() / total
        shown = maxOf(shown, done)
        val cue = SittingCue(answered, total, shown)
        // Said once, on the cue that first passes a quarter.
        if (cue.quarter <= quarterSaid) return cue
        quarterSaid = cue.quarter
        return cue.copy(say = cue.milestone)
    }
}

/** [done] answers of about [total], and how far along the line is, 0 to 1. */
data class SittingCue(
    val done: Int,
    val total: Int,
    val fraction: Float,
    /** What TalkBack says now, once: the quarter just passed. */
    val say: String? = null,
) {
    val line: String get() = if (done >= total) "$done of $total" else "$done of about $total"

    /** Each quarter passed, for TalkBack to say once rather than at every answer: 0 to 4. */
    val quarter: Int get() = (fraction * 4).toInt().coerceIn(0, 4)

    /** What TalkBack says as [quarter] goes up. */
    val milestone: String? get() = when (quarter) {
        1 -> "A quarter done"
        2 -> "Halfway"
        3 -> "Three quarters done"
        else -> null
    }

    companion object {
        val NONE = SittingCue(0, 0, 0f)
    }
}
