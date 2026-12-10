package ca.danielpower.jstudy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontFamily
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The way on into a chapter comes with the lesson's scroll, not pinned over it, so it can't be tapped before the notes (#895). */
@RunWith(RobolectricTestRunner::class)
class LessonReadButtonTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val topic = GrammarTopic("ta", "～た", "Did", listOf("ta"), "～た says it happened.", PathStory("grammar/ta", "～た", "", emptyList()))
    private val reading = StoryReading(
        story = SavedStory(1, "grammar/ta", "～た", "", emptyList()),
        paragraphs = emptyList(), speakers = emptyList(), words = emptyMap(), statuses = emptyMap(), lesson = topic,
    )

    private fun show(then: NextStep?, tildeSeen: Boolean = false) = compose.setContent {
        MaterialTheme { WithDefaultFonts {
            LessonPage(
                state = Screen.StoryReader(reading, ReaderStyle(), then = then, tildeSeen = tildeSeen), topic = topic, size = 26f, family = FontFamily.Default,
                selected = null, lit = emptySet(), washed = emptySet(), spoken = null,
                onTap = {}, onHold = {}, onBlank = {}, onRead = {}, onPlayLine = {},
            )
        } }
    }

    @Test
    fun `a lesson before a chapter has its read button in the scroll`() {
        show(NextStep(2, "Read chapter 1"))
        compose.onNodeWithText("Read chapter 1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `a lesson opened from the list has no chapter button`() {
        show(null)
        compose.onAllNodes(hasText("Read chapter", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `a folded row on a lesson says whether it's open (#1574)`() {
        // The row "More on …" and "What ～ means" share.
        show(null, tildeSeen = true)
        fun row() = compose.onNodeWithText("What ～ means", substring = true)
        fun state(said: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, said)
        row().performScrollTo().assert(state("Collapsed")).performClick()
        row().assert(state("Expanded"))
    }
}
