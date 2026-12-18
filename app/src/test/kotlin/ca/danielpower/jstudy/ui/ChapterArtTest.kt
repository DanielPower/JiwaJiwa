package ca.danielpower.jstudy.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every path has a file, drawn as the test source set's placeholder, as a stand-in for art that hasn't shipped yet (#2187). */
internal object PlaceholderArt : ArtSource {
    private val image: ImageBitmap by lazy {
        val bytes = PlaceholderArt::class.java.getResourceAsStream("/art/placeholder.webp")!!.use { it.readBytes() }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)!!.asImageBitmap()
    }
    var loaded = 0
    override fun has(path: String) = true
    override fun load(path: String, widthPx: Int): ImageBitmap = image.also { loaded++ }
}

/** Every path has a file, whose decode waits until [release]: a shipped picture still loading. */
internal class SlowArt : ArtSource {
    private val gate = java.util.concurrent.CountDownLatch(1)
    @Volatile var loaded = 0
    override fun has(path: String) = true
    override fun load(path: String, widthPx: Int): ImageBitmap {
        gate.await()
        return PlaceholderArt.load(path, widthPx).also { loaded++ }
    }
    fun release() = gate.countDown()
}

/** The chapter's description and picture slots (#2187, docs/art/thumbnail-placement.md), with a file and without. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChapterArtTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val scene = "On the train into Tokyo, Yuki texts again, so Alex watches the mountains and fields go by."
    private val help = "Red words are new. Tap a word to look it up; hold to translate the line."
    private val easyLine = "Easy read: every word in this chapter is one you've met. Tap any to see it again, or hold one for its sentence in English."

    private var art by mutableStateOf<ArtSource>(NoArt)
    private var description by mutableStateOf(scene)
    private var scale by mutableFloatStateOf(1f)

    /** The start pane at [fontScale]; later changes to [scale], [art] or [description] redraw it. */
    private fun pane(fontScale: Float, grammar: Boolean = false, easy: Boolean = false, movedOn: Boolean = false) {
        scale = fontScale
        compose.setContent { Pane(grammar, easy, movedOn) }
    }

    @androidx.compose.runtime.Composable
    private fun Pane(grammar: Boolean, easy: Boolean, movedOn: Boolean) {
        val fontScale = scale
        val height = paneHeight(fontScale)
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalArt provides art) {
            MaterialTheme { WithDefaultFonts {
                Box(Modifier.width(411.dp).height(height)) {
                    // As the reader passes it: the picture's path only where its file has shipped.
                    val path = "art/chapter/arrival/out-the-window.webp".takeIf { artShipped(it) }
                    SceneAndHelp(description, path, grammar, easy, movedOn, {}, height,
                        Modifier.padding(horizontal = if (fontScale >= 1.3f) 16.dp else 24.dp, vertical = 4.dp)) { Text(if (easy) easyLine else help, it) }
                }
            } }
        }
    }

    /** The tiles drawn: not the ones the pane measures to see what fits, which are never placed. */
    private fun tiles() = compose.onAllNodesWithTag(ART_TILE, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }

    /** The pane's room, inside its padding. */
    private fun room(fontScale: Float) = paneHeight(fontScale) - 4.dp

    @Test
    fun `at normal size with its file the start pane has the picture, the description and the help`() {
        art = PlaceholderArt
        pane(1f)
        compose.onNodeWithText(scene).assertIsDisplayed()
        compose.onNodeWithText(help).assertIsDisplayed()
        assertEquals(1, tiles().size)
        assertTrue(compose.onNodeWithText(scene).getBoundsInRoot().left >= 24.dp + PANE_ART_WIDTH)
        val bottom = compose.onNodeWithText(help).getBoundsInRoot().bottom
        assertTrue("help ends at $bottom, past the pane", bottom <= room(1f))
    }

    @Test
    fun `at normal size with no file the description has the pane's width, with no empty space beside it`() {
        pane(1f)
        assertTrue(tiles().isEmpty())
        val words = compose.onNodeWithText(scene).assertIsDisplayed().getBoundsInRoot()
        assertTrue("the description starts at ${words.left}, beside a picture that isn't there", words.left < 24.dp + PANE_ART_WIDTH)
        val bottom = compose.onNodeWithText(help).assertIsDisplayed().getBoundsInRoot().bottom
        assertTrue("help ends at $bottom, past the pane", bottom <= room(1f))
    }

    @Test
    fun `at text size 1_3 there's no picture, with a file or without, and the link stays in the pane`() {
        art = PlaceholderArt
        pane(1.3f)
        for (source in listOf(PlaceholderArt, NoArt)) {
            compose.runOnIdle { art = source }
            compose.onNodeWithText(scene).assertIsDisplayed()
            assertTrue(tiles().isEmpty())
            val bottom = compose.onNodeWithText("How to read this", substring = true).assertIsDisplayed().getBoundsInRoot().bottom
            assertTrue("the link ends at $bottom, past the pane", bottom <= room(1.3f))
        }
    }

    @Test
    fun `at large text every story's description has the pane with the link under it, inside the pane`() {
        art = PlaceholderArt
        pane(2f)
        assertTrue(tiles().isEmpty())
        val all = descriptions()
        assertTrue(all.size > 300)
        for (d in all) {
            compose.runOnIdle { description = d }
            val bottom = compose.onNodeWithText("How to read this", substring = true).getBoundsInRoot().bottom
            assertTrue("under \"$d\" the link ends at $bottom, past the pane", bottom <= room(2f))
        }
    }

    @Test
    fun `at large text a chapter's grammar leads and its description waits`() {
        pane(2f, grammar = true)
        compose.onNodeWithText(help).assertIsDisplayed()
        compose.onNodeWithText(scene).assertDoesNotExist()
    }

    private fun easyAfterScene(size: Float) {
        pane(size, easy = true)
        val words = compose.onNodeWithText(scene).getBoundsInRoot()
        val line = compose.onNodeWithText(easyLine).getBoundsInRoot()
        assertTrue("at $size the easy read's line is above the description", line.top >= words.bottom)
        compose.onNodeWithText("How to read this", substring = true).assertDoesNotExist()
    }

    @Test
    fun `an easy read's line comes after the description, never behind the link`() = easyAfterScene(1f)

    @Test
    fun `at large text an easy read's line still comes after the description`() = easyAfterScene(2f)

    @Test
    fun `once you've moved on the pane is the help again`() {
        pane(1f, movedOn = true)
        compose.onNodeWithText(help).assertIsDisplayed()
        compose.onNodeWithText(scene).assertDoesNotExist()
    }

    @Test
    fun `a shipped picture still decoding keeps its space, so it moves nothing when it lands`() {
        val slow = SlowArt()
        art = slow
        pane(1f)
        fun bounds() = listOf(compose.onNodeWithText(scene).getBoundsInRoot(), compose.onNodeWithText(help).getBoundsInRoot(), tiles().single().boundsInRoot)
        val before = bounds()
        slow.release()
        compose.waitUntil(5_000) { slow.loaded > 0 }
        compose.waitForIdle()
        assertEquals(before, bounds())
    }

    @Test
    fun `a story's first chapter keeps its premise when the text size grows past its picture`() {
        val premise = "Alex has just landed in Japan for a year. A room in a Tokyo share house is waiting."
        art = PlaceholderArt
        scale = 1f
        compose.setContent {
            val fontScale = scale
            val height = paneHeight(fontScale)
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalArt provides art) {
                MaterialTheme { WithDefaultFonts {
                    Box(Modifier.width(411.dp).height(height)) {
                        val path = "art/chapter/arrival/narita.webp".takeIf { artShipped(it) }
                        PremiseAndHelp(premise, false, {}, height, Modifier.padding(horizontal = 24.dp, vertical = 4.dp), art = path) { Text(help, it) }
                    }
                } }
            }
        }
        assertEquals(1, tiles().size)
        compose.runOnIdle { scale = 2f }
        compose.onNodeWithText(premise).assertIsDisplayed()
        assertTrue(tiles().isEmpty())
    }

    @Test
    fun `a file that won't decode leaves no hole`() {
        art = object : ArtSource {
            override fun has(path: String) = true
            override fun load(path: String, widthPx: Int): ImageBitmap? = null
        }
        pane(1f)
        compose.waitUntil(5_000) { tiles().isEmpty() }
        assertTrue(compose.onNodeWithText(scene).getBoundsInRoot().left < 24.dp + PANE_ART_WIDTH)
    }

    private val preview = ChapterPreview("Out the window", scene, "art/chapter/arrival/out-the-window.webp")

    private fun end(fontScale: Float, label: String = "Next", shown: ChapterPreview = preview) {
        scale = fontScale
        compose.setContent { End(label, shown) }
    }

    @androidx.compose.runtime.Composable
    private fun End(label: String, shown: ChapterPreview) {
        val fontScale = scale
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), LocalArt provides art) {
            MaterialTheme { WithDefaultFonts {
                Box(Modifier.width(411.dp).height(paneHeight(fontScale))) { EndPreview(label, shown) }
            } }
        }
    }

    @Test
    fun `the finish page's pane previews Next with its picture at normal size, as one node for TalkBack`() {
        art = PlaceholderArt
        PlaceholderArt.loaded = 0
        end(1f)
        val node = compose.onNodeWithTag(END_PREVIEW).assertIsDisplayed().fetchSemanticsNode()
        assertEquals(listOf("Next chapter: Out the window. $scene"), node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription])
        compose.waitUntil(5_000) { PlaceholderArt.loaded > 0 }
    }

    @Test
    fun `with no file the finish page's preview is its words alone, as at large text`() {
        PlaceholderArt.loaded = 0
        end(1f)
        val alone = compose.onNodeWithTag(END_PREVIEW).assertIsDisplayed().getBoundsInRoot()
        compose.runOnIdle { art = PlaceholderArt }
        compose.waitForIdle()
        val pictured = compose.onNodeWithTag(END_PREVIEW).getBoundsInRoot()
        // Beside the picture the words wrap in a narrower column, so they're taller.
        assertTrue("the words alone are ${alone.bottom} tall, beside a picture ${pictured.bottom}", alone.bottom < pictured.bottom)
    }

    @Test
    fun `at large text the finish page's preview is its words alone, whole in the pane`() {
        art = PlaceholderArt
        PlaceholderArt.loaded = 0
        // The longest description the stories have (90 characters), under the longer label, with a two-word title.
        val longest = ChapterPreview("How do I get one?", "Over breakfast, Yuki asks what you do to get a license, and Sora looks it up on his phone.", preview.art)
        end(1.3f, "Tomorrow", longest)
        for (size in listOf(1.3f, 2f)) {
            compose.runOnIdle { scale = size }
            // Measured inside the scroll, so this is the words' own height, not the pane's.
            val bounds = compose.onNodeWithTag(END_PREVIEW).assertIsDisplayed().getBoundsInRoot()
            compose.waitForIdle()
            assertEquals(0, PlaceholderArt.loaded)
            assertTrue("preview ends at ${bounds.bottom}, past the pane at $size", bounds.bottom <= paneHeight(size))
        }
    }

    @Test
    fun `a shipped picture decoding moves nothing in the finish page's preview`() {
        val slow = SlowArt()
        art = slow
        end(1f)
        fun bounds(): DpRect = compose.onNodeWithTag(END_PREVIEW).getBoundsInRoot()
        val before = bounds()
        slow.release()
        compose.waitUntil(5_000) { slow.loaded > 0 }
        compose.waitForIdle()
        assertEquals(before, bounds())
    }

    @Test
    fun `a locked chapter's tile is blank, never its picture, and a missing file draws no tile`() {
        PlaceholderArt.loaded = 0
        compose.setContent {
            Column {
                CompositionLocalProvider(LocalArt provides PlaceholderArt) {
                    MaterialTheme { ArtTile("art/chapter/arrival/narita.webp", 48.dp, 48.dp, blank = true) }
                }
                MaterialTheme { ArtTile("art/chapter/arrival/narita.webp", 48.dp, 48.dp) }
            }
        }
        compose.waitForIdle()
        assertEquals(0, PlaceholderArt.loaded)
        assertEquals(1, tiles().size)
    }

    /** Every chapter's description, from the stories' source. */
    private fun descriptions(): List<String> =
        File("../tools/stories/series").listFiles()!!.flatMap { it.listFiles { f -> f.name.endsWith(".json") && f.name != "story.json" }.orEmpty().toList() }
            .mapNotNull { JSONObject(it.readText()).optString("description").ifEmpty { null } }
            .sortedByDescending { it.length }
}
