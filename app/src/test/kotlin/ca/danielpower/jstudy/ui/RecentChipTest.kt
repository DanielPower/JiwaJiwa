package ca.danielpower.jstudy.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import ca.danielpower.jstudy.core.inSentence
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Home's Recent chips, with romaji over the kana not practised yet (#1174). */
@RunWith(RobolectricTestRunner::class)
class RecentChipTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun chip(unread: Set<String>) = compose.setContent {
        WithDefaultFonts {
            Chip("だ / です", "Grammar", Color.Black, Color.Black, fontFamily = FontFamily.Default, unread = unread) {}
        }
    }

    @Test
    fun theChipIsOneButtonReadAsWrittenWithRomajiOverItsKana() {
        chip(setOf("だ", "で", "す"))
        compose.onNodeWithText("だ / です").assertHasClickAction()
        compose.onAllNodesWithText("da", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithText("da").assertCountEquals(0)
    }

    @Test
    fun theChipIsPlainOnceItsKanaArePractised() {
        chip(setOf("ぬ"))
        compose.onAllNodesWithText("da", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun aGrammarChipSaysWhatItIsUnderItsPatternAndIsReadAsOne() {
        compose.setContent {
            WithDefaultFonts {
                Chip(
                    "～中", "Grammar", Color.Black, Color.Black, fontFamily = FontFamily.Default,
                    meaning = inSentence("In the middle of"),
                    spoken = WordSpeech.grammarName("～中", inSentence("In the middle of")),
                ) {}
            }
        }
        compose.onNodeWithText("中, in the middle of").assertHasClickAction()
        compose.onAllNodesWithText("in the middle of", useUnmergedTree = true).assertCountEquals(1)
    }
}
