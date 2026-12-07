package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A note too long for the pane says there's more below (#1111). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp")
class NoteMoreTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val reading = StoryReading(
        story = SavedStory(1, "s", "S", "", emptyList()),
        paragraphs = emptyList(), words = emptyMap(), statuses = emptyMap(),
    )

    private fun show(lines: Int) = compose.setContent {
        MaterialTheme { WithDefaultFonts {
            Box(Modifier.width(360.dp).height(180.dp)) {
                NoteCard(List(lines) { listOf(LessonPiece.English("line$it")) }, reading, FontFamily.Default)
            }
        } }
    }

    @Test
    fun `a note that fits has no cue`() {
        show(1)
        compose.onNodeWithTag(MORE_CUE).assertDoesNotExist()
    }

    @Test
    fun `a long note has a cue, and its end is still there for a screen reader`() {
        show(20)
        compose.onNodeWithTag(MORE_CUE).assertExists()
        compose.onNodeWithText("line19").assertExists()
    }

    @Test
    fun `the cue goes at the end of the note`() {
        show(20)
        compose.onNodeWithText("line19").performScrollTo()
        // The last stretch is only the padding under the note.
        compose.onNodeWithTag(MORE_CUE).assertDoesNotExist()
    }
}
