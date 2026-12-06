package ca.danielpower.jstudy.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a screen reader is given for setup's two reading directions (#682). */
@RunWith(RobolectricTestRunner::class)
class DirectionSpeechTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun reads(vararg texts: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.Text, texts.map { AnnotatedString(it) })

    @Test
    fun `each direction is read by its name alone, not its sample`() {
        var vertical by mutableStateOf(false)
        compose.setContent {
            WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { DirectionChoices(vertical) { vertical = it } } }
        }
        compose.onNodeWithText("Horizontal").assert(isSelectable()).assert(reads("Horizontal", "Left to right")).assertIsSelected()
        compose.onNodeWithText("Vertical").assert(reads("Vertical", "Columns right to left")).performClick().assertIsSelected()
        assertTrue(vertical)
    }
}
