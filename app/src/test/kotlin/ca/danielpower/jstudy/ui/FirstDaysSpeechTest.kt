package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The long runs of stops in a learner's first days, each now said in one or a few (#1574). */
@RunWith(RobolectricTestRunner::class)
class FirstDaysSpeechTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) =
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { content() } } }

    private fun said() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        .fetchSemanticsNodes().map { node -> node.config[SemanticsProperties.Text].joinToString { it.text } }

    @Test
    fun `setup's romaji sample is one stop`() {
        show { RomajiExample("ついに") }

        assertEquals(listOf("ついに, with romaji over the kana you don't know yet"), said())
    }

    @Test
    fun `the vowel lesson's chart is a stop a row`() {
        show { SoundChart() }

        val rows = said()
        assertEquals(11, rows.size)
        assertEquals("Vowels: a, i, u, e, o", rows[0])
        assertEquals("k row: ka, ki, ku, ke, ko", rows[1])
        // The gaps in the grid aren't said, and the odd sounds are said as written.
        assertEquals("t row: ta, chi, tsu, te, to", rows[3])
        assertEquals("w row: wa, o", rows[9])
        assertEquals("On its own: n", rows[10])
    }

    @Test
    fun `Home's recent kana are one button, big enough to tap`() {
        var opened = 0
        // Few enough for one line of chips, which alone is under 48 dp.
        show { RecentKana(listOf("あ", "い", "う")) { opened++ } }

        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
        compose.onAllNodesWithText("あ").assertCountEquals(0)
        compose.onNodeWithContentDescription("3 kana this week, open the Kana chart")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun `a group of words is said with its count`() {
        assertEquals("2 new words", wordGroupSaid("New", 2, isNew = true))
        assertEquals("1 new word", wordGroupSaid("New", 1, isNew = true))
        assertEquals("Seen to known, 3 words", wordGroupSaid("Seen → known", 3, isNew = false))
        assertEquals("Looked up, 1 word", wordGroupSaid("Looked up", 1, isNew = false))
    }

    @Test
    fun `I know this names its word`() {
        assertEquals("I know 日本", knewButtonSaid(false, "日本").text)
        assertEquals("Undo, I know 日本", knewButtonSaid(true, "日本").text)
        assertEquals("I know 運転する", knewButtonSaid(false, "運転(する)").text)
    }
}
