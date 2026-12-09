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

    /**
     * One visit to kana practice on [d], as the app runs it: the lapse saved before the first answer, a sitting
     * from Home, and on into today's sets while the sitting goes on. Every answer is right and quick, except the
     * first ask today of any kana [miss] picks. Returns the progress after, and how the last sitting ended.
     */
    private fun visit(start: KanaState, d: Long, miss: (String) -> Boolean = { false }): Pair<KanaState, AfterSitting.Done> {
        val now = noon(d)
        var state = start.lapsedOn(d).takeIf { it.isNotEmpty() }?.let { start.copy(lapse = KanaLapse(d, it)) } ?: start
        val asked = HashSet<String>()
        var more = false
        while (true) {
            val opens = more || state.setOpens(d, now)
            val set = if (opens) state.nextSet(d).orEmpty().mapNotNull { KanaCourse.unit(it) } else emptyList()
            val plan = state.sittingPlan(d, now, more = more, withSet = true, warmUp = false, goingOn = more, opensSet = set.isNotEmpty())
            val session = KanaSession(state, d, now, set, random = Random(d))
            val firstRight = HashSet<String>()
            while (true) {
                val q = session.next() ?: break
                val text = q.unit.text
                val first = asked.add(text)
                val wrong = first && miss(text)
                if (first && !wrong) firstRight += text
                session.answer(q, if (wrong) q.options.first { it != q.answer } else q.answer, 1000, now)
            }
            val lapse = state.lapse?.let { l -> l.copy(firstRight = l.firstRight + firstRight.filter { it in l.kana }.associateWith { (l.firstRight[it].orEmpty() + d) }) }
            state = state.copy(
                progress = state.progress + session.practised.associateWith { session.progress(it) },
                kanaDays = state.kanaDays + d,
                lapse = lapse,
            )
            when (val next = state.afterSitting(plan, d, now, session.practised)) {
                AfterSitting.GoOn -> more = true
                is AfterSitting.Done -> return state to next
            }
        }
    }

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
    fun `checks left over a missed day come before any new kana, and nothing promises them`() {
        val today = day + 2
        val s = state(metOnDayOne, setOf(day))
        assertEquals((row("あ") + row("か")).toSet(), s.lapsedOn(today))
        assertTrue(s.away(today))
        assertTrue(s.todaysSets(today).isEmpty())
        assertFalse(s.setOpens(today, noon(today)))
        assertEquals(0, s.extraNew(today))
        val counts = s.counts(today, noon(today))
        assertEquals(0, counts.new)
        assertEquals(0, counts.held)
        assertEquals(10, counts.check)
        // The sitting starts on the checks alone, ready to open the set once they're back.
        val plan = s.sittingPlan(today, noon(today), more = false, withSet = true, warmUp = false, goingOn = false, opensSet = false)
        assertEquals(SittingPlan(awayHeld = true), plan)
        // No "Learn 5 more" and no more warm-ups meanwhile: the offer isn't made, and says why.
        val offer = s.offer(today, 5)
        assertEquals(KanaOffer.Kind.AWAY, offer.kind)
        assertFalse(offer.made)
        assertEquals(offer, s.stopOffer(today, 5))
        assertEquals("After a break, today starts with the kana you've met already. New kana come once most of them are right.", offer.line)
    }

    @Test
    fun `checks that bring most of them back open the day's set in the same sitting`() {
        val today = day + 4
        val (after, done) = visit(state(metOnDayOne, setOf(day)), today)
        assertEquals(row("さ").size, after.newOn(today))
        assertFalse(after.away(today))
        assertTrue(done.offer?.kind != KanaOffer.Kind.AWAY)
        // Eight of ten right first time is most.
        val eight = (row("あ") + row("か")).take(8).toSet()
        val (most, _) = visit(state(metOnDayOne, setOf(day)), today) { it !in eight }
        assertEquals(row("さ").size, most.newOn(today))
    }

    @Test
    fun `checks that don't end the sitting saying why, and the set waits for a day that brings them back`() {
        val today = day + 4
        // Seven of ten right first time: not most.
        val seven = (row("あ") + row("か")).take(7).toSet()
        val (after, done) = visit(state(metOnDayOne, setOf(day)), today) { it !in seven }
        assertEquals(0, after.newOn(today))
        assertEquals(0, done.more)
        assertEquals(KanaOffer(0, KanaOffer.Kind.AWAY), done.offer)
        assertTrue(after.away(today))
        // A later sitting that day, checking none of them, says nothing more.
        val plan = after.sittingPlan(today, noon(today), more = false, withSet = true, warmUp = false, goingOn = false, opensSet = false)
        assertEquals(AfterSitting.Done(0), after.afterSitting(plan, today, noon(today) + 3_600_000L, emptyList()))
        // The next day isn't a new break, but the set still waits on the three: right this time, it opens.
        assertTrue(after.away(today + 1))
        val (next, _) = visit(after, today + 1)
        assertEquals(row("さ").size, next.newOn(today + 1))
    }

    @Test
    fun `a learner who practises every other day keeps getting new kana for two weeks`() {
        var s = visit(state(emptyMap(), emptySet()), day).first
        for (d in (day + 2)..(day + 14) step 2) {
            assertTrue(s.lapsedOn(d).isNotEmpty(), "day ${d - day} follows a day off with checks overdue")
            s = visit(s, d).first
            assertTrue(s.newOn(d) > 0, "day ${d - day} brings new kana")
        }
    }

    @Test
    fun `a learner who practises every third day keeps getting new kana for two weeks`() {
        var s = visit(state(emptyMap(), emptySet()), day).first
        for (d in (day + 3)..(day + 15) step 3) {
            assertTrue(s.lapsedOn(d).isNotEmpty(), "day ${d - day} follows days off with checks overdue")
            s = visit(s, d).first
            assertTrue(s.newOn(d) > 0, "day ${d - day} brings new kana")
        }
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
