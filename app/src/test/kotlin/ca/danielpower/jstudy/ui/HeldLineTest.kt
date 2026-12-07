package ca.danielpower.jstudy.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Home's card lines at large text (#1132). */
@RunWith(RobolectricTestRunner::class)
class HeldLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun aChapterNumberStaysWithTheTitleAndADotWithTheTextBeforeIt() {
        assertEquals("or read The Umbrella Thief\u00a03", heldLine("or read The Umbrella Thief 3"))
        assertEquals("or read Arrival\u00a09 first", heldLine("or read Arrival 9 first"))
        assertEquals("Arrival\u00a0· 4 new words", heldLine("Arrival · 4 new words"))
        assertEquals("or review 41 due", heldLine("or review 41 due"))
    }

    @Test
    fun talkBackReadsTheOrLineAsWritten() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) { WithDefaultFonts { OrLine("read Arrival 9 first") {} } }
        }
        compose.onNodeWithText("or read Arrival 9 first").assertExists()
    }
}
