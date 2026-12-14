package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A chapter's vertical pages share one right edge, so the text doesn't shift as you turn them (#2146, #2150). */
@RunWith(RobolectricTestRunner::class)
class VerticalEdgeTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(surface: String) =
        ReadingWord(surface, surface, surface, WordKind.WORD, null, emptyList(), listOf(Ruby(surface, null)))

    @Test
    fun `every page of a chapter has one right edge, with speakers' names or without`() {
        // Pages of narration alone, then pages of named lines, whose narrow columns make them wider.
        val narration = List(12) { word("ながいたび") }
        val reading = StoryReading(
            story = SavedStory(1, "ch1", "Narita", ""),
            paragraphs = List(6) { narration } + List(20) { listOf(word("ただいま")) },
            speakers = List(6) { null } + List(20) { "ユキ" },
            words = emptyMap(),
            statuses = emptyMap(),
        )
        var page by mutableStateOf(0)
        var pages = 0
        compose.setContent {
            Box(Modifier.size(411.dp, 700.dp)) {
                key(page) {
                    VerticalStory(
                        reading = reading, size = SIZE, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                        onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                        startPage = page, onPageShown = { _, count, _, _, _ -> pages = count - 1 },
                    )
                }
            }
        }
        compose.waitForIdle()
        // Where each page's first column ends on the right, and whether that column is a name.
        val edges = generateSequence(0) { it + 1 }.takeWhile { it < pages }.map { n ->
            page = n
            compose.waitForIdle()
            val first = compose.onAllNodes(SemanticsMatcher("story text") { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "ユキ" || it.text.startsWith("ながい") || it.text.startsWith("ただい") } == true
            }).fetchSemanticsNodes().maxBy { it.boundsInRoot.right }
            val named = first.config[SemanticsProperties.Text].any { it.text == "ユキ" }
            named to first.boundsInRoot.right
        }.toList()
        assertTrue(edges.any { it.first })
        assertTrue(edges.any { !it.first })
        // A name stands in from its column's edge by the room that sets it off (VerticalStory's NAME_SPACE, in cells).
        val inset = 0.15f * SIZE * 1.15f
        val columns = edges.map { (named, right) -> if (named) right + inset else right }
        for (edge in columns) assertEquals("$edges", columns.first(), edge, 1f)
    }

    private companion object {
        const val SIZE = 22f
    }
}
