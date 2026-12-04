package ca.danielpower.jstudy.core

import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeRefreshTest {
    private val clock = StudyClock(ZoneOffset.UTC)
    private val noon = LocalDateTime.of(2026, 12, 4, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val progress = ProgressStamp(opened = 1, changes = 120)

    private fun built(at: Long = noon, stamp: ProgressStamp = progress) = HomeBuilt(clock.dayOf(at), at, stamp)

    private fun needed(built: HomeBuilt?, now: Long, stamp: ProgressStamp = progress) =
        HomeRefresh.needed(built, clock.dayOf(now), now, stamp)

    @Test
    fun `a cold start's resume right after building Home keeps it, so Home is built once`() {
        assertFalse(needed(built(), noon + 30))
    }

    @Test
    fun `there's nothing to keep before Home is built`() {
        assertTrue(needed(null, noon))
    }

    @Test
    fun `coming back from a review builds Home again, however soon`() {
        // Each answer writes a log row and the card.
        assertTrue(needed(built(), noon + 1_000, progress.copy(changes = 122)))
    }

    @Test
    fun `coming back from a chapter builds Home again, however soon`() {
        // Finishing it marks the story read, and reading words logs them.
        assertTrue(needed(built(), noon + 1_000, progress.copy(changes = 121)))
    }

    @Test
    fun `a restore or reset builds Home again even at the same count of writes`() {
        assertTrue(needed(built(), noon + 1_000, progress.copy(opened = 2)))
    }

    @Test
    fun `the day rolling over builds Home again, even a second later`() {
        val beforeRollover = LocalDateTime.of(2026, 12, 5, 3, 59, 59).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertTrue(needed(built(beforeRollover), beforeRollover + 2_000))
    }

    @Test
    fun `a Home older than a few seconds is built again, since cards fall due with the clock`() {
        assertFalse(needed(built(), noon + HomeRefresh.FRESH_MS - 1))
        assertTrue(needed(built(), noon + HomeRefresh.FRESH_MS))
    }

    @Test
    fun `a clock set back builds Home again`() {
        assertTrue(needed(built(), noon - 1))
    }
}
