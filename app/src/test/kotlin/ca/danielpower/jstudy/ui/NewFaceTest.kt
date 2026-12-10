package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * A finish page's "New face" row has the name's reading over it, as a speaker's label does (#1636), and gives who
 * they are the full width at large text (#1550).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewFaceTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val about = "Runs the ramen shop where Alex works, and doesn't say much."

    private val name = listOf(ReadingWord("大将", "大将", "たいしょう", WordKind.WORD, 1, emptyList(), listOf(Ruby("大将", "たいしょう"))))

    private fun reading(mastery: Int? = null, unreadKana: Set<String> = emptySet()) = StoryReading(
        story = SavedStory(1, "c", "C", ""),
        paragraphs = emptyList(),
        words = emptyMap(),
        statuses = mastery?.let { mapOf(1L to WordStatus(CardState.REVIEW, suspended = false, mastery = it)) }.orEmpty(),
        unreadKana = unreadKana,
    )

    private fun show(fontScale: Float, vararg readings: StoryReading) {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                WithDefaultFonts {
                    // The finish page's width on a 360 dp phone, inside its padding.
                    Column {
                        for (reading in readings) Box(Modifier.width(312.dp).testTag("face")) { NewFace(name, reading, about) }
                    }
                }
            }
        }
    }

    // A screen reader hears the name once, by its reading.
    private fun nameBounds() = compose.onNodeWithText("たいしょう").getUnclippedBoundsInRoot()

    private fun aboutBounds() = compose.onNodeWithText(about).getUnclippedBoundsInRoot()

    private fun heights(vararg readings: StoryReading): List<Float> {
        show(1f, *readings)
        val names = compose.onAllNodesWithText("たいしょう")
        return readings.indices.map { names[it].getUnclippedBoundsInRoot().height.value }
    }

    @Test
    fun `a name has its furigana over it until its word is known`() {
        val (new, known) = heights(reading(), reading(mastery = 80))
        assertTrue("$new should be taller than $known", new > known)
    }

    @Test
    fun `a name with kana not practised has romaji over it, known or not`() {
        val (unpractised, known) = heights(reading(mastery = 80, unreadKana = setOf("た", "い", "しょ", "う")), reading(mastery = 80))
        assertTrue("$unpractised should be taller than $known", unpractised > known)
    }

    @Test
    fun `a reading wider than its name has room on the page, where a speaker's label hangs it into the margin`() {
        compose.setContent {
            WithDefaultFonts {
                Column {
                    NewFace(name, reading(), about)
                    SpeakerLabel(name, reading(), TextStyle(fontSize = 18.sp), 11.sp, FontFamily.Default, Color.Black)
                }
            }
        }
        val names = compose.onAllNodesWithText("たいしょう")
        val inside = names[0].getUnclippedBoundsInRoot().width
        val hanging = names[1].getUnclippedBoundsInRoot().width
        assertTrue("$inside should be wider than $hanging", inside > hanging)
    }

    private fun underTheName(fontScale: Float, reading: StoryReading) {
        show(fontScale, reading)
        assertEquals(compose.onNodeWithTag("face").getUnclippedBoundsInRoot().left, aboutBounds().left)
        assertTrue("beside the name", aboutBounds().top >= nameBounds().bottom)
    }

    @Test
    fun `at normal text who they are sits beside the name`() {
        show(1f, reading())
        assertTrue(aboutBounds().left > nameBounds().right)
    }

    @Test
    fun `at large text it goes under the name at full width`() = underTheName(1.3f, reading())

    @Test
    fun `and at twice the size`() = underTheName(2f, reading())

    @Test
    fun `and with no reading showing`() = underTheName(2f, reading(mastery = 80))
}
