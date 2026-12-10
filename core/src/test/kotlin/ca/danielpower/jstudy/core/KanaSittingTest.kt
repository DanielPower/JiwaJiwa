package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** Whether a kana sitting goes on to the next of today's sets or ends, and what it offers then (#927, #1146, #1173). */
class KanaSittingTest {
    private val day = 20_000L
    private val noon = day * 86_400_000L + 12 * 3_600_000L

    private fun row(kana: String) = KanaCourse.sets.first { kana in it.kana }.kana

    private fun before(kana: String) = KanaCourse.sets.take(KanaCourse.sets.indexOfFirst { kana in it.kana }).flatMap { it.kana }

    private fun learning(texts: List<String>, introduced: Long, last: Long, millis: Long = 1000) =
        texts.associateWith { KanaProgress(it, KanaStage.LEARNING, introducedDay = introduced, lastDay = last, lastMillis = millis) }

    private fun state(progress: Map<String, KanaProgress>) = KanaState(KanaKnown.NONE, progress)

    /** Every row before は met three days ago, last answered slowly yesterday: more than 10 slow, so は waits for their checks. */
    private val slow = state(learning(before("は"), introduced = day - 3, last = day - 1, millis = 4000))

    /** Every row before ま met three days ago, last answered quickly yesterday: ま opens, with や after it. */
    private val quick = state(learning(before("ま"), introduced = day - 3, last = day - 1))

    private fun KanaState.plan(more: Boolean = false, withSet: Boolean = true, warmUp: Boolean = false, goingOn: Boolean = false, opensSet: Boolean) =
        sittingPlan(day, noon, more, withSet, warmUp, goingOn, opensSet)

    @Test
    fun `a held set goes on once the checks are done`() {
        assertTrue(slow.setHeld(day, noon))
        // The sitting opens on the checks alone.
        val plan = slow.plan(opensSet = false)
        assertEquals(SittingPlan(held = true, todaysSet = false, heldAsks = row("は").size * KanaRules.FIRST_RIGHTS), plan)
        // Checked, right but still slow: the h row opens, in the same sitting.
        val checked = state(learning(before("は"), introduced = day - 3, last = day, millis = 4000))
        assertEquals(AfterSitting.GoOn, checked.afterSitting(plan, day, noon))
        // Ended before they were done, it stops there, with nothing more offered.
        assertEquals(AfterSitting.Done(0), slow.afterSitting(plan, day, noon))
    }

    @Test
    fun `with ma and ya due today, the ma sitting goes on to ya`() {
        assertEquals(listOf(row("ま"), row("や")), quick.todaysSets(day).map { it.kana })
        val plan = quick.plan(opensSet = true)
        assertEquals(SittingPlan(held = false, todaysSet = true, heldAsks = row("や").size * KanaRules.FIRST_RIGHTS), plan)
        val maLearned = state(quick.progress + learning(row("ま"), introduced = day, last = day))
        assertEquals(AfterSitting.GoOn, maLearned.afterSitting(plan, day, noon))
        // The や sitting is the same one going on: once it's done, the day's eight are in, and it ends offering the ら row.
        val goingOn = maLearned.plan(more = true, goingOn = true, opensSet = true)
        assertEquals(SittingPlan(held = false, todaysSet = true, heldAsks = 0), goingOn)
        val yaLearned = state(maLearned.progress + learning(row("や"), introduced = day, last = day))
        val done = assertIs<AfterSitting.Done>(yaLearned.afterSitting(goingOn, day, noon))
        val offer = yaLearned.offer(day, row("ら").size)
        assertEquals(offer, done.offer)
        assertEquals(if (offer.made) row("ら").size else 0, done.more)
    }

    @Test
    fun `past the day's allowance the offer says how many came today, and past twice it isn't made (#1198)`() {
        // Kana on two days before today, so today's allowance is 8, and offers stop past 16.
        val earlier = learning(row("あ"), introduced = day - 5, last = day - 1) + learning(row("か"), introduced = day - 4, last = day - 1)
        // The sitting that brought in the day's last set.
        val plan = SittingPlan(todaysSet = true)
        // 10 today, the な row's 5 would make 15: offered, with a word of caution.
        val ten = state(earlier + learning(row("さ") + row("た"), introduced = day, last = day))
        assertEquals(8, ten.allowance(day))
        assertTrue(ten.todaysSets(day).isEmpty())
        val caution = assertIs<AfterSitting.Done>(ten.afterSitting(plan, day, noon))
        assertEquals(row("な").size, caution.more)
        assertEquals(KanaOffer(10, KanaOffer.Kind.CAUTION), caution.offer)
        assertEquals("You've learned 10 new kana today. Each one adds checks over the next few days.", caution.offer?.line)
        // 15 today, the は row's 5 would make 20: no set offered, and more come tomorrow.
        val fifteen = state(earlier + learning(row("さ") + row("た") + row("な"), introduced = day, last = day))
        val stopped = assertIs<AfterSitting.Done>(fifteen.afterSitting(plan, day, noon))
        assertEquals(0, stopped.more)
        assertEquals(KanaOffer(15, KanaOffer.Kind.STOPPED), stopped.offer)
        assertEquals("You've learned 15 new kana today. More come tomorrow.", stopped.offer?.line)
        // The first day's allowance is 15, so 15 learned has reached it, and 30 is the ceiling.
        val firstDay = state(learning(row("あ") + row("か") + row("さ"), introduced = day, last = day))
        assertEquals(KanaOffer(15, KanaOffer.Kind.REACHED, row("た").size), assertIs<AfterSitting.Done>(firstDay.afterSitting(plan, day, noon)).offer)
    }

    @Test
    fun `the day the ra and wa rows make exactly the allowance, the offer informs rather than cautions (#1435)`() {
        val earlier = learning(row("あ"), introduced = day - 5, last = day - 1) + learning(row("か"), introduced = day - 4, last = day - 1)
        val eight = state(earlier + learning(row("ら") + row("わ"), introduced = day, last = day))
        assertEquals(8, eight.allowance(day))
        val offer = eight.offer(day, 5)
        assertEquals(KanaOffer(8, KanaOffer.Kind.REACHED, 5), offer)
        assertTrue(offer.made)
        assertEquals("That's today's 8 new kana. 5 more adds checks over the next few days.", offer.line)
        // The day's stop says nothing of checks there.
        assertEquals(KanaOffer(8, KanaOffer.Kind.OPEN), eight.stopOffer(day, 5))
    }

    @Test
    fun `the day's stop cautions only once today's new kana are past the allowance (#1228)`() {
        // The first day's three warm-ups are its allowance, 15: nothing about checks yet.
        val three = state(learning(row("あ") + row("か") + row("さ"), introduced = day, last = day))
        assertEquals(KanaOffer(15, KanaOffer.Kind.OPEN), three.stopOffer(day, row("た").size))
        // A fourth is past it.
        val four = state(learning(row("あ") + row("か") + row("さ") + row("た"), introduced = day, last = day))
        assertEquals(KanaOffer(20, KanaOffer.Kind.CAUTION), four.stopOffer(day, row("な").size))
        // Twice the allowance stops as any offer does.
        assertEquals(KanaOffer(20, KanaOffer.Kind.STOPPED), four.stopOffer(day, 11))
    }

    @Test
    fun `past the last warm-up, with no row to add, the day's stop still cautions (#1638)`() {
        // Three warm-ups' kana is the first day's allowance: nothing about checks.
        val three = state(learning(row("あ") + row("か") + row("さ"), introduced = day, last = day))
        assertEquals(KanaOffer(15, KanaOffer.Kind.OPEN), three.stopOffer(day, 0))
        // All five warm-ups: 25, past it.
        val five = state(learning(row("あ") + row("か") + row("さ") + row("た") + row("な"), introduced = day, last = day))
        assertEquals(KanaOffer(25, KanaOffer.Kind.CAUTION), five.stopOffer(day, 0))
        // At twice the allowance, more come tomorrow.
        val six = state(learning(row("あ") + row("か") + row("さ") + row("た") + row("な") + row("は"), introduced = day, last = day))
        assertEquals(KanaOffer(30, KanaOffer.Kind.STOPPED), six.stopOffer(day, 0))
    }

    @Test
    fun `the extra set's own end offers no more`() {
        val dayDone = state(quick.progress + learning(row("ま") + row("や"), introduced = day, last = day))
        assertTrue(dayDone.todaysSets(day).isEmpty())
        // "Learn 5 more": the ら row, past today's.
        val plan = dayDone.plan(more = true, opensSet = true)
        assertEquals(SittingPlan(), plan)
        val after = state(dayDone.progress + learning(row("ら"), introduced = day, last = day))
        assertEquals(AfterSitting.Done(0), after.afterSitting(plan, day, noon))
    }

    @Test
    fun `a later check's end offers no more`() {
        val dayDone = state(quick.progress + learning(row("ま") + row("や"), introduced = day, last = day))
        assertTrue(dayDone.extraNew(day) > 0)
        // Checks only: nothing opens, so nothing's offered, though the next set would be extra.
        val plan = dayDone.plan(opensSet = false)
        assertEquals(SittingPlan(), plan)
        assertEquals(AfterSitting.Done(0), dayDone.afterSitting(plan, day, noon))
    }

    @Test
    fun `a warm-up sitting never goes on`() {
        val fresh = state(emptyMap())
        val plan = fresh.plan(warmUp = true, opensSet = true)
        assertEquals(SittingPlan(), plan)
        // Its row done (the vowels, here met yesterday), the day still has room for the k row, but the warm-up's lines come next.
        val vowels = state(learning(row("あ"), introduced = day - 1, last = day - 1))
        assertTrue(vowels.setOpens(day, noon))
        assertEquals(AfterSitting.Done(0), vowels.afterSitting(plan, day, noon))
    }

    @Test
    fun `held asks are the sets still to come's new kana, three rights each`() {
        for (s in listOf(slow, quick)) {
            for ((plan, after) in listOf(
                s.plan(opensSet = false) to (if (s.setHeld(day, noon)) s.todaysSets(day) else emptyList()),
                s.plan(opensSet = true) to (if (s.setHeld(day, noon)) s.todaysSets(day) else s.todaysSets(day).drop(1)),
            )) {
                assertEquals(after.sumOf { s.newIn(it).size } * KanaRules.FIRST_RIGHTS, plan.heldAsks)
            }
        }
        // A part-started set counts only what's left of it.
        val part = state(quick.progress + learning(listOf("ま"), introduced = day - 1, last = day - 1))
        assertEquals(listOf(row("ま"), row("や")), part.todaysSets(day).map { it.kana })
        assertEquals(row("や").size * KanaRules.FIRST_RIGHTS, part.plan(opensSet = true).heldAsks)
    }

    @Test
    fun `a sitting's header counts all the new kana it will bring, as Home does (#1641)`() {
        // The ま row's sitting goes on to や: Home's "8 new", not the ま row's 5.
        for ((s, new) in listOf(quick to row("ま").size + row("や").size, slow to row("は").size)) {
            val counts = s.counts(day, noon)
            assertEquals(new, counts.new + counts.held)
            val set = if (s.setOpens(day, noon)) s.nextSet(day).orEmpty().mapNotNull(KanaCourse::unit) else emptyList()
            val session = KanaSession(s, day, noon, set)
            assertEquals(new, session.newRemaining + s.plan(opensSet = set.isNotEmpty()).heldNew)
        }
    }

    @Test
    fun `whenever a set opens, today's first set is the next set practice brings in`() {
        // The session opens nextSet(day) while the rule says todaysSets(today).first(): every course position, whole or part
        // started, met today or before, quick or slow.
        var checked = 0
        val all = KanaCourse.sets
        for (k in 0..all.size) {
            for (part in 0..2) {
                for (introduced in listOf(day - 3, day)) {
                    for (millis in listOf(1000L, 4000L)) {
                        val met = all.take(k).flatMap { it.kana } + all.getOrNull(k)?.kana.orEmpty().take(part)
                        val s = state(learning(met, introduced = introduced, last = introduced, millis = millis))
                        if (!s.setOpens(day, noon)) continue
                        val first = s.todaysSets(day).first()
                        assertEquals(s.nextSet(day)!!.toSet(), s.newIn(first).toSet(), "${met.size} met")
                        assertTrue(s.nextSet(day)!!.all { it in first.kana })
                        checked++
                    }
                }
            }
        }
        assertTrue(checked > 50, "$checked states had a set open")
        assertFalse(state(learning(KanaCourse.units.map { it.text }, introduced = day - 3, last = day - 1)).setOpens(day, noon))
    }
}
