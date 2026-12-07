package ca.danielpower.jstudy.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.onNodeWithText
import ca.danielpower.jstudy.core.NotReviewed
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** あ in the reader: its meaning in the pane, but not a new word that joins your reviews (#1116). */
@RunWith(RobolectricTestRunner::class)
class NotReviewedPaneTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val id = NotReviewed.IDS.first()
    private val entry = Word(id, null, "あ", false, null, 5, listOf(Sense(listOf("int"), listOf("ah", "oh"), null)))
    private val ah = ReadingWord("あ", "あ", "あ", WordKind.WORD, id, emptyList(), listOf(Ruby("あ", null)))
    private val mise = ReadingWord("店", "店", "みせ", WordKind.WORD, 2, emptyList(), listOf(Ruby("店", "みせ")))
    private val reading = StoryReading(
        story = SavedStory(1, "s", "S", "", emptyList()),
        paragraphs = listOf(listOf(ah, mise)),
        words = mapOf(id to entry, 2L to Word(2, "店", "みせ", false, null, 5, listOf(Sense(listOf("n"), listOf("shop"), null)))),
        statuses = emptyMap(),
    )

    @Test
    fun `the pane gives あ's meaning and no New line`() {
        compose.setContent { MaterialTheme { WithDefaultFonts { WordCard(ah, reading, emptySet(), {}, {}, {}, {}, null, {}) } } }
        compose.onNodeWithText("ah; oh", substring = true).assertExists()
        compose.onNodeWithText("New", substring = true).assertDoesNotExist()
    }

    @Test
    fun `あ is plain ink, and counts neither as new nor known`() {
        assertFalse(reading.isUnknown(ah))
        assertTrue(reading.isUnknown(mise))
        assertTrue(reading.hasNewWords)
        assertTrue(reading.knownWords == 0)
    }
}
