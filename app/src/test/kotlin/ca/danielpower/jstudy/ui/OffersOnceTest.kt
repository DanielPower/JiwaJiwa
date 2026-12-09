package ca.danielpower.jstudy.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OffersOnceTest {
    @Test
    fun `the nothing-new link is dropped when the story it names is the opened library story (Ramen Night 3's The Wait)`() {
        assertFalse(offersOnce(next = "ramen-night", branch = "the-wait", nothingNew = "the-wait"))
    }

    @Test
    fun `the nothing-new link is dropped when it names Next's story`() {
        assertFalse(offersOnce(next = "the-wait", branch = null, nothingNew = "the-wait"))
    }

    @Test
    fun `a different story still gets its link`() {
        assertTrue(offersOnce(next = "ramen-night", branch = "the-wait", nothingNew = "rush-hour"))
        assertTrue(offersOnce(next = "ramen-night", branch = null, nothingNew = "the-wait"))
    }
}
