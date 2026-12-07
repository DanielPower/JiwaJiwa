package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
// Real text layout: Robolectric's default never wraps a line.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WholeWordsTest {
    @get:Rule val compose = composeRuleWithActivity()

    @Test
    fun japaneseWordsHoldTogetherAndSpacesStillBreak() {
        assertEquals("だ / で⁠す (is)", wholeWords("だ / です (is)"))
        assertEquals("3 new words", wholeWords("3 new words"))
    }

    @Test
    fun `a tilde stays with the word it stands for`() {
        assertEquals("～⁠た⁠い want to", wholeWords("～たい want to"))
        assertEquals("～⁠中", wholeWords("～中"))
        assertEquals("～⁠て⁠た⁠ら or ～⁠な⁠き⁠ゃ", wholeWords("～てたら or ～なきゃ"))
        assertEquals("More on ～⁠た", wholeWords("More on ～た"))
    }

    // The widths and text sizes, from [from] dp wide, at which some line of [shown] ends where [bad] says it mustn't.
    private fun badBreaks(shown: String, size: Int = 22, from: Int = 60, bad: (end: Int) -> Boolean): List<String> {
        var width by mutableStateOf(from)
        var scale by mutableStateOf(1f)
        var layout: TextLayoutResult? = null
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                Box(Modifier.width(width.dp)) { Text(shown, fontSize = size.sp, onTextLayout = { layout = it }) }
            }
        }
        val found = mutableListOf<String>()
        var wrapped = false
        for (s in listOf(1f, 2f)) for (w in from..400 step 3) {
            compose.runOnIdle { scale = s; width = w }
            compose.waitForIdle()
            val l = layout!!
            wrapped = wrapped || l.lineCount > 1
            if ((0 until l.lineCount).any { bad(l.getLineEnd(it, visibleEnd = true)) }) found += "scale $s, ${w}dp"
        }
        assertEquals("nothing wrapped, so nothing was checked", true, wrapped)
        return found
    }

    @Test
    fun `no line breaks right after a tilde at any text size or width`() {
        val shown = wholeWords("食べたい: ～たい want to ›")
        assertEquals(emptyList<String>(), badBreaks(shown) { shown.getOrNull(it - 1) == '～' })
    }

    @Test
    fun `the empty pane's hint never splits its grammar pattern`() {
        val forms = hintForms("～てほしい", romaji = false)
        val shown = "Blue is this chapter's grammar, $forms (want someone to)."
        val inside = shown.indexOf(forms).let { it + 1 until it + forms.length }
        // At the pane's text size, from a width the pattern fits in at twice that.
        assertEquals(emptyList<String>(), badBreaks(shown, size = 14, from = 200) { it in inside })
    }

    @Test
    fun `a hint set a word at a time for romaji keeps its pattern as written`() {
        assertEquals("～てほしい", hintForms("～てほしい", romaji = true))
    }

    @Test
    fun `a pattern name wraps only after its slash`() {
        assertEquals("～\u2060よ\u2060う\u2060に\u2060な\u2060る\u00a0/ ～\u2060よ\u2060う\u2060に\u2060す\u2060る", patternName("～ようになる / ～ようにする"))
        assertEquals("～\u2060に\u2060行\u2060く\u00a0/ ～\u2060に\u2060来\u2060る", patternName("～に行く / ～に来る"))
        assertEquals("～\u2060た\u2060い", patternName("～たい"))
    }

    @Test
    fun `a long pattern name gets the whole row, a short one keeps its caption beside it`() {
        assertEquals(true, stackGrammarRow("～ようになる / ～ようにする", tight = false))
        assertEquals(false, stackGrammarRow("～たい", tight = false))
        assertEquals(true, stackGrammarRow("～たい", tight = true))
    }
}
