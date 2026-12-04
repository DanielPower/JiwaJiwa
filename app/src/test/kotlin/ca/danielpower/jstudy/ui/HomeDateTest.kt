package ca.danielpower.jstudy.ui

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeDateTest {
    private val day = LocalDate.of(2026, 12, 4)

    @Test
    fun `the date is in English, in the order the region writes it`() {
        assertEquals("Fri, Dec 4", homeDate(day, Locale.US))
        // ICU versions differ on the comma after the day of the week in British English.
        assertTrue(homeDate(day, Locale.UK).matches(Regex("Fri,? 4 Dec")))
    }

    @Test
    fun `a phone set to another language still gets an English date`() {
        assertEquals("Fri, Dec 4", homeDate(day, Locale.JAPAN))
    }
}
