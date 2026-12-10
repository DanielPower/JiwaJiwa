package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.StoryTotals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Home's one line once the foundation is done (#1486): quiet, not a button, whole at any text size. */
@RunWith(RobolectricTestRunner::class)
class FoundationDoneLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val done = FoundationDone(StoryTotals(190, 40, words = 1050), "The Letter", levels = true)
    private val text = "N5 stories done: 190 chapters, 40 lessons and 1,050 words from the N5 stories. " +
        "Next, The Letter starts the N4 stories, and the Library has more to read whenever you like."

    @Test
    fun `it reads as one sentence and does nothing when tapped`() {
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) { FoundationDoneLine(done) } } }
        compose.onNodeWithText(text).assertExists()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    @Config(fontScale = 2.0f)
    fun `at large text on a narrow phone it wraps whole`() {
        compose.setContent { MaterialTheme { Box(Modifier.width(312.dp)) { FoundationDoneLine(done) } } }
        compose.onNodeWithText(text).assertExists()
    }
}
