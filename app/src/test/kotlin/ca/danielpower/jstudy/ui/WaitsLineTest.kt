package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StepWord
import ca.danielpower.jstudy.core.StoryRow
import ca.danielpower.jstudy.core.WordsWait
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Home's line over its card while the story on your path waits on words (#946). */
@RunWith(RobolectricTestRunner::class)
class WaitsLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun wait(words: Int): WordsWait {
        val chapter = Chapter(PathStory("white-car/1", "Her first drive", "", emptyList()), 1, null, emptyList())
        val series = PathSeries("white-car", "The White Car", "", emptyList(), listOf(chapter))
        val entry = ChapterEntry(series, chapter, StoryRow(1, chapter.story.id), StepGap((1..7).map { StepWord(it.toLong(), "w$it") }, emptyList(), 6), null)
        return WordsWait(SeriesEntry(series, listOf(entry)), entry, words)
    }

    @Test
    fun `it is one button that reads as a sentence and opens the lock sheet`() {
        var opened = 0
        compose.setContent { MaterialTheme { Box(Modifier.width(360.dp)) { WaitsLine(wait(1)) { opened++ } } } }
        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
        val line = compose.onNodeWithContentDescription("The White Car waits for 1 more word: keep reading, or learn it now.")
        line.assert(SemanticsMatcher("says what tapping it does") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Show which words" })
        line.performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    @Config(fontScale = 2.0f)
    fun `at large text on a narrow phone it wraps whole`() {
        compose.setContent { MaterialTheme { Box(Modifier.width(312.dp)) { WaitsLine(wait(3)) {} } } }
        compose.onNodeWithContentDescription("The White Car waits for 3 more words: keep reading, or learn them now.").assertExists()
    }

    @Test
    fun `with nothing else to read, the waiting card says to tap for the words`() {
        assertEquals("Waits for 1 more word · tap to see which", waitingCardLine(1))
        assertEquals("Waits for 4 more words · tap to see which", waitingCardLine(4))
    }
}
