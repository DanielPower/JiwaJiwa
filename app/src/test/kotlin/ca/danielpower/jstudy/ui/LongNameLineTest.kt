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
 * A lesson's line of dialogue sets a long speaker name as the reader does (#1184, #1752): its quote stays beside it,
 * wrapped lines a character in past the 「, unless it doesn't fit there, when the name goes above and the quote is set
 * as speech under it, a character in from the margin, never at it.
 */
@RunWith(RobolectricTestRunner::class)
class LongNameLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    /** A name [nameWidth] wide, then 「 and words [words] wide, each 20 tall, in a line 200 wide. */
    private fun show(nameWidth: Int, vararg words: Int) = compose.setContent {
        KinsokuFlow(Modifier.width(200.dp), quoteSize = 20.sp) {
            Box(Modifier.size(nameWidth.dp, 20.dp).testTag("name"))
            Box(Modifier.size(20.dp, 20.dp).testTag("quote").flowText("「"))
            words.forEachIndexed { i, w -> Box(Modifier.size(w.dp, 20.dp).testTag("word$i").flowText("あ".repeat(w / 20))) }
        }
    }

    private fun at(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().let { it.left to it.top }

    private fun quote() = at("quote")

    @Test
    fun `a short name has its quote beside it`() {
        show(50)
        assertEquals(50.dp to 0.dp, quote())
    }

    @Test
    fun `a long name keeps its quote beside it, wrapped lines past its 「`() {
        show(100, 40, 40, 40)
        assertEquals(100.dp to 0.dp, quote())
        assertEquals(120.dp to 0.dp, at("word0"))
        // Under the text after the 「, not back at the margin (#1752).
        assertEquals(120.dp to 20.dp, at("word2"))
    }

    @Test
    fun `a long name has its quote under it, a character in, when its first word can't start beside it`() {
        show(150, 80)
        assertEquals(20.dp to 20.dp, quote())
        assertEquals(40.dp to 20.dp, at("word0"))
    }

    @Test
    fun `a long name's quote under it wraps a character past its 「`() {
        show(150, 80, 80, 80)
        assertEquals(20.dp to 20.dp, quote())
        assertEquals(120.dp to 20.dp, at("word1"))
        assertEquals(40.dp to 40.dp, at("word2"))
    }
}
