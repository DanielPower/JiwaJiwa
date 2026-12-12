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
import ca.danielpower.jstudy.core.Streak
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
        compose.onNodeWithContentDescription("Review, 5 cards due, kana to check").assertIsNotSelected().assert(role(Role.Tab))
        compose.onNodeWithText("5").assertDoesNotExist()
    }

    @Test
    fun `with only kana waiting, the badge is a dot with no number, and says kana`() {
        compose.setContent { WashiNavBar(Tab.HOME, badges = mapOf(Tab.REVIEW to TabBadge(0, kana = true))) {} }

        compose.onNodeWithContentDescription("Review, kana to check").assert(role(Role.Tab))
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
    fun `a rest day keeps the count and says so, and an ended streak offers a new one, never 0 days (#1943)`() {
        val days = (saturday - 12..saturday - 2).toSet()
        compose.setContent { StreakWeek(days, streak = 11, today = saturday) }
        compose.onNodeWithText("11 days").assertExists()
        compose.onNodeWithText("Yesterday was a rest day. One rest day won't break your streak.").assertExists()
    }

    @Test
    fun `two missed days end the streak with no 0 days shown`() {
        val days = (saturday - 12..saturday - 3).toSet()
        compose.setContent { StreakWeek(days, streak = 0, today = saturday) }
        compose.onNodeWithText("0 days").assertDoesNotExist()
        compose.onNodeWithText("Start a new streak today.").assertExists()
    }

    private fun date(month: Int, day: Int) = LocalDate.of(2026, month, day).toEpochDay()

    @Test
    fun `the study days calendar starts on Monday, as Home's streak does (#1807)`() {
        // Three days, Thursday to Saturday: this week alone, from its Monday.
        assertEquals(HeatmapWindow(date(11, 30), 1), heatmapWindow(first = saturday - 2, today = saturday))
        // A Sunday ends its week, as on Home.
        assertEquals(HeatmapWindow(date(11, 30), 1), heatmapWindow(first = saturday - 2, today = saturday + 1))
        assertEquals(Streak.weekOf(saturday + 1), heatmapWindow(first = saturday, today = saturday + 1).firstDay)
    }

    @Test
    fun `a few weeks of study days are those weeks, a row each`() {
        assertEquals(HeatmapWindow(date(11, 9), 4), heatmapWindow(first = date(11, 9), today = saturday))
        assertEquals(HeatmapWindow(date(11, 2), 5), heatmapWindow(first = date(11, 4), today = saturday))
    }

    @Test
    fun `a long history stays a calendar of the latest six weeks, never a block of columns (#1807)`() {
        val latest = HeatmapWindow(date(10, 26), CALENDAR_WEEKS)
        // Ten weeks, and six months.
        assertEquals(latest, heatmapWindow(first = saturday - 7 * 10, today = saturday))
        assertEquals(latest, heatmapWindow(first = saturday - 182, today = saturday))
    }

    @Test
    fun `a tap on the calendar picks the nearest day, never before the first or after today`() {
        // 52 apart across with 48 drawn, 32 down with 28; two weeks, from Tuesday of the first to Monday of the second.
        fun at(week: Int, column: Int) = nearestCalendarDay(column * 52 + 24f, week * 32 + 14f, 52f, 32f, 4f, weeks = 2, from = 1, to = 7)
        assertEquals(3, at(0, 3))
        assertEquals(7, at(1, 0))
        assertEquals(7, at(1, 6))
        assertEquals(1, at(0, 0))
        // In the gap just right of Thursday's square, nearer to it than Friday's.
        assertEquals(3, nearestCalendarDay(3 * 52 + 49f, 14f, 52f, 32f, 4f, weeks = 2, from = 1, to = 7))
        assertEquals(7, nearestCalendarDay(500f, 500f, 52f, 32f, 4f, weeks = 2, from = 1, to = 7))
    }

    @Test
    fun `with no study day the calendar is this week`() {
        assertEquals(HeatmapWindow(date(11, 30), 1), heatmapWindow(first = null, today = saturday))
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
