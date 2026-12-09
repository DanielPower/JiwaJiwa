package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.Genre
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "What do you like to read?" at the library's door (#684): a checkbox a genre, said with its state, then Done or skip. */
@RunWith(RobolectricTestRunner::class)
class GenreSheetTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val genres = listOf(Genre("food", "Food"), Genre("mystery", "Mystery"), Genre("romance", "Romance"))

    private fun boxes() = compose.onAllNodes(SemanticsMatcher("checkbox") { it.config.getOrNull(SemanticsProperties.Role) == Role.Checkbox })
        .fetchSemanticsNodes().map { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") to n.config.getOrNull(SemanticsProperties.ToggleableState)
        }

    @Test
    fun `each genre is a checkbox read with its hint and whether it's ticked, and Done keeps the ticked ones`() {
        var done: List<String>? = null
        compose.setContent { MaterialTheme { GenreSheet(genres, liked = setOf("mystery")) { done = it } } }
        assertEquals(
            listOf(
                "Food Cooking, eating out and the people who feed you." to ToggleableState.Off,
                "Mystery Small puzzles and things that go missing." to ToggleableState.On,
                // A genre with no hint is just its name.
                "Romance" to ToggleableState.Off,
            ),
            boxes(),
        )
        compose.onNodeWithText("Food").performClick()
        compose.onNodeWithText("Done").performClick()
        // In the library's order, whatever order they were ticked in.
        assertEquals(listOf("food", "mystery"), done)
    }

    @Test
    fun `Done waits for a pick, and Anything is fine skips with none`() {
        var done: List<String>? = null
        compose.setContent { MaterialTheme { GenreSheet(genres, liked = emptySet()) { done = it } } }
        compose.onNodeWithText("Done").assertIsNotEnabled()
        compose.onNodeWithText("Anything is fine").performClick()
        assertEquals(emptyList<String>(), done)
        compose.onNodeWithText("Food").performClick()
        compose.onNodeWithText("Done").assertIsEnabled()
    }

    @Test
    fun `the card asks the question, with a way to pick and a way to dismiss it (#1426)`() {
        var picked = 0
        var skipped = 0
        compose.setContent { MaterialTheme { GenreAskCard(onPick = { picked++ }, onSkip = { skipped++ }) } }
        compose.onNodeWithText(GENRES_QUESTION).assertIsDisplayed()
        compose.onNodeWithText("Pick what you like").performClick()
        assertEquals(1 to 0, picked to skipped)
        compose.onNodeWithText("Anything is fine").performClick()
        assertEquals(1 to 1, picked to skipped)
    }

    @Test
    fun `the buttons stay on screen below a list too long to fit`() {
        val many = (1..30).map { Genre("g$it", "Genre $it") }
        compose.setContent { MaterialTheme { Box(Modifier.height(300.dp)) { GenreSheet(many, liked = emptySet()) {} } } }
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNodeWithText("Anything is fine").assertIsDisplayed()
        compose.onNodeWithText("Genre 30").assertIsNotDisplayed()
        compose.onNodeWithText("Genre 30").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsDisplayed()
    }
}
