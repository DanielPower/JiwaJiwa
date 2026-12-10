package ca.danielpower.jstudy.ui

import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The reader hangs a closing mark into the page's margin rather than carry the word before it down (#1281). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HangingMarkTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(surface: String, kind: WordKind) = ReadingWord(surface, surface, surface, kind, null, emptyList(), listOf(Ruby(surface, null)))

    /** The text as drawn, not the word said by it. */
    private fun bounds(text: String): Rect = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot

    @Test
    fun `a full stop that doesn't fit hangs in the margin, on the screen`() {
        val paragraph = listOf(word("あああああ", WordKind.WORD), word("いいいいい", WordKind.WORD), word("。", WordKind.PUNCTUATION))
        val reading = StoryReading(story = SavedStory(1, "c", "C", ""), paragraphs = listOf(paragraph), words = emptyMap(), statuses = emptyMap())
        compose.setContent {
            // The app's gothic for every font, so widths are the reader's.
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
            CompositionLocalProvider(LocalFontFamilyResolver provides resolver) {
                JStudyTheme(ThemeMode.LIGHT) {
                    // 282 dp leaves 232 for text: ten characters of 22 sp, but not eleven.
                    Box(Modifier.size(282.dp, 500.dp)) {
                        HorizontalStory(
                            reading = reading, size = 22f, family = FontFamily.Default,
                            selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                            onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                            startPage = 0, onPageShown = { _, _, _, _, _ -> },
                        )
                    }
                }
            }
        }
        val first = bounds("あああああ")
        val last = bounds("いいいいい")
        val stop = bounds("。")
        assertEquals("いいいいい carried down", first.top, last.top, 0.5f)
        assertEquals("。 on another line", last.right, stop.left, 0.5f)
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        assertTrue("。 ends at ${stop.right / density} dp", stop.right <= 282 * density)
    }
}
