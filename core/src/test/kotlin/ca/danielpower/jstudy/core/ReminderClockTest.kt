package ca.danielpower.jstudy.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class ReminderClockTest {
    private fun at(hour: Int, minute: Int) = hour * 60 + minute

    @Test
    fun `the hour steps round the clock and keeps the minutes`() {
        assertEquals(at(8, 30), ReminderClock.stepHour(at(7, 30), 1))
        assertEquals(at(0, 15), ReminderClock.stepHour(at(23, 15), 1))
        assertEquals(at(23, 15), ReminderClock.stepHour(at(0, 15), -1))
    }

    @Test
    fun `minutes step by five, snapping an odd time to the next five either way`() {
        assertEquals(at(7, 35), ReminderClock.stepMinutes(at(7, 30), 1))
        assertEquals(at(7, 25), ReminderClock.stepMinutes(at(7, 30), -1))
        assertEquals(at(7, 5), ReminderClock.stepMinutes(at(7, 3), 1))
        assertEquals(at(7, 0), ReminderClock.stepMinutes(at(7, 3), -1))
    }

    @Test
    fun `minutes wrap within the hour, as the hour has its own stepper`() {
        assertEquals(at(7, 0), ReminderClock.stepMinutes(at(7, 55), 1))
        assertEquals(at(7, 55), ReminderClock.stepMinutes(at(7, 0), -1))
        assertEquals(at(23, 0), ReminderClock.stepMinutes(at(23, 58), 1))
    }

    @Test
    fun `AM and PM move the time half a day and keep the clock time`() {
        assertEquals(at(19, 30), ReminderClock.withPm(at(7, 30), pm = true))
        assertEquals(at(7, 30), ReminderClock.withPm(at(19, 30), pm = false))
        assertEquals(at(19, 30), ReminderClock.withPm(at(19, 30), pm = true))
        assertEquals(at(0, 10), ReminderClock.withPm(at(12, 10), pm = false))
        assertTrue(ReminderClock.isPm(at(12, 0)))
        assertFalse(ReminderClock.isPm(at(0, 0)))
    }

    @Test
    fun `the label follows the phone's 12- or 24-hour setting`() {
        assertEquals("7:30 PM", ReminderClock.label(at(19, 30), h24 = false))
        assertEquals("19:30", ReminderClock.label(at(19, 30), h24 = true))
        assertEquals("12:05 AM", ReminderClock.label(at(0, 5), h24 = false))
        assertEquals("12:00 PM", ReminderClock.label(at(12, 0), h24 = false))
        assertEquals("07:00", ReminderClock.label(at(7, 0), h24 = true))
    }

    @Test
    fun `the new day's hour reads as the other times do, 4 AM on a 12-hour phone and 04 00 on a 24-hour one`() {
        assertEquals("4:00 AM", ReminderClock.label(4 * 60, h24 = false))
        assertEquals("04:00", ReminderClock.label(4 * 60, h24 = true))
        assertEquals("12:00 AM", ReminderClock.label(0, h24 = false))
        assertEquals("11:00 PM", ReminderClock.label(23 * 60, h24 = false))
        assertEquals("23:00", ReminderClock.label(23 * 60, h24 = true))
    }

    @Test
    fun `the common times are in order and all within the day`() {
        assertEquals(ReminderClock.PRESETS.sorted(), ReminderClock.PRESETS)
        assertTrue(ReminderClock.PRESETS.all { it in 0 until ReminderClock.DAY && it % ReminderClock.MINUTE_STEP == 0 })
    }
}
