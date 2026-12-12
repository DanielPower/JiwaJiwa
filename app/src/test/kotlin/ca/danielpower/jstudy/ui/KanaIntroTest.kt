package ca.danielpower.jstudy.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.KanaCourse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    // The full screen before っ and ー has explained them (#1599). ッ has none, so its row keeps an example.
    private fun assertOnlyTheRow(kana: String, does: String, fontScale: Float, example: String? = null) {
        show(kana, fontScale)
        compose.onNodeWithText(does).assertIsDisplayed()
        // No line over the row says it again.
        compose.onAllNodesWithText(does, substring = true).assertCountEquals(1)
        for (gone in listOf("Small", "The dash", "kitte", "raamen")) {
            compose.onAllNodesWithText(gone, substring = true).assertCountEquals(0)
        }
        if (example != null) compose.onNodeWithText(wholeWords(example)).assertIsDisplayed()
        else compose.onAllNodesWithText(" is ", substring = true).assertCountEquals(0)
    }

    @Test
    fun `small tsu's intro is only its row`() = assertOnlyTheRow("っ", "doubles the next sound", 1f)

    @Test
    fun `small tsu's intro is only its row at text size 2`() = assertOnlyTheRow("っ", "doubles the next sound", 2f)

    @Test
    fun `katakana small tsu's intro is its row and example`() = assertOnlyTheRow("ッ", "doubles the next sound", 1f, "アレックス is arekkusu.")

    @Test
    fun `katakana small tsu's intro is its row and example at text size 2`() = assertOnlyTheRow("ッ", "doubles the next sound", 2f, "アレックス is arekkusu.")

    @Test
    fun `the long vowel's intro is only its row`() = assertOnlyTheRow("ー", "makes a vowel long", 1f)

    @Test
    fun `the long vowel's intro is only its row at text size 2`() = assertOnlyTheRow("ー", "makes a vowel long", 2f)

    @Test
    fun `another set keeps its line over its rows`() {
        show("か", 1f)
        compose.onNodeWithText("The k row: k + each vowel. Tap one to hear it.").assertIsDisplayed()
    }

    // At text size 2 the h row's rows run under Practice: the one the foot would cut waits below it whole.
    @Test
    fun `a kana row the foot would cut waits below it whole at text size 2`() {
        val set = KanaCourse.sets.first { "は" in it.kana }
        val step = KanaStep.Intro(set.kana.map { KanaCourse.unit(it)!! }, emptyMap(), 6, KanaCourse.introLine(set), emptyList())
        val lines = FoldLines()
        var fold = 0
        var px = 1f
        var foot by mutableStateOf(300.dp)
        compose.setContent {
            WithDefaultFonts {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    px = LocalDensity.current.density
                    fold = with(LocalDensity.current) { foot.roundToPx() }
                    JStudyTheme(ThemeMode.LIGHT) { KanaIntroList(step, onSay = {}, modifier = Modifier.height(foot + 16.dp), scroll = ScrollState(0), lines = lines) }
                }
            }
        }
        compose.waitForIdle()
        // The foot goes through the middle of the second row, wherever the rows' sizes put it.
        val second = lines.spans.values.sortedBy { it.first }[1]
        compose.runOnIdle { foot = with(Density(px, 2f)) { ((second.first + second.second) / 2).toDp() } }
        compose.waitForIdle()
        // Every row is marked, and some row crosses the foot, so the page stops above it, cutting none.
        assertEquals(set.kana.size, lines.spans.size)
        val cut = foldCut(lines.spans.values, fold)
        assertTrue("a row should cross the foot", cut < fold)
        assertTrue(lines.spans.values.none { (top, bottom) -> top < cut && bottom > cut })
    }
}
