package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A chapter whose speaker names are hidden: no name is drawn or said, and holding a word of the line, or a screen
 * reader's "Who's speaking" action on it, names the speaker in the pane over its English. A tap opens the word as ever.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h914dp-xhdpi")
class HiddenSpeakerTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val viewModels = ViewModelStore()
    private lateinit var vm: AppViewModel
    private lateinit var fixture: RepositoryFixture

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `across, a shown name is drawn and holding says nothing more`() = walk(null, vertical = false)

    @Test
    fun `across, a hidden name is held for, not drawn`() = walk("hidden", vertical = false)

    @Test
    fun `down, a hidden name is held for, not drawn`() = walk("hidden", vertical = true)

    @Test
    fun `a speaker's first line keeps its name`() = walk("first", vertical = false)

    private fun walk(labels: String?, vertical: Boolean) {
        val hidden = labels == "hidden"
        fixture = RepositoryFixture(extras = true, speakerLabels = labels)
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
        compose.setContent {
            val screen by vm.screen.collectOnMain()
            WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { Box(Modifier.size(411.dp, 866.dp)) {
                (screen as? Screen.StoryReader)?.let { StoryReaderScreen(it, vm) }
            } } }
        }
        vm.openStory(fixture.saved("alpha/one").id)
        vm.await<Screen.StoryReader>(WHERE, "Alpha 1")
        if (vertical) vm.setReaderStyle(vm.await<Screen.StoryReader>(WHERE, "Alpha 1").style.copy(vertical = true))
        vm.settle(WHERE)
        compose.waitForIdle()

        // The name's own stop, drawn over or above the line.
        assertEquals("the name drawn", if (hidden) 0 else 1, said { it == "ユキ" }.size)
        assertEquals("no word says the speaker", emptyList<String>(), said { it.startsWith("ユキ、") })
        val asks = SemanticsMatcher("asks who's speaking") { it.asks() != null }
        assertEquals("the action on a hidden line's words only", hidden, compose.onAllNodes(asks).fetchSemanticsNodes().isNotEmpty())

        val story = SemanticsMatcher("a story word") { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP }
        compose.onAllNodes(story).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals("a tapped word names no speaker", 0, speakerInPane())

        compose.onAllNodes(story).onFirst().performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitForIdle()
        assertEquals("the speaker over the line's English", if (hidden) 1 else 0, speakerInPane())
        if (hidden) {
            // Closed by the tap, then asked for again by the action.
            compose.onAllNodes(story).onFirst().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertEquals(0, speakerInPane())
            compose.runOnUiThread { compose.onAllNodes(asks).onFirst().fetchSemanticsNode().asks()!!.action() }
            compose.waitForIdle()
            assertEquals("the action names the speaker", 1, speakerInPane())
            val inPane = compose.onAllNodes(hasAnyAncestor(hasTestTag(SENTENCE_SPEAKER)), useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue("names ユキ: $inPane", inPane.any { "ユキ" in it.words() })
            val announced = compose.onAllNodes(hasContentDescription("ユキ", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue("the pane's announcement names ユキ", announced.isNotEmpty() || said { "ユキ" in it && "Alpha" !in it }.isNotEmpty())
        }
    }

    private fun androidx.compose.ui.semantics.SemanticsNode.asks() =
        config.getOrNull(SemanticsActions.CustomActions)?.firstOrNull { it.label == WordSpeech.WHO_SPEAKS }

    private fun speakerInPane() = compose.onAllNodes(hasTestTag(SENTENCE_SPEAKER), useUnmergedTree = true).fetchSemanticsNodes().size

    private fun androidx.compose.ui.semantics.SemanticsNode.words() =
        config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } +
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString("")

    private fun said(matches: (String) -> Boolean): List<String> =
        compose.onAllNodes(SemanticsMatcher("has words") { it.words().isNotEmpty() }).fetchSemanticsNodes().map { it.words() }.filter(matches)

    private companion object {
        const val WHERE = "Hidden speaker"
    }
}
