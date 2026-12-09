package ca.danielpower.jstudy.ui

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.data.Repository
import ca.danielpower.jstudy.data.RepositoryFixture
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** "What do you like to read?" is a card in Read until it's answered or dismissed, then never again (#798, #1426). */
@RunWith(RobolectricTestRunner::class)
class GenreAskedOnceTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private lateinit var fixture: RepositoryFixture
    private lateinit var vm: AppViewModel

    @After
    fun forgetRepository() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun stories(check: (Screen.Stories) -> Boolean) {
        compose.waitUntil(5_000) { (vm.screen.value as? Screen.Stories)?.let(check) == true }
    }

    private fun pastFoundation() {
        fixture = RepositoryFixture(shelf = true)
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, fixture.repo)
        vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        compose.waitUntil(5_000) { vm.screen.value is Screen.Setup }
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        compose.waitUntil(5_000) { vm.screen.value is Screen.Home }
        for (id in listOf("alpha/one", "alpha/two", "beta/one", "beta/two", "beta/three")) {
            fixture.repo.finishChapter(fixture.saved(id), System.currentTimeMillis(), emptySet(), emptySet())
        }
    }

    @Test
    fun `the door asks with a card, not a sheet over Read`() {
        pastFoundation()
        vm.openStories()
        stories { it.askGenres }
        assertFalse((vm.screen.value as Screen.Stories).picking)
        // Looking isn't answering: it's still there next time.
        assertFalse(fixture.repo.genresAsked())
        vm.openStories()
        stories { it.askGenres }
    }

    @Test
    fun `Anything is fine dismisses the card for good`() {
        pastFoundation()
        vm.openStories()
        stories { it.askGenres }
        vm.likeGenres(emptyList())
        stories { !it.askGenres }
        assertTrue(fixture.repo.genresAsked())
        assertEquals(emptySet<String>(), fixture.repo.likedGenres())
        vm.openStories()
        stories { !it.askGenres }
    }

    @Test
    fun `picking from the card keeps the picks and the card doesn't come back`() {
        pastFoundation()
        vm.openStories()
        stories { it.askGenres }
        vm.pickGenres()
        stories { it.picking }
        vm.likeGenres(listOf("food"))
        stories { !it.picking && !it.askGenres && it.liked == setOf("food") }
        vm.openStories()
        stories { !it.askGenres && it.liked == setOf("food") }
    }

    @Test
    fun `closing the card's sheet unanswered counts as an answer, so Read doesn't ask again`() {
        pastFoundation()
        vm.openStories()
        stories { it.askGenres }
        vm.pickGenres()
        stories { it.picking }
        vm.closeGenres()
        stories { !it.picking && !it.askGenres }
        assertTrue(fixture.repo.genresAsked())
        assertEquals(emptySet<String>(), fixture.repo.likedGenres())
        vm.openStories()
        stories { !it.askGenres }
    }

    @Test
    fun `closing the sheet reopened from Change keeps the picks`() {
        pastFoundation()
        vm.likeGenres(listOf("food"))
        vm.openStories()
        stories { it.liked == setOf("food") }
        vm.pickGenres()
        vm.closeGenres()
        stories { !it.picking }
        assertEquals(setOf("food"), fixture.repo.likedGenres())
    }
}
