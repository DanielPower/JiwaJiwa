package ca.danielpower.jstudy.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import ca.danielpower.jstudy.core.MasteryRules
import ca.danielpower.jstudy.core.Pace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The words the first days' pass gave the app (#1863, #1854), held to what the code does. */
@RunWith(RobolectricTestRunner::class)
class NewcomerLinesTest {
    @get:Rule val compose = composeRuleWithActivity()

    @Test
    fun `the legend's week and month are mastery's thresholds`() {
        assertEquals("known is a week's stability", 7, MasteryRules.stabilityDays(MasteryRules.HIDE_AT))
        assertEquals("mastered is a month's", 30, MasteryRules.stabilityDays(MasteryRules.OFF_AT))
        val (known, mastered) = WORD_STAGES.map { it.second }.drop(1)
        assertTrue(known, "a week" in known)
        assertTrue(mastered, "a month" in mastered)
    }

    @Test
    fun `under Review, the words are fresh only when the sitting is just them`() {
        assertEquals(REVIEW_FRESH, reviewFreshLine(3, Pace(3, 20, 3, 20)))
        assertEquals(REVIEW_FRESH, reviewFreshLine(3, Pace(3, 20, 1, 20, reviewsAhead = 2)))
        assertEquals("older reviews mixed in", REVIEW_INCLUDING, reviewFreshLine(3, Pace(3, 20, 30, 20, reviewsAhead = 3)))
        assertNull("a chapter that started no words says nothing", reviewFreshLine(0, Pace(0, 20, 4, 20)))
    }

    @Test
    fun `the 済 seal is read as Done, not as its kanji`() {
        compose.setContent { WithDefaultFonts { DoneSeal() } }
        compose.onNodeWithContentDescription("Done").assertExists()
        compose.onAllNodesWithText("済").assertCountEquals(0)
    }
}
