package ca.danielpower.jstudy.ui

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.ComposeTimeoutException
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * What the app comes back to when Android stops it in the background and starts it again from its saved state
 * (#462): the chapter or lesson that was open, on the word you were at, but not kana practice or a finished
 * chapter's end page, which go to Home. Drives the real [AppViewModel] over [RepositoryFixture].
 */
@RunWith(RobolectricTestRunner::class)
class ProcessDeathTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    // The view model after process death, in its own store.
    private val restored = ViewModelStore()
    private lateinit var fixture: RepositoryFixture
    private lateinit var handle: SavedStateHandle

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

    /** Past setup, on Home; with [extras], the grammar pages have their text. */
    private fun start(extras: Boolean = false): AppViewModel {
        fixture = RepositoryFixture(extras = extras)
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        val vm = viewModel(viewModels, SavedStateHandle())
        vm.await<Screen.Setup>()
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        vm.await<Screen.Home>()
        return vm
    }

    /** The process dies: the saved state outlives it, the view model doesn't. */
    private fun restart(): AppViewModel = viewModel(restored, SavedStateHandle(handle.keys().associateWith { handle.get<Any?>(it) }))

    private inline fun <reified T : Screen> AppViewModel.await(crossinline also: (T) -> Boolean = { true }): T {
        try {
            compose.waitUntil(5_000) {
                // The end page waits out the finish stamp on the main thread's clock.
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
                (screen.value as? T)?.let(also) == true
            }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("Waited for a ${T::class.simpleName}, still on ${screen.value}", e)
        }
        // The screen is set on an IO thread; what's saved for it is written on the main thread after. Waits for
        // that: the chapter it reopens, or none, as the app would save it.
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            handle.get<Long>("reader") == (screen.value as? Screen.StoryReader)?.reopens?.id
        }
        return screen.value as T
    }

    @Test
    fun `a chapter being read comes back on the word you were at`() {
        val vm = start()
        val id = fixture.saved("alpha/one").id
        vm.openStory(id)
        vm.await<Screen.StoryReader>()
        vm.readerAt(1, 3, 2 to 5)

        val again = restart().await<Screen.StoryReader>()
        assertEquals(id, again.reading.story.id)
        assertEquals(2 to 5, again.resumeAt)
    }

    @Test
    fun `a lesson before a chapter comes back, still leading into the chapter`() {
        val vm = start(extras = true)
        val chapter = fixture.saved("beta/one").id
        vm.openStory(chapter, anyway = true)
        val lesson = vm.await<Screen.StoryReader> { it.reading.lesson != null }

        val again = restart().await<Screen.StoryReader>()
        assertEquals(lesson.reading.story.id, again.reading.story.id)
        assertNotNull(again.reading.lesson)
        assertEquals(lesson.then, again.then)
        assertEquals(chapter, again.then?.storyId)
    }

    @Test
    fun `a finished chapter's end page goes to Home`() {
        val vm = start()
        val id = fixture.saved("alpha/one").id
        vm.openStory(id)
        vm.await<Screen.StoryReader>()
        vm.readerAt(0, 2, 0 to 1)
        // Saved while it's being read, so it's the end page that lets it go.
        assertEquals(id, handle.get<Long>("reader"))
        vm.finishStory()
        vm.await<Screen.StoryReader> { it.impact != null }
        assertNull(handle.get<Long>("reader"))

        restart().await<Screen.Home>()
    }

    @Test
    fun `kana practice goes to Home`() {
        val vm = start()
        // A chapter open first, and saved, so it's kana practice that lets it go. Read with every kana known, then
        // none, as Settings can, so the chapter opens without a kana preview and practice has kana to ask.
        val id = fixture.saved("alpha/one").id
        vm.openStory(id)
        vm.await<Screen.StoryReader>()
        assertEquals(id, handle.get<Long>("reader"))
        vm.setKanaKnown(KanaKnown.NONE)
        vm.startKana(thenCards = false)
        vm.await<Screen.Kana>()
        assertNull(handle.get<Long>("reader"))

        restart().await<Screen.Home>()
    }
}
