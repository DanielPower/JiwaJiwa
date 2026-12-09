package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import ca.danielpower.jstudy.core.Chapter
import ca.danielpower.jstudy.core.ChapterEntry
import ca.danielpower.jstudy.core.NextHeld
import ca.danielpower.jstudy.core.PathSeries
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.StepGap
import ca.danielpower.jstudy.core.StoryRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A finish page whose story's next chapter is locked says why, with the way to its lock sheet; and Next names a library story as Read does (#1425). */
@RunWith(RobolectricTestRunner::class)
class NextHeldLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val chapter3: ChapterEntry = run {
        val stories = (1..3).map { PathStory("miho/$it", "Miho $it", "", emptyList()) }
        val path = PathSeries("miho", "Miho's Manga", "", emptyList(), stories.mapIndexed { n, s -> Chapter(s, n + 1, null, emptyList()) })
        ChapterEntry(path, path.chapters[2], StoryRow(2, "miho/3"), StepGap(emptyList(), emptyList(), 0), null)
    }

    private fun opensSheet(line: String, said: String, action: String) {
        var opened = 0
        compose.setContent { WithDefaultFonts { NextHeldLine(NextHeld(line, chapter3, words = if (action == "Show which words") 1 else null)) { opened++ } } }
        compose.onNodeWithContentDescription(said).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
                SemanticsMatcher("says what it does") { it.config.getOrNull(SemanticsActions.OnClick)?.label == action },
        ).performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `a chapter waiting on a word says Home's line and opens its sheet`() =
        opensSheet("Miho's Manga waits for 1 more word: keep reading, or learn it now", "Miho's Manga waits for 1 more word: keep reading, or learn it now.", "Show which words")

    @Test
    fun `a chapter waiting on grammar says why and opens its sheet`() =
        opensSheet("Miho's Manga, Ch. 3: waits on the ～たら lesson", "Miho's Manga, Ch. 3: waits on the ～たら lesson.", "Show why")

    @Test
    fun `a library story is Next on your path, as the Read tab heads it, and Next to read once the path's read`() {
        assertEquals("Next on your path: The Bakery on the Hill", libraryNextLabel("The Bakery on the Hill", pathDone = false))
        assertEquals("Next to read: The Umbrella Thief", libraryNextLabel("The Umbrella Thief", pathDone = true))
    }
}
