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
    fun `days before the first study day say nothing, as they aren't misses`() {
        // Installed on the Wednesday: Monday and Tuesday are before the app (#1330).
        val wednesday = saturday - 3
        compose.setContent { StreakWeek(setOf(wednesday), streak = 1, today = wednesday) }

        compose.onNodeWithContentDescription("Monday, not done").assertDoesNotExist()
        compose.onNodeWithContentDescription("Tuesday, not done").assertDoesNotExist()
        compose.onNodeWithContentDescription("Wednesday, today, done").assertExists()
        compose.onNodeWithContentDescription("Thursday, still to come").assertExists()
        compose.onNodeWithText("M").assertDoesNotExist()
    }

    @Test
    fun `before anything is done, the days before today say nothing either`() {
        val wednesday = saturday - 3
        compose.setContent { StreakWeek(emptySet(), streak = 0, today = wednesday) }

        compose.onNodeWithContentDescription("Tuesday, not done").assertDoesNotExist()
        compose.onNodeWithContentDescription("Wednesday, today, not done yet").assertExists()
    }

    @Test
    fun `the study days grid starts at the first study day's week until it has weeks to show`() {
        val window = heatmapWindow(first = saturday - 7 * 4 - 1, today = saturday + 1, fit = 22)
        assertEquals(LocalDate.of(2026, 11, 1).toEpochDay(), window.firstDay)
        assertEquals(MIN_HEATMAP_WEEKS, window.weeks)
        assertEquals(6, window.shownWeeks)
        assertEquals(false, window.calendar)
    }

    @Test
    fun `a few weeks of study days are just those weeks, as a calendar (#1778)`() {
        val two = heatmapWindow(first = saturday - 1, today = saturday + 1, fit = 22)
        assertEquals(HeatmapWindow(LocalDate.of(2026, 11, 29).toEpochDay(), 2, 2, calendar = true), two)
        val four = heatmapWindow(first = saturday - 7 * 3, today = saturday, fit = 22)
        assertEquals(HeatmapWindow(LocalDate.of(2026, 11, 8).toEpochDay(), CALENDAR_WEEKS, CALENDAR_WEEKS, calendar = true), four)
        // A fifth week is the columns again.
        assertEquals(false, heatmapWindow(first = saturday - 7 * 4, today = saturday, fit = 22).calendar)
    }

    @Test
    fun `a tap on the calendar picks the nearest day, never before the first or after today`() {
        // 32 apart with 28 drawn; two weeks, from Tuesday of the first to Monday of the second.
        fun at(week: Int, column: Int) = nearestCalendarDay(column * 32 + 14f, week * 32 + 14f, 32f, 4f, weeks = 2, from = 2, to = 8)
        assertEquals(3, at(0, 3))
        assertEquals(7, at(1, 0))
        assertEquals(8, at(1, 6))
        assertEquals(2, at(0, 0))
        assertEquals(8, nearestCalendarDay(500f, 500f, 32f, 4f, weeks = 2, from = 2, to = 8))
    }

    @Test
    fun `the study days grid fills the width once the history is longer`() {
        val window = heatmapWindow(first = saturday - 7 * 40, today = saturday, fit = 22)
        assertEquals(22, window.weeks)
        assertEquals(22, window.shownWeeks)
        assertEquals(LocalDate.of(2026, 12, 5).toEpochDay() - 6 - 7L * 21, window.firstDay)
    }

    @Test
    fun `with no study day the grid is this week`() {
        val window = heatmapWindow(first = null, today = saturday, fit = 22)
        assertEquals(LocalDate.of(2026, 11, 29).toEpochDay(), window.firstDay)
        assertEquals(1, window.shownWeeks)
        assertEquals(1, window.weeks)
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
