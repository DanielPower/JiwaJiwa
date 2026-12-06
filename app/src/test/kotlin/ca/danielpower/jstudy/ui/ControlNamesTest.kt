package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.danielpower.jstudy.core.Card
import ca.danielpower.jstudy.core.Direction
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What a screen reader calls controls that show only a symbol, and what kind it says they are (#681). */
@RunWith(RobolectricTestRunner::class)
class ControlNamesTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { Column { content() } } } }
    }

    private fun role(role: Role) = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    private fun state(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

    @Test
    fun `the reminder row is one switch with the reminder's name`() {
        var on by mutableStateOf(false)
        show { ReminderSwitch(on) { on = it } }
        compose.onNode(isToggleable()).assert(role(Role.Switch)).assertIsOff().performClick()
        compose.onNodeWithText("Daily reminder").assert(role(Role.Switch)).assertIsOn()
    }

    @Test
    fun `a stepper's buttons say what they change and its value`() {
        var words by mutableStateOf(20)
        show { Stepper("New words per day", "$words", "Fewer new words per day", "More new words per day") { words += it * 5 } }
        compose.onNodeWithContentDescription("More new words per day").assert(role(Role.Button)).assert(state("20")).performClick()
        compose.onNodeWithContentDescription("Fewer new words per day").assert(role(Role.Button)).assert(state("25"))
        compose.onNodeWithText("+").assertDoesNotExist()
        compose.onNodeWithText("−").assertDoesNotExist()
        // Said with the buttons, so not a stop of its own.
        compose.onNodeWithText("25").assertDoesNotExist()
    }

    @Test
    fun `a choice of one is a radio button`() {
        show { WashiChip(selected = true, onClick = {}, label = "Dark") }
        compose.onNodeWithText("Dark").assert(role(Role.RadioButton)).assertIsSelected().assertHasClickAction()
    }

    @Test
    fun `a filter that combines with others stays a check box`() {
        show { WashiChip(selected = true, onClick = {}, label = "N5", combines = true) }
        compose.onNodeWithText("N5").assert(role(Role.Checkbox))
    }

    private val inAGroup = hasParent(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))

    @Test
    fun `choices of one are grouped, so they're counted as a set`() {
        show {
            KanaKnownChips(KanaKnown.BOTH) {}
            ReadLevelChips(ReadLevel.NONE) {}
            ReaderMenu(ReaderStyle(), {}, direction = true, directionNew = false)
        }
        for (name in listOf("Both", "None", "Sans", "Vertical")) compose.onNodeWithText(name).assert(inAGroup)
        compose.onNodeWithContentDescription("Small").assert(inAGroup)
    }

    @Test
    fun `each text size has its own name`() {
        var style by mutableStateOf(ReaderStyle(size = ReaderStyle.SIZES[1]))
        show { ReaderMenu(style, { style = it }, direction = false, directionNew = false) }
        compose.onNodeWithContentDescription("Medium").assert(role(Role.RadioButton)).assertIsSelected()
        compose.onNodeWithContentDescription("Small").assert(role(Role.RadioButton))
        compose.onNodeWithContentDescription("Large").assert(role(Role.RadioButton))
        compose.onNodeWithContentDescription("Largest").performClick().assertIsSelected()
        assertEquals(ReaderStyle.SIZES.last(), style.size)
        compose.onNodeWithText("あ").assertDoesNotExist()
    }

    @Test
    fun `the reader bar's speed and play are named buttons`() {
        show { PlaybackBar(playing = false, rate = 1f, open = false, onPlay = {}, onMenu = {}) }
        compose.onNodeWithContentDescription("Reading speed, 1.0×").assert(role(Role.Button)).assertHasClickAction()
        compose.onNodeWithContentDescription("Read aloud").assert(role(Role.Button)).assertHasClickAction()
        compose.onNodeWithText("1.0×").assertDoesNotExist()
    }

    @Test
    fun `the grade buttons are read as Wrong and Right, without their marks`() {
        val word = Word(1, null, "ついに", true, null, 5, listOf(Sense(emptyList(), listOf("finally"), null)))
        val card = reviewCard(Card(1, word.id, Direction.RECOGNITION), word, 10, null, null)
        val state = Screen.Review(card, revealed = true, furiganaVisible = true, counts = ReviewCounts(1, 0, 0), canUndo = false)
        val actions = ReviewActions(reveal = {}, toggleFurigana = {}, answer = {}, say = {}, openWord = {}, close = {}, undo = {})
        show { ReviewScreen(state, actions) }
        compose.onNodeWithText("Wrong").assert(role(Role.Button))
        compose.onNodeWithText("Right").assert(role(Role.Button))
        compose.onNodeWithText("×").assertDoesNotExist()
        compose.onNodeWithText("○").assertDoesNotExist()
    }
}
