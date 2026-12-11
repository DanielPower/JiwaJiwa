package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.Fsrs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/**
 * MODEL BRANCH: a learner's own memory of each word, apart from what the app's scheduler believes, so that answers
 * and lookups depend on how long it's been. Each card has a memory that follows FSRS-6's default parameters (fit
 * across many Anki users, the same ones the app schedules with), fed the learner's own answers at real elapsed time.
 *
 * - Recognition (Japanese → English): a story word just met is missed [Walk]'s metWrong times at its first step (the
 *   testers' drivers' rule). With [introGraded] those misses are Agains to the memory too; without, they're only its
 *   first study, and the memory starts at the first Right. After that, each answer is Right with probability
 *   R(elapsed, [k] × S).
 * - Production (English → Japanese): its memory starts at its first answer from the recognition memory, [prodShare] of
 *   its stability, its difficulty and its last review; then as recognition.
 * - Reading: each started word's first use in a chapter is recalled with probability R. Recalled, it's read on, and the
 *   memory gains [readGain] of a Right's stability gain; not, it's tapped (looked up), which is an Again to the memory.
 *   A word whose card was never answered is always tapped.
 */
class TrueLearner(
    seed: Long,
    val k: Double = 1.0,
    val prodShare: Double = 0.5,
    val readGain: Double = 0.5,
    val introGraded: Boolean = true,
) {
    private val random = Random(seed)
    private val w = Fsrs.DEFAULT_PARAMETERS
    private val decay = -w[20]
    private val factor = 0.9.pow(1.0 / decay) - 1.0

    private class Memory(var s: Double?, var d: Double?, var last: Long)

    private val memory = HashMap<Pair<Long, Direction>, Memory>()

    private fun days(from: Long, to: Long) = (to - from) / 86_400_000.0

    fun r(s: Double, elapsed: Double) = (1.0 + factor * max(0.0, elapsed) / (s * k)).pow(decay)

    /** The learner's answer to [card] at [now]: right or wrong. */
    fun answer(card: Card, now: Long, forcedWrong: Boolean, scripted: Boolean? = null): Boolean {
        val key = card.wordId to card.direction
        var m = memory[key]
        if (forcedWrong) {
            if (m == null) m = Memory(null, null, now).also { memory[key] = it }
            if (introGraded) update(m, false, now) else m.last = now
            return false
        }
        if (m == null || m.s == null) {
            if (card.direction == Direction.PRODUCTION) {
                val rec = memory[card.wordId to Direction.RECOGNITION]
                m = Memory(rec?.s?.let { it * prodShare } ?: w[2], rec?.d ?: d0(3), rec?.last ?: now)
                memory[key] = m
            } else {
                // A word met with no forced miss, or whose misses were only its first study: its first answer is its first Right.
                val fresh = m ?: Memory(null, null, now).also { memory[key] = it }
                val ok = scripted ?: true
                update(fresh, ok, now)
                return ok
            }
        }
        val ok = scripted ?: (random.nextDouble() < r(m.s!!, days(m.last, now)))
        update(m, ok, now)
        // Producing the word retrieves its form too: the recognition memory gains as from reading it.
        if (ok && card.direction == Direction.PRODUCTION) memory[card.wordId to Direction.RECOGNITION]?.let { boost(it, now) }
        return ok
    }

    /** The learner meets [card]'s word in a story at [now]: true if they tap it to look it up. */
    fun read(card: Card, now: Long): Boolean {
        val m = memory[card.wordId to Direction.RECOGNITION]
        if (m?.s == null) return true
        val elapsed = days(m.last, now)
        val ok = random.nextDouble() < r(m.s!!, elapsed)
        if (!ok) {
            update(m, false, now)
            return true
        }
        boost(m, now)
        return false
    }

    /** A successful retrieval out of a card's test: [readGain] of a Right's stability gain. */
    private fun boost(m: Memory, now: Long) {
        val s = m.s ?: return
        val elapsed = days(m.last, now)
        val good = if (elapsed < SAME_DAY) shortTerm(s, 3) else next(m.d!!, s, r(s, elapsed), 3)
        m.s = s + (good - s) * readGain
        m.last = now
    }

    private fun update(m: Memory, right: Boolean, now: Long) {
        val g = if (right) 3 else 1
        val s = m.s
        val d = m.d
        if (s == null || d == null) {
            m.s = w[g - 1]
            m.d = d0(g).coerceIn(1.0, 10.0)
        } else {
            val elapsed = days(m.last, now)
            m.s = if (elapsed < SAME_DAY) shortTerm(s, g) else next(d, s, r(s, elapsed), g)
            m.d = nextD(d, g)
        }
        m.last = now
    }

    private fun d0(g: Int) = w[4] - exp(w[5] * (g - 1)) + 1.0

    private fun nextD(d: Double, g: Int): Double {
        val delta = -(w[6] * (g - 3))
        val damped = d + (10.0 - d) * delta / 9.0
        return (w[7] * d0(4) + (1 - w[7]) * damped).coerceIn(1.0, 10.0)
    }

    private fun shortTerm(s: Double, g: Int): Double {
        var inc = exp(w[17] * (g - 3 + w[18])) * s.pow(-w[19])
        if (g != 1) inc = max(inc, 1.0)
        return max(s * inc, 0.001)
    }

    private fun next(d: Double, s: Double, r: Double, g: Int): Double = max(
        0.001,
        if (g == 1) {
            min(w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp((1 - r) * w[14]), s / exp(w[17] * w[18]))
        } else {
            s * (1 + exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp((1 - r) * w[10]) - 1))
        },
    )

    private companion object {
        /** Under this many days since the last review, FSRS's same-day (short-term) update. */
        const val SAME_DAY = 0.75
    }
}
