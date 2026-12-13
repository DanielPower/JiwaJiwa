package ca.danielpower.jstudy.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A lesson's empty pane is a slim strip, and an open one stays clear of the word that opened it and the Read button (#1832). */
class LessonStripTest {
    // A 360 × 640 dp phone's reader under its status bar and gesture bar.
    private val shortReader = 560.dp

    @Test
    fun `an empty lesson pane takes far less than a quarter of a small phone`() {
        for (scale in listOf(1f, 1.3f, 2f)) {
            val strip = lessonStripHeight(scale)
            assertTrue("$strip at $scale", strip < paneHeight(lesson = true, fontScale = scale, readerHeight = shortReader))
            assertTrue("$strip at $scale", strip <= 640.dp * 0.1f)
        }
    }

    @Test
    fun `the strip grows with the text, so its line still fits`() {
        assertTrue(lessonStripHeight(1.3f) > lessonStripHeight(1f))
        assertTrue(lessonStripHeight(2f) > lessonStripHeight(1.3f))
        // Bodies of text are 20sp a line: the strip holds one with room to spare.
        assertTrue(lessonStripHeight(2f) >= 40.dp + 16.dp)
    }

    @Test
    fun `a word below the open pane moves nothing`() {
        assertEquals(0f to 0f, reveal(tapTop = 200f, covered = 120f, scrolled = 500f))
    }

    @Test
    fun `a word under the open pane scrolls back into sight`() {
        assertEquals(80f to 0f, reveal(tapTop = 40f, covered = 120f, scrolled = 500f))
    }

    @Test
    fun `a word in a lesson's first lines pushes the lesson down only by what scrolling can't`() {
        assertEquals(30f to 50f, reveal(tapTop = 40f, covered = 120f, scrolled = 30f))
        assertEquals(0f to 80f, reveal(tapTop = 40f, covered = 120f, scrolled = 0f))
    }

    @Test
    fun `the foot's fade stops under a Read button that ends inside it`() {
        // A 400px view, a 48px fade: a button ending at 380 keeps the fade to the last 20.
        assertEquals(380f, fadeTop(400f, 48f, 380f))
    }

    @Test
    fun `the fade is as before with no button inside it`() {
        assertEquals(352f, fadeTop(400f, 48f, null))
        // Above the fade, or cut off by the foot anyway.
        assertEquals(352f, fadeTop(400f, 48f, 300f))
        assertEquals(352f, fadeTop(400f, 48f, 420f))
    }

    @Test
    fun `a Read button the foot cuts off ends the fade above it, so it stays solid`() {
        // A 400px view; the button runs 350 to 420, past the foot.
        assertEquals(350f, fadeEnd(400f, 350f, 420f))
    }

    @Test
    fun `no fade end is moved for a button that fits or is out of sight`() {
        assertEquals(null, fadeEnd(400f, 300f, 380f))
        assertEquals(null, fadeEnd(400f, 450f, 500f))
        assertEquals(null, fadeEnd(400f, null, null))
    }
}
