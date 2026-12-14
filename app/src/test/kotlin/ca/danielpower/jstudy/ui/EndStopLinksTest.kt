package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.Finished
import ca.danielpower.jstudy.core.FoundationDone
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KEEP_REVIEWING
import ca.danielpower.jstudy.core.Pace
import ca.danielpower.jstudy.core.StoryTotals
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import ca.danielpower.jstudy.data.WarmUpsDone
import org.junit.After
import org.junit.Assert.assertEquals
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
    private lateinit var fixture: RepositoryFixture

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    /** The end page of the fixture's first chapter, at today's new words with nothing due and a Library story just opened. */
    private fun stopPage(): Screen.StoryReader {
        fixture = RepositoryFixture()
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
        return end.copy(pace = Pace(20, 20, 0, 20, readToday = true), next = next.copy(newWords = 3, branch = library, nothingNew = null, easyRead = null))
    }

    private fun show(state: Screen.StoryReader) {
        compose.runOnIdle { page = state }
        compose.waitForIdle()
    }

    private fun width(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().size.width

    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    @Test
    fun `a finished story heads its end page with its name alone (W6)`() {
        val page = stopPage()
        val series = page.chapter!!.series
        show(page.copy(finished = Finished.STORY))
        compose.onNodeWithText("Finished: ${series.title}").assertExists()
        compose.onNodeWithText("Chapter ${page.chapter!!.chapter.number} done").assertDoesNotExist()
        // The chapter's title is the reader's top bar's, so the page doesn't repeat it.
        if (!series.single) compose.onAllNodesWithText(page.chapter!!.chapter.story.title).assertCountEquals(0)
        // The name leads for every story, so one ending in ? or ! still reads well.
        assertEquals("Finished: Where's Yuki?", endLabel("Where's Yuki?"))
    }

    @Test
    fun `at the stop with reviews due and time left they lead, sized in minutes, and Next is the button under them (#1852)`() {
        val stop = stopPage().let { it.copy(pace = Pace(20, 20, 19, 20, readToday = true), reviewMinutes = 4) }
        val next = stop.next!!
        show(stop)
        // The new-word stop ends new chapters, not the day: no Good for today while reviews wait.
        compose.onNodeWithText(GOOD_FOR_TODAY).assertDoesNotExist()
        compose.onNodeWithText("20 new words is enough for one day. Your reviews are next.").assertExists()
        assertTrue(width(REVIEW_LEADS) == width(next.label))
        assertTrue(top(REVIEW_LEADS) < top(next.label))

        // With nothing new to stop before, they lead as before (#1714).
        show(stop.copy(next = next.copy(newWords = 0)))
        compose.onNodeWithText(GOOD_FOR_TODAY).assertDoesNotExist()
        assertTrue(top(REVIEW_LEADS) < top(next.label))
    }

    @Test
    fun `at the stop past the day's time Good for today leads and the reviews are a quiet Keep reviewing link`() {
        val stop = stopPage().let { it.copy(pace = Pace(20, 20, 19, 20, minutesToday = 21.0, readToday = true), reviewMinutes = 4) }
        val next = stop.next!!
        show(stop)
        compose.onNodeWithText(GOOD_FOR_TODAY).assertExists()
        compose.onNodeWithText(REVIEW_LEADS).assertDoesNotExist()
        // Next is a button across the page; the reviews' link is only as wide as its words.
        val keep = compose.onNodeWithText(KEEP_REVIEWING, substring = true).fetchSemanticsNode().size.width
        assertTrue(keep < width(next.label))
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

    @Test
    fun `at the stop the easy read takes the button under Good for today, and Next stays a quiet link (#1634)`() {
        val stop = stopPage()
        val next = stop.next!!.copy(branch = null)
        val easy = NextStep(next.storyId + 100, EASY_BUTTON)
        show(stop.copy(next = next.copy(easyRead = easy, nothingNew = NextStep(easy.storyId, "or read the story “The\u00a0Wait” · Easy read"))))
        compose.onNodeWithText(EASY_READ_WHY).assertExists()
        // The why sits under its button, before Next's link, so the fold can't leave it alone over a button out of sight (#1947).
        assertTrue(top(EASY_READ_WHY) > top(EASY_BUTTON))
        assertTrue(top(EASY_READ_WHY) < top(next.label))
        assertTrue(width(EASY_BUTTON) == width(GOOD_FOR_TODAY))
        assertTrue(width(next.label) < width(EASY_BUTTON))
        // One offer of the easy read, not the quiet link as well.
        compose.onNodeWithText("or read the story “The\u00a0Wait” · Easy read").assertDoesNotExist()

        // When Next is the easy read, it's the one button, with no link beside it.
        show(stop.copy(next = next.copy(newWords = 0, easyRead = NextStep(next.storyId, EASY_BUTTON)), pace = Pace(19, 20, 0, 20, stopShown = true, readToday = true)))
        compose.onNodeWithText(EASY_BUTTON).assertExists()
        compose.onNodeWithText(next.label).assertDoesNotExist()

        // With no easy read, Next is the button as before and nothing is said.
        show(stop.copy(next = next))
        assertTrue(width(next.label) == width(GOOD_FOR_TODAY))
        compose.onNodeWithText(EASY_READ_WHY).assertDoesNotExist()
    }

    @Test
    fun `past the last warm-up Good for today leads and Next is a button under it, never a lock (#1597)`() {
        val stop = stopPage()
        // Day one, every warm-up read: the chapter after them is for tomorrow, as the warm-ups' own stop says.
        val done = WarmUpsDone(fixture.entry("alpha/two"), newKana = 25)
        val next = stop.next!!.copy(newWords = 0, branch = null, warmUpsDone = done)
        show(stop.copy(pace = Pace(0, 20, 0, 20, readToday = true), next = next))
        compose.onNodeWithText(GOOD_FOR_TODAY).assertExists()
        compose.onNodeWithText("25 new kana is enough for one day. They'll stick better after a night's sleep.").assertExists()
        // Next is an outlined button across the page, as wide as Good for today; there's no warm-up left to offer.
        assertTrue(width(next.label) == width(GOOD_FOR_TODAY))
        compose.onNodeWithText(ONE_MORE_WARM_UP).assertDoesNotExist()
    }

    @Test
    fun `with the warm-ups done and a backlog there's one Review button, the ways on under it (#1678)`() {
        val stop = stopPage()
        val chapter = fixture.entry("alpha/two")
        val warmUp = chapter.copy(series = chapter.series.copy(prologue = true))
        val kanaLine = "15 new kana is enough for one day. They'll stick better after a night's sleep."
        // An end page left open until its reviews piled up: Next still has the warm-ups' stop.
        fun page(done: WarmUpsDone) = stop.copy(pace = Pace(0, 20, 60, 20, readToday = true), next = stop.next!!.copy(newWords = 0, branch = null, warmUpsDone = done))

        // Past the last warm-up, Next is a button under Review.
        val next = page(WarmUpsDone(chapter, newKana = 15))
        show(next)
        compose.onAllNodesWithText(BACKLOG).assertCountEquals(1)
        compose.onNodeWithText(GOOD_FOR_TODAY).assertDoesNotExist()
        assertTrue(top(kanaLine) < top(BACKLOG))
        assertTrue(top(BACKLOG) < top(next.next!!.label))

        // With a warm-up still to come, it's the quiet link.
        show(page(WarmUpsDone(warmUp, newKana = 15)))
        compose.onAllNodesWithText(BACKLOG).assertCountEquals(1)
        assertTrue(top(BACKLOG) < top(ONE_MORE_WARM_UP))
    }

    private companion object {
        const val WHERE = "End stop"
        const val EASY_BUTTON = "Read the short story “The\u00a0Wait” · no new words"
        const val REVIEW_LEADS = "Review · 19 due · About 4 minutes"
        const val BACKLOG = "Review · 60 due"
        const val LIBRARY_LINK = "Now open in your Library: Rush hour"
    }
}
