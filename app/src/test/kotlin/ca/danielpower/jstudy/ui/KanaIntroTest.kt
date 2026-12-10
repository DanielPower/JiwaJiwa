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

    // The full screen before っ and ー has explained them, and ッ works as っ does (#1599).
    private fun assertOnlyTheRow(kana: String, does: String, fontScale: Float) {
        show(kana, fontScale)
        compose.onNodeWithText(does).assertIsDisplayed()
        // Nothing over or under the row repeats it, or gives an example word.
        compose.onAllNodesWithText(does, substring = true).assertCountEquals(1)
        for (gone in listOf("Small", "The dash", "kitte", "arekkusu", "raamen")) {
            compose.onAllNodesWithText(gone, substring = true).assertCountEquals(0)
        }
    }

    @Test
    fun `small tsu's intro is only its row`() = assertOnlyTheRow("っ", "doubles the next sound", 1f)

    @Test
    fun `small tsu's intro is only its row at text size 2`() = assertOnlyTheRow("っ", "doubles the next sound", 2f)

    @Test
    fun `katakana small tsu's intro is only its row`() = assertOnlyTheRow("ッ", "doubles the next sound", 1f)

    @Test
    fun `katakana small tsu's intro is only its row at text size 2`() = assertOnlyTheRow("ッ", "doubles the next sound", 2f)

    @Test
    fun `the long vowel's intro is only its row`() = assertOnlyTheRow("ー", "makes a vowel long", 1f)

    @Test
    fun `the long vowel's intro is only its row at text size 2`() = assertOnlyTheRow("ー", "makes a vowel long", 2f)

    @Test
    fun `another set keeps its line over its rows`() {
        show("か", 1f)
        compose.onNodeWithText("The k row: k + each vowel. Tap one to hear it.").assertIsDisplayed()
    }
}
