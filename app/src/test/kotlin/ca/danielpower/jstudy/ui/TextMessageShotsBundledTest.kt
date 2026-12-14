package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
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
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshots of text messages in the reader (#2117), only with -Pshots=text-messages: Landed? and The konbini, as a
 * learner reading Arrival in order meets them, at text size 1.0 and 2.0, light and dark, horizontal and vertical, each
 * page with text saved to app/build/text-messages. It checks nothing; it's for the pull request's before and after.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h914dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextMessageShotsBundledTest {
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

    private class Look(val dark: Boolean, val scale: Float, val vertical: Boolean) {
        val name get() = "${if (vertical) "v" else "h"}-${if (dark) "dark" else "light"}-${scale}"
    }

    private var state by mutableStateOf<Screen.StoryReader?>(null)
    private var look by mutableStateOf(Look(false, 1f, false))
    private var view: View? = null

    @Test
    fun `text messages in Landed and The konbini`() {
        assumeTrue(System.getProperty("jstudy.shots") == "text-messages")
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
        compose.setContent {
            view = LocalView.current
            val shown = state ?: return@setContent
            val l = look
            key(l.name, shown.reading.story.id) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, l.scale)) {
                    JStudyTheme(if (l.dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        // On the theme's paper, as the app's own Surface draws it.
                        WithAppFonts { Surface(Modifier.fillMaxSize()) { StoryReaderScreen(shown.copy(style = shown.style.copy(vertical = l.vertical)), vm) } }
                    }
                }
            }
        }
        val path = repo.storyPath()
        val rows = repo.store.pathRows()
        val chapters = path.first { it.series.id == "arrival" }.chapters.map { it.chapter.story.id }
        var read = 0
        for ((chapter, name) in listOf("arrival/narita" to "landed", "arrival/the-konbini" to "konbini")) {
            val at = chapters.indexOf(chapter)
            chapters.subList(read, at).forEach { repo.finishChapter(repo.story(rows.getValue(it).id)!!, now, emptySet(), emptySet()) }
            read = at
            vm.openStory(rows.getValue(chapter).id, anyway = true)
            vm.waitFor { it is Screen.StoryReader && it.reading.story.id != state?.reading?.story?.id }
            while ((vm.screen.value as Screen.StoryReader).then != null) {
                val page = (vm.screen.value as Screen.StoryReader).reading.story.id
                vm.readAfterLesson()
                vm.waitFor { it is Screen.StoryReader && it.reading.story.id != page }
            }
            val opened = vm.screen.value as Screen.StoryReader
            for (vertical in listOf(false, true)) for (dark in listOf(false, true)) for (scale in listOf(1f, 2f)) {
                look = Look(dark, scale, vertical)
                state = opened
                shoot("$name-${look.name}", vertical)
            }
        }
    }

    private val pageLabel = SemanticsMatcher("page label") { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { PAGE.matches(it.text) }
    }

    /** Each page of text, turned to in turn, saved; the finish stamp's page isn't. */
    private fun shoot(name: String, vertical: Boolean) {
        repeat(6) { n ->
            idle()
            val label = compose.onAllNodes(pageLabel, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrNull(SemanticsProperties.Text)?.firstNotNullOfOrNull { PAGE.matchEntire(it.text) }
            save("$name-p${n + 1}")
            val (page, pages) = label?.destructured?.let { (a, b) -> a.toInt() to b.toInt() } ?: return
            if (page >= pages) return
            compose.onRoot().performTouchInput {
                val y = height * 0.8f
                val (from, to) = if (vertical) width * 0.1f to width * 0.9f else width * 0.9f to width * 0.1f
                swipe(Offset(from, y), Offset(to, y), 300)
            }
        }
    }

    private fun idle() = repeat(10) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        compose.waitForIdle()
    }

    private fun save(name: String) {
        val v = view ?: return
        val shot = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(shot))
        File("build/text-messages/$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun AppViewModel.waitFor(also: (Screen) -> Boolean) = compose.waitUntil(30_000) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        also(screen.value)
    }

    private companion object {
        val PAGE = Regex("""(\d+) / (\d+)""")
    }
}
