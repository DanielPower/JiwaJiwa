package ca.danielpower.jstudy.core

import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Kana checks space out as kana are answered right (#2049, Lesson Planner's option c): two quick days, the second 3 days
 * after the first, make a kana clear, and a clear kana's checks come 7, 18, 44 days apart and on, so once the course is
 * done kana practice is a small part of the day. A clear kana read in a chapter can count as its check.
 */
class KanaSpacingTest {
    private val zone = ZoneId.of("America/St_Johns")
    private val clock = StudyClock(zone)
    private val first = LocalDate.parse("2026-12-07").toEpochDay()

    private fun at(day: Long, hour: Int) = LocalDate.ofEpochDay(day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    /** One simulated day: the kana answers it took, the new kana it brought in, and kana still to bring in at its end. */
    class Day(val answers: Int, val brought: Int, val left: Int)

    /**
     * A learner who practises every day, as Home offers it: the morning's checks and the day's sets, then the late
     * checks in the evening. Every answer is quick and right, but the first sight of each new set's first kana, missed.
     */
    private fun simulate(known: KanaKnown, days: Int): List<Day> {
        var state = KanaState(known, emptyMap())
        val out = ArrayList<Day>()
        for (n in 1..days) {
            val day = first + n - 1
            var answers = 0
            var brought = 0
            fun sit(now: Long, sets: List<KanaSet>) {
                val fresh = sets.flatMap { state.newIn(it) }
                val s = KanaSession(state, day, now, fresh.map { KanaCourse.unit(it)!! }, random = Random(n), lateCheck = { KanaRules.lateCheckAt(it, clock) })
                var missed = false
                while (true) {
                    val q = s.next() ?: break
                    val miss = !missed && q.unit.text == fresh.firstOrNull() && s.progress(q.unit.text).stage == KanaStage.NEW
                    if (miss) missed = true
                    answers++
                    s.answer(q, if (miss) q.options.first { it != q.answer } else q.answer, 1500, now)
                }
                brought += fresh.size
                state = state.copy(
                    progress = state.progress + s.practised.associateWith { s.progress(it) },
                    lastSetDay = if (fresh.isNotEmpty()) day else state.lastSetDay,
                    lessonsSeen = state.lessonsSeen + sets.mapNotNull { state.lessonFor(it) },
                    kanaDays = state.kanaDays + day,
                )
            }
            sit(at(day, 9), state.todaysSets(day))
            sit(at(day, 19), emptyList())
            out += Day(answers, brought, state.toLearn.count { state.stage(it) == KanaStage.NEW })
        }
        return out
    }

    private fun List<Day>.lastSet(): Int = indexOfLast { it.brought > 0 } + 1

    @Test
    fun `once a from-zero learner's last set is in, kana practice is about 20 answers a day or fewer`() {
        val days = simulate(KanaKnown.NONE, 49)
        val after = days.drop(days.lastSet())
        assertTrue(after.size >= 7, "the course ran to day ${days.lastSet()}")
        // Main had about 37 a day on the four days after the last set, and its weekly checks of clear kana ran on.
        assertTrue(after.map { it.answers }.average() <= 20, days.map { it.answers }.toString())
    }

    @Test
    fun `by week 7 both learners answer about 20 kana a day or fewer`() {
        for (known in listOf(KanaKnown.NONE, KanaKnown.HIRAGANA)) {
            val week7 = simulate(known, 49).drop(42)
            assertTrue(week7.map { it.answers }.average() <= 20, "$known: " + week7.map { it.answers })
        }
    }

    @Test
    fun `spacing leaves the day's new kana and the course's end as they were`() {
        // The allowance (15, 12, then 8) and whole sets decide these, not the checks: as on main.
        val none = simulate(KanaKnown.NONE, 49)
        assertEquals(KanaState(KanaKnown.NONE, emptyMap()).toLearn.size, none.sumOf { it.brought })
        assertTrue(none.all { it.brought <= KanaRules.NEW_PER_DAY || it === none.first() }, none.map { it.brought }.toString())
        assertEquals(EXPECTED_NONE, none.map { it.brought }.filter { it > 0 })
        assertEquals(listOf(15, 12, 8, 8), (0..3).map { KanaRules.allowance(it) })
        assertEquals(KanaRules.NEW_PER_DAY, KanaRules.allowance(0, KanaKnown.HIRAGANA))
        val hira = simulate(KanaKnown.HIRAGANA, 49)
        assertEquals(KanaState(KanaKnown.HIRAGANA, emptyMap()).toLearn.size, hira.sumOf { it.brought })
        assertTrue(hira.all { it.brought <= KanaRules.NEW_PER_DAY })
    }

    private fun clearKana(text: String, due: Long, checks: Int = 0) =
        KanaProgress(text, KanaStage.CLEAR, introducedDay = first, passDays = KanaRules.CLEAR_DAYS, lastDay = due - 7, checkDue = due, checks = checks, lastMillis = 1500)

    private fun check(p: KanaProgress, day: Long, right: Boolean): KanaProgress {
        val s = KanaSession(KanaState(KanaKnown.NONE, mapOf(p.text to p)), day, at(day, 9), emptyList(), random = Random(1))
        val q = s.next()!!
        return s.answer(q, if (right) q.answer else q.options.first { it != q.answer }, 1500, at(day, 9)).progress
    }

    @Test
    fun `a clear kana's checks come further apart each time it's answered quickly`() {
        var p = clearKana("あ", first + 10)
        val gaps = mutableListOf<Long>()
        var day = first + 10
        repeat(4) {
            p = check(p, day, right = true)
            gaps += p.checkDue!! - day
            day = p.checkDue!!
        }
        assertEquals(listOf(18L, 44L, 109L, 273L), gaps)
    }

    @Test
    fun `two quick days, the second 3 days after the first, make a kana clear`() {
        val day = first + 1
        val p = check(KanaProgress("か", KanaStage.LEARNING, introducedDay = first, lastDay = first, lastMillis = 1500), day, right = true)
        assertEquals(KanaStage.LEARNING, p.stage)
        assertEquals(1, p.passDays)
        assertEquals(day + KanaRules.LEARNING_GAP, p.checkDue)
        assertTrue(!KanaState(KanaKnown.NONE, mapOf("か" to p)).isDue("か", day + 2, at(day + 2, 9)))
        val later = check(p, day + KanaRules.LEARNING_GAP, right = true)
        assertEquals(KanaStage.CLEAR, later.stage)
        assertEquals(day + KanaRules.LEARNING_GAP + KanaRules.CHECK_DAYS, later.checkDue)
    }

    @Test
    fun `a missed kana comes back the next day, and one quick day makes it clear again`() {
        val day = first + 30
        val missed = check(clearKana("さ", day, checks = 2), day, right = false)
        assertEquals(KanaStage.LEARNING, missed.stage)
        assertTrue(KanaState(KanaKnown.NONE, mapOf("さ" to missed)).isDue("さ", day + 1, at(day + 1, 9)))
        val back = check(missed, day + 1, right = true)
        assertEquals(KanaStage.CLEAR, back.stage)
        // Its gap steps back one: 18 days, not the 44 it was on its way to.
        assertEquals(day + 1 + 18, back.checkDue)
    }

    @Test
    fun `a clear kana read untapped counts as its check when that's due within 3 days`() {
        val today = first + 20
        val state = KanaState(
            KanaKnown.NONE,
            listOf(clearKana("た", today + 3), clearKana("な", today + 4), clearKana("ま", today - 2), clearKana("や", today - 4))
                .associateBy { it.text } +
                ("に" to KanaProgress("に", KanaStage.LEARNING, introducedDay = today - 1, passDays = 1, lastDay = today - 1, checkDue = today)),
        )
        val credited = state.readCredits(listOf("たな", "まや", "に"), today).associateBy { it.text }
        assertEquals(setOf("た", "ま"), credited.keys)
        assertEquals(1, credited.getValue("た").checks)
        assertEquals(today + 18, credited.getValue("た").checkDue)
        // Asked today already: no credit on top.
        val asked = state.copy(progress = state.progress + ("た" to state.progress.getValue("た").copy(lastDay = today)))
        assertNull(asked.readCredits(listOf("た"), today).firstOrNull())
        // Credited once, its next check is weeks off, so a second chapter that day doesn't count it again.
        val after = state.copy(progress = state.progress + credited)
        assertTrue(after.readCredits(listOf("た", "ま"), today).isEmpty())
        assertNotNull(credited["ま"])
    }

    private companion object {
        /** The new kana each day brings a from-zero learner who practises daily (no warm-ups), as on main. */
        val EXPECTED_NONE = listOf(5, 5, 5, 5, 5, 5, 8, 8, 1, 5, 5, 8, 5, 8, 5, 6, 5, 5, 5, 6, 6, 5, 6, 5, 6, 5, 6, 5, 6, 5, 3, 5, 5, 6, 6, 6, 6, 6, 8, 4, 6)
    }
}
