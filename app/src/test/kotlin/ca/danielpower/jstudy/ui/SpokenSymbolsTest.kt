package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SpokenSymbolsTest {
    @Test
    fun `an arrow between two things is said as to`() {
        assertEquals("Japanese to English", spokenSymbols("Japanese → English"))
        assertEquals("ku · ru to ki · ta", spokenSymbols("ku · ru → ki · ta"))
    }

    @Test
    fun `an arrow pointing the way isn't said`() {
        assertEquals("Full entry", spokenSymbols("Full entry →"))
        assertEquals("Stats", spokenSymbols("Stats ›"))
        assertEquals("Your picks: Food · Change", spokenSymbols("Your picks: Food · Change ›"))
    }

    @Test
    fun `Coming up gives each day its count, from tomorrow`() {
        // A Monday.
        val today = LocalDate.of(2026, 12, 7).toEpochDay()
        assertEquals("Tuesday 12, Wednesday 0, Thursday 3", comingUpSaid(listOf(12, 0, 3), today))
    }
}
