package ca.danielpower.jstudy.core

import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

/** After a break, no new kana until most of the ones left overdue are back (#1247). */
class KanaBreakTest {
    private val day = 20_000L

    private fun noon(d: Long) = d * 86_400_000L + 12 * 3_600_000L

    private fun row(kana: String) = KanaCourse.sets.first { kana in it.kana }.kana

    private fun learning(texts: List<String>, introduced: Long, last: Long, millis: Long = 1000, checkDue: Long? = null, lateCheckAt: Long? = null) =
        texts.associateWith {
            KanaProgress(it, KanaStage.LEARNING, introducedDay = introduced, lastDay = last, lastMillis = millis, checkDue = checkDue, lateCheckAt = lateCheckAt)
        }

    private fun state(progress: Map<String, KanaProgress>, days: Set<Long>, lapse: KanaLapse? = null) =
        KanaState(KanaKnown.NONE, progress, kanaDays = days, lapse = lapse)

    /** The vowels and the k row met on [day], answered nowhere since. */
    private val metOnDayOne = learning(row("あ") + row("か"), introduced = day, last = day, lateCheckAt = noon(day) + 3 * 3_600_000L)

    @Test
    fun `day 2 is an ordinary day, whether or not day 1's evening check was done`() {
        val today = day + 1
        val s = state(metOnDayOne, setOf(day))
        assertEquals(emptySet(), s.lapsedOn(today))
        assertFalse(s.away(today))
        assertEquals(row("さ"), s.todaysSets(today).first().kana)
        // Learned late, its second look moved into day 2's morning: still an ordinary day.
        val late = state(learning(row("あ"), introduced = day, last = day, lateCheckAt = today * 86_400_000L + 3_600_000L), setOf(day))
        assertFalse(late.away(today))
        assertTrue(late.setOpens(today, noon(today)))
    }

    @Test
    fun `checks left over a missed day hold back new kana the whole day`() {
        val today = day + 2
        val s = state(metOnDayOne, setOf(day))
        assertEquals((row("あ") + row("か")).toSet(), s.lapsedOn(today))
        assertTrue(s.away(today))
        assertTrue(s.todaysSets(today).isEmpty())
        assertFalse(s.setOpens(today, noon(today)))
        assertFalse(s.setHeld(today, noon(today)))
        assertEquals(0, s.extraNew(today))
        val counts = s.counts(today, noon(today))
        assertEquals(0, counts.new)
        assertEquals(0, counts.held)
        assertEquals(10, counts.check)
        // No "Learn 5 more", and no more warm-ups: the offer isn't made, and says why.
        val offer = s.offer(today, 5)
        assertEquals(KanaOffer.Kind.AWAY, offer.kind)
        assertFalse(offer.made)
        assertEquals(offer, s.stopOffer(today, 5))
        // Once the day's first answer is in, the lapse saved then keeps the hold, however the checks go.
        val answered = state(learning(row("あ") + row("か"), introduced = day, last = today), setOf(day, today), KanaLapse(today, s.lapsedOn(today), (row("あ") + row("か")).associateWith { setOf(today) }))
        assertTrue(answered.away(today))
        assertTrue(answered.todaysSets(today).isEmpty())
        assertTrue(answered.awayEndsTomorrow(today))
        assertFalse(answered.away(today + 1))
        assertEquals(row("さ"), answered.todaysSets(today + 1).first().kana)
    }

    @Test
    fun `a sitting run on the return day brings in nothing new, and its end says why once`() {
        val today = day + 4
        val s = state(metOnDayOne, setOf(day))
        val plan = s.sittingPlan(today, noon(today), more = false, withSet = true, warmUp = false, goingOn = false, opensSet = s.setOpens(today, noon(today)))
        assertEquals(SittingPlan(), plan)
        val session = KanaSession(s, today, noon(today), emptyList(), random = Random(3))
        while (true) {
            val q = session.next() ?: break
            session.answer(q, q.answer, 1000, noon(today))
        }
        val after = state(
            (s.progress.keys).associateWith { session.progress(it) },
            setOf(day, today),
            KanaLapse(today, s.lapsedOn(today), session.practised.associateWith { setOf(today) }),
        )
        val done = assertIs<AfterSitting.Done>(after.afterSitting(plan, today, noon(today), session.practised))
        assertEquals(0, done.more)
        assertEquals(KanaOffer.Kind.AWAY, done.offer?.kind)
        assertEquals(
            "After a break, today is for the kana you've met already. Most are back, so new kana come again tomorrow.",
            done.offer?.line,
        )
        // A later sitting that day, checking none of them, says nothing more.
        assertEquals(AfterSitting.Done(0), after.afterSitting(plan, today, noon(today) + 3_600_000L, emptyList()))
    }

    @Test
    fun `most right first time brings new kana back the next day, and fewer keeps them waiting`() {
        val lapsed = (row("あ") + row("か")).toSet()
        val back = day + 5
        val progress = learning(lapsed.toList(), introduced = day, last = back)
        // Eight of ten right first time: two left is within one in four.
        val eight = state(progress, setOf(day, back), KanaLapse(back, lapsed, lapsed.take(8).associateWith { setOf(back) }))
        assertTrue(eight.away(back))
        assertFalse(eight.away(back + 1))
        // Seven of ten: three left, so tomorrow waits too.
        val seven = KanaLapse(back, lapsed, lapsed.take(7).associateWith { setOf(back) })
        val s7 = state(progress, setOf(day, back), seven)
        assertFalse(s7.awayEndsTomorrow(back))
        assertTrue(s7.away(back + 1))
        assertEquals(
            "After a break, today is for the kana you've met already. New kana come again the day after most of them are right.",
            s7.offer(back, 5).line,
        )
        // Tomorrow one of the three is right first time: new kana come the day after.
        val nextDay = state(progress, setOf(day, back, back + 1), seven.copy(firstRight = seven.firstRight + (lapsed.drop(7).first() to setOf(back + 1))))
        assertTrue(nextDay.away(back + 1))
        assertFalse(nextDay.away(back + 2))
    }

    @Test
    fun `kana the daily cap held back over days practised aren't a break`() {
        val today = day + 6
        // Slow kana last checked three days ago, still waiting their turn, but practice came yesterday.
        val s = state(learning(row("あ") + row("か"), introduced = day, last = day + 3, millis = 4000), setOf(day + 3, day + 4, day + 5))
        assertEquals(emptySet(), s.lapsedOn(today))
        assertFalse(s.away(today))
    }

    @Test
    fun `days away with nothing overdue hold nothing back`() {
        val today = day + 9
        // Put off to today by slow answers, and a clear kana's weekly check due today: due, but not overdue.
        val progress = learning(row("あ"), introduced = day, last = day + 5, millis = 4000, checkDue = today) +
            mapOf("か" to KanaProgress("か", KanaStage.CLEAR, introducedDay = day, lastDay = day + 2, checkDue = today, passDays = 3, lastMillis = 1000))
        val s = state(progress, setOf(day, day + 2, day + 5))
        assertTrue(s.due(today, noon(today)).isNotEmpty())
        assertFalse(s.away(today))
        assertTrue(s.setOpens(today, noon(today)))
    }

    @Test
    fun `a lapse saves and reads back`() {
        val value = KanaLapse.format(day, setOf("あ", "きゃ"))
        assertEquals(day to setOf("あ", "きゃ"), KanaLapse.parse(value))
        assertEquals(null, KanaLapse.parse("nonsense"))
    }
}
