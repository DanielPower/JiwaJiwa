package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.width
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every Settings stepper is the same width, so "4:00 AM" doesn't crowd its buttons while "5" has room (#1997). */
@RunWith(RobolectricTestRunner::class)
class StepperWidthTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun gap(value: String): Dp {
        val less = compose.onNodeWithContentDescription("Less $value").getUnclippedBoundsInRoot()
        val more = compose.onNodeWithContentDescription("More $value").getUnclippedBoundsInRoot()
        return more.left - less.right
    }

    private val VALUES = listOf("5", "Off", "2000", "120 min", "12:00 AM")

    @Test
    fun `a stepper's value takes the same room whatever it says`() {
        compose.setContent {
            WithDefaultFonts {
                JStudyTheme(ThemeMode.LIGHT) {
                    Column {
                        for (v in VALUES) Stepper("Row", v, "Less $v", "More $v") {}
                    }
                }
            }
        }
        val first = gap(VALUES.first())
        for (v in VALUES) assertEquals(v, first.value, gap(v).value, 0.5f)
    }

    @Test
    fun `and at twice the text size too, wide enough for the widest value`() {
        compose.setContent {
            WithDefaultFonts {
                JStudyTheme(ThemeMode.LIGHT) {
                    val d = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(d.density, 2f)) {
                        Column {
                            for (v in VALUES) Stepper("Row", v, "Less $v", "More $v") {}
                            Text("12:00 AM", Modifier.testTag("widest"), fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
        val first = gap(VALUES.first())
        for (v in VALUES) assertEquals(v, first.value, gap(v).value, 0.5f)
        // The gap holds the widest value with its padding.
        assertTrue(first.value >= compose.onNodeWithTag("widest").getUnclippedBoundsInRoot().width.value)
    }
}
