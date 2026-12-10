package ca.danielpower.jstudy.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** On a short phone the reader's pane takes at most 30% of the reader, so large text keeps a few lines a page (#1576). */
@RunWith(RobolectricTestRunner::class)
class ShortPhonePaneTest {
    @get:Rule val compose = composeRuleWithActivity()

    // The reader's height on a 360 × 568 dp phone, under the status and navigation bars, and on a 360 × 640 dp one.
    private val short = 512.dp
    private val normal = 584.dp

    @Test
    fun `at text size 2 on a short phone the pane takes at most 30% of the reader`() {
        assertEquals(short * 0.3f, paneHeight(lesson = false, fontScale = 2f, readerHeight = short))
        assertTrue(paneHeight(lesson = false, fontScale = 2f, readerHeight = short) < paneHeight(lesson = false, fontScale = 2f))
    }

    @Test
    fun `at normal text on a normal phone the pane is as before`() {
        assertEquals(160.dp, paneHeight(lesson = false, fontScale = 1f, readerHeight = normal))
        assertEquals(160.dp, paneHeight(lesson = true, fontScale = 1f, readerHeight = normal))
    }

    @Test
    fun `a lesson's pane is held to the same share`() {
        assertEquals(short * 0.3f, paneHeight(lesson = true, fontScale = 1f, readerHeight = short))
    }

    @Test
    fun `the cap only ever makes the pane shorter`() {
        for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
            for (reader in listOf(400.dp, short, normal, 900.dp)) {
                assertTrue(paneHeight(lesson = false, fontScale = scale, readerHeight = reader) <= paneHeight(lesson = false, fontScale = scale))
            }
        }
    }

    @Test
    fun `a page's top and bottom margins close up at large text, so a short phone's page has room for a second line`() {
        var normalText = 0.dp
        var largeText = 0.dp
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 1f)) { normalText = pagePadding() }
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) { largeText = pagePadding() }
        }
        compose.waitForIdle()
        assertEquals(PAGE_PADDING, normalText)
        assertEquals(PAGE_PADDING / 2, largeText)
    }
}
