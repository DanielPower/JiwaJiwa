package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which quiet line leads where several sit together (#1946), and the kana bar's legend (#1945). */
class QuietLeadsTest {
    @Test
    fun `under Good for today the line that opens the finish page's button leads, never Keep reviewing (#1946, #1967)`() {
        assertEquals(DoneOr.ALT, doneOrLead(DoneOr.ALT, lines = 2))
        assertEquals(DoneOr.SHORT_READ, doneOrLead(DoneOr.SHORT_READ, lines = 3))
        // With one line there's no choice to weigh.
        assertNull(doneOrLead(DoneOr.ALT, lines = 1))
        // "Time left?" already sets the easy read apart.
        assertNull(doneOrLead(DoneOr.TIME_LEFT, lines = 2))
        assertNull(doneOrLead(null, lines = 3))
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
