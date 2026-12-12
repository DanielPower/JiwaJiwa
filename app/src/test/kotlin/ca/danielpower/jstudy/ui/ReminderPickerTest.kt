package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The reminder's time picker, the app's own in place of Android's clock face (#1837). */
@RunWith(RobolectricTestRunner::class)
class ReminderPickerTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private var set: Int? = null
    private var cancelled = false

    private fun open(start: Int, h24: Boolean) {
        compose.setContent {
            WithDefaultFonts { MaterialTheme { ReminderTimePicker(start, h24, onCancel = { cancelled = true }, onSet = { set = it }) } }
        }
    }

    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    @Test
    fun `a common time is one tap, then Set keeps it as the minute of the day`() {
        open(start = 13 * 60 + 46, h24 = false)
        tap("8:00 PM")
        // The large time and the chip, now picked, both say it.
        assertEquals(2, compose.onAllNodesWithText("8:00 PM").fetchSemanticsNodes().size)
        compose.onNodeWithText("Set").performClick()
        assertEquals(20 * 60, set)
    }

    @Test
    fun `it opens on the time it's given, and Cancel sets nothing`() {
        open(start = 7 * 60 + 30, h24 = false)
        compose.onNodeWithText("7:30 AM").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertTrue(cancelled)
        assertNull(set)
    }

    @Test
    fun `the steppers move the hour and five minutes, and say the whole time to a screen reader`() {
        open(start = 7 * 60 + 3, h24 = false)
        compose.onNodeWithContentDescription("An hour later").performScrollTo().performClick()
        compose.onNodeWithContentDescription("5 minutes later").performScrollTo().performClick()
        val said = compose.onNodeWithContentDescription("5 minutes later").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        assertEquals("8:05 AM", said)
        tap("PM")
        compose.onNodeWithText("PM").assertIsSelected()
        compose.onNodeWithText("Set").performClick()
        assertEquals(20 * 60 + 5, set)
    }

    @Test
    fun `a 24-hour phone gets 24-hour times and no AM or PM`() {
        open(start = 19 * 60 + 30, h24 = true)
        compose.onNodeWithText("19:30").assertExists()
        compose.onNodeWithText("21:00").assertExists()
        compose.onNodeWithText("PM").assertDoesNotExist()
        compose.onAllNodes(SemanticsMatcher("AM chip") { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "AM" } == true })
            .fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    @Test
    fun `the time shown is announced after a chip, but not after a stepper, which says it itself`() {
        open(start = 7 * 60 + 10, h24 = false)
        fun live(time: String) = compose.onNodeWithText(time).fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion) != null
        assertTrue(live("7:10 AM"))
        compose.onNodeWithContentDescription("5 minutes later").performScrollTo().performClick()
        assertFalse(live("7:15 AM"))
        tap("PM")
        assertTrue(live("7:15 PM"))
    }

    @Test
    fun `at text size 2 on a small phone, Set and Cancel are on screen whole, and the choices scroll`() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                WithDefaultFonts {
                    MaterialTheme {
                        Box(Modifier.size(360.dp, 600.dp)) {
                            ReminderTimePicker(7 * 60, h24 = false, onCancel = { cancelled = true }, onSet = { set = it })
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Set").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        // One line each: side by side, "Cancel" broke inside the word.
        listOf("Set", "Cancel").forEach { label ->
            val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            compose.onNodeWithText(label).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(layout)
            assertEquals(label, 1, layout.single().lineCount)
        }
        compose.onNodeWithContentDescription("5 minutes later").performScrollTo().performClick()
        compose.onNodeWithText("Set").performClick()
        assertEquals(7 * 60 + 5, set)
    }
}
