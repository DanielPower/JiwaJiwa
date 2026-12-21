package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.VerticalReading
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import ca.danielpower.jstudy.data.SavedKeys
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Vertical text waits for the N5 stories once the kana allow it (#2194): offered in the reader's settings but not
 * pickable, a saved choice of it kept and read across until then, and open at once to a learner placed past N5.
 */
@RunWith(RobolectricTestRunner::class)
class VerticalLockTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val fixture = RepositoryFixture(extras = true)
    private val repo = fixture.repo
    private val now = 20_000 * 86_400_000L + 15 * 3_600_000L
    private val viewModels = ViewModelStore()
    private var composed: Screen? = null

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun saved() = repo.store.getValue(SavedKeys.STORY_VERTICAL)

    @Test
    fun `vertical waits for the N5 stories, keeping a saved choice of it, which comes back once they're read`() {
        repo.setKanaKnown(KanaKnown.BOTH)
        repo.store.setValues(mapOf(SavedKeys.STORY_VERTICAL to "1", SavedKeys.KANA_CLEAR_DAY to "1"))
        // Offered by the kana, not open: read across, the choice kept, nothing new to mark.
        assertTrue(repo.verticalAllowed())
        assertFalse(repo.verticalOpen())
        assertFalse(repo.readerStyle().vertical)
        assertFalse(repo.verticalNew())
        // Changing the text size from the menu meanwhile, which shows Horizontal, doesn't lose it.
        repo.setReaderStyle(repo.readerStyle().copy(size = repo.readerStyle().size + 2))
        assertEquals("1", saved())

        fixture.readFoundation(now)
        assertTrue(repo.verticalOpen())
        assertTrue("the saved choice comes back", repo.readerStyle().vertical)
        assertTrue("and the row is new now", repo.verticalNew())

        // A chapter the stories add to the foundation later, here one read no more, doesn't close it again.
        repo.store.writableDatabase.execSQL("UPDATE story SET read_at = NULL WHERE path_id = 'alpha/one'")
        assertFalse(ca.danielpower.jstudy.data.pastFoundation(repo.storyPath()))
        repo.noteVerticalOpen(repo.storyPath())
        assertTrue(repo.verticalOpen())
        assertTrue(repo.readerStyle().vertical)

        // Open, choosing Horizontal is saved as it is.
        repo.setReaderStyle(repo.readerStyle().copy(vertical = false))
        assertEquals("0", saved())
    }

    @Test
    fun `a learner placed past N5 has vertical open, and one placed at N5 or none waits`() {
        repo.setKanaKnown(KanaKnown.BOTH)
        for ((level, open) in listOf(0 to false, 5 to false, 4 to true, 1 to true)) {
            repo.store.setValues(mapOf(SavedKeys.READ_LEVEL to level.toString()))
            assertEquals("level $level", open, repo.verticalOpen())
        }
        // Lowering the level afterwards changes nothing.
        repo.setReadLevel(5, now)
        assertTrue(repo.verticalOpen())
        // Setup asks the direction only of a level that has it to choose, and keeps a choice only from there.
        for ((level, asked) in listOf(0 to false, 5 to false, 4 to true)) {
            val setup = Screen.Setup(levelCounts = emptyMap(), kana = KanaKnown.BOTH, readLevel = level, reminderMinute = null)
            assertEquals("level $level", asked, SetupPage.DIRECTION in setup.pages)
        }
    }

    /** The app on [vm], for a learner set up with [level] and [kana], with the helpers a test drives it by. */
    private inner class Driver(level: Int, kana: KanaKnown) {
        val vm: AppViewModel

        init {
            Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
            repo.finishSetup(level, kana, vertical = true, reminderMinute = null, now = now)
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
            }
            vm = ViewModelProvider(viewModels, factory)[AppViewModel::class.java]
            compose.setContent {
                WithDefaultFonts {
                    JStudyTheme(ThemeMode.LIGHT) {
                        val screen by vm.screen.collectOnMain()
                        App(vm, screen)
                        SideEffect { composed = screen }
                    }
                }
            }
            await { it is Screen.Home }
        }

        fun await(what: (Screen) -> Boolean) {
            compose.waitUntil(5_000) { vm.screen.value.let { what(it) && composed === it } }
            compose.waitForIdle()
        }

        fun open(chapter: String): Screen.StoryReader {
            vm.goHome()
            await { it is Screen.Home }
            vm.openStory(fixture.saved(chapter).id)
            await { it is Screen.StoryReader }
            return vm.screen.value as Screen.StoryReader
        }

        fun menu() {
            compose.onNodeWithContentDescription("Reader settings").performClick()
            compose.waitForIdle()
        }

        fun locked() = compose.onAllNodesWithTag(VERTICAL_LOCKED).fetchSemanticsNodes().isNotEmpty()
    }

    /** What a screen reader says of the Vertical option: that it's off, and why. */
    private fun verticalState() = compose.onNodeWithText("Vertical").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    @Test
    fun `the reader's settings show the Direction row with Vertical unpickable and why, until the N5 stories are read`() {
        val app = Driver(0, KanaKnown.BOTH)
        app.open("alpha/one").let { assertTrue(it.reading.verticalAllowed && !it.reading.verticalOpen && !it.style.vertical) }
        app.menu()
        assertTrue(compose.onAllNodesWithText("Direction").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText(VerticalReading.LOCKED_LINE).assertExists()
        assertTrue(app.locked())
        compose.onNodeWithText("Vertical").assertIsNotEnabled()
        // A screen reader hears that it's off and why, besides the line under it.
        assertEquals(VerticalReading.LOCKED_SHORT, verticalState())
        // Horizontal is chosen and can still be tapped.
        val horizontal = compose.onNodeWithText("Horizontal").fetchSemanticsNode()
        assertTrue(horizontal.config.contains(SemanticsProperties.Text))
        compose.onNodeWithText("Horizontal").assertIsEnabled()

        // Not noted here: opening a chapter notes it.
        fixture.readFoundation(now, noted = false)
        app.open("alpha/one").let { assertTrue(it.reading.verticalOpen && it.style.vertical) }
        app.menu()
        assertFalse("still says why", app.locked())
        compose.onNodeWithText("Vertical").assertIsEnabled()
        assertEquals(null, verticalState())
    }

    @Test
    fun `a learner who still has kana to learn sees the row too, locked with the N5 reason`() {
        // Neither: every kana to learn, none clear, so the row used to be missing with no word why (#2200).
        val app = Driver(0, KanaKnown.NONE)
        app.open("alpha/one").let { assertFalse(it.reading.verticalAllowed || it.reading.verticalOpen) }
        app.menu()
        assertTrue(compose.onAllNodesWithText("Direction").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText(VerticalReading.LOCKED_LINE).assertExists()
        compose.onNodeWithText("Vertical").assertIsNotEnabled()
        assertEquals(VerticalReading.LOCKED_SHORT, verticalState())
    }

    @Test
    fun `a learner past the N5 stories whose kana aren't clear is told the kana are what it waits on`() {
        val app = Driver(0, KanaKnown.NONE)
        fixture.readFoundation(now, noted = false)
        app.open("alpha/one").let { assertTrue(it.reading.verticalOpen && !it.reading.verticalAllowed) }
        app.menu()
        compose.onNodeWithText(VerticalReading.KANA_LINE).assertExists()
        compose.onNodeWithText("Vertical").assertIsNotEnabled()
        assertEquals(VerticalReading.KANA_SHORT, verticalState())
    }

    @Test
    fun `a learner placed past N5 has Vertical open in the reader's settings`() {
        val app = Driver(4, KanaKnown.BOTH)
        app.open("alpha/one").let { assertTrue(it.reading.verticalOpen && it.reading.verticalAllowed) }
        app.menu()
        assertTrue(compose.onAllNodesWithText("Direction").fetchSemanticsNodes().isNotEmpty())
        assertFalse(app.locked())
        compose.onNodeWithText("Vertical").assertIsEnabled()
        assertEquals(null, verticalState())
    }
}
