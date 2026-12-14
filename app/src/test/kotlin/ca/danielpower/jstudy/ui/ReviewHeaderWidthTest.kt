package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The review header's flag takes no more width from the card count than it did beside Undo (#2130). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp")
class ReviewHeaderWidthTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun `a three-digit count stays on one line beside the flag at text size 2`() {
        val word = Word(2, "山", "やま", false, emptyList(), 5, listOf(Sense(emptyList(), listOf("mountain"), null)))
        val state = Screen.Review(
            reviewCard(Card(2, 2, Direction.RECOGNITION), word, 10, null, null),
            revealed = false, furiganaVisible = true, counts = ReviewCounts(124, 0, 0), canUndo = false,
        )
        // The flag's room, without the view model the real one needs.
        val actions = ReviewActions({}, {}, {}, {}, {}, {}, {}) { Box(Modifier.size(48.dp)) }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { ReviewScreen(state, actions) } }
            }
        }
        val height = compose.onNodeWithTag(REVIEW_HEADER).getUnclippedBoundsInRoot().height
        // One line of the title at 2.0 is 42 dp.
        assertTrue("the count is $height tall", height < 60.dp)
    }
}
