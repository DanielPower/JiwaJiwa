package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The ring of a streak day with nothing done, which all but vanished in dark theme (#1575). */
class StreakRingTest {
    @Test
    fun `in dark theme an empty day's ring stands out at 3 to 1, past or still to come`() {
        for (future in listOf(false, true)) {
            val ring = Dark.emptyDayRing(future)
            for (surface in Dark.readingSurfaces()) {
                val ratio = contrast(ring.compositeOver(surface), surface)
                assertTrue("future $future: $ratio", ratio >= CUE_CONTRAST)
            }
        }
    }

    @Test
    fun `in dark theme it's the day letters' ink, faded`() {
        val ring = Dark.emptyDayRing(future = false)
        assertEquals(Dark.onSurfaceVariant, ring.copy(alpha = 1f))
        assertTrue("${ring.alpha}", ring.alpha < 1f)
    }

    @Test
    fun `light theme keeps its divider rings, fainter for a day still to come`() {
        assertEquals(Light.outlineVariant, Light.emptyDayRing(future = false))
        assertEquals(Light.outlineVariant.copy(alpha = 0.5f), Light.emptyDayRing(future = true))
    }
}
