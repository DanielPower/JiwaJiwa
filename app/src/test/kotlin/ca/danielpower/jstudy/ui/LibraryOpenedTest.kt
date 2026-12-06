package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.SeriesEntry
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StoryKind
import ca.danielpower.jstudy.core.StoryRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A library story that just opened (#904): the end page's link to it, and its "New" mark in the library. */
@RunWith(RobolectricTestRunner::class)
class LibraryOpenedTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val sora: SeriesEntry = run {
        val stories = (1..2).map { PathStory("sora/$it", "Sora $it", "", emptyList()) }
        val path = PathSeries(
            "sora", "Sora's First Term", "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) },
            kind = StoryKind.LIBRARY, genres = listOf("school"),
        )
        SeriesEntry(path, path.chapters.mapIndexed { n, c -> ChapterEntry(path, c, StoryRow(n.toLong(), c.story.id), StepGap(emptyList(), emptyList(), 0), null) })
    }

    @Test
    fun `the end page names the story as one button that opens it`() {
        var opened = 0
        compose.setContent { WithDefaultFonts { LibraryOpenedLink("Sora's First Term") { opened++ } } }
        compose.onNodeWithText("Now open in your Library: Sora's First Term").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
                SemanticsMatcher("says what it opens") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open Sora's First Term" },
        ).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `a story that just opened says New to a screen reader, and others don't`() {
        compose.setContent { WithDefaultFonts { PathRow(sora, null, emptyMap(), new = true) {} } }
        compose.onNodeWithContentDescription("New", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Sora's First Term").assertExists()
    }

    @Test
    fun `without the mark there's no New`() {
        compose.setContent { WithDefaultFonts { PathRow(sora, null, emptyMap()) {} } }
        compose.onNodeWithContentDescription("New", useUnmergedTree = true).assertDoesNotExist()
    }
}
