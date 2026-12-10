package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Text that falls into different pages keeps you at the words you were reading, not the page number (#1526). */
@RunWith(RobolectricTestRunner::class)
class ReaderKeepsPlaceTest {
    @get:Rule val compose = composeRuleWithActivity()

    // A word a paragraph, so how many fit a page turns on the text's size alone.
    private val reading = StoryReading(
        story = SavedStory(1, "ch1", "New Year", ""),
        paragraphs = List(40) { listOf(ReadingWord("語$it", "語$it", "語$it", WordKind.WORD, null, emptyList(), listOf(Ruby("語$it", null)))) },
        words = emptyMap(),
        statuses = emptyMap(),
    )

    private data class Shown(val page: Int, val pages: Int, val first: Pair<Int, Int>?, val at: Pair<Int, Int>?)

    private var shown: Shown? = null
    private var size by mutableStateOf(32f)
    private var fontScale by mutableStateOf(1f)
    private var vertical by mutableStateOf(false)

    @Composable
    private fun Reader(open: Pair<Int, Int>?) {
        val density = LocalDensity.current.density
        CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
            Box(Modifier.size(320.dp, 480.dp)) {
                val place = rememberSaveable { mutableStateOf(open) }
                val onShown = { page: Int, pages: Int, first: Pair<Int, Int>?, at: Pair<Int, Int>?, _: Int -> shown = Shown(page, pages, first, at) }
                if (vertical) {
                    VerticalStory(
                        reading = reading, size = size, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                        onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                        startPage = 0, onPageShown = onShown, place = place,
                    )
                } else {
                    HorizontalStory(
                        reading = reading, size = size, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                        onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                        startPage = 0, onPageShown = onShown, place = place,
                    )
                }
            }
        }
    }

    private fun open(at: Pair<Int, Int>?) {
        compose.setContent { WithDefaultFonts { Reader(at) } }
        compose.waitForIdle()
    }

    private fun change(what: () -> Unit): Shown {
        compose.runOnIdle(what)
        compose.waitForIdle()
        return shown!!
    }

    private fun assertReading(paragraph: Int) {
        compose.onNodeWithText("語$paragraph").assertIsDisplayed()
        assertEquals(paragraph to 0, shown!!.at)
        assertTrue("not on the stamp", shown!!.page < shown!!.pages - 1)
    }

    @Test
    fun `a smaller size shows the page with the word you were at, not the same page number or the stamp`() {
        // Late in the chapter, so the old page number is past the end of the new pages, even with a large
        // text page's gaps closed up (#1532).
        open(36 to 0)
        val large = shown!!
        val small = change { size = 16f }
        // The old page number is past the end of the new pages: it would have been the stamp.
        assertTrue(large.page >= small.pages - 1)
        assertReading(36)
    }

    @Test
    fun `going back to the old size goes back to the old page`() {
        open(24 to 0)
        val before = shown!!
        change { size = 16f }
        change { size = 24f }
        assertReading(24)
        assertEquals(before.page, change { size = 32f }.page)
        assertReading(24)
    }

    @Test
    fun `turning the page moves the place, which a new size then keeps`() {
        open(null)
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val turned = shown!!
        assertEquals(2, turned.page)
        assertEquals(turned.first, turned.at)
        change { size = 16f }
        assertReading(turned.first!!.first)
    }

    @Test
    fun `vertical text, and changing direction, keep the place too`() {
        vertical = true
        open(24 to 0)
        change { size = 16f }
        assertReading(24)
        change { vertical = false }
        assertReading(24)
        change { vertical = true }
        assertReading(24)
    }

    @Test
    fun `the phone's text size changing, which rebuilds the screen, keeps the place`() {
        val restoration = StateRestorationTester(compose)
        fontScale = 2f
        restoration.setContent { WithDefaultFonts { Reader(null) } }
        compose.waitForIdle()
        repeat(6) {
            compose.onRoot().performTouchInput { swipeLeft() }
            compose.waitForIdle()
        }
        val large = shown!!
        assertNotEquals(0, large.page)
        fontScale = 1f
        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertReading(large.at!!.first)
    }

    @Test
    fun `a reader on the stamp stays on it, and turns back into the text`() {
        open(ON_STAMP)
        assertEquals(shown!!.pages - 1, shown!!.page)
        val small = change { size = 16f }
        assertEquals(small.pages - 1, small.page)
        val large = change { size = 40f }
        assertEquals(large.pages - 1, large.page)
        compose.onRoot().performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(shown!!.pages - 2, shown!!.page)
    }
}
