package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Column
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

    @Test
    fun `a stepper's value takes the same room whatever it says`() {
        compose.setContent {
            WithDefaultFonts {
                JStudyTheme(ThemeMode.LIGHT) {
                    Column {
                        for (v in listOf("5", "12:00 AM")) Stepper("Row", v, "Less $v", "More $v") {}
                    }
                }
            }
        }
        val short = gap("5")
        assertEquals(short.value, gap("12:00 AM").value, 0.5f)
    }
}
