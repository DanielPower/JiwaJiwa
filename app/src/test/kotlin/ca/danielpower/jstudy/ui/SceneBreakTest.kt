package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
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

/** A scene marker shows as one blank line, or column, in the middle of a page and nothing at a page's edge (#2162). */
@RunWith(RobolectricTestRunner::class)
class SceneBreakTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(surface: String) =
        ReadingWord(surface, surface, surface, WordKind.WORD, null, emptyList(), listOf(Ruby(surface, null)))

    private var scenes by mutableStateOf(emptySet<Int>())
    private var page by mutableStateOf(0)

    /** Each paragraph is one short word, its number in kana, so it's one line or column. */
    private val names = listOf("あ", "い", "う", "え", "お", "か", "き", "く", "け", "こ").flatMap { a -> listOf("さ", "し", "す").map { a + it } }

    private fun reading() = StoryReading(
        story = SavedStory(1, "ch1", "Narita", ""),
        paragraphs = names.map { listOf(word(it)) },
        words = emptyMap(),
        statuses = emptyMap(),
        sceneStarts = scenes,
    )

    /** Where each word on the page showing is drawn, by paragraph. */
    private fun shown(): Map<Int, Rect> {
        compose.waitForIdle()
        return compose.onAllNodes(SemanticsMatcher("story text") { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text in names } == true })
            .fetchSemanticsNodes().associate { node -> names.indexOf(node.config[SemanticsProperties.Text].first { it.text in names }.text) to node.boundsInRoot }
            .toSortedMap()
    }

    private fun show(vertical: Boolean) = compose.setContent {
        WithDefaultFonts { Box(Modifier.size(411.dp, 500.dp)) {
            key(page, scenes) {
                if (vertical) VerticalStory(
                    reading = reading(), size = SIZE, family = FontFamily.Default,
                    selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                    onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                    startPage = page, onPageShown = { _, _, _, _, _ -> },
                ) else HorizontalStory(
                    reading = reading(), size = SIZE, family = FontFamily.Default,
                    selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                    onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                    startPage = page, onPageShown = { _, _, _, _, _ -> },
                )
            }
        } }
    }

    /** [along] is how far a paragraph's word is from the page's start: down it, or in from its right. */
    private fun check(vertical: Boolean, along: (Rect) -> Float) {
        show(vertical)
        val plain = shown()
        val step = along(plain.getValue(1)) - along(plain.getValue(0))
        scenes = setOf(2)
        val marked = shown()
        // One blank line before the third paragraph, and nothing else moves but what follows it.
        assertEquals(along(plain.getValue(1)), along(marked.getValue(1)), 1f)
        val blank = along(marked.getValue(2)) - along(plain.getValue(2))
        if (vertical) assertEquals(step, blank, 1f) else assertTrue("$blank of $step", blank > step / 2 && blank <= step)
        assertEquals(along(plain.getValue(3)) + blank, along(marked.getValue(3)), 1f)

        // At the head of the second page it adds nothing.
        scenes = emptySet()
        page = 1
        val second = shown()
        val head = second.keys.first()
        assertTrue(head > 0)
        scenes = setOf(head)
        assertEquals(second, shown())
        // Nor at the foot of the first: the paragraph that starts the next page is the only one the marker is at.
        page = 0
        val first = shown()
        scenes = emptySet()
        assertEquals(shown(), first)
    }

    @Test
    fun `a horizontal page has one blank line at a scene, but none at its head or foot`() = check(vertical = false) { it.top }

    @Test
    fun `a vertical page has one blank column at a scene, but none at its head or foot`() = check(vertical = true) { -it.right }

    private companion object {
        const val SIZE = 22f
    }
}
