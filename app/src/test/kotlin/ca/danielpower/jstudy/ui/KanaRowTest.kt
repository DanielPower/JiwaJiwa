package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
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
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
// Real text layout: Robolectric's default never wraps a line.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h568dp-xhdpi")
class KanaRowTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun show(kana: String, scale: Float): String {
        val (word, meaning) = KanaCourse.examples.getValue(kana)
        val line = KanaCourse.exampleLine(kana, word, word, meaning)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                // The intro's width: the screen less its 24dp sides.
                MaterialTheme { WithDefaultFonts { Box(Modifier.width(312.dp)) { KanaRow(kana, "label", listOf(line), onSay = {}) } } }
            }
        }
        return wholeWords(line)
    }

    private fun lines(shown: String): List<String> {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(shown, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(layouts)
        val l = layouts.single()
        return (0 until l.lineCount).map { shown.substring(l.getLineStart(it), l.getLineEnd(it)) }
    }

    private fun left(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot().left

    // A line may end at a space, or between a phrase's words, never inside a word or its romaji.
    private fun assertWholeWords(shown: String) {
        val lines = lines(shown)
        for (line in lines.dropLast(1)) assertTrue("broke inside a word: $lines", line.last() == ' ' || line.last() == '​')
    }

    @Test
    fun `at large text the example goes under the kana, and no word of it is split`() {
        val shown = show("ざ", 2f)
        assertTrue(left(shown) < left("label"))
        assertWholeWords(shown)
    }

    @Test
    fun `a long katakana word stays whole at large text`() {
        assertWholeWords(show("ピュ", 2f))
    }

    @Test
    fun `at normal text the example stays beside the kana`() {
        val shown = show("ざ", 1f)
        assertEquals(left("label"), left(shown))
    }
}
