package ca.danielpower.jstudy.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A learner's first weeks of kana, day by day (#842): a morning sitting (the checks, then the day's new
 * kana) and an afternoon one for the second look. New kana come in as a Neither learner's do: 25 from the
 * five warm-ups on day 1, then 12, 18 and 10 from chapter previews, then 8 a day. Every answer is right;
 * [quick] says whether it's quick (1.5 s) or slow (4.5 s).
 */
class KanaPaceTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone)
    private val first = LocalDate.parse("2026-12-07").toEpochDay()

    private fun at(day: Long, hour: Int) = LocalDate.ofEpochDay(day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun newOn(n: Int) = when (n) {
        1 -> 25
        2 -> 12
        3 -> 18
        4 -> 10
        else -> 8
    }

    class Day(val morning: KanaCounts, val checked: Int, val clear: Int, val learning: Int, val throttledSet: Boolean = false, val asks: Int = 0)

    internal fun simulate(days: Int, quick: (String, Int) -> Boolean): List<Day> {
        var state = KanaState(KanaKnown.NONE, emptyMap())
        val out = ArrayList<Day>()
        for (n in 1..days) {
            val day = first + n - 1
            val morning = at(day, 8)
            val counts = state.counts(day, morning, clock.startOf(day + 1))
            // While many are slow, the day's new kana are one set, once the checks are done (#842).
            val slow = state.slowPool > KanaRules.SLOW_POOL
            val fresh = if (slow) emptyList() else state.toLearn.filter { state.stage(it) == KanaStage.NEW }.take(newOn(n)).map { KanaCourse.unit(it)!! }
            var setDay = false
            var checked = 0
            var asks = 0
            fun sit(now: Long, newSet: List<KanaUnit>) {
                val s = KanaSession(state, day, now, newSet, random = Random(n), lateCheck = { KanaRules.lateCheckAt(it, clock) })
                val seen = HashSet<String>()
                while (true) {
                    val q = s.next() ?: break
                    val text = q.unit.text
                    val p = s.progress(text)
                    if (p.stage != KanaStage.NEW && p.introducedDay != day && seen.add(text)) checked++
                    asks++
                    s.answer(q, q.answer, if (quick(text, n)) 1500 else 4500, now)
                }
                state = state.copy(progress = state.progress + s.practised.associateWith { s.progress(it) })
            }
            sit(morning, fresh)
            if (fresh.isNotEmpty()) state = state.copy(lastSetDay = day)
            if (slow && state.setOpens(day, at(day, 12))) {
                sit(at(day, 12), state.nextSet(day)!!.map { KanaCourse.unit(it)!! })
                state = state.copy(lastSetDay = day)
                setDay = true
            }
            if (!slow && fresh.isEmpty()) state = state.copy(lastSetDay = day)
            sit(at(day, 15), emptyList())
            // Nothing more to check that day once both sittings are done.
            sit(at(day, 21), emptyList())
            out += Day(counts, checked, state.toLearn.count { state.stage(it) == KanaStage.CLEAR }, state.toLearn.count { state.stage(it) == KanaStage.LEARNING }, setDay, asks)
        }
        return out
    }

    @Test
    fun `a slow reader checks at most the day's cap, so the pile can't grow without end`() {
        val days = simulate(14) { _, _ -> false }
        for ((i, d) in days.withIndex()) {
            assertTrue(d.morning.check <= KanaRules.DAILY_CHECKS, "day ${i + 1}: ${d.morning.check} to check")
            assertTrue(d.checked <= KanaRules.DAILY_CHECKS, "day ${i + 1}: ${d.checked} checked")
        }
        // Before, it was 25, 37, 55, 65, 73 and on up by each day's new kana: 137 on day 14. Since #927 slow
        // kana space out, so the cap is a ceiling the day rarely reaches.
        assertTrue(days.drop(1).all { it.checked > 0 }, days.map { it.checked }.toString())
    }

    @Test
    fun `while many kana are slow, a new set waits for the day's checks, and a quick reader never waits`() {
        val slow = simulate(14) { _, _ -> false }
        // From day 3 the pool is over the threshold: no new kana before the checks, then one set.
        assertTrue(slow.drop(2).all { it.morning.new == 0 && it.throttledSet }, slow.map { it.morning.new }.toString())
        assertTrue(simulate(8) { _, _ -> true }.none { it.throttledSet })
        // A pool over the threshold with checks still due holds the set back; with them done, it opens.
        val day = first + 5
        val texts = KanaState(KanaKnown.NONE, emptyMap()).toLearn.take(KanaRules.SLOW_POOL + 1)
        fun state(lastDay: Long) = KanaState(
            KanaKnown.NONE,
            texts.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = first, lastDay = lastDay, lastMillis = 4500) },
        )
        assertEquals(0, state(day - 1).counts(day, at(day, 8)).new)
        assertTrue(state(day).counts(day, at(day, 8)).new > 0)
    }

    @Test
    fun `a quick reader's first week isn't held back by the cap`() {
        val days = simulate(8) { _, _ -> true }
        // Kana last answered quickly are never held back, so this is the plain schedule: each day's kana are checked the next
        // day and 3 days after that, and clear then (#2049; #842's table had 37, 55, 40 from days 3 to 5, checked daily).
        assertEquals(listOf(0, 25, 12, 18, 35, 20, 26, 18), days.map { it.morning.check })
        // Clear a day later than daily checks made them, on the second quick day.
        assertEquals(listOf(0, 0, 0, 0, 25, 37, 55, 65), days.map { it.clear })
    }

    @Test
    fun `slow kana take turns, the longest waiting first`() {
        val day = first + 10
        // Half the cap's worth asked yesterday, as many the day before, and as many three days ago; all slow.
        val group = KanaRules.DAILY_CHECKS / 2
        val texts = KanaState(KanaKnown.NONE, emptyMap()).toLearn.take(3 * group)
        val state = KanaState(
            KanaKnown.NONE,
            texts.withIndex().associate { (i, t) ->
                t to KanaProgress(t, KanaStage.LEARNING, introducedDay = first, lastDay = day - 1 - i / group, lastMillis = 4500)
            },
        )
        val due = state.due(day, at(day, 8))
        assertEquals(KanaRules.DAILY_CHECKS, due.size)
        assertEquals(texts.drop(group).toSet(), due.toSet())
    }

    @Test
    fun `of slow kana waiting as long, the missed and the slowest come first`() {
        val day = first + 5
        val texts = KanaState(KanaKnown.NONE, emptyMap()).toLearn.take(KanaRules.DAILY_CHECKS + 5)
        val millis = texts.indices.map { i -> if (i == texts.lastIndex) KanaProgress.MISSED else 3000L + 100 * i }
        val state = KanaState(
            KanaKnown.NONE,
            texts.withIndex().associate { (i, t) ->
                t to KanaProgress(t, KanaStage.LEARNING, introducedDay = first, lastDay = day - 1, lastMillis = millis[i])
            },
        )
        val due = state.due(day, at(day, 8))
        assertEquals(KanaRules.DAILY_CHECKS, due.size)
        // The five quickest of the slow wait for tomorrow.
        assertEquals(texts.take(5).toSet(), texts.toSet() - due.toSet())
    }

    @Test
    fun `kana last answered quickly are checked whatever the cap, and fill it first`() {
        val day = first + 5
        val quick = KanaRules.DAILY_CHECKS + 5
        val texts = KanaState(KanaKnown.NONE, emptyMap()).toLearn.take(quick + 10)
        val state = KanaState(
            KanaKnown.NONE,
            texts.withIndex().associate { (i, t) ->
                t to KanaProgress(t, KanaStage.LEARNING, introducedDay = first, lastDay = day - 1, lastMillis = if (i < quick) 1200 else 4500)
            },
        )
        // More quick ones than the cap: all of them, and no room for the slow.
        assertEquals(texts.take(quick), state.due(day, at(day, 8)))
    }

    @Test
    fun `checks done today count against the cap`() {
        val day = first + 5
        val done = KanaRules.DAILY_CHECKS / 2
        val texts = KanaState(KanaKnown.NONE, emptyMap()).toLearn.take(KanaRules.DAILY_CHECKS + 20)
        val state = KanaState(
            KanaKnown.NONE,
            texts.withIndex().associate { (i, t) ->
                t to KanaProgress(t, KanaStage.LEARNING, introducedDay = first, lastDay = if (i < done) day else day - 1, lastMillis = 4500)
            },
        )
        assertEquals(KanaRules.DAILY_CHECKS - done, state.counts(day, at(day, 15)).check)
    }

    @Test
    fun `an answer records how long it took, a miss as the slowest`() {
        val state = KanaState(KanaKnown.NONE, emptyMap())
        val set = state.nextSet(first)!!.map { KanaCourse.unit(it)!! }
        val s = KanaSession(state, first, at(first, 8), set, random = Random(3))
        val q = s.next()!!
        s.answer(q, q.answer, 2400, at(first, 8))
        assertEquals(2400L, s.progress(q.unit.text).lastMillis)
        val q2 = s.next()!!
        s.answer(q2, q2.options.first { it != q2.answer }, 900, at(first, 8))
        assertEquals(KanaProgress.MISSED, s.progress(q2.unit.text).lastMillis)
    }

    @Test
    fun `a right but slow answer puts the next check off 1, 2, 4, then 8 days`() {
        val text = "あ"
        var p = KanaProgress(text, KanaStage.LEARNING, introducedDay = first, lastDay = first, lastMillis = 4500)
        var day = first + 1
        val gaps = ArrayList<Int>()
        repeat(6) {
            val state = KanaState(KanaKnown.NONE, mapOf(text to p))
            assertEquals(listOf(text), state.due(day, at(day, 8)), "due on ${day - first}")
            // Not the day before it's due.
            if (gaps.isNotEmpty()) assertTrue(state.copy().due(day - 1, at(day - 1, 8)).isEmpty())
            val s = KanaSession(state, day, at(day, 8), emptyList(), random = Random(1))
            val q = s.next()!!
            s.answer(q, q.answer, 4500, at(day, 8))
            p = s.progress(text)
            assertEquals(KanaStage.LEARNING, p.stage)
            assertEquals(0, p.passDays)
            gaps += (p.checkDue!! - day).toInt()
            day = p.checkDue!!
        }
        assertEquals(listOf(1, 2, 4, 8, 8, 8), gaps)
    }

    @Test
    fun `after a slow stretch, a quick day still counts towards clear and a miss, either way, brings it back the next day`() {
        val text = "あ"
        val spaced = KanaProgress(text, KanaStage.LEARNING, introducedDay = first, passDays = 0, lastDay = first + 5, checkDue = first + 9, lastMillis = 4500)
        val day = first + 9
        fun answer(millis: Long, right: Boolean): KanaProgress {
            val s = KanaSession(KanaState(KanaKnown.NONE, mapOf(text to spaced)), day, at(day, 8), emptyList(), random = Random(1))
            val q = s.next()!!
            s.answer(q, if (right) q.answer else q.options.first { it != q.answer }, millis, at(day, 8))
            return s.progress(text)
        }
        val quick = answer(1500, right = true)
        assertEquals(1, quick.passDays)
        // Its second quick day is a few days off, as for any kana (#2049).
        assertEquals(day + KanaRules.LEARNING_GAP, quick.checkDue)
        assertEquals(listOf(text), KanaState(KanaKnown.NONE, mapOf(text to quick)).due(day + KanaRules.LEARNING_GAP, at(day + KanaRules.LEARNING_GAP, 8)))
        val missed = answer(1500, right = false)
        assertEquals(0, missed.passDays)
        assertNull(missed.checkDue)
    }

    @Test
    fun `a slow reader's day of checks falls as their kana space out`() {
        val days = simulate(21) { _, _ -> false }
        val checked = days.map { it.checked }
        // Before #927 every day from the second week checked the cap's 40; now a day where spaced checks
        // fall together may still reach it, but the weeks average well under.
        assertTrue(checked.drop(7).average() < 30, checked.toString())
        assertTrue(checked.drop(14).average() < 30, checked.toString())
        // Still never clear: that takes quick answers.
        assertEquals(0, days.last().clear)
    }

    @Test
    fun `a set held back for the checks is counted as waiting, not dropped`() {
        val day = first + 5
        val texts = KanaState(KanaKnown.NONE, emptyMap()).toLearn.take(KanaRules.SLOW_POOL + 1)
        val state = KanaState(
            KanaKnown.NONE,
            texts.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = first, lastDay = day - 1, lastMillis = 4500) },
        )
        val counts = state.counts(day, at(day, 8))
        assertEquals(0, counts.new)
        assertEquals(state.nextSet(day)!!.size, counts.held)
        assertTrue(state.setHeld(day, at(day, 8)))
        // With today's new kana all in already, nothing is held: the next set comes tomorrow.
        val full = state.copy(progress = state.progress + state.todaysSets(day).flatMap { state.newIn(it) }.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = day) })
        assertEquals(0, full.counts(day, at(day, 8)).held)
    }
}
