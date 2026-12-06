package ca.danielpower.jstudy.ui

import ca.danielpower.jstudy.core.PathStart
import org.junit.Assert.assertEquals
import org.junit.Test

/** Home's "Start here" line for where the path starts ([startReason]). */
class StartReasonTest {
    @Test
    fun `with the whole path at your level it says so, with no invitation to read from the start`() {
        assertEquals("You already know every word on the path.", startReason(PathStart(5, 0, setOf(2)), invite = true, pathAtLevel = true))
    }

    @Test
    fun `stories folded before the start still invite the quick read`() {
        assertEquals(
            "You already know every word in the stories before it. They're a quick read if you want the story from the start.",
            startReason(PathStart(2, 0), invite = true),
        )
    }
}
