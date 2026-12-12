package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.data.ReaderStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Two small-screen layout rules from the 360 × 640 pass (#1835, #1836). */
@RunWith(RobolectricTestRunner::class)
class SmallScreenFitsTest {
    @get:Rule val compose = composeRuleWithActivity()

    @Test
    fun `at normal text the Size and Font rows sit together, not at either end of the pane (#1836)`() {
        compose.setContent {
            MaterialTheme { WithDefaultFonts { Box(Modifier.width(360.dp).height(160.dp)) { ReaderMenu(ReaderStyle(), {}, direction = false, directionNew = false) } } }
        }
        val size = compose.onNodeWithText("Size").getBoundsInRoot()
        val font = compose.onNodeWithText("Font").getBoundsInRoot()
        // A row is 38 dp tall: the gap between them is a few dp, where spread over the pane it was close to 100.
        val gap = font.top - size.bottom
        assertTrue("the rows are $gap apart", gap < 30.dp)
        // The pair sits in the pane's middle.
        assertEquals(80f, ((size.top + font.bottom) / 2).value, 12f)
    }

    @Test
    fun `Practice and I know these share a row until the largest text sizes (#1835)`() {
        val stacked = mutableMapOf<Float, Boolean>()
        compose.setContent {
            for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) { stacked[scale] = stackPracticeButtons() }
            }
        }
        compose.waitForIdle()
        assertFalse(stacked.getValue(1f))
        assertFalse("1.3 keeps them side by side, so a lesson has room for another row", stacked.getValue(1.3f))
        assertTrue(stacked.getValue(2f))
    }
}
