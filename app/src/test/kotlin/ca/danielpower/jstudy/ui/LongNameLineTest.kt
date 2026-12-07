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

/** A lesson's line of dialogue gives a long speaker name a line of its own, as the reader does (#1184). */
@RunWith(RobolectricTestRunner::class)
class LongNameLineTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    private fun show(nameWidth: Int) = compose.setContent {
        KinsokuFlow(Modifier.width(200.dp), quoteSize = 20.sp) {
            Box(Modifier.size(nameWidth.dp, 20.dp).testTag("name"))
            Box(Modifier.size(20.dp, 20.dp).testTag("quote").flowText("「"))
        }
    }

    private fun quote() = compose.onNodeWithTag("quote").getUnclippedBoundsInRoot().let { it.left to it.top }

    @Test
    fun `a short name has its quote beside it`() {
        show(50)
        assertEquals(50.dp to 0.dp, quote())
    }

    @Test
    fun `a long name has its quote under it, from the margin`() {
        show(100)
        assertEquals(0.dp to 20.dp, quote())
    }
}
