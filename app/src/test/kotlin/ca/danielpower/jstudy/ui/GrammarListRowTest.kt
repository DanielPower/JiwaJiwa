package ca.danielpower.jstudy.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GrammarListRowTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun `a topic not met yet is not a button and says it isn't open yet and where it opens`() {
        compose.setContent {
            WithDefaultFonts { GrammarListRow("～たら", "if, when", seen = false, taught = null, opens = "Opens before The White Car, ch. 2", tight = false, onOpen = {}) }
        }
        compose.onNodeWithContentDescription("Not open yet, opens before The White Car, ch. 2", substring = true).assert(
            SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick) and SemanticsMatcher.keyNotDefined(SemanticsProperties.Role),
        )
        compose.onNode(hasClickAction()).assertDoesNotExist()
    }

    @Test
    fun `the line says where it opens on screen`() {
        compose.setContent {
            WithDefaultFonts { GrammarListRow("～たら", "if, when", seen = false, taught = null, opens = "Opens when a story needs it", tight = true, onOpen = {}) }
        }
        compose.onNodeWithText("Opens when a story needs it", substring = true, useUnmergedTree = true).assertExists()
    }

    @Test
    fun `a met topic is still a button`() {
        compose.setContent {
            WithDefaultFonts { GrammarListRow("～たら", "if, when", seen = true, taught = "Ramen Night 3", opens = null, tight = false, onOpen = {}) }
        }
        compose.onNode(hasClickAction()).assertExists()
    }
}
