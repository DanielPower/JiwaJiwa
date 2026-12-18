package ca.danielpower.jstudy.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Repository
import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RobolectricTestRunner

/**
 * Local only, for the art style guide's placement notes: the screens a story or chapter shows on, at 411 × 914 dp, text
 * size 1.0 and 2.0, saved to app/build/art-shots. Runs only when app/build/art-shots-on exists. Checks nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = END_PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtShotsBundledTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private var t = System.currentTimeMillis() - 2 * 86_400_000L

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private var scale by mutableFloatStateOf(1f)
    private var height by mutableIntStateOf(914)
    private var dark by mutableStateOf(false)
    private val art: ArtSource = if (File("build/art-shots-image").exists()) PlaceholderArt else NoArt
    private var view: View? = null
    private val d get() = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density

    private fun snap(name: String, tall: Int? = null) {
        for (s in listOf(1f, 2f)) {
            for (h in listOfNotNull(914, tall)) {
                compose.runOnIdle { scale = s; height = h }
                compose.waitForIdle()
                // The pictures decode on the IO pool, which waitForIdle doesn't wait on.
                Thread.sleep(300)
                compose.waitForIdle()
                runCatching {
                    val shot = Bitmap.createBitmap((d * 411).roundToInt(), (d * h).roundToInt(), Bitmap.Config.ARGB_8888)
                    view!!.draw(Canvas(shot))
                    val suffix = (if (h == 914) "" else "-full") + (if (dark) "-dark" else "")
                    File("build/art-shots/$name$suffix-${if (s == 1f) "1.0" else "2.0"}.png").apply { parentFile!!.mkdirs() }
                        .outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.onFailure { println("no shot $name: $it") }
            }
        }
        compose.runOnIdle { scale = 1f; height = 914 }
        compose.waitForIdle()
    }

    @Test
    fun shots() {
        assumeTrue(File("build/art-shots-on").exists()); BundledAssets.assume()
        val (repo, vm) = bundledApp(viewModels, Random(7))
        vm.clock = { t }
        compose.setContent {
            view = LocalView.current
            val screen by vm.screen.collectOnMain()
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalArt provides art) {
                JStudyTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    WithAppFonts { Box(Modifier.size(411.dp, height.dp)) { App(vm, screen) } }
                }
            }
        }
        val where = "art shots"
        var s = vm.await<Screen.Setup>(where, "setup") { it.genres.isNotEmpty() }
        while (true) {
            if (s.page == SetupPage.KANA) vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
            s = vm.screen.value as Screen.Setup
            if (s.page == s.pages.last()) break
            val page = s.page
            vm.setupNext()
            s = vm.await(where, "next page") { it.page != page }
        }
        vm.finishSetup()
        vm.await<Screen.Home>(where, "home")
        vm.settle(where)
        snap("home-first")

        fun readNext(name: String?) {
            vm.goHome(); vm.settle(where)
            val home = vm.await<Screen.Home>(where, "home")
            val entry = when (val n = home.dashboard.next) {
                is NextUp.Read -> n.chapter.item
                is NextUp.Review -> n.orRead?.item ?: error("Home offers $n")
                else -> error("Home offers $n")
            }
            vm.openStory(entry.story.id, anyway = true)
            vm.settle(where)
            while (true) {
                val sc = vm.screen.value
                if (sc is Screen.StoryReader && sc.reading.lesson != null) {
                    if (name != null) snap("$name-lesson", 2400)
                    vm.readAfterLesson(); vm.settle(where)
                } else if (sc is Screen.StoryReader) break
                else error("opened ${sc::class.simpleName}")
            }
            if (name != null) snap("$name-reader")
            vm.readerAt(0, 2, null, 200)
            vm.readerAt(1, 2, null, 0)
            vm.finishStory()
            vm.await<Screen.StoryReader>(where, "end page") { it.impact != null }
            vm.settle(where)
            if (name != null) snap("$name-end", 2400)
            t += 10 * 60_000L
        }

        readNext("ch1")
        readNext(null)
        readNext(null)
        vm.goHome(); vm.settle(where)
        snap("home-day1", 1800)
        vm.openStories(); vm.settle(where)
        snap("read", 3200)
        vm.openSeries("arrival"); vm.settle(where)
        snap("story-arrival", 2400)
        // Next day: the same chapter flow again, with a lesson likely on the way.
        t += 86_400_000L
        readNext("next")
        vm.goHome(); vm.settle(where)
        snap("home-day2", 1800)
        dark = true
        vm.openStories(); vm.settle(where)
        snap("read", 3200)
        vm.goHome(); vm.settle(where)
        snap("home-day2")
        dark = false
        // The next morning, reading first: Home's card offers a chapter.
        t += 86_400_000L
        vm.goHome(); vm.settle(where)
        snap("home-day3")
        vm.openSeries("arrival"); vm.settle(where)
        snap("story-arrival-day3")
    }

    @Test
    fun libraryShots() {
        assumeTrue(File("build/art-shots-on").exists()); BundledAssets.assume()
        val (_, vm) = bundledApp(viewModels, Random(7))
        vm.clock = { t }
        compose.setContent {
            view = LocalView.current
            val screen by vm.screen.collectOnMain()
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalArt provides art) {
                JStudyTheme(ThemeMode.LIGHT) { WithAppFonts { Box(Modifier.size(411.dp, height.dp)) { App(vm, screen) } } }
            }
        }
        val where = "library shots"
        var s = vm.await<Screen.Setup>(where, "setup") { it.genres.isNotEmpty() }
        while (true) {
            if (s.page == SetupPage.KANA) vm.editSetup { it.copy(kana = KanaKnown.BOTH) }
            if (s.page == SetupPage.LEVEL) vm.editSetup { it.copy(readLevel = 4) }
            s = vm.screen.value as Screen.Setup
            if (s.page == s.pages.last()) break
            val page = s.page
            vm.setupNext()
            s = vm.await(where, "next page") { it.page != page }
        }
        vm.finishSetup()
        vm.await<Screen.Home>(where, "home")
        vm.settle(where)
        snap("lv-home")
        vm.openStories(); vm.settle(where)
        snap("lv-read")
        vm.openSeries("bakery-on-the-hill"); vm.settle(where)
        snap("lv-story-bakery")
        vm.openSeries("summer-to-snow"); vm.settle(where)
        snap("lv-story-summer")
    }
}
