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
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * A chapter's end page shows the Next it keeps from its first frame (#1505): Next set at the chapter's opening
 * pointed at the chapter itself, and the page drew it before swapping in the real one.
 */
@RunWith(RobolectricTestRunner::class)
class FinishNextTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private val watching = CoroutineScope(Dispatchers.Unconfined)

    @After
    fun forget() {
        watching.cancel()
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    @Test
    fun `the end page's first state already has the Next it keeps`() {
        val fixture = RepositoryFixture()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        val vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        vm.waitFor { it is Screen.Setup }
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        vm.waitFor { it is Screen.Home }
        val id = fixture.saved("alpha/one").id
        vm.openStory(id)
        vm.waitFor { it is Screen.StoryReader }
        // Every end page state as it's set: unconfined, the watcher sees each on the thread that sets it.
        val ends = Collections.synchronizedList(mutableListOf<NextStep?>())
        watching.launch { vm.screen.collect { s -> if (s is Screen.StoryReader && s.impact != null) ends += s.next } }
        vm.finishStory()
        vm.waitFor { it is Screen.StoryReader && it.impact != null && it.reading.story.readAt != null }
        compose.waitForIdle()
        val kept = (vm.screen.value as Screen.StoryReader).next
        assertEquals(fixture.saved("alpha/two").id, kept?.storyId)
        assertEquals(listOf(kept), ends.distinct())
    }

    private fun AppViewModel.waitFor(also: (Screen) -> Boolean) = compose.waitUntil(5_000) {
        // The end page waits out the finish stamp on the main thread's clock.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        also(screen.value)
    }
}
