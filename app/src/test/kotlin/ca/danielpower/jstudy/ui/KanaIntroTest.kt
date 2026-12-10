package ca.danielpower.jstudy.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import ca.danielpower.jstudy.core.KanaCourse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A new set's intro, after its lesson if it has one. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class KanaIntroTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun show(kana: String, fontScale: Float) {
        val set = KanaCourse.sets.first { kana in it.kana }
        val step = KanaStep.Intro(set.kana.map { KanaCourse.unit(it)!! }, emptyMap(), 11, KanaCourse.introLine(set), emptyList())
        compose.setContent {
            WithDefaultFonts {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    JStudyTheme(ThemeMode.LIGHT) { KanaIntroList(step, onSay = {}) }
                }
            }
        }
    }

    // The full screen before it has explained small っ, with きて and きって to hear (#1599).
    private fun assertOnlyTheRow(fontScale: Float) {
        show("っ", fontScale)
        compose.onNodeWithText("doubles the next sound").assertIsDisplayed()
        compose.onAllNodesWithText("Small っ", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("kitte", substring = true).assertCountEquals(0)
    }

    @Test
    fun `small tsu's intro is only its row`() = assertOnlyTheRow(1f)

    @Test
    fun `small tsu's intro is only its row at text size 2`() = assertOnlyTheRow(2f)

    @Test
    fun `another set keeps its line over its rows`() {
        show("か", 1f)
        compose.onNodeWithText("The k row: k + each vowel. Tap one to hear it.").assertIsDisplayed()
    }
}
