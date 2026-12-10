package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.SheetLead
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The over-limit sheet's main button is the calm way to stop, never "Review instead" with nothing due (#1626). */
@RunWith(RobolectricTestRunner::class)
class LimitSheetLeadTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val viewModels = ViewModelStore()
    private lateinit var vm: AppViewModel
    private var prompt by mutableStateOf<LimitPrompt?>(null)

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun setUp() {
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
        compose.setContent { WithDefaultFonts { JStudyTheme(ThemeMode.LIGHT) { prompt?.let { LimitSheet(it, vm) } } } }
    }

    private fun show(lead: SheetLead) {
        compose.runOnIdle { prompt = LimitPrompt(1, "Arrival", "Chapter 9", "20 new words is enough for one day. This one adds 3 more.", lead) }
        compose.waitForIdle()
    }

    @Test
    fun `with nothing due and no easy read, Good for today leads and reading on is the quieter button`() {
        setUp()
        vm.openStories()
        vm.await<Screen>(WHERE, "the Read tab") { it !is Screen.Home }
        show(SheetLead.GOOD_FOR_TODAY)
        compose.onNodeWithText("Review instead").assertDoesNotExist()
        compose.onNodeWithText("Pick an easy read").assertDoesNotExist()
        compose.onNodeWithText("Read it anyway").assertExists()
        compose.onNodeWithText("Good for today").performClick()
        vm.await<Screen.Home>(WHERE, "Home after Good for today")
        assertNull(vm.limit.value)
    }

    @Test
    fun `reviews lead only when some are due, and an easy read before them`() {
        setUp()
        show(SheetLead.REVIEWS)
        compose.onNodeWithText("Review instead").assertExists()
        compose.onNodeWithText("Good for today").assertDoesNotExist()
        show(SheetLead.EASY_READ)
        compose.onNodeWithText("Pick an easy read").assertExists()
        compose.onNodeWithText("Review instead").assertDoesNotExist()
        compose.onNodeWithText("Read it anyway").assertExists()
    }

    private companion object {
        const val WHERE = "Limit sheet"
    }
}
