package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Review tab's headline at the warm-ups' stop on a 360 dp phone, where "tomorrow" had been left alone (#1870). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BeforeFirstHeadlineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val line = "Good for today · Warm-up 4 tomorrow"

    private fun lines(scale: Float): List<String> {
        var lines = emptyList<String>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                JStudyTheme(ThemeMode.LIGHT) { WithAppFonts {
                    // The tab's 24 dp padding on each side.
                    Box(Modifier.size(360.dp, 300.dp).padding(horizontal = 24.dp)) { BeforeFirstHeadline(line) { lines = it } }
                } }
            }
        }
        compose.waitForIdle()
        return lines
    }

    @Test
    fun `at text size 1 the break comes after the dot, not before tomorrow`() {
        assertEquals(listOf("Good for today\u00A0·", "Warm-up 4 tomorrow"), lines(1f))
    }

    @Test
    fun `at the largest text, where the run can't fit one line, no word is split`() {
        val shown = lines(2f)
        assertEquals(line.replace(' ', ' ').split(' '), shown.flatMap { it.replace(' ', ' ').split(' ') })
    }

    @Test
    fun `the headline is a heading`() {
        lines(1f)
        compose.onNodeWithText(line).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }
}
