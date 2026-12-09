package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** At large text the pane shows a story's premise or the colour key, never both with one cut off (#1438). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp")
class PanePremiseTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun show(fontScale: Float, premise: String?, movedOn: Boolean) = compose.setContent {
        var moved by remember { mutableStateOf(movedOn) }
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            MaterialTheme { WithDefaultFonts {
                PremiseAndHelp(premise, moved, { moved = true }, 224.dp) { Text("Red words are new.", it) }
            } }
        }
    }

    private fun link() = compose.onNodeWithText("How to read this", substring = true)

    private fun premise() = compose.onNodeWithText("Alex has just landed.")
    private fun help() = compose.onNodeWithText("Red words are new.")

    @Test
    fun `at normal size the premise sits over the help`() {
        show(1f, "Alex has just landed.", movedOn = false)
        premise().assertIsDisplayed()
        help().assertIsDisplayed()
        link().assertDoesNotExist()
    }

    @Test
    fun `at normal size the premise stays after a word or a page turn`() {
        show(1f, "Alex has just landed.", movedOn = true)
        premise().assertIsDisplayed()
        help().assertIsDisplayed()
    }

    @Test
    fun `at large text the premise has the pane to itself at first`() {
        show(2f, "Alex has just landed.", movedOn = false)
        premise().assertIsDisplayed()
        help().assertDoesNotExist()
        link().assertIsDisplayed()
    }

    @Test
    fun `at large text the link swaps the premise for the help`() {
        show(2f, "Alex has just landed.", movedOn = false)
        link().performClick()
        help().assertIsDisplayed()
        premise().assertDoesNotExist()
    }

    @Test
    fun `at large text the help takes over once the learner has moved on`() {
        show(2f, "Alex has just landed.", movedOn = true)
        help().assertIsDisplayed()
        premise().assertDoesNotExist()
    }

    @Test
    fun `on a narrow phone at text size 2 the whole premise and its link are inside the pane`() {
        val long = "Alex has just landed in Japan for a year. A room is waiting in a share house across Tokyo, " +
            "if he can find it. Alex tells this story himself."
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                MaterialTheme { WithDefaultFonts {
                    Box(Modifier.width(360.dp).height(224.dp)) {
                        PremiseAndHelp(long, false, {}, 224.dp, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {}
                    }
                } }
            }
        }
        val bottom = link().getBoundsInRoot().bottom
        assertTrue("link ends at $bottom, past the pane", bottom <= 224.dp)
    }

    @Test
    fun `with no premise the help shows at once`() {
        show(2f, null, movedOn = false)
        help().assertIsDisplayed()
    }
}
