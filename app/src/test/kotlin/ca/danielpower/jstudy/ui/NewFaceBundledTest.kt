package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Dictionary
import ca.danielpower.jstudy.data.DictionaryInstall
import ca.danielpower.jstudy.data.ProgressStore
import ca.danielpower.jstudy.data.Repository
import java.io.File
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The finish page of Ramen Night's "The manager" gets 店長's reading with its New face (#1636): they never speak under
 * a label with one before then, so it comes from the cast's names, as "People so far" has them.
 */
@RunWith(RobolectricTestRunner::class)
class NewFaceBundledTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private val now = System.currentTimeMillis() - 3 * 86_400_000L

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private fun repo(): Repository {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(ProgressStore.NAME)
        context.deleteDatabase(Dictionary.NAME)
        BundledAssets.dictionary.copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
        val identity = Dictionary.identity(
            bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
            updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
        )
        context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
        return Repository(context, { name ->
            if (name.startsWith("stories/")) File(BundledAssets.stories, name.removePrefix("stories/")).inputStream() else context.assets.open(name)
        })
    }

    @Test
    fun `the end page has the manager's reading over their name`() {
        BundledAssets.assume()
        val repo = repo()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
        val vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
        })[AppViewModel::class.java]
        vm.waitFor { it is Screen.Setup }
        vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
        vm.finishSetup()
        vm.waitFor { it is Screen.Home }
        // The path first: asking for it saves each chapter's row.
        val path = repo.storyPath()
        val rows = repo.store.pathRows()
        val chapters = path.filter { it.series.id == "arrival" || it.series.id == "ramen-night" }.flatMap { it.chapters }
        val manager = chapters.indexOfFirst { it.chapter.story.id == "ramen-night/the-manager" }
        chapters.take(manager).forEach { repo.finishChapter(repo.story(rows.getValue(it.chapter.story.id).id)!!, now, emptySet(), emptySet()) }
        val id = rows.getValue("ramen-night/the-manager").id
        vm.openStory(id, anyway = true)
        vm.waitFor { it is Screen.StoryReader }
        // Grammar pages come first, one for each topic the chapters finished above left unlearned.
        while ((vm.screen.value as Screen.StoryReader).then != null) {
            val page = (vm.screen.value as Screen.StoryReader).reading.story.id
            vm.readAfterLesson()
            vm.waitFor { it is Screen.StoryReader && it.reading.story.id != page }
        }
        vm.finishStory()
        vm.waitFor { it is Screen.StoryReader && it.impact != null }
        val end = vm.screen.value as Screen.StoryReader
        val faces = end.faces!!
        assertEquals("てんちょう", faces.reading.labelPieces(faces.names.single()).single { (piece, shown) -> shown && piece.base == "店長" }.first.ruby)
    }

    private fun AppViewModel.waitFor(also: (Screen) -> Boolean) = compose.waitUntil(30_000) {
        // The end page waits out the finish stamp on the main thread's clock.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        also(screen.value)
    }
}
