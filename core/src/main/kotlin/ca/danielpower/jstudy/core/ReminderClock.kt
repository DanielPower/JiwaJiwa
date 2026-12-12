package ca.danielpower.jstudy.core

/**
 * The reminder time picker's arithmetic (#1837), on a minute of the day
 * (0 to 1439), the value the reminder keeps. The picker is a few common
 * times to tap, then an hour and a minutes stepper and, on a 12-hour phone,
 * AM and PM, so any time is a few taps away without a clock face.
 */
object ReminderClock {
    const val DAY = 24 * 60

    /** Minutes move 5 at a time: nobody needs a reminder at 7:03. */
    const val MINUTE_STEP = 5

    /** The common times offered first: morning, lunch, after work, evening, before bed. */
    val PRESETS = listOf(7 * 60, 8 * 60, 12 * 60 + 30, 18 * 60, 20 * 60, 21 * 60)

    /** [minute] an hour later ([steps] > 0) or earlier, round the clock, the minutes kept. */
    fun stepHour(minute: Int, steps: Int): Int = Math.floorMod(minute + steps * 60, DAY)

    /**
     * [minute] with its minutes stepped to the next multiple of [MINUTE_STEP]
     * up or down, so a time opened at 7:03 goes to 7:05 or 7:00. They wrap
     * within the hour (7:55 goes on to 7:00), as the hour has its own stepper.
     */
    fun stepMinutes(minute: Int, steps: Int): Int {
        val hour = Math.floorMod(minute, DAY) / 60
        val m = Math.floorMod(minute, 60)
        val next = when {
            steps > 0 -> (m / MINUTE_STEP + steps) * MINUTE_STEP
            steps < 0 -> ((m + MINUTE_STEP - 1) / MINUTE_STEP + steps) * MINUTE_STEP
            else -> m
        }
        return hour * 60 + Math.floorMod(next, 60)
    }

    fun isPm(minute: Int): Boolean = Math.floorMod(minute, DAY) >= 12 * 60

    /** [minute] moved to the morning or the afternoon, the clock time kept: 7:30 AM to 7:30 PM. */
    fun withPm(minute: Int, pm: Boolean): Int {
        val m = Math.floorMod(minute, DAY)
        return when {
            pm && !isPm(m) -> m + 12 * 60
            !pm && isPm(m) -> m - 12 * 60
            else -> m
        }
    }

    /** The hour as the phone shows it: 19 on a 24-hour phone, 7 on a 12-hour one, 12 for noon and midnight. */
    fun hourShown(minute: Int, h24: Boolean): Int {
        val hour = Math.floorMod(minute, DAY) / 60
        return if (h24) hour else (hour + 11) % 12 + 1
    }

    /** "7:30 PM" or "19:30", by the phone's 12- or 24-hour setting. */
    fun label(minute: Int, h24: Boolean): String {
        val mm = Math.floorMod(minute, 60).toString().padStart(2, '0')
        return if (h24) {
            "${(Math.floorMod(minute, DAY) / 60).toString().padStart(2, '0')}:$mm"
        } else {
            "${hourShown(minute, false)}:$mm ${if (isPm(minute)) "PM" else "AM"}"
        }
    }
}
