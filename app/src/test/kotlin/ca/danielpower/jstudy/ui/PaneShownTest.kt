package ca.danielpower.jstudy.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaneShownTest {
    @Test
    fun `the pane is always over a story's text and a grammar page`() {
        assertTrue(paneShown(open = false, finished = false, onStamp = false))
    }

    @Test
    fun `the stamp and the summary have no empty pane`() {
        assertFalse(paneShown(open = false, finished = false, onStamp = true))
        assertFalse(paneShown(open = false, finished = true, onStamp = false))
    }

    @Test
    fun `anything opened there still shows`() {
        assertTrue(paneShown(open = true, finished = false, onStamp = true))
        assertTrue(paneShown(open = true, finished = true, onStamp = false))
    }
}
