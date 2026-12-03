package ca.danielpower.jstudy.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaneShownTest {
    @Test
    fun `the pane is always over a story's text`() {
        assertTrue(paneShown(open = false, lesson = false, finished = false, onStamp = false))
    }

    @Test
    fun `a grammar page, the stamp and the summary have no empty pane`() {
        assertFalse(paneShown(open = false, lesson = true, finished = false, onStamp = false))
        assertFalse(paneShown(open = false, lesson = false, finished = false, onStamp = true))
        assertFalse(paneShown(open = false, lesson = false, finished = true, onStamp = false))
    }

    @Test
    fun `anything opened there still shows`() {
        assertTrue(paneShown(open = true, lesson = true, finished = false, onStamp = false))
        assertTrue(paneShown(open = true, lesson = false, finished = true, onStamp = false))
    }

    @Test
    fun `a grammar page keeps the pane once it has opened, so tapping through doesn't shift it`() {
        assertTrue(paneShown(open = false, lesson = true, finished = false, onStamp = false, opened = true))
        assertFalse(paneShown(open = false, lesson = false, finished = false, onStamp = true, opened = true))
    }
}
