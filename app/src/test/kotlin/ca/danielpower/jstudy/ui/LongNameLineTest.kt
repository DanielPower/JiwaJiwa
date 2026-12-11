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
 * A lesson's line of dialogue sets a long speaker name as the reader does (#1184): its quote's wrapped lines carry on
 * from the margin, its start beside the name (#1724), unless even that can't fit there.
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
    fun `a long name keeps its quote's start beside it, and the rest wraps from the margin`() {
        show(100, 40, 40, 40)
        assertEquals(100.dp to 0.dp, quote())
        assertEquals(120.dp to 0.dp, at("word0"))
        // Past the margin's first line, a character (20) in.
        assertEquals(20.dp to 20.dp, at("word2"))
    }

    @Test
    fun `a long name has its quote under it, from the margin, when even its first word can't start beside it`() {
        show(150, 80)
        assertEquals(0.dp to 20.dp, quote())
    }
}
