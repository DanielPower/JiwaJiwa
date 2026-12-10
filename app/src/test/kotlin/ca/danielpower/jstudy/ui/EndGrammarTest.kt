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

/** A finish page's long grammar title leaves its English a line of its own, so Next stays near (#1471). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EndGrammarTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    // The finish page's width on a 360 dp phone, inside its padding.
    private fun height(fontScale: Float, unread: Set<String>) = run {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                WithDefaultFonts {
                    Box(Modifier.width(312.dp).testTag("grammar")) {
                        EndGrammar("～てくれる / ～てあげる / ～てもらう", "Doing for someone", unread)
                    }
                }
            }
        }
        compose.onNodeWithTag("grammar").getUnclippedBoundsInRoot().height
    }

    // Three lines of title and one of English at most; squeezed beside the title, the English took a line a letter.
    private fun fits(fontScale: Float, unread: Set<String> = emptySet()) {
        val height = height(fontScale, unread)
        assertTrue("$height tall", height < (4 * 40 * fontScale).dp)
    }

    @Test
    fun `the longest title takes a few lines at normal text`() = fits(1f)

    @Test
    fun `and at twice the size`() = fits(2f)

    @Test
    fun `and with romaji over it`() = fits(2f, setOf("て", "く", "れ", "る", "あ", "げ", "も", "ら", "う"))
}
