package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which quiet line leads where several sit together (#1946), and the kana bar's legend (#1945). */
class QuietLeadsTest {
    @Test
    fun `under Good for today the easy read leads its or lines, else the next chapter, never Keep reviewing (#1946)`() {
        assertEquals(DoneOr.SHORT_READ, doneOrLead(done = true, timeLeft = false, shortRead = true, keep = true, alt = true))
        assertEquals(DoneOr.ALT, doneOrLead(done = true, timeLeft = false, shortRead = false, keep = true, alt = true))
        // Keep reviewing alone with nothing to read leads nothing: there's no choice to weigh.
        assertNull(doneOrLead(done = true, timeLeft = false, shortRead = false, keep = true, alt = false))
        assertNull(doneOrLead(done = true, timeLeft = false, shortRead = false, keep = false, alt = true))
        // "Time left?" already sets the easy read apart, and a card with a button leads with that.
        assertNull(doneOrLead(done = true, timeLeft = true, shortRead = false, keep = true, alt = true))
        assertNull(doneOrLead(done = false, timeLeft = false, shortRead = true, keep = true, alt = true))
    }

    @Test
    fun `the kana progress line colours each count as the bar draws it (#1945)`() {
        val learning = Color.Red
        val clear = Color.Green
        // As held at large text too, its spaces no-break.
        for (shown in listOf("17 learning · 35 clear", "17 learning · 35 clear")) {
            val key = kanaProgressKey(shown, learning, clear)
            assertEquals(shown, key.text)
            val spans = key.spanStyles.associate { key.text.substring(it.start, it.end).replace(' ', ' ') to it.item }
            assertEquals(setOf("17 learning", "35 clear"), spans.keys)
            assertEquals(learning, spans.getValue("17 learning").color)
            assertEquals(clear, spans.getValue("35 clear").color)
            assertEquals(FontWeight.Bold, spans.getValue("35 clear").fontWeight)
        }
    }
}
