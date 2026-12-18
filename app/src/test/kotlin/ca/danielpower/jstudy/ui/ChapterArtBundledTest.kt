package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import ca.danielpower.jstudy.core.KanaKnown
import ca.danielpower.jstudy.core.NextUp
import ca.danielpower.jstudy.data.BundledAssets
import ca.danielpower.jstudy.data.Repository
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Chapter descriptions and picture slots over the bundled stories (#2187): where they show, that a locked chapter
 * shows neither, that large text (1.3 and up) drops the pictures, that a slot with no file is left out and one with
 * a file is drawn, and that the finish page's main button stays on the first screen with Next's picture and without.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = END_PHONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChapterArtBundledTest {
    @get:Rule val compose = composeRuleWithActivity()
    private val viewModels = ViewModelStore()
    private var t = System.currentTimeMillis() - 2 * 86_400_000L
    private val where = "chapter art"

    @After
    fun forget() {
        viewModels.clear()
        Repository::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    private var scale by mutableFloatStateOf(1f)
    private var art by mutableStateOf<ArtSource>(NoArt)

    private fun fresh(): AppViewModel {
        val (_, vm) = bundledApp(viewModels, Random(7))
        vm.clock = { t }
        return vm
    }

    private fun setUp(vm: AppViewModel) {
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
    }

    /** Reads Home's chapter through to its end page. */
    private fun readNext(vm: AppViewModel): Screen.StoryReader {
        vm.goHome(); vm.settle(where)
        val home = vm.await<Screen.Home>(where, "home")
        val entry = when (val n = home.dashboard.next) {
            is NextUp.Read -> n.chapter.item
            is NextUp.Review -> n.orRead?.item ?: error("Home offers $n")
            else -> error("Home offers $n")
        }
        vm.openStory(entry.story.id, anyway = true)
        vm.settle(where)
        while ((vm.screen.value as Screen.StoryReader).reading.lesson != null) {
            vm.readAfterLesson(); vm.settle(where)
        }
        vm.readerAt(0, 2, null, 200)
        vm.readerAt(1, 2, null, 0)
        vm.finishStory()
        val end = vm.await<Screen.StoryReader>(where, "end page") { it.impact != null }
        vm.settle(where)
        t += 10 * 60_000L
        return end
    }

    private fun texts(tag: String) = compose.onAllNodes(hasAnyAncestor(hasTestTag(tag)) or hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    private fun placedTiles() = compose.onAllNodesWithTag(ART_TILE, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }

    private fun tiles() = placedTiles().size

    private fun at(size: Float) {
        compose.runOnIdle { scale = size }
        compose.waitForIdle()
    }

    @Test
    fun `descriptions show where the doc puts them, never on a locked chapter, and pictures only where their files are`() {
        BundledAssets.assume()
        val vm = fresh()
        compose.setContent {
            val screen by vm.screen.collectOnMain()
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), LocalArt provides art) {
                JStudyTheme(ThemeMode.LIGHT) { WithAppFonts { Box(Modifier.size(411.dp, 842.dp)) { App(vm, screen) } } }
            }
        }
        setUp(vm)
        // A fresh install's card: Arrival 1, with the story's premise in the scene's slot, at 1.0 and 2.0 alike.
        val premise = requireNotNull((vm.screen.value as Screen.Home).dashboard.let { (it.next as NextUp.Read).chapter.item.series.premiseShort })
        compose.waitForIdle()
        assertEquals(listOf(premise), texts(HOME_SCENE))
        at(2f)
        assertEquals(listOf(premise), texts(HOME_SCENE))
        assertEquals(0, tiles())
        at(1f)
        val end = readNext(vm)
        // The finish page names Next's chapter with its scene.
        requireNotNull(end.next?.preview) { "Arrival 1's end page previews its Next" }
        assertEquals("Next", endPreview(end)?.first)
        compose.waitForIdle()
        compose.onNodeWithTag(END_PREVIEW).fetchSemanticsNode()

        // Home's card the next morning, reading first: the chapter's scene under its lines at 1.0, with its picture
        // where the file has shipped and no empty square where it hasn't; at 1.3 and 2.0 neither.
        t += 86_400_000L
        vm.goHome(); vm.settle(where)
        val home = vm.await<Screen.Home>(where, "home")
        val offered = (home.dashboard.next as NextUp.Read).chapter.item
        compose.waitForIdle()
        assertEquals(listOf(offered.chapter.description), texts(HOME_SCENE))
        fun cardTiles() = compose.onAllNodes(hasTestTag(ART_TILE) and hasAnyAncestor(hasTestTag(HOME_CARD)), useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals(0, cardTiles())
        withArt(PlaceholderArt)
        assertEquals(listOf(offered.chapter.description), texts(HOME_SCENE))
        assertEquals(1, cardTiles())
        for (size in listOf(1.3f, 2f)) {
            at(size)
            assertTrue(texts(HOME_SCENE).isEmpty())
            assertEquals(0, tiles())
        }
        at(1f)
        withArt(NoArt)

        // The story page: the current row's scene, and no locked chapter's; with no art, no cover and no tiles, and with
        // it, a cover and a tile a row at 1.0, none at 1.3.
        vm.openSeries("arrival"); vm.settle(where)
        val series = vm.await<Screen.Series>(where, "story page")
        compose.waitForIdle()
        val next = requireNotNull(series.entry.next)
        assertEquals(listOf(next.chapter.description), texts(ROW_SCENE))
        for (locked in series.entry.chapters.filter { !it.ready && !it.read }) {
            assertTrue("${locked.chapter.story.id}'s description shows while it's locked",
                compose.onAllNodes(hasText(locked.chapter.description), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        }
        assertEquals(0, tiles())
        withArt(PlaceholderArt)
        // The cover and the rows on screen (the list draws only those).
        assertTrue(tiles() > 2)
        for (size in listOf(1.3f, 2f)) {
            at(size)
            assertEquals(0, tiles())
            assertEquals(listOf(next.chapter.description), texts(ROW_SCENE))
        }
        at(1f)
        withArt(NoArt)

        // The Read tab: a card's cover only where its file is.
        vm.openStories(); vm.settle(where)
        vm.await<Screen.Stories>(where, "read tab")
        compose.waitForIdle()
        assertEquals(0, tiles())
        withArt(PlaceholderArt)
        assertTrue(tiles() > 0)
    }

    private fun withArt(source: ArtSource) {
        compose.runOnIdle { art = source }
        compose.waitForIdle()
    }

    @Test
    fun `the finish page's main button stays on the first screen with Next's picture in its pane and without`() {
        BundledAssets.assume()
        val vm = fresh()
        setUp(vm)
        val ends = listOf(readNext(vm), readNext(vm))
        val guard = EndPageGuard(compose, vm)
        for (end in ends) {
            requireNotNull(end.next?.preview)
            for (source in listOf(PlaceholderArt, NoArt)) {
                compose.runOnIdle { guard.art = source }
                for (size in listOf(1f, 2f)) assertNull("${end.reading.story.title} at $size with ${source::class.simpleName}", guard.miss(end, size))
            }
        }
    }
}
