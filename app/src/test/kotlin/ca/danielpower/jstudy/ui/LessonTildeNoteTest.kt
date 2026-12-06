package ca.danielpower.jstudy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.font.FontFamily
import ca.danielpower.jstudy.core.FormRow
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.LessonForms
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What ～ means opens the first grammar page with a ～ in its title and folds on the ones after (#832). */
@RunWith(RobolectricTestRunner::class)
class LessonTildeNoteTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val topic = GrammarTopic(
        "ta", "～た", "Did", listOf("ta"), "～た says it happened.",
        PathStory("grammar/ta", "～た", "", emptyList()),
        forms = LessonForms(listOf("Word", "Did"), listOf(FormRow("来る", "来た", "came"))),
    )
    private val reading = StoryReading(
        story = SavedStory(1, "grammar/ta", "～た", "", emptyList()),
        paragraphs = emptyList(), speakers = emptyList(), words = emptyMap(), statuses = emptyMap(), lesson = topic,
    )
    private var shown = 0

    private fun show(seen: Boolean) = compose.setContent {
        MaterialTheme { WithDefaultFonts {
            LessonPage(
                state = Screen.StoryReader(reading, ReaderStyle(), tildeSeen = seen), topic = topic, size = 26f, family = FontFamily.Default,
                selected = null, lit = emptySet(), washed = emptySet(), spoken = null,
                onTap = {}, onHold = {}, onBlank = {}, onRead = {}, onPlayLine = {}, onTildeShown = { shown++ },
            )
        } }
    }

    private val note = hasText("～ marks where the word goes", substring = true)

    @Test
    fun `the first lesson with a tilde opens with what it means and says it was shown`() {
        show(seen = false)
        compose.onAllNodes(note).assertCountEquals(1)
        compose.onAllNodes(hasText("What ～ means")).assertCountEquals(0)
        assertEquals(1, shown)
    }

    @Test
    fun `later lessons fold it under a row that opens it`() {
        show(seen = true)
        compose.onAllNodes(note).assertCountEquals(0)
        compose.onNodeWithText("What ～ means").performScrollTo().performClick()
        compose.onAllNodes(note).assertCountEquals(1)
        compose.onNodeWithText("What ～ means").performClick()
        compose.onAllNodes(note).assertCountEquals(0)
        assertEquals(0, shown)
    }
}
