package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class StudyTimeTest {
    private val second = 1_000L
    private val minute = 60_000L

    private fun page(n: Int, chars: Int = 150, chapter: String = "arrival/one") = TimedPage("7:$n", chapter, chars)

    @Test
    fun `a page counts the time it was on screen, up to a cap that grows with its length`() {
        assertEquals(StudyTime.PAGE_FLOOR_MILLIS, StudyTime.pageCap(1))
        assertEquals(20 * second + 100 * 3 * second, StudyTime.pageCap(100))
        assertEquals(StudyTime.PAGE_CEILING_MILLIS, StudyTime.pageCap(1_000))
        assertEquals(StudyTime.LESSON_CAP_MILLIS, StudyTime.pageCap(null))
        assertEquals(45 * second, StudyTime.page(45 * second, 100))
        assertEquals(StudyTime.pageCap(100), StudyTime.page(2 * 60 * minute, 100))
    }

    @Test
    fun `a page left open on the reader counts no more than its cap`() {
        val timer = PageTimer()
        assertNull(timer.show(page(0), 0))
        // An hour on one page while making dinner.
        val idle = timer.show(page(1), 60 * minute)!!
        assertEquals(StudyTime.pageCap(150), idle.millis)
        assertEquals(6 * minute, idle.millis)
        assertTrue(idle.millis < 60 * minute)
    }

    @Test
    fun `a very short page counts at least half a minute's room, and a long one no more than six minutes`() {
        val timer = PageTimer()
        timer.show(page(0, chars = 4), 0)
        assertEquals(25 * second, timer.show(page(1, chars = 600), 25 * second)!!.millis)
        val long = timer.close(25 * second + 20 * minute)!!
        assertEquals(StudyTime.PAGE_CEILING_MILLIS, long.millis)
        val short = PageTimer().apply { show(page(0, chars = 1), 0) }.close(10 * minute)!!
        assertEquals(StudyTime.PAGE_FLOOR_MILLIS, short.millis)
    }

    @Test
    fun `the app in the background or the screen off stops the clock, and it starts again on return`() {
        val timer = PageTimer()
        timer.show(page(0), 0)
        // 40 s reading, then the screen goes off for two hours.
        assertEquals(40 * second, timer.pause(40 * second)!!.millis)
        timer.resume(2 * 60 * minute)
        // 30 s more on the same page once back.
        assertEquals(30 * second, timer.show(page(1), 2 * 60 * minute + 30 * second)!!.millis)
    }

    @Test
    fun `nothing is timed after a pause until the app's back, and a second pause adds nothing`() {
        val timer = PageTimer()
        timer.show(page(0), 0)
        timer.pause(10 * second)
        assertNull(timer.pause(20 * minute))
        assertNull(timer.close(30 * minute))
        // Resumed after the reader was left: still nothing open.
        timer.resume(31 * minute)
        assertNull(timer.close(40 * minute))
    }

    @Test
    fun `the same page laid out again carries on, and the finish stamp's page times nothing`() {
        val timer = PageTimer()
        timer.show(page(0, chars = 150), 0)
        // A new text size: the same page settles again with fewer characters.
        assertNull(timer.show(page(0, chars = 80), 20 * second))
        val first = timer.show(TimedPage("7:2", "arrival/one", 0, timed = false), 50 * second)!!
        assertEquals(50 * second, first.millis)
        assertEquals(80, first.chars)
        assertNull(timer.close(10 * minute))
    }

    @Test
    fun `a clock set back makes a visit count nothing, never less`() {
        val timer = PageTimer()
        timer.show(page(0), 10 * minute)
        assertEquals(0, timer.close(5 * minute)!!.millis)
    }

    @Test
    fun `a lesson is one page, capped as one`() {
        val timer = PageTimer()
        timer.show(TimedPage("9:lesson", null, null), 0)
        assertEquals(StudyTime.LESSON_CAP_MILLIS, timer.show(page(0), 30 * minute)!!.millis)
    }

    @Test
    fun `an answer counts the gap since the one before, or the mean past its cap and with nothing before it`() {
        val at = listOf(0L, 8 * second, 20 * second, 20 * second + 5 * minute, 20 * second + 5 * minute + 9 * second)
        // The first and the one after a five-minute break count 10 s each; the rest their gaps.
        assertEquals(10.0 + 8 + 12 + 10 + 9, StudyTime.answers(at, StudyTime.CARD_CAP_MILLIS, 10.0), 1e-9)
        // A new kana's first answer holds its set's pages, counted apart.
        assertEquals(4.0 + 4.0 + 12, StudyTime.answers(listOf(0L, 60 * second, 72 * second), StudyTime.KANA_CAP_MILLIS, 4.0, listOf(false, true, false)), 1e-9)
        // A clock set back between two answers.
        assertEquals(10.0 + 10.0, StudyTime.answers(listOf(60 * second, 0L), StudyTime.CARD_CAP_MILLIS, 10.0), 1e-9)
    }

    @Test
    fun `today's time is the answers' gaps, the set pages and the reading timed`() {
        val pace = SittingPace.DEFAULT
        val cards = (0 until 10).map { CardAnswer(it * 7 * second, true) }
        val kana = (0 until 5).map { KanaAnswer(10 * minute + it * 3 * second, true) }
        val read = ReadToday(1, 4 * minute, setOf("arrival/one"))
        val seconds = pace.spentToday(kana, cards, sets = 1, read = read)
        assertEquals(pace.cardSeconds + 9 * 7 + pace.kanaSeconds + 4 * 3 + SittingPace.SET_PAGES_SECONDS + 240, seconds, 1e-9)
    }

    @Test
    fun `a chapter finished without the reader's timing falls back to your reading pace, else the fixed rate`() {
        val pace = SittingPace.DEFAULT
        val chapter = ChapterLength(words = 100, chars = 300)
        val none = ReadToday(1)
        // Nothing measured yet (day one, or a read before this came in): 9 s a counted word.
        assertEquals(900.0, pace.spentToday(emptyList(), emptyList(), 0, none, listOf(chapter)), 1e-9)
        // Five pages at 0.4 s a character (150 a minute).
        val fast = (1..5).fold(ReadingPace()) { p, _ -> p.plus(PageTime("arrival/one", 150, 60 * second)) }
        assertEquals(0.4, fast.secondsPerChar!!, 1e-9)
        assertEquals(120.0, pace.spentToday(emptyList(), emptyList(), 0, none, listOf(chapter), fast), 1e-9)
    }

    @Test
    fun `your reading pace is the median of your last pages, leaving out lessons and pages too short to tell`() {
        var pace = ReadingPace()
        repeat(4) { pace = pace.plus(PageTime("c", 100, 50 * second)) }
        assertNull(pace.secondsPerChar)
        pace = pace.plus(PageTime(null, null, 4 * minute)).plus(PageTime("c", 10, 30 * second))
        assertNull(pace.secondsPerChar)
        // One page left open to its cap doesn't move the median.
        pace = pace.plus(PageTime("c", 100, StudyTime.pageCap(100)))
        assertEquals(0.5, pace.secondsPerChar!!, 1e-9)
        // It keeps the last 30: a reader who speeds up is read as they are now.
        repeat(ReadingPace.KEEP) { pace = pace.plus(PageTime("c", 100, 30 * second)) }
        assertEquals(0.3, pace.secondsPerChar!!, 1e-9)
        assertEquals(pace, ReadingPace.parse(pace.format()))
    }

    @Test
    fun `today's reading starts again from nothing on a new day, and keeps the chapters it timed`() {
        val t = ReadToday(5).plus(PageTime("a/one", 100, minute), 5).plus(PageTime(null, null, minute), 5)
        assertEquals(ReadToday(5, 2 * minute, setOf("a/one")), t)
        assertEquals(t, ReadToday.parse(t.format()))
        assertEquals(ReadToday(6, minute, setOf("b/two")), t.plus(PageTime("b/two", 100, minute), 6))
        assertEquals(ReadToday(6), t.on(6))
        assertNull(ReadToday.parse("rubbish"))
    }
}
