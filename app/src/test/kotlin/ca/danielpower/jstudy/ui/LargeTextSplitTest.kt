package ca.danielpower.jstudy.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ca.danielpower.jstudy.data.Sense
import ca.danielpower.jstudy.data.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** At text size 2.0 on a 360 dp phone, no Japanese word on the end page or Home's card is split (#1685). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1600dp")
// Real text layout: Robolectric's default never wraps a line.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LargeTextSplitTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(id: Long, kanji: String?, kana: String, meaning: String = "a word") =
        Word(id, kanji, kana, kanji == null, null, 5, listOf(Sense(emptyList(), listOf(meaning), null)))

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                WithAppFonts { JStudyTheme(ThemeMode.LIGHT, content) }
            }
        }
    }

    private fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun height(text: String) = bounds(text).let { (it.bottom - it.top).value }

    @Test
    fun `an end page word and its kana stay whole beside their buttons, which go under a long one`() {
        show {
            // The end page's width, inside its margins.
            Column(Modifier.padding(horizontal = 24.dp)) {
                ImpactWord(word(1, null, "ねこ"), null, emptySet(), {}, knew = false)
                ImpactWord(word(5, "犬", "いぬ"), "犬", emptySet(), {}, knew = false)
                ImpactWord(word(2, null, "ラーメン"), null, emptySet(), {}, knew = true)
                ImpactWord(word(3, null, "いらっしゃいませ"), null, emptySet(), {}, knew = false)
                ImpactWord(word(4, "緊張する", "きんちょうする"), "緊張する", emptySet(), {}, knew = true)
            }
        }
        val line = height("ねこ")
        // Found by the text as written, which is what TalkBack is given.
        for (title in listOf("ラーメン", "いらっしゃいませ", "緊張する")) assertEquals("$title is on one line", line, height(title), 1f)
        assertEquals("a long reading is on one line", height("いぬ"), height("きんちょうする"), 1f)
        assertTrue("a short word keeps its button beside it", bounds("I know ねこ").top < bounds("ねこ").bottom)
        assertTrue("a long word's button goes under it", bounds("I know いらっしゃいませ").top >= bounds("いらっしゃいませ").bottom)
    }

    @Test
    fun `a button under its word stays put when it's tapped`() {
        val words = listOf("ねこ", "ラーメン", "コンビニ", "いらっしゃいませ")
        var knew by mutableStateOf(false)
        var scale by mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                WithAppFonts {
                    JStudyTheme(ThemeMode.LIGHT) {
                        Column(Modifier.padding(horizontal = 24.dp)) {
                            // A meaning long enough to take a line of its own, which goes once the word's known.
                            words.forEachIndexed { i, w -> ImpactWord(word(i + 1L, null, w, "convenience store"), null, emptySet(), {}, knew = knew) }
                        }
                    }
                }
            }
        }
        // How far under its word's top each button is, for those under their word; null for those beside it.
        fun drops() = words.map { w ->
            val button = bounds(if (knew) "Undo, I know $w" else "I know $w")
            (button.top - bounds(w).top).value.takeIf { button.top >= bounds(w).bottom }
        }
        for (size in listOf(1f, 1.3f, 2f)) {
            compose.runOnIdle { scale = size; knew = false }
            val before = drops()
            compose.runOnIdle { knew = true }
            assertEquals("at text size $size", before, drops())
            if (size == 2f) assertTrue("ラーメン's button is under it, before and after", before[1] != null)
        }
    }

    @Test
    fun `Home's card title breaks only at spaces`() {
        show {
            Column(Modifier.width(224.dp)) {
                // Held, each word takes a line of its own; split anywhere, they'd fit in two.
                Column(Modifier.testTag("held")) { CardTitle("ああああ いいいい うううう", emptySet()) }
                Column(Modifier.testTag("three")) { CardTitle("あ\nい\nう", emptySet()) }
            }
        }
        fun tall(tag: String) = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
        assertEquals(tall("three"), tall("held"), 1f)
        compose.onNodeWithText("ああああ いいいい うううう").assertExists()
    }
}
