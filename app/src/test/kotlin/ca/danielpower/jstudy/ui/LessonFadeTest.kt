package ca.danielpower.jstudy.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** The fade at a lesson's foot stays off its Read button (#1832). */
class LessonFadeTest {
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
