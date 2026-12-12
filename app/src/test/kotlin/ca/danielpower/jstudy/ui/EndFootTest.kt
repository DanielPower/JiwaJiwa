package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The foot of a chapter's end page on a short screen: the links under the main button, and the reason beside "Good for today" (#1833, #1834). */
@RunWith(RobolectricTestRunner::class)
// A window tall enough for the boxes below, which the default one would cut down.
@Config(qualifiers = "w360dp-h900dp-xhdpi")
class EndFootTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val viewModels = ViewModelStore()
    private lateinit var vm: AppViewModel
    private var page by mutableStateOf<Screen.StoryReader?>(null)
    private var height by mutableStateOf(900.dp)
    private var scale by mutableFloatStateOf(1f)

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    /** The end page of the fixture's first chapter, drawn in a box [height] tall at text size [scale]. */
    private fun endPage(): Screen.StoryReader {
        val fixture = RepositoryFixture()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        vm.await<Screen.Setup>(WHERE, "setup")
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        vm.await<Screen.Home>(WHERE, "Home")
        vm.openStory(fixture.saved("alpha/one").id)
        vm.await<Screen.StoryReader>(WHERE, "the chapter")
        vm.finishStory()
        val end = vm.await<Screen.StoryReader>(WHERE, "its end page") { it.impact != null }
        vm.settle(WHERE)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { Box(Modifier.size(360.dp, height)) { page?.let { StoryEnd(it, vm) } } } }
            }
        }
        return end
    }

    private fun show(state: Screen.StoryReader) {
        compose.runOnIdle { page = state }
        compose.waitForIdle()
    }

    private fun pinned(text: String) = compose.onAllNodes(hasText(text, substring = true) and hasAnyAncestor(hasTestTag(END_PINNED)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** [end] at today's new words with Next adding 3 more: the stop, whose button is Good for today. */
    private fun stop(end: Screen.StoryReader) = end.copy(pace = Pace(20, 20, 0, 20, readToday = true), next = end.next!!.copy(newWords = 3, branch = null, nothingNew = null, easyRead = null))

    @Test
    fun `a pinned Good for today carries its reason (#1834)`() {
        val end = endPage()
        compose.runOnIdle { scale = 2f; height = 560.dp }
        val stop = stop(end)
        show(stop)
        compose.onNodeWithTag(END_PINNED).assertExists()
        val line = stop.pace!!.today(3).line!!
        val reason = firstSentence(line)
        assertTrue("the reason's first sentence is shorter than the line: $line", reason.length < line.length)
        assertTrue("pinned beside the button: $reason", pinned(reason))
        assertTrue(pinned(GOOD_FOR_TODAY))
        // The line itself is on the page as before, not reworded.
        compose.onAllNodes(hasText(line), useUnmergedTree = true).fetchSemanticsNodes().let { assertEquals(1, it.size) }
    }

    @Test
    fun `a pinned Next has no reason beside it`() {
        val end = endPage()
        compose.runOnIdle { scale = 2f; height = 560.dp }
        show(end.copy(pace = Pace(5, 20, 0, 20, readToday = true), next = end.next!!.copy(newWords = 3, branch = null, nothingNew = null, easyRead = null)))
        compose.onNodeWithTag(END_PINNED).assertExists()
        assertTrue(!pinned("enough for one day"))
    }

    @Test
    fun `the first sentence is the reason, and a line of one sentence stays whole`() {
        assertEquals("15 new kana is enough for one day.", firstSentence("15 new kana is enough for one day. They'll stick better after a night's sleep."))
        assertEquals("You've done a full day's study.", firstSentence("You've done a full day's study."))
    }

    @Test
    fun `the pinned button carries the reason when the page's own is cut off (#1834)`() {
        val end = endPage()
        val stop = stop(end)
        show(stop)
        val density = ApplicationProvider.getApplicationContext<Application>().resources.displayMetrics.density
        val line = stop.pace!!.today(3).line!!
        val reason = compose.onNode(hasText(line), useUnmergedTree = true).fetchSemanticsNode()
        val reasonBottom = (reason.positionInRoot.y + reason.size.height) / density
        // The foot of the page cuts its reason, so the button carries it.
        compose.runOnIdle { height = (reasonBottom - 20).dp }
        compose.waitForIdle()
        compose.onNodeWithTag(END_PINNED).assertExists()
        assertTrue(pinned(firstSentence(line)))
    }

    @Test
    fun `a page with its main button in view shows it once, whatever is under it (#1833)`() {
        val end = endPage()
        val stop = stop(end)
        show(stop)
        compose.onNodeWithTag(END_PINNED).assertDoesNotExist()
        val main = compose.onNodeWithTag(END_MAIN).fetchSemanticsNode()
        val bottom = (main.positionInRoot.y + main.size.height) / ApplicationProvider.getApplicationContext<Application>().resources.displayMetrics.density
        // Just tall enough for the button but not the links under it: still one button, in place, with the page fading below it.
        compose.runOnIdle { height = (bottom + 4).dp }
        compose.waitForIdle()
        compose.onNodeWithTag(END_PINNED).assertDoesNotExist()
        assertEquals(1, compose.onAllNodes(hasText(GOOD_FOR_TODAY), useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    private companion object {
        const val WHERE = "End foot"
    }
}
