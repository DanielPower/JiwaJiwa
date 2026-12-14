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

    /**
     * One simulated day: the kana answers it took, the new kana it brought in, kana still to bring in at its end, the
     * longest any kana due by its end had waited past the day its check fell due, and the kana missed at their first
     * ask that day and those asked at all.
     */
    class Day(val answers: Int, val brought: Int, val left: Int, val waited: Int = 0, val missed: Set<String> = emptySet(), val asked: Set<String> = emptySet())

    /**
     * A learner who practises every day, as Home offers it: the morning's checks and the day's sets, then the late
     * checks in the evening. Every answer is quick and right, but the first sight of each new set's first kana, missed,
     * and with [missRate] any question missed at that rate, drawn from [seed] (#2109).
     */
    private fun simulate(known: KanaKnown, days: Int, missRate: Double = 0.0, seed: Int = 0): List<Day> {
        val draws = Random(seed)
        var state = KanaState(known, emptyMap())
        val out = ArrayList<Day>()
        for (n in 1..days) {
            val day = first + n - 1
            var answers = 0
            var brought = 0
            val missed = HashSet<String>()
            val asked = HashSet<String>()
            fun sit(now: Long, sets: List<KanaSet>) {
                val fresh = sets.flatMap { state.newIn(it) }
                val s = KanaSession(state, day, now, fresh.map { KanaCourse.unit(it)!! }, random = Random(n), lateCheck = { KanaRules.lateCheckAt(it, clock) })
                var firstMissed = false
                while (true) {
                    val q = s.next() ?: break
                    val firstSight = !firstMissed && q.unit.text == fresh.firstOrNull() && s.progress(q.unit.text).stage == KanaStage.NEW
                    if (firstSight) firstMissed = true
                    val miss = firstSight || draws.nextDouble() < missRate
                    if (asked.add(q.unit.text) && miss) missed += q.unit.text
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
            val waited = state.toLearn.mapNotNull { t ->
                val p = state.progress[t] ?: return@mapNotNull null
                val due = when (p.stage) {
                    KanaStage.NEW -> null
                    KanaStage.LEARNING -> if (p.introducedDay == day) null else p.checkDue ?: ((p.lastDay ?: day) + 1)
                    KanaStage.CLEAR -> p.checkDue
                }
                due?.takeIf { it <= day }?.let { (day - it).toInt() }
            }.maxOrNull() ?: 0
            out += Day(answers, brought, state.toLearn.count { state.stage(it) == KanaStage.NEW }, waited, missed, asked)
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
    fun `after the course a learner who misses 1 in 5 answers about 20 kana a day, and the kana held back still come back`() {
        // #2109: such a learner had 27 to 42 on the days after the last set, and one slow at first 40 a day, every day.
        // Each learner's own course: a hiragana reader's ends with katakana's last set.
        for (known in listOf(KanaKnown.NONE, KanaKnown.HIRAGANA)) for (seed in 1..5) {
            val days = simulate(known, 60, missRate = 0.2, seed = seed)
            val after = days.drop(days.lastSet()).take(14)
            val answers = after.map { it.answers }
            val what = "$known, seed $seed"
            assertTrue(answers.average() <= 22, "$what: $answers")
            // A day that misses about twice the usual share, each miss asked again with a kana between, is under 32.
            assertTrue(answers.all { it <= 32 }, "$what: $answers")
            // Kana held back wait their turn, the longest waiting first: none waits more than 5 days past its due day.
            assertTrue(after.all { it.waited <= 5 }, "$what, waited: " + after.map { it.waited })
            // A kana missed is the first to come back: asked again within 2 days.
            for ((i, day) in after.withIndex()) {
                if (i + 2 >= after.size) break
                for (k in day.missed) assertTrue(k in after[i + 1].asked || k in after[i + 2].asked, "$what: $k missed on day ${i + 1} after the course, not back by day ${i + 3}")
            }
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

    @Test
    fun `once the course is over, a learning kana read untapped counts as a quick day when its check is due`() {
        // #2109: a slow but right reader's practice answers rarely come under 3 s, so reading moves their kana on.
        val today = first + 60
        val learned = KanaState(KanaKnown.NONE, emptyMap()).toLearn.associateWith { clearKana(it, today + 30) }
        fun learning(text: String, due: Long?, passDays: Int = 0) =
            KanaProgress(text, KanaStage.LEARNING, introducedDay = first, passDays = passDays, lastDay = today - 4, checkDue = due, lastMillis = 4000)
        val state = KanaState(
            KanaKnown.NONE,
            learned + listOf(learning("か", today - 6), learning("き", today, passDays = 1), learning("く", today + 1), learning("け", null))
                .associateBy { it.text },
        )
        assertTrue(state.courseOver(today))
        val credited = state.readCredits(listOf("か", "き", "く", "け"), today).associateBy { it.text }
        // Due, however long the cap held it: a quick day. Not one not due yet, nor one missed at its last check.
        assertEquals(setOf("か", "き"), credited.keys)
        assertEquals(KanaStage.LEARNING, credited.getValue("か").stage)
        assertEquals(today + KanaRules.LEARNING_GAP, credited.getValue("か").checkDue)
        assertEquals(KanaStage.CLEAR, credited.getValue("き").stage)
        // Once credited it isn't due, so a second chapter that day doesn't count it again.
        assertTrue(state.copy(progress = state.progress + credited).readCredits(listOf("か", "き"), today).isEmpty())
        // During the course, practice gives learning kana their quick days.
        val during = state.copy(progress = state.progress + ("こ" to KanaProgress("こ", KanaStage.LEARNING, introducedDay = today, lastDay = today)))
        assertTrue(during.readCredits(listOf("か"), today).isEmpty())
    }

    @Test
    fun `once the course is over, a day checks at most 15 kana, the ones missed first, then the longest waiting`() {
        val today = first + 60
        val all = KanaState(KanaKnown.NONE, emptyMap()).toLearn
        // 20 clear kana due, the first fell due 20 days ago and each one after a day later, and 3 missed yesterday.
        val due = all.take(20).withIndex().associate { (i, t) -> t to clearKana(t, today - 20 + i) }
        val missed = all.drop(20).take(3).associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = first, passDays = 0, lastDay = today - 1, lastMillis = 1500) }
        val rest = all.drop(23).associateWith { clearKana(it, today + 30) }
        val state = KanaState(KanaKnown.NONE, due + missed + rest)
        val now = at(today, 9)
        val checks = state.due(today, now)
        assertEquals(KanaRules.CHECKS_AFTER_COURSE, checks.size)
        assertEquals(missed.keys + all.take(12), checks.toSet())
        // A second sitting that day gets only what's left of the 15.
        val done = checks.take(10).associateWith { state.progress.getValue(it).copy(lastDay = today) }
        assertEquals(5, state.copy(progress = state.progress + done).due(today, now).size)
        // The day of the last new set, the course isn't over yet: every check due is asked.
        val lastSet = state.copy(progress = state.progress + (all.last() to KanaProgress(all.last(), KanaStage.LEARNING, introducedDay = today, lastDay = today)))
        assertEquals(23, lastSet.due(today, now).size)
    }

    private companion object {
        /** The new kana each day brings a from-zero learner who practises daily (no warm-ups), as on main. */
        val EXPECTED_NONE = listOf(5, 5, 5, 5, 5, 5, 8, 8, 1, 5, 5, 8, 5, 8, 5, 6, 5, 5, 5, 6, 6, 5, 6, 5, 6, 5, 6, 5, 6, 5, 3, 5, 5, 6, 6, 6, 6, 6, 8, 4, 6)
    }
}
