package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.StoryTotals
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Under the day's stop, "Good for today" is the clear end: what's below it stays quiet (#1531). */
@RunWith(RobolectricTestRunner::class)
class EndStopLinksTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val viewModels = ViewModelStore()
    private lateinit var vm: AppViewModel
    private var page by mutableStateOf<Screen.StoryReader?>(null)

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    /** The end page of the fixture's first chapter, at today's new words with 19 reviews due and a Library story just opened. */
    private fun stopPage(): Screen.StoryReader {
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
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { page?.let { StoryEnd(it, vm) } } } }
        val next = end.next!!
        val library = NextStep(next.storyId, "Rush hour", libraryStory = "rush-hour", libraryIntro = true)
        return end.copy(pace = Pace(20, 20, 19, 50), next = next.copy(newWords = 3, branch = library, nothingNew = null))
    }

    private fun show(state: Screen.StoryReader) {
        compose.runOnIdle { page = state }
        compose.waitForIdle()
    }

    private fun width(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().size.width

    @Test
    fun `at the stop reviews are a quiet link, not a second button beside Next`() {
        val stop = stopPage()
        val next = stop.next!!
        show(stop)
        compose.onNodeWithText(GOOD_FOR_TODAY).assertExists()
        // Next is a button across the page; the review link is only as wide as its words.
        assertTrue(width(REVIEW) < width(next.label))

        // With nothing new to stop before, Next leads and Review is the button under it, as before.
        show(stop.copy(next = next.copy(newWords = 0)))
        compose.onNodeWithText(GOOD_FOR_TODAY).assertDoesNotExist()
        assertTrue(width(REVIEW) == width(next.label))
    }

    @Test
    fun `the page that stops the day and finishes the foundation keeps the Library to one line`() {
        val stop = stopPage()
        val done = FoundationDone(StoryTotals(190, lessons = 61, words = 665), "The Letter", levels = true)
        show(stop.copy(foundation = done))
        compose.onNodeWithText(GOOD_FOR_TODAY).assertExists()
        compose.onNodeWithText(LIBRARY_LINK).assertExists()
        compose.onNodeWithText(LIBRARY_INTRO_LINE).assertDoesNotExist()

        // Either one alone still says what the Library is, the first time.
        show(stop)
        compose.onNodeWithText(LIBRARY_INTRO_LINE).assertExists()
        show(stop.copy(foundation = done, next = stop.next!!.copy(newWords = 0)))
        compose.onNodeWithText(LIBRARY_INTRO_LINE).assertExists()
    }

    private companion object {
        const val WHERE = "End stop"
        const val REVIEW = "Review · 19 due"
        const val LIBRARY_LINK = "Now open in your Library: Rush hour"
    }
}
