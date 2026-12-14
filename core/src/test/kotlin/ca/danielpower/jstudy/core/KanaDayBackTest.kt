package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** On the day back after a break, reading comes first, and kana practice with it (#2001, #1987). */
class KanaDayBackTest {
    private val day = 20_000L

    private fun noon(d: Long) = d * 86_400_000L + 12 * 3_600_000L

    /** Plain hiragana up to the w row, met on [day] and answered quickly then: each due daily after. */
    private val met = KanaCourse.sets.take(10).flatMap { it.kana }.filter { KanaCourse.unit(it)!!.script == Script.HIRAGANA }
    private val progress = met.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = day, lastMillis = 1000) }

    private fun state(back: KanaDayBack? = null, readOn: Long? = null) =
        KanaState(KanaKnown.NONE, progress, kanaDays = setOf(day), readOn = readOn, back = back)

    /** A chapter's words as the reader shows them: ねこ, いぬ and みる, ね most. */
    private val chapter = KanaDayBack.used(listOf("ねこ", "いぬ", "みる", "ね"))

    @Test
    fun `the day back is two or more missed days, as Home's welcome back counts them`() {
        assertFalse(state().dayBack(day + 1))
        assertFalse(state().dayBack(day + 2), "one missed day is an ordinary break, every-other-day practice")
        assertTrue(state().dayBack(day + 3))
        assertTrue(state().dayBack(day + 6))
        assertFalse(KanaState(KanaKnown.NONE, emptyMap()).dayBack(day), "a first day isn't a day back")
    }

    @Test
    fun `the kana a chapter uses come most used first`() {
        assertEquals(listOf("ね", "こ", "い", "ぬ", "み", "る"), chapter)
    }

    @Test
    fun `before the day's first chapter only the kana it uses are checked, and nothing new comes from any way in`() {
        for (today in listOf(day + 3, day + 6)) {
            val s = state(KanaDayBack(chapter))
            assertEquals(chapter.toSet(), s.due(today, noon(today)).toSet())
            val counts = s.counts(today, noon(today))
            assertEquals(6, counts.check)
            assertEquals(0, counts.new + counts.held + counts.awayHeld)
            assertTrue(s.away(today))
            assertEquals(0, s.extraNew(today))
            // Saying why, in Lesson Planner's words.
            assertEquals(KanaOffer.Kind.BACK, s.offer(today, 5).kind)
            assertEquals(KanaOffer.BACK_LINE, s.offer(today, 5).line)
            assertTrue(s.warmUpsStop(today))
            // Every lapsed kana is still found as the day starts, not only the chapter's.
            assertEquals(met.toSet(), s.lapsedOn(today))
        }
    }

    @Test
    fun `before reading at most ten are checked`() {
        val many = KanaDayBack(met)
        assertEquals(KanaDayBack.BEFORE_READING, state(many).due(day + 3, noon(day + 3)).size)
    }

    @Test
    fun `the ten before reading are for the day, so a chapter's other kana wait for after it`() {
        // A chapter with 14 kana: the first sitting checks 10, then reading leads, as its done page says (#2034).
        val today = day + 3
        val fourteen = met.take(14)
        val first = state(KanaDayBack(fourteen)).due(today, noon(today))
        assertEquals(fourteen.take(10), first)
        val answered = progress + first.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = today, lastMillis = 1000) }
        val after = state(KanaDayBack(fourteen)).copy(progress = answered, kanaDays = setOf(day, today))
        assertTrue(after.dayBack(today), "still the day back once its kana are answered")
        assertEquals(emptyList(), after.due(today, noon(today)))
        assertEquals(0, after.counts(today, noon(today)).check)
        // Read, the chapter's other four come with the rest: none is lost.
        val read = after.copy(readOn = today).due(today, noon(today))
        assertTrue(read.containsAll(fourteen.drop(10)))
        assertTrue(first.none { it in read })
    }

    @Test
    fun `after reading the rest come, as many as the day's time left takes, and the others carry over`() {
        val today = day + 3
        val all = state().due(today, noon(today))
        assertEquals(all, state(KanaDayBack(chapter), readOn = today).due(today, noon(today)))
        // Two minutes left at 4 s a check, none missed: 30 of them.
        val quick = SittingPace.DEFAULT.copy(kanaSeconds = 4.0, kanaMisses = 0.0)
        assertEquals(30, state(KanaDayBack(chapter, secondsLeft = 120.0, pace = quick), readOn = today).due(today, noon(today)).size)
        // The day's time used: none, and Home's kana card gives way.
        assertEquals(0, state(KanaDayBack(chapter, secondsLeft = 0.0), readOn = today).counts(today, noon(today)).check)
        // Tomorrow, after kana practised today, is an ordinary day: every one is due as the schedule has it.
        val practised = state(KanaDayBack(chapter, secondsLeft = 0.0), readOn = today).copy(kanaDays = setOf(day, today))
        assertEquals(state().due(today + 1, noon(today + 1)), practised.due(today + 1, noon(today + 1)))
    }

    @Test
    fun `after reading, new kana follow the break's own rule`() {
        val today = day + 3
        // Read, but the break's kana aren't back yet: the set still waits for them (#1247).
        assertTrue(state(KanaDayBack(chapter), readOn = today).away(today))
        assertEquals(KanaOffer.Kind.AWAY, state(KanaDayBack(chapter), readOn = today).offer(today, 5).kind)
        // Most of them back: the set opens.
        val back = KanaLapse(today, met.toSet(), met.associateWith { setOf(today) })
        val settled = state(KanaDayBack(chapter), readOn = today).copy(lapse = back, kanaDays = setOf(day, today))
        assertFalse(settled.away(today))
        assertTrue(settled.todaysSets(today).isNotEmpty())
        // The same, before reading: it waits.
        assertTrue(settled.copy(readOn = day).away(today))
    }

    @Test
    fun `after reading, with little of the day's time left, the kana offered fit it and the rest wait for tomorrow`() {
        // #2072: the break's kana back, so only the day's time could hold the set. At 16.2 minutes of 20 Home offered
        // 30 checks and 6 new kana, about 7 minutes.
        val today = day + 3
        val back = KanaLapse(today, met.toSet(), met.associateWith { setOf(today) })
        fun s(left: Double?) = state(KanaDayBack(chapter, secondsLeft = left), readOn = today).copy(lapse = back, kanaDays = setOf(day, today))
        val all = s(null).due(today, noon(today))
        assertTrue(s(null).todaysSets(today).isNotEmpty(), "with no day's time, the set opens")
        val pace = SittingPace.DEFAULT
        for (left in listOf(60.0, 120.0, 228.0)) {
            val counts = s(left).counts(today, noon(today))
            val takes = pace.seconds(counts, 0)
            assertTrue(takes <= left, "$left s left: the offer takes $takes s")
            assertTrue(counts.check in 1 until all.size, "$left s left: ${counts.check} of ${all.size} checked")
            assertEquals(0, counts.new + counts.held + counts.awayHeld, "$left s left: no set")
            assertTrue(s(left).todaysSets(today).isEmpty())
            assertEquals(0, s(left).extraNew(today))
            assertEquals(KanaOffer.Kind.LATER, s(left).offer(today, 5).kind)
            assertEquals(KanaOffer.LATER_LINE, s(left).offer(today, 5).line)
        }
        // Time for every check but not the set: the checks, and the set another day, not on from them in the same sitting.
        val checksOnly = all.size * pace.checkSeconds + 30
        assertEquals(all, s(checksOnly).due(today, noon(today)))
        assertTrue(s(checksOnly).todaysSets(today).isEmpty())
        // Once they're answered the time left is what they've left: 30 s.
        val done = s(30.0).copy(progress = progress + all.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = today, lastMillis = 1000) })
        val plan = done.sittingPlan(today, noon(today), more = false, withSet = true, warmUp = false, goingOn = false, opensSet = false)
        assertTrue(done.afterSitting(plan, today, noon(today), all) is AfterSitting.Done)
        // Time for the set too: it opens.
        val set = s(null).todaysSets(today)
        val both = checksOnly + pace.newKanaSeconds(set.sumOf { it.kana.size }, set.size)
        assertEquals(set, s(both).todaysSets(today))
        // Tomorrow is an ordinary day: every check the schedule has is due, the ones left today among them.
        val practised = s(60.0).copy(kanaDays = setOf(day, today))
        assertEquals(state().due(today + 1, noon(today + 1)), practised.due(today + 1, noon(today + 1)))
    }

    @Test
    fun `after reading, a new set fits only with the word cards the sitting goes on to counted too`() {
        // #2088: 45 reviews due, and a set that fit the time before them took the day to 23 minutes of 20.
        val today = day + 3
        val back = KanaLapse(today, met.toSet(), met.associateWith { setOf(today) })
        fun s(left: Double?, reviews: Double) =
            state(KanaDayBack(chapter, secondsLeft = left, reviewSeconds = reviews), readOn = today).copy(lapse = back, kanaDays = setOf(day, today))
        val pace = SittingPace.DEFAULT
        val all = s(null, 0.0).due(today, noon(today))
        val set = s(null, 0.0).todaysSets(today)
        assertTrue(set.isNotEmpty())
        val both = all.size * pace.checkSeconds + pace.newKanaSeconds(set.sumOf { it.kana.size }, set.size)
        // Room for the checks and the set, and none for the reviews: the set waits for tomorrow, and says so.
        assertEquals(set, s(both + 1, 0.0).todaysSets(today))
        assertTrue(s(both + 1, 500.0).todaysSets(today).isEmpty())
        assertEquals(KanaOffer.Kind.LATER, s(both + 1, 500.0).offer(today, 5).kind)
        assertEquals(0, s(both + 1, 500.0).counts(today, noon(today)).let { it.new + it.thenNew })
        // The checks still take the time as before: only the set waits.
        assertEquals(all, s(both + 1, 500.0).due(today, noon(today)))
        // Room for all of it: the set opens.
        assertEquals(set, s(both + 501, 500.0).todaysSets(today))
    }

    @Test
    fun `after reading, the day's sets come whole or wait whole for tomorrow, and Home's count says which`() {
        // #2134: room for ま's row but not や's after it. Home named both rows' 8, and the sitting taught ま's 5 alone.
        val today = day + 3
        val sixRows = KanaCourse.sets.take(6).flatMap { it.kana }
        val known = sixRows.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = day, lastDay = day, lastMillis = 1000) }
        val back = KanaLapse(today, sixRows.toSet(), sixRows.associateWith { setOf(today) })
        fun s(left: Double?, decided: Boolean? = null) =
            KanaState(KanaKnown.NONE, known, kanaDays = setOf(day, today), lapse = back, readOn = today, back = KanaDayBack(chapter, left, newFits = decided))
        val sets = s(null).todaysSets(today)
        assertEquals(listOf(listOf("ま", "み", "む", "め", "も"), listOf("や", "ゆ", "よ")), sets.map { it.kana })
        val pace = SittingPace.DEFAULT
        val checks = s(null).due(today, noon(today)).size * pace.checkSeconds
        val first = checks + pace.newKanaSeconds(5, 1) + 1
        // Room for the first set alone: neither comes, and Home names none but says they come tomorrow.
        assertTrue(s(first).todaysSets(today).isEmpty())
        val counts = s(first).counts(today, noon(today))
        assertEquals(0, counts.new + counts.thenNew)
        assertTrue(counts.newTomorrow)
        assertEquals(KanaOffer.Kind.LATER, s(first).offer(today, 5).kind)
        // Room for both: both, named, and nothing for tomorrow.
        val both = checks + pace.newKanaSeconds(8, 2) + 1
        assertEquals(sets, s(both).todaysSets(today))
        assertFalse(s(both).counts(today, noon(today)).newTomorrow)
        // Decided as the first sitting after reading began, it holds whatever the time left says later.
        assertEquals(true, s(both).backNewDecision(today))
        assertEquals(false, s(first).backNewDecision(today))
        assertEquals(null, s(first, decided = true).backNewDecision(today), "decided once")
        assertEquals(sets, s(0.0, decided = true).todaysSets(today))
        assertTrue(s(both + 600, decided = false).todaysSets(today).isEmpty())
        // Once the first set is in, the second still comes: the day's sets were promised together.
        val inFirst = known + sets[0].kana.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = today, lastDay = today, lastMillis = 1000) }
        assertEquals(listOf(sets[1]), s(0.0, decided = true).copy(progress = inFirst).todaysSets(today))
    }

    @Test
    fun `with nothing to read there's no chapter to wait for`() {
        val today = day + 3
        assertEquals(state().due(today, noon(today)), state(KanaDayBack(chapter = null)).due(today, noon(today)))
    }
}
