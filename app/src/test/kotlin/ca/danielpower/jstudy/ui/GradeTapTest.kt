package ca.danielpower.jstudy.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GradeTapTest {
    @Test
    fun `a grade tap before the answer shows doesn't count`() {
        assertFalse(gradeTapCounts(revealedAt = null, at = 5_000))
    }

    @Test
    fun `the second tap of a double tap on Show answer doesn't grade the card`() {
        assertFalse(gradeTapCounts(revealedAt = 5_000, at = 5_150))
        assertFalse(gradeTapCounts(revealedAt = 5_000, at = 5_299))
    }

    @Test
    fun `a grade tap once the answer has been up a moment counts`() {
        assertTrue(gradeTapCounts(revealedAt = 5_000, at = 5_300))
        assertTrue(gradeTapCounts(revealedAt = 5_000, at = 9_000))
    }
}
