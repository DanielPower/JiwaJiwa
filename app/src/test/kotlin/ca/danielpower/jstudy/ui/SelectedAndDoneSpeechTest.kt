package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontFamily
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What's selected and what's done, as a screen reader is told it (#680). */
@RunWith(RobolectricTestRunner::class)
class SelectedAndDoneSpeechTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val saturday = LocalDate.of(2026, 12, 5).toEpochDay()

    private fun role(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    @Test
    fun `the tab you're on is selected, and the badge is said after its tab's name`() {
        compose.setContent { WashiNavBar(Tab.HOME, badges = mapOf(Tab.REVIEW to TabBadge(5, kana = true))) {} }

        compose.onNodeWithText("Home").assertIsSelected().assert(role(Role.Tab))
        compose.onNodeWithText("Read").assertIsNotSelected()
        compose.onNodeWithContentDescription("Review, 5 cards due, kana to practice").assertIsNotSelected().assert(role(Role.Tab))
        compose.onNodeWithText("5").assertDoesNotExist()
    }

    @Test
    fun `with only kana waiting, the badge is a dot with no number, and says kana`() {
        compose.setContent { WashiNavBar(Tab.HOME, badges = mapOf(Tab.REVIEW to TabBadge(0, kana = true))) {} }

        compose.onNodeWithContentDescription("Review, kana to practice").assert(role(Role.Tab))
        compose.onNodeWithText("0").assertDoesNotExist()
    }

    @Test
    fun `the graph's range says which is on`() {
        var all = false
        compose.setContent { RangeToggle(all) { all = it } }

        compose.onNodeWithText("30 days").assertIsSelected().assert(role(Role.RadioButton))
        compose.onNodeWithText("All").assertIsNotSelected().performClick()
        assertEquals(true, all)
    }

    @Test
    fun `each day of the streak is one stop saying whether it's done`() {
        compose.setContent { StreakWeek(setOf(saturday - 5, saturday), streak = 1, today = saturday) }

        compose.onNodeWithContentDescription("Monday, done").assertExists()
        compose.onNodeWithContentDescription("Tuesday, not done").assertExists()
        compose.onNodeWithContentDescription("Saturday, today, done").assertExists()
        compose.onNodeWithContentDescription("Sunday, still to come").assertExists()
        compose.onNodeWithText("✓").assertDoesNotExist()
        compose.onNodeWithText("M").assertDoesNotExist()
    }

    @Test
    fun `today with nothing done yet says so`() {
        assertEquals("Saturday, today, not done yet", dayLabel(saturday, saturday, done = false))
    }

    @Test
    fun `a read chapter's tick says Read, and a lock is only said where its row doesn't`() {
        compose.setContent {
            Column {
                ReadTick()
                RowLock(said = true)
                RowLock(said = false)
            }
        }

        compose.onNodeWithContentDescription("Read").assertExists()
        compose.onNodeWithText("✓").assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Locked").assertCountEquals(1)
    }

    @Test
    fun `a recent item says whether it's a word or grammar`() {
        compose.setContent { Chip("～たい", "Grammar", Color.Black, Color.Black, Color.White, FontFamily.Default) {} }

        compose.onNodeWithText("～たい").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Grammar"))
    }
}
