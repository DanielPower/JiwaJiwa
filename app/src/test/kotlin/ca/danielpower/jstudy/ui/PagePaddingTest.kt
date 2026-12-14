package ca.danielpower.jstudy.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A story page's margins close up at large text, so a page keeps more lines (#1576). */
@RunWith(RobolectricTestRunner::class)
class PagePaddingTest {
    @get:Rule val compose = composeRuleWithActivity()

    @Test
    fun `a page's top and bottom margins close up at large text, so a page has room for another line`() {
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
