package ca.danielpower.jstudy.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A heading that takes focus as its page appears, as a chapter's finish page's does (#1151). */
@RunWith(RobolectricTestRunner::class)
class TakesFocusTest {
    @get:Rule
    val compose = composeRuleWithActivity()

    @Test
    fun aPageScrolledDownKeepsItsPlaceWhenTheScreenIsRebuilt() {
        // Switching between light and dark rebuilds the screen: the heading took focus again, and focus brought it
        // into view, so a finish page scrolled to its buttons went back to its top (#1815).
        var scroll: ScrollState? = null
        val tester = StateRestorationTester(compose)
        tester.setContent {
            val state = rememberScrollState().also { scroll = it }
            Column(Modifier.height(300.dp).verticalScroll(state)) {
                Text("Chapter 2 done", Modifier.testTag("heading").takesFocus())
                Spacer(Modifier.height(3000.dp))
            }
        }
        compose.onNodeWithTag("heading").assertIsFocused()
        compose.runOnIdle { runBlocking { scroll!!.scrollTo(1500) } }

        tester.emulateSavedInstanceStateRestore()

        compose.waitForIdle()
        assertEquals(1500, scroll!!.value)
    }
}
