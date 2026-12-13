package ca.danielpower.jstudy.ui

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The lines a newcomer sees once (#1863): the first review card's hint and the first end page's "I know this" note. */
@RunWith(RobolectricTestRunner::class)
class FirstTimeNotesTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private lateinit var fixture: RepositoryFixture
    private lateinit var vm: AppViewModel

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun launch() {
        fixture = RepositoryFixture()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        waitFor { it is Screen.Setup }
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        waitFor { it is Screen.Home }
    }

    /** Reads [pathId] to its end page and gives back what it did. */
    private fun finish(pathId: String): ReadImpact {
        vm.openStory(fixture.saved(pathId).id)
        waitFor { it is Screen.StoryReader && it.impact == null }
        vm.finishStory()
        waitFor { it is Screen.StoryReader && it.impact != null && it.reading.story.readAt != null }
        return (vm.screen.value as Screen.StoryReader).impact!!
    }

    @Test
    fun `the I know this note is on the first end page with new words only, not the next or a reread`() {
        launch()
        val first = finish("alpha/one")
        assertTrue("the first chapter started words", first.seen.isNotEmpty())
        assertTrue("its end page says what I know this does", first.knowNote)
        assertFalse("not on the next chapter's", finish("alpha/two").knowNote)
        assertFalse("nor on reading the first again", finish("alpha/one").knowNote)
    }

    @Test
    fun `the first card's hint shows until it's answered, and again if that answer is undone`() {
        launch()
        finish("alpha/one")
        vm.startReview()
        waitFor { it is Screen.Review }
        assertTrue("the first card ever says how to answer it", (vm.screen.value as Screen.Review).reviewIntro)
        vm.reveal()
        waitFor { it is Screen.Review && it.revealed }
        assertTrue("its back half too", (vm.screen.value as Screen.Review).reviewIntro)
        answerRight()
        assertFalse("never on the next card", (vm.screen.value as? Screen.Review)?.reviewIntro == true)
        vm.undoLast()
        waitFor { it is Screen.Review && it.reviewIntro }
        vm.reveal()
        waitFor { it is Screen.Review && it.revealed }
        answerRight()
        vm.goHome()
        waitFor { it is Screen.Home }
        vm.startReview()
        waitFor { it !is Screen.Home }
        assertFalse("nor in a later sitting", (vm.screen.value as? Screen.Review)?.reviewIntro == true)
    }

    @Test
    fun `a Japanese to English front asks what it means on a learner's first study days (W4)`() {
        launch()
        finish("alpha/one")
        vm.startReview()
        waitFor { it is Screen.Review }
        assertTrue("day one's front says what to do", (vm.screen.value as Screen.Review).askMeaning)
        assertTrue(fixture.repo.inFirstStudyDays(System.currentTimeMillis()))
    }

    @Test
    fun `a sitting with new words in their steps says so, and never what's coming due on top`() {
        launch()
        finish("alpha/one")
        vm.startReview()
        waitFor { it is Screen.Review }
        // The first card ever has its own line; the sitting's line is on the card after it.
        vm.reveal()
        waitFor { it is Screen.Review && it.revealed }
        answerRight()
        val lines = mutableListOf<Pair<Boolean, String?>>()
        while (true) {
            val s = vm.screen.value as? Screen.Review ?: break
            lines += s.stepsAhead to s.comingDue
            vm.reveal()
            waitFor { it is Screen.Review && it.revealed }
            answerRight()
        }
        assertTrue("the second card says new words come back", lines.first().first)
        assertTrue("no card says what's coming due: $lines", lines.all { it.second == null })
    }

    @Test
    fun `under Review, words tapped I know this aren't counted as the words just read`() {
        launch()
        finish("alpha/one")
        // The next day, alpha/one's words are due when alpha/two starts three more.
        val start = System.currentTimeMillis()
        vm.clock = { start + 26 * 3_600_000L }
        val impact = finish("alpha/two")
        val page = { vm.screen.value as Screen.StoryReader }
        assertEquals("old reviews are mixed in", REVIEW_INCLUDING, endFreshLine(page()))
        val new = impact.seen.map { it.id }
        for (id in new) {
            vm.toggleKnewNew(id)
            waitFor { (it as? Screen.StoryReader)?.knewNew?.contains(id) == true }
        }
        assertNull("with every new word known there's none to review fresh: ${page().pace}", endFreshLine(page()))
    }

    /** Answers the card showing Right, past the tap guard's gap after the answer shows ([gradeTapCounts]). */
    private fun answerRight() {
        val card = (vm.screen.value as Screen.Review).current.card.id
        Thread.sleep(350)
        vm.answer(true)
        waitFor { it !is Screen.Review || it.current.card.id != card || !it.revealed }
    }

    private fun waitFor(also: (Screen) -> Boolean) = compose.waitUntil(5_000) {
        // The end page waits out the finish stamp on the main thread's clock.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        also(vm.screen.value)
    }
}
