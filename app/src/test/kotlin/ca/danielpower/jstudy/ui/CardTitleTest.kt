package ca.danielpower.jstudy.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Home's lesson card title, with romaji over the kana not practised yet (#1113). */
@RunWith(RobolectricTestRunner::class)
class CardTitleTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private val title = "だ / です, then Ch. 1"

    @Test
    fun theTitleIsReadAsWrittenWithRomajiOverItsKana() {
        compose.setContent { WithDefaultFonts { CardTitle(title, setOf("だ", "で", "す")) } }
        compose.onNodeWithText(title).assertExists()
        // The romaji is drawn, but TalkBack gets no "da" between the kana.
        compose.onAllNodesWithText("da", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithText("da").assertCountEquals(0)
    }

    @Test
    fun theTitleIsPlainOnceItsKanaArePractised() {
        compose.setContent { WithDefaultFonts { CardTitle(title, setOf("ぬ")) } }
        compose.onNodeWithText(title).assertExists()
        compose.onAllNodesWithText("da", useUnmergedTree = true).assertCountEquals(0)
    }
}
