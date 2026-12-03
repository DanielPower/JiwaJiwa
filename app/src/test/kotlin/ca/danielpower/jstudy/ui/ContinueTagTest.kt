package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ContinueTagTest {
    @Test
    fun `a chapter of one page gives no page number`() {
        assertEquals("Continue", continueTag(resumePage = 0, pages = 1))
    }

    @Test
    fun `a longer chapter says which page of how many`() {
        assertEquals("Continue · page 2 of 3", continueTag(resumePage = 1, pages = 3))
    }

    @Test
    fun `an unknown page count gives the page alone`() {
        assertEquals("Continue · page 1", continueTag(resumePage = 0, pages = 0))
    }
}
