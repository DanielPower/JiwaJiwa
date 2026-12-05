package ca.danielpower.jstudy.core

/**
 * How a grammar page's forms table is set: its Japanese at [size], each
 * column's width, and the English's. [stacked] puts the English under its
 * row, the full width, instead of in a column beside it.
 */
data class FormsPlan(val size: Float, val columns: List<Float>, val english: Float, val stacked: Boolean)

/**
 * Fits a forms table into its width. Each column of Japanese is as wide as
 * what's drawn in it, readings and all, so a long row (準備しておいた, with
 * じゅんび wider than its kanji) takes the room it needs and no more, and
 * the text only shrinks when the whole table doesn't fit.
 */
object FormsFit {
    /** Sizes are tried this far apart. */
    private const val STEP = 0.25f

    /**
     * The plan for a table [width] wide with [gap] between columns, its text
     * between [minSize] and [maxSize]. [columns] gives each Japanese column's
     * width at a size; they only grow with it. The English is [englishLine]
     * wide unwrapped, and beside the Japanese never narrower than
     * [englishLeast] (or its line, if that's less). When that would take the
     * text below [minBeside], the English goes under each row instead, as it
     * does when that makes the text [stackGain] times the size or more.
     */
    fun plan(
        width: Float,
        gap: Float,
        englishLeast: Float,
        englishLine: Float,
        minSize: Float,
        minBeside: Float,
        maxSize: Float,
        stackGain: Float = Float.POSITIVE_INFINITY,
        columns: (Float) -> List<Float>,
    ): FormsPlan {
        val least = minOf(englishLeast, englishLine)
        val beside = largest(minOf(minBeside, maxSize), maxSize) { cells -> columns(cells).let { it.sum() + gap * it.size + least <= width } }
        val under = largest(minSize, maxSize) { cells -> columns(cells).let { it.sum() + gap * (it.size - 1) <= width } } ?: minSize
        if (beside != null && under < beside * stackGain) {
            val natural = columns(beside)
            val room = width - natural.sum() - gap * natural.size
            val english = minOf(englishLine, room)
            // What's left over is shared out, so a short table still spreads across the page.
            val share = (room - english) / (natural.size + 1)
            return FormsPlan(beside, natural.map { it + share }, english + share, stacked = false)
        }
        val natural = columns(under)
        val room = width - gap * (natural.size - 1)
        val spread = if (natural.sum() <= room) {
            val share = (room - natural.sum()) / natural.size
            natural.map { it + share }
        } else {
            // Too wide even at the smallest size: each column gives up its part, and its words wrap.
            natural.map { it * room / natural.sum() }
        }
        return FormsPlan(under, spread, width, stacked = true)
    }

    /** The largest size from [min] to [max] that [fits], or null when even [min] doesn't. */
    private fun largest(min: Float, max: Float, fits: (Float) -> Boolean): Float? {
        if (fits(max)) return max
        if (!fits(min)) return null
        var low = 0
        var high = ((max - min) / STEP).toInt()
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (fits(min + mid * STEP)) low = mid else high = mid - 1
        }
        return min + low * STEP
    }
}
