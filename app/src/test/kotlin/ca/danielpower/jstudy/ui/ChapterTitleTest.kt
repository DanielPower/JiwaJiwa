package ca.danielpower.jstudy.ui

import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.io.File
import java.lang.reflect.Proxy
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every chapter's title shows whole in the reader's header on a 360 dp phone, in the app's own bold font (#1160). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChapterTitleTest {
    @get:Rule val compose = composeRuleWithActivity()

    @Test
    fun `at normal text every title shows whole at the heading's size`() {
        assertEquals(emptyList<String>(), measure(1f).filter { it.sp < 24f }.map { it.title })
    }

    @Test
    fun `at text size 2 every title shows whole, set no smaller than 16 sp`() {
        assertEquals(emptyList<String>(), measure(2f).filter { it.sp < 16f }.map { it.title })
    }

    private class Shown(val title: String, val sp: Float)

    private fun titles(): List<String> = File("../tools/stories/series").walk()
        .filter { it.extension == "json" && it.name != "story.json" }
        .map { JSONObject(it.readText()).getString("title") }
        .toList()

    /** Shows each title as the header does, between two buttons, and checks none of it is cut off. */
    private fun measure(scale: Float): List<Shown> {
        var title by mutableStateOf("")
        compose.setContent {
            val bold = remember { mutableStateOf<Any>(Typeface.createFromFile("src/main/res/font/zen_kaku_gothic_new_bold.ttf")) }
            val resolver = remember {
                Proxy.newProxyInstance(FontFamily.Resolver::class.java.classLoader, arrayOf(FontFamily.Resolver::class.java)) { self, method, args ->
                    when {
                        method.name.startsWith("resolve") -> bold
                        method.name == "equals" -> self === args[0]
                        method.name == "hashCode" -> System.identityHashCode(self)
                        method.name == "toString" -> "AppBold"
                        else -> Unit // preload
                    }
                } as FontFamily.Resolver
            }
            CompositionLocalProvider(
                LocalFontFamilyResolver provides resolver,
                LocalDensity provides Density(LocalDensity.current.density, scale),
            ) {
                JStudyTheme(ThemeMode.LIGHT) {
                    Row(Modifier.width(360.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        WashiIconButton(WashiIcons.Back, "Back", {})
                        Box(Modifier.weight(1f).height(readerTitleHeight()), contentAlignment = Alignment.CenterStart) { ChapterTitle(title) }
                        WashiIconButton(WashiIcons.Settings, "Reader settings", {})
                    }
                }
            }
        }
        val all = titles()
        assertTrue("no titles found", all.size > 100)
        // The longest first, by far the most likely to be cut.
        return all.sortedByDescending { it.length }.map { text ->
            compose.runOnIdle { title = text }
            val laid = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(laid)
            val result = laid.single()
            val cut = result.didOverflowHeight || (0 until result.lineCount).any(result::isLineEllipsized) ||
                result.getLineEnd(result.lineCount - 1) < text.length
            assertTrue("cut off at $scale: $text", !cut)
            Shown(text, result.layoutInput.style.fontSize.value).also {
                if (it.sp < 24f || result.lineCount > 1) println("TITLE\t$scale\t${it.sp}\t${result.lineCount}\t$text")
            }
        }
    }
}
