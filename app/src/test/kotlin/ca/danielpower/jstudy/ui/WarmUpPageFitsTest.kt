package ca.danielpower.jstudy.ui

import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import java.lang.reflect.Proxy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/**
 * A warm-up page at large text holds each sentence it shows with its English
 * under it, on the page and clear of the lines above (#1572): at text 2.0 on a
 * short phone a line and its English were taller than the page, so the English
 * was squeezed off it and the lines ran into each other.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WarmUpPageFitsTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(surface: String, kind: WordKind = WordKind.WORD) =
        ReadingWord(surface, surface, surface, kind, null, emptyList(), listOf(Ruby(surface, null)))

    // Warm-up 1's first sentence, and three more that take two lines at 2.0.
    private val reading = StoryReading(
        story = SavedStory(1, "kana-prologue/blue-house", "A blue house", "", translations = listOf("A blue house.", "A nice home!", "A big red car.", "A big blue house.")),
        paragraphs = listOf(
            listOf(word("あおい"), word("いえ"), word("。", WordKind.PUNCTUATION)),
            listOf(word("いい"), word("うち"), word("！", WordKind.PUNCTUATION)),
            listOf(word("おおきい"), word("あかい"), word("くるま"), word("。", WordKind.PUNCTUATION)),
            listOf(word("おおきい"), word("あおい"), word("いえ"), word("。", WordKind.PUNCTUATION)),
        ),
        words = emptyMap(),
        statuses = emptyMap(),
        warmUp = true,
    )

    /** The app's gothic for every font, so words are as wide as the reader's and lines wrap where they do on a phone. */
    @Composable
    private fun WithGothic(content: @Composable () -> Unit) {
        val face = remember { mutableStateOf<Any>(Typeface.createFromFile("src/main/res/font/zen_kaku_gothic_new_regular.ttf")) }
        val resolver = remember {
            Proxy.newProxyInstance(FontFamily.Resolver::class.java.classLoader, arrayOf(FontFamily.Resolver::class.java)) { self, method, args ->
                when {
                    method.name.startsWith("resolve") -> face
                    method.name == "equals" -> self === args[0]
                    method.name == "hashCode" -> System.identityHashCode(self)
                    method.name == "toString" -> "AppGothic"
                    else -> Unit
                }
            } as FontFamily.Resolver
        }
        CompositionLocalProvider(LocalFontFamilyResolver provides resolver, content = content)
    }

    /** Where [text] is drawn on the page showing, not a page beside it. */
    private fun bounds(text: String): Rect? = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
        .map { it.boundsInRoot }.firstOrNull { it.left >= 0f && it.right <= 360 * RuntimeEnvironment.getApplication().resources.displayMetrics.density + 1f }

    /** Opens the page with word [i] of paragraph [p] in a story area [height] tall, at text 2.0, and checks its sentence fits it. */
    private fun checkFits(height: Int, p: Int, english: String, first: String, last: String, i: Int = 0) {
        compose.setContent {
            WithGothic {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                    Box(Modifier.size(360.dp, height.dp)) {
                        HorizontalStory(
                            reading = reading, size = 22f, family = FontFamily.Default,
                            selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                            onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                            startPage = 0, onPageShown = { _, _, _, _, _ -> }, place = rememberSaveable { mutableStateOf(p to i) },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val px = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val gloss = bounds(english) ?: error("$english isn't on the page")
        // Both ends of the sentence are on the page with its English.
        val start = bounds(first) ?: error("$first isn't on the page")
        val end = bounds(last) ?: error("$last isn't on the page")
        // Laid out whole, not squeezed into what was left of the page.
        val layout = ArrayList<TextLayoutResult>()
        compose.onAllNodesWithText(english, useUnmergedTree = true).fetchSemanticsNodes().first { it.boundsInRoot == gloss }
            .config[SemanticsActions.GetTextLayoutResult].action!!(layout)
        assertFalse("$english cut short, ${gloss.height} tall", layout.single().didOverflowHeight)
        assertTrue("$english below the page: ${gloss.bottom} of ${height * px}", gloss.bottom <= height * px + 0.5f)
        // A word's box runs a little past its line, by its font's padding, so they're compared by most of the word.
        assertTrue("$english over its sentence: ${gloss.top} of ${end.top}..${end.bottom}", gloss.top >= end.top + end.height * 0.8f)
        // The sentence's lines are clear of each other: a wrapped line starts under the one before.
        val drop = end.bottom - start.bottom
        if (drop > 1f) assertTrue("lines overlap: a line down by $drop of ${start.height}", drop >= start.height * 0.8f)
    }

    // 163 dp is the story's room on a 360 × 568 dp phone at text 2.0 with warm-up 1's pane open; 235 dp on 360 × 640.

    @Test
    fun `a short phone's first page has the sentence and its English`() = checkFits(163, 0, "A blue house.", "あおい", "いえ")

    @Test
    fun `a short phone's second page has the sentence and its English`() = checkFits(163, 1, "A nice home!", "いい", "うち")

    @Test
    fun `a taller phone's first page keeps the sentence whole with its English`() = checkFits(235, 0, "A blue house.", "あおい", "いえ")

    @Test
    fun `a sentence that would break across pages is set smaller to stay whole`() =
        checkFits(235, 3, "A big blue house.", "おおきい", "いえ")

    @Test
    fun `a sentence too long for a page even set smaller keeps its English under its last line`() =
        checkFits(235, 2, "A big red car.", "くるま", "くるま", i = 2)
}
