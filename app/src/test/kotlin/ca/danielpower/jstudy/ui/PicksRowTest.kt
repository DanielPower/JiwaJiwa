package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Library's "Pick what you like" link sits near its label and cards without its touch target giving anything up (#2053). */
@RunWith(RobolectricTestRunner::class)
class PicksRowTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun `the link keeps a 48 dp target that overlaps neither the label above nor the card below`() {
        var tapped = 0
        compose.setContent {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(READ_SPACING)) {
                Box(Modifier.fillMaxWidth().height(20.dp).testTag("label"))
                PicksRow(emptyList()) { tapped++ }
                Box(Modifier.fillMaxWidth().height(100.dp).testTag("card"))
            }
        }
        val label = compose.onNodeWithTag("label").getBoundsInRoot()
        val link = compose.onNode(hasClickAction()).getBoundsInRoot()
        val card = compose.onNodeWithTag("card").getBoundsInRoot()
        assertTrue("the target is under 48 dp: ${link.bottom - link.top}", link.bottom - link.top >= 48.dp)
        assertTrue("the target runs over the label: ${link.top} < ${label.bottom}", link.top >= label.bottom)
        assertTrue("the target runs over the card: ${link.bottom} > ${card.top}", link.bottom <= card.top)
        // It sits closer to the label than a row with the list's spacing and a centred 48 dp target would.
        assertTrue("the link floats ${link.top - label.bottom} under its label", link.top - label.bottom < 1.dp)
        compose.onNode(hasClickAction()).performClick()
        assertEquals(1, tapped)
    }
}
