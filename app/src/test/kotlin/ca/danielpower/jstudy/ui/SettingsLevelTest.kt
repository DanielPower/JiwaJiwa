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
import ca.danielpower.jstudy.core.KanaCourse
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.KanaProgress
import ca.danielpower.jstudy.core.KanaStage
import ca.danielpower.jstudy.core.Script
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
    private fun settings(kana: KanaKnown, done: Boolean = false, level: Int = ReadLevel.NONE, clear: Set<Script> = emptySet(), stillLearning: Int = 0) {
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
        // Every kana of these scripts clear, as practice leaves them.
        val shown = KanaCourse.sets.filter { it.script in clear }.flatMap { it.kana }
        for ((i, k) in shown.withIndex()) {
            // The last few still being checked, so all are practised and not all clear.
            val stage = if (i >= shown.size - stillLearning) KanaStage.LEARNING else KanaStage.CLEAR
            fixture.store.saveKana(KanaProgress(k, stage, introducedDay = 1, lastDay = 1), 0L, 1L, true, 900)
        }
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
    fun `a Neither learner on day 1 still reads Neither (#2051)`() {
        settings(KanaKnown.NONE)
        compose.onNodeWithText("Kana you already read: Neither").assertExists()
    }

    @Test
    fun `a Neither learner who has cleared hiragana reads Hiragana only, and the help is about katakana (#2051)`() {
        settings(KanaKnown.NONE, clear = setOf(Script.HIRAGANA))
        compose.onNodeWithText("Kana you already read: Hiragana only").assertExists()
        compose.onNodeWithText("If you already read katakana, change it to Both to skip its practice.").assertExists()
        compose.onNodeWithText("Level you can already read").assertDoesNotExist()
        // Neither is behind them, and the chip already selected changes nothing when tapped.
        compose.onNodeWithText("Neither").assertDoesNotExist()
        compose.onNodeWithText("Hiragana only", substring = false).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(KanaKnown.NONE, Repository.get(ApplicationProvider.getApplicationContext<Application>()).kanaKnown())
    }

    @Test
    fun `between all hiragana practised and all clear, Settings shows progress and never says to learn (#2051)`() {
        settings(KanaKnown.NONE, clear = setOf(Script.HIRAGANA), stillLearning = 6)
        val total = KanaCourse.sets.filter { it.script == Script.HIRAGANA }.sumOf { it.kana.size }
        compose.onNodeWithText("Hiragana: all practiced, ${total - 6} of $total clear").assertExists()
        // The row keeps its heading under the progress line, which only says what the app has seen.
        compose.onNodeWithText("Kana you already read: Neither").assertExists()
        compose.onNodeWithText("to learn", substring = true).assertDoesNotExist()
        // The chips are what you claim, so they stay under it.
        compose.onNodeWithText("Both").performScrollTo().assertExists()
    }

    @Test
    fun `in that stretch the chips stay and Both can be picked, as at setup (#2051)`() {
        settings(KanaKnown.NONE, clear = setOf(Script.HIRAGANA), stillLearning = 6)
        compose.onNodeWithText("Both").performScrollTo().performClick()
        vm.await<Screen.Settings>(WHERE, "Settings after Both") { it.kana == KanaKnown.BOTH }
        compose.waitForIdle()
        compose.onNodeWithText("Kana you already read: Both").assertExists()
        compose.onNodeWithText("Level you can already read").performScrollTo().assertExists()
    }

    @Test
    fun `a learner who finished the course before hiragana's day was kept has no progress line after a miss (#2051)`() {
        settings(KanaKnown.NONE, done = true, clear = setOf(Script.HIRAGANA), stillLearning = 3)
        compose.onNodeWithText("Hiragana: all practiced", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Kana you already read: Neither").assertDoesNotExist()
    }

    @Test
    fun `a Neither learner who has cleared the course has no kana row, only the level (#2051)`() {
        settings(KanaKnown.NONE, done = true, clear = setOf(Script.HIRAGANA, Script.KATAKANA))
        compose.onNodeWithText("Kana you already read: Neither").assertDoesNotExist()
        compose.onNodeWithText("Kana you already read: Hiragana only").assertDoesNotExist()
        compose.onNodeWithText("Change it to skip practice for a script you already read.").assertDoesNotExist()
        compose.onNodeWithText("Level you can already read").performScrollTo().assertExists()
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
