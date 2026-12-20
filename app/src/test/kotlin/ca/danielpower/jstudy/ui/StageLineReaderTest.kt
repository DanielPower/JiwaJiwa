package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithTag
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
 * A chapter's stage lines in the reader (#2194): quiet English on lines of their own, one before the text and one after
 * it, read as plain text by a screen reader, with nothing to tap, across the page and down it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h914dp")
class StageLineReaderTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val fixture = RepositoryFixture(extras = true, alphaStages = listOf(0 to "Alex lands in Tokyo.", 1 to "Yuki waves."))
    private val repo = fixture.repo
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L
    private val viewModels = ViewModelStore()
    private var composed: Screen? = null

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun stages() = compose.onAllNodesWithTag(STAGE_LINE).fetchSemanticsNodes()

    private fun storyWords() =
        compose.onAllNodes(SemanticsMatcher("a story word") { it.config.getOrNull(SemanticsActions.OnClick)?.label == WordSpeech.LOOK_UP }).fetchSemanticsNodes()

    private fun read(vertical: Boolean) {
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
        repo.finishSetup(if (vertical) 4 else 0, KanaKnown.BOTH, vertical = vertical, reminderMinute = null, now = now)
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        }
        val vm = ViewModelProvider(viewModels, factory)[AppViewModel::class.java]
        compose.setContent {
            WithDefaultFonts {
                JStudyTheme(ThemeMode.LIGHT) {
                    val screen by vm.screen.collectOnMain()
                    App(vm, screen)
                    SideEffect { composed = screen }
                }
            }
        }
        compose.waitUntil(5_000) { vm.screen.value.let { it is Screen.Home && composed === it } }
        vm.openStory(fixture.saved("alpha/one").id)
        compose.waitUntil(5_000) { vm.screen.value.let { it is Screen.StoryReader && composed === it } }
        compose.waitForIdle()
        val reader = vm.screen.value as Screen.StoryReader
        assertEquals(vertical, reader.style.vertical)
        assertEquals(mapOf(0 to listOf("Alex lands in Tokyo."), 1 to listOf("Yuki waves.")), reader.reading.stages)
    }

    private fun checkStages() {
        val shown = stages()
        assertEquals(listOf("Alex lands in Tokyo.", "Yuki waves."), shown.map { it.config[SemanticsProperties.Text].joinToString { t -> t.text } })
        // Plain text: nothing to tap or hold, no word to look up.
        for (s in shown) assertTrue(s.config.getOrNull(SemanticsActions.OnClick) == null && s.config.getOrNull(SemanticsActions.OnLongClick) == null)
        // Not counted among the text's words, and none of its words is English.
        assertTrue(storyWords().none { w -> w.config.getOrNull(SemanticsProperties.Text).orEmpty().any { "Yuki" in it.text } })
    }

    @Test
    fun `across the page, a stage line sits over the text and one after it under it`() {
        read(vertical = false)
        checkStages()
        val (before, after) = stages().map { it.boundsInRoot }
        val first = storyWords().first().boundsInRoot
        assertTrue("over the first word", before.bottom <= first.center.y)
        assertTrue("under the text", after.top >= first.center.y)
    }

    @Test
    fun `down the page, a stage line runs sideways in a column right of the text, and one after it to its left`() {
        read(vertical = true)
        checkStages()
        val (before, after) = stages().map { it.boundsInRoot }
        val first = storyWords().first().boundsInRoot
        assertTrue("right of the first column", before.left >= first.center.x)
        assertTrue("left of the text", after.right <= first.center.x)
    }
}
