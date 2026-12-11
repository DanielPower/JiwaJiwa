package ca.danielpower.jstudy.core

import java.nio.ByteBuffer

/**
 * The words graph's replay of the log ([WordHistory.met], [WordHistory.days]) a row at a time, so it
 * can be kept and carried on: a cold start reads only the rows logged since it was saved (#480).
 * It keeps each word's stage and the day it got there, and the known and mastered counts' steps up
 * to then; what's still open is added when the graph is drawn.
 */
class WordReplay private constructor() {
    private class Track(var started: Boolean = false, var recent: Boolean = false, var introducedDay: Long? = null, var filled: Boolean = false) {
        /** The first day it was answered or read, not just marked known; a level's word, answered. */
        var firstUse: Long? = null
        var level = NONE
        var lastDay = Long.MIN_VALUE
        /** The day its stage last changed; null while it isn't counted yet (not started, or not met). */
        var since: Long? = null

        /**
         * Whether a row of [kind] is your own use of it. Counting it differently means bumping [RULES].
         * Reading a word your level filled in isn't: a story
         * shows hundreds of them in a few days, which looked like that many learned (#1187). Its English → Japanese
         * Right answering it ([LogKind.PRODUCED], #1820) is.
         */
        fun used(kind: LogKind) = if (filled) kind == LogKind.ANSWER || kind == LogKind.PRODUCED else kind != LogKind.KNOWN

        /** The day it counts from, null while it doesn't. */
        fun start(): Long? = when {
            !started -> null
            recent -> introducedDay ?: Long.MIN_VALUE
            else -> firstUse
        }
    }

    private val words = HashMap<Long, Track>()
    private val known = HashMap<Long, Int>()
    private val mastered = HashMap<Long, Int>()

    /**
     * Takes in the words started since it was kept. False when the started words changed in a way it can't
     * follow, so it needs a full replay: one dropped or changed, or started after its log rows were replayed.
     */
    fun take(started: List<StartedWord>): Boolean {
        for (w in started) {
            val t = words[w.wordId]
            if (t == null) {
                words[w.wordId] = Track(true, w.source.recent, w.introducedDay, w.source == StartSource.LEVEL).also { it.since = it.start() }
            } else if (!t.started || t.recent != w.source.recent || t.filled != (w.source == StartSource.LEVEL) || t.introducedDay != w.introducedDay) {
                return false
            }
        }
        return words.values.count { it.started } == started.size
    }

    /** Replays [changes], oldest first, logged after any replayed before. False when it needs a full replay. */
    fun apply(changes: List<MasteryChange>): Boolean {
        for (c in changes) {
            val t = words.getOrPut(c.wordId) { Track() }
            if (t.firstUse == null && t.used(c.kind)) t.firstUse = c.day
            if (t.since == null) {
                t.start()?.let { start ->
                    // Met only now, after a row from a later day (the clock turned back): that row would have counted.
                    if (t.lastDay > start) return false
                    t.since = start
                }
            }
            if (t.level == NONE) t.level = c.before
            val since = t.since
            if (since != null && c.day > since) {
                if (t.level >= MasteryRules.HIDE_AT) known.step(since, c.day)
                if (t.level >= MasteryRules.OFF_AT) mastered.step(since, c.day)
                t.since = c.day
            }
            t.level = c.after
            t.lastDay = maxOf(t.lastDay, c.day)
        }
        return true
    }

    private fun HashMap<Long, Int>.step(from: Long, until: Long) {
        merge(from, 1) { a, b -> (a + b).takeIf { it != 0 } }
        merge(until, -1) { a, b -> (a + b).takeIf { it != 0 } }
    }

    /** Each started word's first day, as [WordHistory.met] gives it. */
    fun met(): Map<Long, Long?> = buildMap {
        for ((id, t) in words) {
            if (t.started && t.recent) put(id, t.introducedDay) else if (t.started) t.firstUse?.let { put(id, it) }
        }
    }

    /** One [WordDay] for each day from [from] to [to], as [WordHistory.days] gives them; [mastery] is for words with no changes. */
    fun days(mastery: Map<Long, Int>, from: Long, to: Long): List<WordDay> {
        if (to < from) return emptyList()
        val size = (to - from + 1).toInt()
        val seen = IntArray(size + 1)
        val k = IntArray(size + 1)
        val m = IntArray(size + 1)
        // Days before the range land on its first day; the last slot is past the end.
        fun index(day: Long) = when {
            day <= from -> 0
            day > to -> size
            else -> (day - from).toInt()
        }
        for ((day, by) in known) k[index(day)] += by
        for ((day, by) in mastered) m[index(day)] += by
        // Each counted word's stage now, from the day it got there on.
        for ((id, t) in words) {
            val start = t.start() ?: continue
            seen[index(start)]++
            val level = if (t.level == NONE) mastery[id] ?: 0 else t.level
            val since = index(t.since ?: start)
            if (level >= MasteryRules.HIDE_AT) k[since]++
            if (level >= MasteryRules.OFF_AT) m[since]++
        }
        var s = 0
        var kn = 0
        var ma = 0
        return List(size) { i ->
            s += seen[i]
            kn += k[i]
            ma += m[i]
            WordDay(from + i, s, kn, ma)
        }
    }

    /** The replay to save and carry on later with [fromBytes]. Saving it another way means bumping [RULES]. */
    fun toBytes(): ByteArray {
        val b = ByteBuffer.allocate(12 + words.size * 45 + (known.size + mastered.size) * 12)
        b.putInt(words.size)
        for ((id, t) in words) {
            val flags = listOf(t.started, t.recent, t.introducedDay != null, t.firstUse != null, t.since != null, t.filled)
                .foldIndexed(0) { i, f, on -> if (on) f or (1 shl i) else f }
            b.putLong(id).put(flags.toByte()).putInt(t.level).putLong(t.lastDay)
            listOfNotNull(t.introducedDay, t.firstUse, t.since).forEach { b.putLong(it) }
        }
        for (steps in listOf(known, mastered)) {
            b.putInt(steps.size)
            for ((day, by) in steps) b.putLong(day).putInt(by)
        }
        return b.array().copyOf(b.position())
    }

    companion object {
        private const val NONE = -1

        /**
         * The version of how a replay counts ([Track.used], [Track]) and saves ([toBytes]). Bump it with any
         * change to them, so a replay saved by an older version is replayed afresh, not carried on (#1193).
         */
        const val RULES = 2

        /** The replay of the whole log, [changes] oldest first, for the [started] words. */
        fun of(started: List<StartedWord>, changes: List<MasteryChange>): WordReplay = WordReplay().apply {
            take(started)
            // Knowing when each word is met up front, its rows from before then are replayed as the graph has them.
            for (c in changes) words.getOrPut(c.wordId) { Track() }.let { if (it.used(c.kind)) it.firstUse = it.firstUse ?: c.day }
            for (t in words.values) t.since = t.start()
            apply(changes)
        }

        /** A replay saved with [toBytes], or null if [bytes] isn't one. */
        fun fromBytes(bytes: ByteArray): WordReplay? = runCatching {
            val b = ByteBuffer.wrap(bytes)
            WordReplay().apply {
                repeat(b.int) {
                    val id = b.long
                    val flags = b.get().toInt()
                    fun on(i: Int) = flags and (1 shl i) != 0
                    words[id] = Track(on(0), on(1), filled = on(5)).also { t ->
                        t.level = b.int
                        t.lastDay = b.long
                        if (on(2)) t.introducedDay = b.long
                        if (on(3)) t.firstUse = b.long
                        if (on(4)) t.since = b.long
                    }
                }
                for (steps in listOf(known, mastered)) repeat(b.int) { steps[b.long] = b.int }
                check(!b.hasRemaining())
            }
        }.getOrNull()
    }
}
