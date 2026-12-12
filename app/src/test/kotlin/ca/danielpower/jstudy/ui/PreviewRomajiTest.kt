package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * A Read card's preview of a chapter's first line takes two lines at large text so it doesn't end mid-word, and the
 * romaji under it does too: Arrival's ended "shimokitazawa da! tsuini ki…" at text size 2.0.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreviewRomajiTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun heightAt(fontScale: Float): Float {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                // A Read card's text width on a 360 dp phone.
                Box(Modifier.width(300.dp).testTag("romaji")) { PreviewRomaji("shimokitazawa da! tsuini kita!") }
            }
        }
        return compose.onNodeWithTag("romaji").getUnclippedBoundsInRoot().height.value
    }

    @Test
    fun `at text size 2 the preview's romaji goes on to a second line rather than ending mid-word`() {
        // labelMedium's 16 sp line is 32 dp at 2.0: one line would be about that, two about twice it.
        assertTrue(heightAt(2f) > 48f)
    }
}
