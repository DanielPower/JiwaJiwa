package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.Word
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** At text size 2.0 the word pane shows the first meaning under the word, before its status line (#953). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp")
class WordPaneLargeTextTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val tsuyoi = Word(
        1, "強い", "つよい", false, null, 3,
        listOf(Sense(listOf("adj-i"), listOf("strong", "powerful"), null), Sense(listOf("adj-i"), listOf("good at"), null)),
    )
    private val word = ReadingWord("強い", "強い", "つよい", WordKind.WORD, 1, emptyList(), listOf(Ruby("強", "つよ"), Ruby("い", null)))
    private val reading = StoryReading(
        story = SavedStory(1, "s", "S", "", emptyList()),
        paragraphs = listOf(listOf(word)), words = mapOf(1L to tsuyoi),
        statuses = mapOf(1L to WordStatus(CardState.REVIEW, false, 40)),
    )

    private fun show(fontScale: Float, hint: String? = null, height: Dp = 180.dp) = compose.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            MaterialTheme { WithDefaultFonts {
                // The pane's height at the reader: 180dp is shorter than the card at 2.0.
                Box(Modifier.width(360.dp).height(height)) {
                    WordCard(word, reading, emptySet(), {}, {}, {}, {}, null, {}, hint)
                }
            } }
        }
    }

    @Test
    fun `at text size 2 the first meaning is inside the pane, above the status line`() {
        show(2f)
        val meaning = compose.onNodeWithText("strong; powerful").getBoundsInRoot()
        val status = compose.onNodeWithText("mastery", substring = true).getBoundsInRoot()
        assertTrue("meaning ${meaning.bottom} should fit in 180dp", meaning.bottom <= 180.dp)
        assertTrue("status should follow the meaning", status.top >= meaning.bottom)
    }

    @Test
    fun `at text size 2 the opening word's instruction is whole in the pane, above the word`() {
        // The reader's pane at text size 2.0.
        val height = paneHeight(lesson = false, fontScale = 2f)
        show(2f, TAP_INTRO, height)
        val hint = compose.onNodeWithText(TAP_INTRO).getBoundsInRoot()
        // The title is said by its reading.
        val title = compose.onNodeWithText("つよい").getBoundsInRoot()
        val meaning = compose.onNodeWithText("strong; powerful").getBoundsInRoot()
        assertTrue("hint ${hint.bottom} should end above the fade in $height", hint.bottom <= height - 28.dp)
        assertTrue("the word should follow the hint", title.top >= hint.bottom)
        assertTrue("meaning ${meaning.bottom} should fit in $height", meaning.bottom <= height)
    }

    @Test
    fun `at text size 2 on a short phone the word and its first meaning are in the capped pane`() {
        // A 360 × 568 dp phone's reader is about 512dp tall, and the pane takes 30% of it (#1576).
        val height = paneHeight(lesson = false, fontScale = 2f, readerHeight = 512.dp)
        show(2f, height = height)
        val title = compose.onNodeWithText("つよい").getBoundsInRoot()
        val meaning = compose.onNodeWithText("strong; powerful").getBoundsInRoot()
        assertTrue("the word should start in the pane", title.top >= 0.dp)
        assertTrue("meaning ${meaning.bottom} should fit in $height", meaning.bottom <= height)
    }

    @Test
    fun `at normal size the instruction stays under the meanings`() {
        // Tall enough that nothing is scrolled out of view.
        show(1f, TAP_INTRO, 400.dp)
        val hint = compose.onNodeWithText(TAP_INTRO).getBoundsInRoot()
        val meaning = compose.onNodeWithText("good at").getBoundsInRoot()
        assertTrue(hint.top >= meaning.bottom)
    }

    @Test
    fun `at normal size the status line stays above the meanings`() {
        show(1f)
        val meaning = compose.onNodeWithText("strong; powerful").getBoundsInRoot()
        val status = compose.onNodeWithText("mastery", substring = true).getBoundsInRoot()
        assertTrue(status.bottom <= meaning.top)
    }
}
