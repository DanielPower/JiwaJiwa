package ca.danielpower.jstudy.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WordReplayTest {
    /** The words graph as Home drew it before the replay was kept (#480): every word's rows, replayed from the start. */
    private fun replayedFromScratch(words: List<StartedWord>, changes: List<MasteryChange>, from: Long, to: Long): Pair<Map<Long, Long?>, List<WordDay>> {
        val firstUse = HashMap<Long, Long>()
        val level = words.filter { it.source == StartSource.LEVEL }.mapTo(HashSet()) { it.wordId }
        for (change in changes) {
            // A level's word is only your own once answered (#1187).
            val used = if (change.wordId in level) change.kind == LogKind.ANSWER || change.kind == LogKind.PRODUCED else change.kind != LogKind.KNOWN
            if (used) firstUse.putIfAbsent(change.wordId, change.day)
        }
        val started = buildMap {
            for (w in words) if (w.source.recent) put(w.wordId, w.introducedDay) else firstUse[w.wordId]?.let { put(w.wordId, it) }
        }
        val mastery = words.associate { it.wordId to it.mastery }
        val size = (to - from + 1).toInt()
        val seen = IntArray(size + 1)
        val known = IntArray(size + 1)
        val mastered = IntArray(size + 1)
        fun index(day: Long) = when {
            day <= from -> 0
            day > to -> size
            else -> (day - from).toInt()
        }
        val byWord = changes.groupBy { it.wordId }
        for ((word, firstDay) in started) {
            val own = byWord[word].orEmpty()
            val start = firstDay ?: Long.MIN_VALUE
            seen[index(start)]++
            var level = own.firstOrNull()?.before ?: mastery[word] ?: 0
            var since = start
            fun close(until: Long) {
                if (until <= since) return
                if (level >= MasteryRules.HIDE_AT) { known[index(since)]++; known[index(until)]-- }
                if (level >= MasteryRules.OFF_AT) { mastered[index(since)]++; mastered[index(until)]-- }
            }
            for (change in own) {
                if (change.day > since) {
                    close(change.day)
                    since = change.day
                }
                level = change.after
            }
            close(Long.MAX_VALUE)
        }
        var s = 0
        var k = 0
        var m = 0
        return started to List(size) { i ->
            s += seen[i]
            k += known[i]
            m += mastered[i]
            WordDay(from + i, s, k, m)
        }
    }

    private fun WordReplay.graph(words: List<StartedWord>, from: Long, to: Long) =
        met() to days(words.associate { it.wordId to it.mastery }, from, to)

    private fun Random.word(id: Long, day: Long) = StartedWord(
        id, if (nextInt(8) == 0) null else day - nextLong(0, 5), nextInt(0, 101), StartSource.entries.random(this),
    )

    /** [n] log rows for words 1 to [words] from day [firstDay] on, a day at a time, now and then one from an earlier day. */
    private fun Random.log(n: Int, firstDay: Long = 100, words: Long = 40): List<MasteryChange> {
        var day = firstDay
        val level = HashMap<Long, Int>()
        return List(n) {
            if (nextInt(6) == 0) day++
            val word = nextLong(1, words + 1)
            val before = level[word] ?: nextInt(0, 60)
            val after = (before + nextInt(-30, 31)).coerceIn(0, 100).also { level[word] = it }
            val kind = LogKind.entries.random(this)
            MasteryChange(word, if (nextInt(40) == 0) day - nextLong(1, 4) else day, before, after, kind)
        }
    }

    @Test
    fun `the whole log replayed gives the graph a replay from scratch does`() {
        repeat(300) { seed ->
            val r = Random(seed)
            val changes = r.log(r.nextInt(0, 200))
            val words = (1L..40L).filter { r.nextInt(3) > 0 }.map { r.word(it, 100 + r.nextLong(0, 20)) }
            val from = r.nextLong(90, 115)
            val to = from + r.nextLong(0, 40)
            assertEquals(replayedFromScratch(words, changes, from, to), WordReplay.of(words, changes).graph(words, from, to), "seed $seed")
        }
    }

    @Test
    fun `a kept replay carried on gives the graph a replay from scratch does, whenever it says it can`() {
        var carried = 0
        repeat(500) { seed ->
            val r = Random(seed)
            val before = r.log(r.nextInt(0, 150), words = 32)
            val after = r.log(r.nextInt(0, 80), firstDay = before.maxOfOrNull { it.day } ?: 100)
            val words = (1L..30L).filter { r.nextInt(3) > 0 }.map { r.word(it, 100 + r.nextLong(0, 20)) }
            // Words started since it was kept, some with no rows before (the usual way), some with.
            val later = (31L..40L).filter { r.nextBoolean() }.map { r.word(it, 130) }
            val kept = WordReplay.fromBytes(WordReplay.of(words, before).toBytes())!!
            val all = words + later
            if (kept.take(all) && kept.apply(after)) {
                carried++
                val to = 130 + r.nextLong(0, 5)
                assertEquals(replayedFromScratch(all, before + after, 95, to), kept.graph(all, 95, to), "seed $seed")
            }
        }
        assertTrue(carried > 150, "only $carried of 500 carried on")
    }

    @Test
    fun `a kept replay carries on across a new study day`() {
        val words = listOf(StartedWord(1, 10, 0, StartSource.STORY), StartedWord(2, 10, 50, StartSource.LEVEL))
        val before = listOf(MasteryChange(1, 10, 0, 45), MasteryChange(2, 10, 0, 50, LogKind.KNOWN))
        val after = listOf(MasteryChange(1, 11, 45, 75), MasteryChange(2, 11, 50, 72))
        val kept = WordReplay.fromBytes(WordReplay.of(words, before).toBytes())!!
        assertTrue(kept.take(words) && kept.apply(after))
        assertEquals(replayedFromScratch(words, before + after, 4, 12), kept.graph(words, 4, 12))
    }

    @Test
    fun `a dropped or changed word, or one started after its rows were kept, needs a full replay`() {
        val words = listOf(StartedWord(1, 10, 0, StartSource.STORY), StartedWord(2, 10, 0, StartSource.STORY))
        val kept = WordReplay.of(words, listOf(MasteryChange(3, 10, 0, 40, LogKind.READ))).toBytes()
        assertFalse(WordReplay.fromBytes(kept)!!.take(words.take(1)))
        assertFalse(WordReplay.fromBytes(kept)!!.take(listOf(words[0], words[1].copy(introducedDay = 11))))
        assertFalse(WordReplay.fromBytes(kept)!!.take(words + StartedWord(3, 10, 0, StartSource.STORY)))
        assertTrue(WordReplay.fromBytes(kept)!!.take(words + StartedWord(4, 10, 0, StartSource.STORY)))
    }

    @Test
    fun `a damaged save isn't read`() {
        val bytes = WordReplay.of(listOf(StartedWord(1, 10, 0, StartSource.STORY)), listOf(MasteryChange(1, 10, 0, 45))).toBytes()
        assertNull(WordReplay.fromBytes(bytes.copyOf(bytes.size - 3)))
        assertNull(WordReplay.fromBytes(bytes + 0))
    }
}
