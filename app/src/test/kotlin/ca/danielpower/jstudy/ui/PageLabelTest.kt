package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageLabelTest {
    @Test
    fun `a chapter of one page reads one of one, not one of two`() {
        assertEquals("1 / 1", pageLabel(current = 0, count = 2))
    }

    @Test
    fun `the stamp's page is left out of the count and has no number`() {
        assertEquals("3 / 3", pageLabel(current = 2, count = 4))
        assertNull(pageLabel(current = 3, count = 4))
    }
}
