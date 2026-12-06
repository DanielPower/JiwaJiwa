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
import org.junit.Test

@RunWith(RobolectricTestRunner::class)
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

    // The widths and text sizes at which some line ends right after a ～.
    private fun tildeEnds(text: (String) -> String): List<String> {
        val line = "食べたい: ～たい want to ›"
        var width by mutableStateOf(100)
        var scale by mutableStateOf(1f)
        var layout: TextLayoutResult? = null
        val shown = text(line)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                Box(Modifier.width(width.dp)) { Text(shown, fontSize = 22.sp, onTextLayout = { layout = it }) }
            }
        }
        val bad = mutableListOf<String>()
        for (s in listOf(1f, 2f)) for (w in 60..400 step 3) {
            compose.runOnIdle { scale = s; width = w }
            compose.waitForIdle()
            val l = layout!!
            if ((0 until l.lineCount).any { shown.getOrNull(l.getLineEnd(it, visibleEnd = true) - 1) == '～' }) bad += "scale $s, ${w}dp"
        }
        return bad
    }

    @Test
    fun `no line breaks right after a tilde at any text size or width`() {
        assertEquals(emptyList<String>(), tildeEnds(::wholeWords))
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
