package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The word pane is always there, one height, so the page never moves (Daniel, 2026-12-04): on a chapter's pages,
 * its finish stamp's page, its summary and a grammar lesson, before and after a tap, at text size 1.0 and 2.0,
 * across and down (#2137, #2138).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h914dp-xhdpi")
class ReaderPaneHeightTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val viewModels = ViewModelStore()
    private lateinit var vm: AppViewModel
    private lateinit var fixture: RepositoryFixture
    private var scale by mutableFloatStateOf(1f)

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `the pane keeps its place and height at normal text, across`() = walk(1f, vertical = false)

    @Test
    fun `the pane keeps its place and height at text size 2, across`() = walk(2f, vertical = false)

    @Test
    fun `the pane keeps its place and height at normal text, down`() = walk(1f, vertical = true)

    @Test
    fun `the pane keeps its place and height at text size 2, down`() = walk(2f, vertical = true)

    /** A lesson, its chapter's page, the stamp's page and the summary, with a tap on a word on the first two. */
    private fun walk(fontScale: Float, vertical: Boolean) {
        fixture = RepositoryFixture(extras = true)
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
        scale = fontScale
        compose.setContent {
            val screen by vm.screen.collectOnMain()
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { Box(Modifier.size(411.dp, 866.dp)) {
                    (screen as? Screen.StoryReader)?.let { StoryReaderScreen(it, vm) }
                } } }
            }
        }

        // まで's lesson, before Beta 1: the pane is full from the start, and a tapped word fills it.
        vm.openStory(fixture.saved("alpha/one").id)
        vm.await<Screen.StoryReader>(WHERE, "Alpha 1")
        if (vertical) vm.setReaderStyle(vm.await<Screen.StoryReader>(WHERE, "Alpha 1").style.copy(vertical = true))
        vm.settle(WHERE)
        vm.openGrammar(fixture.saved("grammar/made").id)
        vm.await<Screen.StoryReader>(WHERE, "まで's lesson") { it.reading.lesson != null }
        val lesson = pane()
        tapFirstWord()
        assertEquals("a word open on the lesson", lesson, pane())

        // A chapter's page, before and after a tap.
        vm.openStory(fixture.saved("alpha/one").id)
        vm.await<Screen.StoryReader>(WHERE, "Alpha 1") { it.reading.lesson == null }
        // Its header can be taller than a lesson's (#1100), so only the height carries over between the two screens.
        val expected = pane()
        assertEquals("the chapter's first page", lesson.height, expected.height)
        tapFirstWord()
        assertEquals("a word open on the page", expected, pane())

        // The stamp's page, and the summary that takes its place.
        compose.onNodeWithText("Finish", substring = true).performClick()
        compose.waitForIdle()
        assertEquals("the stamp's page", expected, pane())
        assertNothingToStopOn("the stamp's page")
        vm.finishStory()
        vm.await<Screen.StoryReader>(WHERE, "its summary") { it.impact != null }
        assertEquals("the summary", expected, pane())
        assertNothingToStopOn("the summary")
    }

    /** The blank pane gives a screen reader nothing to land on. */
    private fun assertNothingToStopOn(where: String) {
        val inside = compose.onAllNodes(hasAnyAncestor(hasTestTag(READER_PANE)), useUnmergedTree = true).fetchSemanticsNodes()
        val heard = inside.filter { node ->
            listOf(SemanticsProperties.Text, SemanticsProperties.ContentDescription, SemanticsProperties.Focused, SemanticsActions.OnClick)
                .any { it in node.config }
        }
        assertEquals("$where: what the empty pane says", emptyList<Any>(), heard.map { it.config })
    }

    /** Looks up the first word: a story's is a button, a lesson's line offers each as an action (#676). */
    private fun tapFirstWord() {
        compose.waitForIdle()
        val button = SemanticsMatcher("a story word") { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP }
        val words = compose.onAllNodes(button)
        if (words.fetchSemanticsNodes().isNotEmpty()) {
            words[0].performClick()
        } else {
            val line = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
            val action = compose.onAllNodes(line)[0].fetchSemanticsNode().config[SemanticsActions.CustomActions].first()
            compose.runOnIdle { action.action() }
        }
        compose.waitForIdle()
    }

    private fun pane(): DpRect {
        vm.settle(WHERE)
        compose.waitForIdle()
        return compose.onNodeWithTag(READER_PANE, useUnmergedTree = true).getUnclippedBoundsInRoot()
    }

    private companion object {
        const val WHERE = "Pane height"
    }
}
