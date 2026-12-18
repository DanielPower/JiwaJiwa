package ca.danielpower.jstudy.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Dictionary
import ca.danielpower.jstudy.data.DictionaryInstall
import ca.danielpower.jstudy.data.ProgressStore
import ca.danielpower.jstudy.data.Repository
import java.io.File
import java.time.Duration
import kotlin.math.roundToInt
import kotlin.random.Random
import org.robolectric.Shadows.shadowOf

// What the tests of chapters' end pages over the bundled stories share: IntroPathBundledTest, which walks to them,
// and N5DoneEndPageBundledTest, which builds the foundation's last.

/** The screen those tests run on: a typical phone of 6 inches or more (small phones aren't a target, #2137). Real text sizes need @GraphicsMode(NATIVE) too. */
internal const val END_PHONE = "w411dp-h914dp-xxhdpi"

// A typical phone's reader: 411 × 914 dp, less the status bar (24 dp) and three-button navigation (48 dp).
private const val SCREEN_WIDTH = 411
private const val SCREEN_HEIGHT = 914 - 24 - 48

// The least of the end page left in view above its pinned button: about a quarter of that screen.
private const val MIN_PAGE = 120f

private val END_SHOTS = File("build/end-pages")

/**
 * End pages drawn in the real reader on a typical phone, to check each keeps its main button on the first screen
 * (#1495): 411 × 914 dp, less a 24 dp status bar and a 48 dp three-button navigation bar, as the reader sits inside
 * safeDrawing, in the app's own font.
 *
 * What counts as seen: the page's main button (Next, or Review or "Good for today" when that leads) whole on the
 * first screen, unscrolled. Either the button in place lies wholly inside the scrolling page's view, or, when it
 * doesn't, its pinned copy ([END_PINNED]) is there and lies wholly above the bottom of the screen, with at least
 * [MIN_PAGE] dp of the page still in view above it, so the summary isn't left a strip too thin to read. Nothing
 * else is asked of the pinned copy: it's the same button, laid out under the page rather than over it, so it covers
 * nothing. A page with no main button at all is a miss too. A second button under a leading Review isn't asked to fit.
 *
 * Text size 2.0 is a linear font scale here; Android 14 and up grow large text less than that, so real phones
 * draw it smaller and this errs on the safe side.
 *
 * One composition draws them all, its state swapped from page to page, which keeps it to a few seconds. So make
 * one of these a test.
 */
internal class EndPageGuard(private val compose: ComposeContentTestRule, vm: AppViewModel, art: ArtSource = NoArt) {
    /** The pictures drawn (#2187): with a file or without, switched between pages as the page is. */
    var art by mutableStateOf(art)
    private var shown by mutableStateOf<Screen.StoryReader?>(null)
    private var scale by mutableFloatStateOf(1f)
    private var view: View? = null
    private val d = ApplicationProvider.getApplicationContext<Context>().resources.displayMetrics.density

    init {
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalArt provides art) {
                JStudyTheme(ThemeMode.LIGHT) {
                    WithAppFonts {
                        Box(Modifier.size(SCREEN_WIDTH.dp, SCREEN_HEIGHT.dp)) { shown?.let { StoryReaderScreen(it, vm) } }
                    }
                }
            }
        }
    }

    /**
     * Draws [end] at text size [size] and says how its main button is hidden, or null when it's seen. With [stop],
     * [end] is the day's soft stop, so that button must be "Good for today".
     */
    fun miss(end: Screen.StoryReader, size: Float, stop: Boolean = false): String? {
        compose.runOnIdle {
            scale = size
            shown = end
        }
        compose.waitForIdle()
        fun one(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        fun top(n: SemanticsNode) = n.positionInRoot.y / d
        fun bottom(n: SemanticsNode) = (n.positionInRoot.y + n.size.height) / d
        val page = one(END_PAGE)
        val main = one(END_MAIN)
        val pinned = one(END_PINNED)
        val stopShown = !stop || compose.onAllNodes(hasText(GOOD_FOR_TODAY) and hasAnyAncestor(hasTestTag(END_MAIN)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        return when {
            !stopShown -> "its main button isn't \"$GOOD_FOR_TODAY\" at the day's new-word limit"
            page == null || (main == null && pinned == null) -> "no main button"
            main != null && top(main) >= top(page) && bottom(main) <= bottom(page) -> null
            pinned != null && bottom(pinned) > SCREEN_HEIGHT -> "its main button is ${(bottom(pinned) - SCREEN_HEIGHT).roundToInt()} dp below the fold"
            pinned != null && bottom(page) - top(page) < MIN_PAGE -> "only ${(bottom(page) - top(page)).roundToInt()} dp of page left above the pinned button"
            pinned != null -> null
            else -> "its main button is ${(bottom(main!!) - bottom(page)).roundToInt()} dp below the fold"
        }
    }

    /**
     * Draws [end] at text size 1.0 and gives its main button's text, and whether a button reading [next] is on the
     * page outside it that can be tapped, as the outlined Next under "Good for today" is at the day's stop, never locked (#1620).
     */
    fun buttons(end: Screen.StoryReader, next: String?): Pair<String, Boolean> {
        compose.runOnIdle {
            scale = 1f
            shown = end
        }
        compose.waitForIdle()
        val main = compose.onAllNodes(hasTestTag(END_MAIN) or hasAnyAncestor(hasTestTag(END_MAIN)), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }.joinToString(" ")
        val under = next != null && compose.onAllNodes(hasText(next) and hasAnyAncestor(hasClickAction()) and !hasAnyAncestor(hasTestTag(END_MAIN)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        return main to under
    }

    /**
     * Draws [end] at text size [size] and says how the foundation-done mark heading it is hidden, or null when the
     * whole of it, seal to count, is on the first screen above any pinned button (#1530).
     */
    fun markMiss(end: Screen.StoryReader, size: Float): String? {
        compose.runOnIdle {
            scale = size
            shown = end
        }
        compose.waitForIdle()
        fun one(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        val page = one(END_PAGE) ?: return "no end page"
        val mark = one(END_FOUNDATION) ?: return "no foundation-done mark"
        // Its full height, not what's left after clipping.
        val under = (mark.positionInRoot.y + mark.size.height - page.positionInRoot.y - page.size.height) / d
        return when {
            mark.positionInRoot.y < page.positionInRoot.y -> "the mark is scrolled off the top"
            under > 0 -> "the mark ends ${under.roundToInt()} dp below the fold"
            else -> null
        }
    }

    /** Saves the screen as last drawn to app/build/end-pages, as [name]. It takes a second or two. */
    fun save(name: String) {
        runCatching {
            // Drawn straight from the view: Robolectric's PixelCopy, under captureToImage, never finishes.
            val shot = Bitmap.createBitmap((d * SCREEN_WIDTH).roundToInt(), (d * SCREEN_HEIGHT).roundToInt(), Bitmap.Config.ARGB_8888)
            view!!.draw(Canvas(shot))
            File(END_SHOTS, "$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { println("no screenshot $name: $it") }
    }
}

/**
 * A fresh install: the built dictionary copied in as on a first run, the bundled stories, and a view model over them,
 * kept in [viewModels]. The test clears that and [Repository]'s instance after.
 */
internal fun bundledApp(viewModels: ViewModelStore, random: Random): Pair<Repository, AppViewModel> {
    val context: Context = ApplicationProvider.getApplicationContext()
    context.deleteDatabase(ProgressStore.NAME)
    context.deleteDatabase(Dictionary.NAME)
    BundledAssets.dictionary.copyTo(context.getDatabasePath(Dictionary.NAME), overwrite = true)
    val identity = Dictionary.identity(
        bundled = { context.assets.open("databases/${Dictionary.IDENTITY}").bufferedReader().use { it.readText() } },
        updatedAt = { context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime },
    )
    context.getSharedPreferences("dictionary", Context.MODE_PRIVATE).edit().putString(DictionaryInstall.COPIED, identity).commit()
    val repo = Repository(context, { name ->
        if (name.startsWith("stories/")) File(BundledAssets.stories, name.removePrefix("stories/")).inputStream() else context.assets.open(name)
    }, random)
    Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, repo)
    val vm = ViewModelProvider(viewModels, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AppViewModel(ApplicationProvider.getApplicationContext<Application>(), SavedStateHandle()) as T
    })[AppViewModel::class.java]
    return repo to vm
}

/**
 * Waits until the view model's taps' work has all run ([AppViewModel.busy]). It doesn't wait for work the view
 * model posts to the main thread for later, as the end page's summary after the stamp: [await] that.
 */
internal fun AppViewModel.settle(where: String) {
    val until = System.nanoTime() + 30_000_000_000L
    while (true) {
        shadowOf(Looper.getMainLooper()).idle()
        if (!busy) {
            shadowOf(Looper.getMainLooper()).idle()
            if (!busy) return
        }
        if (System.nanoTime() > until) throw AssertionError("$where: the view model's work didn't settle, on ${screen.value}")
        Thread.sleep(1)
    }
}

/**
 * Waits for the view model's next screen of type [T] that passes [also], running the main looper (the end
 * page's summary waits there for the stamp) while its taps' work runs on IO threads.
 */
internal inline fun <reified T : Screen> AppViewModel.await(where: String, what: String, crossinline also: (T) -> Boolean = { true }): T {
    val until = System.nanoTime() + 30_000_000_000L
    while (true) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        val s = screen.value
        if (s is T && also(s)) return s
        if (T::class == Screen::class && limit.value != null) return s as T
        if (System.nanoTime() > until) throw AssertionError("$where: waited for $what, still on $s")
        Thread.sleep(1)
    }
}
