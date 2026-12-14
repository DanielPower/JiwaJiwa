package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The end page's easy-read button with every one-chapter story's title, on 320 and 360 dp phones. At any text size
 * nothing is cut and a short title is whole; at 2.0 "no new words" has its own line and the title starts one.
 */
@RunWith(RobolectricTestRunner::class)
// Real text layout: Robolectric's default never wraps a line.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EasyReadButtonLayoutTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val titles = File("../tools/stories/series").listFiles()!!.mapNotNull { dir ->
        val story = File(dir, "story.json").takeIf { it.exists() }?.let { JSONObject(it.readText()) } ?: return@mapNotNull null
        story.getString("title").takeIf { story.getJSONArray("chapters").length() == 1 && story.optString("kind") != "prologue" }
    }.sorted()

    @Test
    fun `every one-chapter title is whole on the button`() {
        assertTrue("$titles", "The Manager Remembers" in titles && "Day Off" in titles)
        var shown by mutableStateOf<Triple<String, Int, Float>?>(null)
        var layout: TextLayoutResult? = null
        compose.setContent {
            shown?.let { (title, width, scale) ->
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    JStudyTheme(ThemeMode.LIGHT) {
                        WithGothic {
                            // The end page's side padding, and the button as the page draws it.
                            Box(Modifier.requiredWidth(width.dp).padding(horizontal = 24.dp)) {
                                SecondaryButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                                    ButtonLine("Read the short story ${quoted(title)} · no new words") { layout = it }
                                }
                            }
                        }
                    }
                }
            }
        }
        val problems = mutableListOf<String>()
        for (scale in listOf(1f, 2f)) for (width in listOf(320, 360)) for (title in titles) {
            compose.runOnIdle { layout = null; shown = Triple(title, width, scale) }
            compose.waitForIdle()
            val laid = layout!!
            val text = laid.layoutInput.text.text
            val lines = List(laid.lineCount) { text.substring(laid.getLineStart(it), laid.getLineEnd(it)).trim() }
            val what = "$title at $width dp, text size $scale: $lines"
            if (laid.hasVisualOverflow || (0 until laid.lineCount).any { laid.isLineEllipsized(it) }) problems += "cut, $what"
            if (title.length <= 12 && lines.none { quoted(title) in it }) problems += "a short title split, $what"
            if (scale == 1f) continue
            if (lines.joinToString(" ") != "Read the short story ${quoted(title)} no new words") problems += "a word broken, $what"
            if (lines.last() != "no new words") problems += "\"no new words\" not on its own line, $what"
            if (lines.none { it.startsWith("“") }) problems += "the title doesn't start a line, $what"
        }
        assertEquals(emptyList<String>(), problems)
    }
}
