package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onRoot
import ca.danielpower.jstudy.core.WayOn
import ca.danielpower.jstudy.core.KanaCounts
import ca.danielpower.jstudy.data.Summary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The review done screen on the day it says your first words are known (#1637). */
@RunWith(RobolectricTestRunner::class)
class DoneScreenTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val line = "Your first 15 words are known: あっち, 山, わかる and 12 more."

    private val summary = Summary(
        newCards = 0, learning = 0, reviews = 0, streak = 4, activeToday = true, daysAhead = 0,
        reviewedToday = 23, correctToday = 21, today = 100, answersPerDay = emptyMap(), readDays = emptySet(),
        comingUp = List(7) { 0 }, started = true,
        kana = KanaCounts(new = 0, check = 0, clear = 0, total = 105, later = 5, laterAt = 0),
    )

    /** Every text on the screen, in the order TalkBack reads it. */
    private fun read(node: SemanticsNode): List<String> =
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.children.flatMap(::read)

    @Test
    fun `the first words known come right under the title, read as written`() {
        compose.setContent { WithDefaultFonts { DoneScreen(summary, false, line, {}, {}, wayOn = WayOn.None) } }

        val texts = read(compose.onRoot().fetchSemanticsNode())
        assertEquals(
            listOf("Done for now", line, kanaCheckLine(summary.kana), "23 answers today, 91% right", "Home"),
            texts.take(5),
        )
    }

    @Test
    fun `a named word never breaks inside, kanji or kana`() {
        val held = wholeNames("Your first 3 words are known: わかる, 見る and 運転(する).")
        // The only places left to break are the spaces.
        assertEquals(
            listOf("Your", "first", "3", "words", "are", "known:", "わ⁠か⁠る⁠,", "見⁠る", "and", "運⁠転⁠(⁠す⁠る⁠)⁠."),
            held.split(' '),
        )
    }

    @Test
    fun `a rare kanji keeps its two halves together`() {
        assertEquals("𠮟⁠る", wholeNames("𠮟る"))
    }
}
