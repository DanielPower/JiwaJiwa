package ca.danielpower.jstudy.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.RubyPiece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The story page's header is short, and keeps its title and subtitle, at large text and on a narrow phone (#869). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp")
class SeriesHeaderTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun show(fontScale: Float, cast: List<String> = listOf("ユキ", "ケン", "サラ", "タロウ"), onBack: () -> Unit = {}) {
        compose.setContent {
            WithDefaultFonts {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    JStudyTheme(ThemeMode.LIGHT) {
                        SeriesHeader("The Share House", "Alex's year in Tokyo, from spring to his flight home.", cast.map { CastName(listOf(listOf(RubyPiece(it, null))), it) }, true, "Chapters · 3 of 24 read", onBack)
                    }
                }
            }
        }
    }

    @Test
    fun `the header keeps its title and subtitle and its Back button works`() {
        var back = 0
        show(1f, onBack = { back++ })
        compose.onNodeWithText("The Share House").assertExists()
        compose.onNodeWithText("Alex's year in Tokyo, from spring to his flight home.").assertExists()
        compose.onNodeWithText("Chapters · 3 of 24 read", ignoreCase = true).assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, back)
    }

    @Test
    fun `the title is a heading`() {
        show(1f)
        val node = compose.onNodeWithText("The Share House").fetchSemanticsNode()
        assertTrue(node.config.getOrNull(SemanticsProperties.Heading) != null)
    }

    @Test
    fun `at normal text the header is about a quarter of a phone or less`() {
        show(1f)
        val h = compose.onRoot().getUnclippedBoundsInRoot().let { it.bottom - it.top }
        assertTrue("header is $h", h < 260.dp)
    }

    @Test
    fun `at text size 2 the header shows everything and still leaves room for the chapters`() {
        show(2f)
        compose.onNodeWithText("The Share House").assertExists()
        compose.onNodeWithText("ユキ").assertExists()
        compose.onNodeWithText("Chapters · 3 of 24 read", ignoreCase = true).assertExists()
        val h = compose.onRoot().getUnclippedBoundsInRoot().let { it.bottom - it.top }
        assertTrue("header is $h", h < 600.dp)
    }
}
