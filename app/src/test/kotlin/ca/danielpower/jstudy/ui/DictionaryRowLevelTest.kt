package ca.danielpower.jstudy.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onNodeWithText
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.data.Entry
import ca.danielpower.jstudy.data.WordStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DictionaryRowLevelTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val entry = Entry(1, "猫", "ねこ", "ねこ", 5, ca.danielpower.jstudy.core.StoryGloss(listOf(listOf("cat")), pinnedSense = null))

    private fun show(levels: Boolean, status: WordStatus?) = compose.setContent {
        WithDefaultFonts {
            CompositionLocalProvider(LocalShowLevels provides levels) { DictionaryRowItem(DictionaryRow(entry, status), onClick = {}) }
        }
    }

    @Test
    fun `a row shows its level to a learner who picked a reading level`() {
        show(true, null)
        compose.onNodeWithText("N5").assertExists()
    }

    @Test
    fun `a row shows no level to a learner who picked none`() {
        show(false, null)
        compose.onNodeWithText("N5").assertDoesNotExist()
    }

    @Test
    fun `a started word at mastery 0 shows no bare 0`() {
        show(true, WordStatus(CardState.LEARNING, suspended = false, mastery = 0))
        compose.onNodeWithText("0").assertDoesNotExist()
    }

    @Test
    fun `a started word with mastery shows its number`() {
        show(true, WordStatus(CardState.REVIEW, suspended = false, mastery = 42))
        compose.onNodeWithText("42").assertExists()
    }
}
