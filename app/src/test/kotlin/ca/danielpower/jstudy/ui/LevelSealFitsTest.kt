package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import ca.danielpower.jstudy.data.levelLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The card's level seal draws every label whole, at any text size, on a narrow phone (#2014: "Other" read "Oth" at 2.0). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real glyph widths: the default mode measures every string a few pixels wide
class LevelSealFitsTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val labels = (0..5).map { levelLabel(it) }.distinct()
    private val scales = listOf(1f, 1.5f, 2f)

    @Test
    fun `every label is drawn whole on one line inside its seal at each text size`() {
        compose.setContent {
            WithDefaultFonts {
                JStudyTheme(ThemeMode.LIGHT) {
                    val d = LocalDensity.current
                    Column {
                        for (scale in scales) CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                            for (label in labels) {
                                // 320 dp: the narrowest supported width, as a card's row has it.
                                Row(Modifier.width(320.dp)) {
                                    Spacer(Modifier.weight(1f))
                                    Box(Modifier.testTag("seal $label $scale")) { LevelSeal(label) }
                                }
                            }
                        }
                    }
                }
            }
        }
        for (scale in scales) for (label in labels) {
            val what = "$label at $scale"
            val seal = compose.onNodeWithTag("seal $label $scale")
            val text = seal.onChildren()[0]
            val results = mutableListOf<TextLayoutResult>()
            text.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!.invoke(results)
            val r = results.single()
            assertEquals(what, 1, r.lineCount)
            assertFalse("$what loses letters", r.multiParagraph.didExceedMaxLines)
            assertFalse("$what is cut", r.isLineEllipsized(0))
            assertTrue("$what is drawn narrower than its text", r.size.width >= r.multiParagraph.maxIntrinsicWidth.toInt())
            val sealBox = seal.getUnclippedBoundsInRoot()
            assertTrue("$what: text ${text.getUnclippedBoundsInRoot().width} wider than seal ${sealBox.width}", text.getUnclippedBoundsInRoot().width < sealBox.width)
            assertTrue("$what: seal is off the card", sealBox.right <= 320.dp)
        }
    }
}
