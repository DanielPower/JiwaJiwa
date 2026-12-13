package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.ReadLevel
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import ca.danielpower.jstudy.data.SavedKeys
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings asks the level you can already read only as setup does: once you read both kana (#1988). */
@RunWith(RobolectricTestRunner::class)
class SettingsLevelTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val viewModels = ViewModelStore()

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private lateinit var vm: AppViewModel

    /** Settings for a learner set up with [kana], [done] when they've finished the kana course since, drawn as the app draws it. */
    private fun settings(kana: KanaKnown, done: Boolean = false, level: Int = ReadLevel.NONE) {
        val fixture = RepositoryFixture()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        vm.await<Screen.Setup>(WHERE, "setup")
        vm.editSetup { it.copy(kana = kana, readLevel = level) }
        vm.finishSetup()
        vm.await<Screen.Home>(WHERE, "Home")
        // Every kana cleared once, as the course's end records it.
        if (done) fixture.store.setValues(mapOf(SavedKeys.KANA_CLEAR_DAY to "20000"))
        vm.openSettings()
        vm.await<Screen.Settings>(WHERE, "Settings")
        compose.setContent {
            val screen by vm.screen.collectOnMain()
            WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { (screen as? Screen.Settings)?.let { SettingsScreen(it, ThemeMode.LIGHT, {}, {}, {}, vm) } } }
        }
        compose.waitForIdle()
    }

    @Test
    fun `a Neither learner sees no level to pick`() {
        settings(KanaKnown.NONE)
        compose.onNodeWithText("Level you can already read").assertDoesNotExist()
        compose.onNodeWithText("Kana you already read: Neither").assertExists()
        compose.onNodeWithText("Change it to skip practice for a script you already read.").assertExists()
    }

    @Test
    fun `a Both learner is given no hint to skip practice (W5)`() {
        settings(KanaKnown.BOTH)
        compose.onNodeWithText("Kana you already read: Both").assertExists()
        compose.onNodeWithText("Change it to skip practice for a script you already read.").assertDoesNotExist()
    }

    @Test
    fun `a Hiragana-only learner sees no level to pick`() {
        settings(KanaKnown.HIRAGANA)
        compose.onNodeWithText("Level you can already read").assertDoesNotExist()
    }

    @Test
    fun `a learner who has finished the kana course does, as one who read both from the start`() {
        settings(KanaKnown.NONE, done = true)
        compose.onNodeWithText("Level you can already read").performScrollTo().assertExists()
    }

    @Test
    fun `a learner who read both kana from the start does`() {
        settings(KanaKnown.BOTH)
        compose.onNodeWithText("Level you can already read").performScrollTo().assertExists()
    }

    @Test
    fun `switching to Neither in Settings takes the row away there and then`() {
        settings(KanaKnown.BOTH)
        compose.onNodeWithText("Level you can already read").performScrollTo().assertExists()
        compose.onNodeWithText("Neither").performScrollTo().performClick()
        vm.await<Screen.Settings>(WHERE, "Settings after Neither") { it.kana == KanaKnown.NONE }
        compose.waitForIdle()
        compose.onNodeWithText("Level you can already read").assertDoesNotExist()
    }

    /** The level a learner read at as setup saved it, then the kana answer switched to [to] in Settings. */
    private fun switchedTo(to: KanaKnown, done: Boolean = false) {
        settings(KanaKnown.BOTH, done = done, level = 5)
        assertEquals(5, fixtureRepoLevel())
        compose.onNodeWithText(to.label).performScrollTo().performClick()
        vm.await<Screen.Settings>(WHERE, "Settings after ${to.label}") { it.kana == to }
        compose.waitForIdle()
    }

    private fun fixtureRepoLevel() = Repository.get(ApplicationProvider.getApplicationContext<Application>()).readLevel()

    @Test
    fun `switching to Neither clears the level, as setup saves none for it`() {
        switchedTo(KanaKnown.NONE)
        assertEquals(ReadLevel.NONE, fixtureRepoLevel())
        assertEquals(ReadLevel.NONE, (vm.screen.value as Screen.Settings).readLevel)
        compose.onNodeWithText("Level you can already read").assertDoesNotExist()
    }

    @Test
    fun `switching to Hiragana only clears the level, as setup saves none for it`() {
        switchedTo(KanaKnown.HIRAGANA)
        assertEquals(ReadLevel.NONE, fixtureRepoLevel())
        assertEquals(ReadLevel.NONE, (vm.screen.value as Screen.Settings).readLevel)
        compose.onNodeWithText("Level you can already read").assertDoesNotExist()
    }

    @Test
    fun `a learner who has finished the kana course keeps the level when they switch, as the row stays`() {
        switchedTo(KanaKnown.NONE, done = true)
        assertEquals(5, fixtureRepoLevel())
        compose.onNodeWithText("Level you can already read").performScrollTo().assertExists()
    }

    private companion object {
        const val WHERE = "Settings' level row"
    }
}
