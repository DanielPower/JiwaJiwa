package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A finish page's "New face" row gives who they are the full width at large text (#1550). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewFaceTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val about = "Runs the ramen shop where Alex works, and doesn't say much."

    private fun show(fontScale: Float, romaji: String?) {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                WithDefaultFonts {
                    // The finish page's width on a 360 dp phone, inside its padding.
                    Box(Modifier.width(312.dp).testTag("face")) { NewFace("大将", romaji, about) }
                }
            }
        }
    }

    private fun bounds(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun underTheName(fontScale: Float, romaji: String?) {
        show(fontScale, romaji)
        val left = compose.onNodeWithTag("face").getUnclippedBoundsInRoot().left
        assertEquals(left, bounds(about).left)
        assertTrue("beside the name", bounds(about).top >= bounds("大将").bottom)
        romaji?.let { assertTrue("beside the romaji", bounds(about).top >= bounds(it).bottom) }
    }

    @Test
    fun `at normal text who they are sits beside the name`() {
        show(1f, "taishou")
        assertTrue(bounds(about).left > bounds("taishou").right)
        assertTrue(bounds("taishou").left > bounds("大将").right)
    }

    @Test
    fun `at large text it goes under the name at full width`() = underTheName(1.3f, "taishou")

    @Test
    fun `and at twice the size`() = underTheName(2f, "taishou")

    @Test
    fun `and with no romaji`() = underTheName(2f, null)
}
