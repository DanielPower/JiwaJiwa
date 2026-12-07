package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.LockInfo
import ca.danielpower.jstudy.core.LockTopic
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Back from a word opened on a lock sheet finds the sheet as you left it: its word fold still open, and the
 * Read tab under it on the same visit (#973). Coming to Read afresh starts it closed again, after process death too.
 *
 * The sheet is drawn as [App] draws Read, under a saveable state holder keyed by [readKey], in a window of
 * its own as the real sheet is (with its own saved-state registry), but a plain Dialog: ModalBottomSheet needs
 * Material's string resources, which the app's unit tests don't load.
 */
@RunWith(RobolectricTestRunner::class)
class LockSheetBackTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    // The view model after process death, in its own store.
    private val restored = ViewModelStore()
    private lateinit var fixture: RepositoryFixture
    // The view model drawn, swapped for a new one to emulate process death.
    private val current = mutableStateOf<AppViewModel?>(null)
    private val vm get() = current.value!!
    private lateinit var handle: SavedStateHandle
    /**
     * The sheet drawn whenever Read has one open. The fixture's locks wait on a lesson or two at most, and only
     * past three does the sheet fold its words, so it's Alpha 2's with four lessons it waits on, none open, and
     * more words than it allows.
     */
    private lateinit var folding: LockInfo
    private var composed: Screen? = null

    @After
    fun forgetRepository() {
        viewModels.clear()
        restored.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun viewModel(store: ViewModelStore, saved: SavedStateHandle): AppViewModel {
        handle = saved
        return ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), saved) as T
        })[AppViewModel::class.java]
    }

    /** Read's lock sheet as [App] draws it ([LockSheetBackTest]). */
    @Composable
    private fun Drawn() {
        val vm = current.value ?: return
        WithDefaultFonts {
            JStudyTheme(ThemeMode.LIGHT) {
                val screen by vm.screen.collectAsState()
                val holder = rememberSaveableStateHolder()
                val key = readKey(screen)
                if (key != null) {
                    holder.SaveableStateProvider(key) {
                        val lock = (screen as? Screen.Stories)?.lock
                        val folds = rememberLockFolds(lock)
                        if (lock != null) Dialog(onDismissRequest = {}) { LockSheet(folding, vm, folds) }
                    }
                } else {
                    Text("Elsewhere")
                }
                SideEffect { composed = screen }
            }
        }
    }

    private fun start(restoring: StateRestorationTester? = null) {
        fixture = RepositoryFixture()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        current.value = viewModel(viewModels, SavedStateHandle())
        val made = fixture.repo.lockInfo("beta/three")!!.grammar.single().topic
        folding = fixture.repo.lockInfo("alpha/two")!!.let { lock ->
            lock.copy(
                entry = lock.entry.copy(gap = lock.entry.gap.copy(allowance = 0)),
                // Not "read chapter 1 first", which is all the sheet would say.
                first = null,
                grammar = (1..4).map { LockTopic(made.copy(id = "t$it", title = "Topic $it"), gated = false, open = null, later = "Beta") },
            )
        }
        if (restoring != null) restoring.setContent { Drawn() } else compose.setContent { Drawn() }
        await<Screen.Setup>()
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        await<Screen.Home>()
    }

    private inline fun <reified T : Screen> await(crossinline also: (T) -> Boolean = { true }): T {
        try {
            compose.waitUntil(5_000) { vm.screen.value.let { s -> (s as? T)?.let(also) == true && composed === s } }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Waited for a ${T::class.simpleName}, still on ${vm.screen.value}", e)
        }
        compose.waitForIdle()
        return vm.screen.value as T
    }

    private fun openSheet(): Screen.Stories {
        vm.openStories()
        await<Screen.Stories>()
        vm.showLock("alpha/two")
        return await<Screen.Stories> { it.lock != null }
    }

    private fun foldRow() = compose.onNodeWithText("ITS NEW WORDS", substring = true)

    /** A word's chip, read once by its description: the word, its reading and meaning (#1153). */
    private fun chip(title: String) = compose.onNodeWithContentDescription("$title, ", substring = true)

    @Test
    fun `Back from a word opened on a lock sheet keeps its words unfolded`() {
        start()
        val before = openSheet()
        val word = folding.words.first()
        chip(word.title).assertDoesNotExist()
        foldRow().performClick()
        chip(word.title).performClick()
        await<Screen.WordPage>()

        vm.closeWord()
        val back = await<Screen.Stories> { it.lock != null }
        assertEquals(before.visit, back.visit)
        chip(word.title).assertExists()
    }

    @Test
    fun `coming back to Read another time starts the sheet folded`() {
        start()
        val first = openSheet()
        foldRow().performClick()
        chip(folding.words.first().title).assertExists()

        vm.goHome()
        await<Screen.Home>()
        val again = openSheet()
        assertNotEquals(first.visit, again.visit)
        chip(folding.words.first().title).assertDoesNotExist()
    }

    @Test
    fun `a new visit after process death doesn't take an old visit's folds`() {
        val restoration = StateRestorationTester(compose)
        start(restoration)
        val first = openSheet()
        foldRow().performClick()
        chip(folding.words.first().title).assertExists()

        // The process dies on Read: the saved state outlives it, the view model doesn't.
        val saved = SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) })
        current.value = viewModel(restored, saved)
        restoration.emulateSavedInstanceStateRestore()
        await<Screen.Home>()
        val again = openSheet()
        assertNotEquals(first.visit, again.visit)
        chip(folding.words.first().title).assertDoesNotExist()
    }
}
