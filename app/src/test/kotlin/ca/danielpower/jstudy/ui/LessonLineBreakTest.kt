package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A lesson's line of dialogue breaks as the reader's speech does (#1787): where the quote would leave closing
 * punctuation alone on a line beside its speaker's name, the name goes above it, whatever the name's length.
 */
@RunWith(RobolectricTestRunner::class)
class LessonLineBreakTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun at(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().let { it.left to it.top }

    @Test
    fun `the ～て lesson's lead keeps its ！」 with 待ってください`() {
        // 「ちょっと待ってください！」 beside アレックス (3.75 characters at 26) in the lesson's 280 dp box on a 360 dp phone,
        // which script lines broke as 「ちょっと / 待ってください / ！」.
        val words = listOf("「", "ちょっと", "待ってください", "！", "」")
        compose.setContent {
            KinsokuFlow(Modifier.width(280.dp), quoteSize = 26.sp) {
                Box(Modifier.size(97.5.dp, 26.dp).testTag("name"))
                words.forEachIndexed { i, w -> Box(Modifier.size((26 * w.length).dp, 26.dp).testTag("word$i").flowText(w)) }
            }
        }
        // The name above, the quote under it a character in, its wrapped line two, and ！」 on 待ってください's line.
        assertEquals(0.dp to 0.dp, at("name"))
        assertEquals(26.dp to 26.dp, at("word0"))
        assertEquals(52.dp to 52.dp, at("word2"))
        assertEquals(234.dp to 52.dp, at("word3"))
        assertEquals(260.dp to 52.dp, at("word4"))
    }

    @Test
    fun `a narrow quote goes under a name shorter than its lines rather than squeeze beside it`() {
        // Arrival's 「うん、アレックスだよ！」 beside アレックス with romaji over both, 108 dp, in the lesson's 331 dp box on a
        // 411 dp phone at 26 (#1853): beside the name it broke as 「うん、 / アレックスだ / よ！」, three lines, and under
        // it took two and the name's. The name's row is shorter than the quote's lines, so the quote goes under it.
        val words = listOf("「", "うん", "、", "アレックス", "だ", "よ", "！", "」")
        compose.setContent {
            KinsokuFlow(Modifier.width(331.dp), quoteSize = 26.sp) {
                Box(Modifier.size(108.dp, 30.dp).testTag("name"))
                words.forEachIndexed { i, w -> Box(Modifier.size((26 * w.length).dp, 40.dp).testTag("word$i").flowText(w)) }
            }
        }
        // The name above, the quote a character in under it, its wrapped line two characters in.
        assertEquals(0.dp to 0.dp, at("name"))
        assertEquals(26.dp to 30.dp, at("word0"))
        assertEquals(52.dp to 70.dp, at("word5"))
    }

    @Test
    fun `a narrow quote stays beside a name as tall as its lines when that's no shorter`() {
        // The same, its name as tall as a line of the quote: under the name it would take as many rows.
        val words = listOf("「", "うん", "、", "アレックス", "だ", "よ", "！", "」")
        compose.setContent {
            KinsokuFlow(Modifier.width(331.dp), quoteSize = 26.sp) {
                Box(Modifier.size(108.dp, 40.dp).testTag("name"))
                words.forEachIndexed { i, w -> Box(Modifier.size((26 * w.length).dp, 40.dp).testTag("word$i").flowText(w)) }
            }
        }
        assertEquals(108.dp to 0.dp, at("word0"))
    }
}
