package ca.danielpower.jstudy.ui

import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A stage line over a speaker's name row keeps clear of what's drawn in that row (#2200): the name's romaji or furigana,
 * or the name itself where it has none, a text message's included (its row draws up). Where each is drawn comes from
 * the reader; how far each glyph reaches, from the font.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StageGapTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val face = Typeface.createFromFile("src/main/res/font/zen_kaku_gothic_new_regular.ttf")

    private fun word(id: Long?, kind: WordKind, vararg ruby: Pair<String, String?>) = ruby.joinToString("") { it.first }.let { surface ->
        ReadingWord(surface, surface, ruby.joinToString("") { it.second ?: it.first }, kind, id, emptyList(), ruby.map { Ruby(it.first, it.second) })
    }

    private fun reach(chars: Collection<Char>): Pair<Float, Float> {
        val paint = Paint().apply { typeface = face; textSize = 1000f }
        val bounds = Rect()
        var top = 0
        var bottom = Int.MIN_VALUE
        for (c in chars) {
            paint.getTextBounds(c.toString(), 0, 1, bounds)
            if (bounds.isEmpty) continue
            top = minOf(top, bounds.top)
            bottom = maxOf(bottom, bounds.bottom)
        }
        return top / 1000f to bottom / 1000f
    }

    @Composable
    private fun Face(content: @Composable () -> Unit) {
        val resolver = remember {
            Proxy.newProxyInstance(FontFamily.Resolver::class.java.classLoader, arrayOf(FontFamily.Resolver::class.java)) { self, method, args ->
                when {
                    method.name.startsWith("resolve") -> mutableStateOf<Any>(face)
                    method.name == "equals" -> self === args[0]
                    method.name == "hashCode" -> System.identityHashCode(self)
                    method.name == "toString" -> "Face"
                    else -> Unit
                }
            } as FontFamily.Resolver
        }
        CompositionLocalProvider(LocalFontFamilyResolver provides resolver) { JStudyTheme(ThemeMode.LIGHT) { content() } }
    }

    private class Drawn(val node: SemanticsNode, val layout: TextLayoutResult) {
        val text get() = layout.layoutInput.text.text
        val top get() = node.boundsInRoot.top
        val size get() = with(layout.layoutInput.density) { layout.layoutInput.style.fontSize.toPx() }
        fun baseline(line: Int = 0) = top + layout.getLineBaseline(line)
    }

    private val hasLayout = SemanticsMatcher("has a text layout") { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }

    private fun drawn(): List<Drawn> = compose.onAllNodes(hasLayout, useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced && it.boundsInRoot.width > 0f }
        .mapNotNull { node ->
            val results = ArrayList<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            results.firstOrNull()?.takeIf { it.layoutInput.text.text.isNotBlank() }?.let { Drawn(node, it) }
        }

    private val stage = "Alex's phone buzzes."

    /** A stage line over [name] (with [reading] over it, or none) speaking [quote], with narration before and after. */
    private fun reading(name: String, reading: String?, message: Boolean, romaji: Boolean): StoryReading {
        val open = if (message) "『" else "「"
        val close = if (message) "』" else "」"
        val quote = listOf(word(null, WordKind.PUNCTUATION, open to null), word(2, WordKind.WORD, "着" to "つ", "いた" to null), word(null, WordKind.PUNCTUATION, close to null))
        val narration = listOf(word(1, WordKind.WORD, "駅" to "えき"), word(null, WordKind.GRAMMAR, "に" to null), word(null, WordKind.PUNCTUATION, "。" to null))
        val label = listOf(word(null, WordKind.NAME, name to reading))
        val kana = if (romaji) (('ぁ'..'ゖ') + ('ァ'..'ヺ')).map(Char::toString).toSet() else emptySet()
        return StoryReading(
            story = SavedStory(1, "c", "C", ""), paragraphs = listOf(narration, quote, narration),
            speakers = listOf(null, name, null), words = emptyMap(), statuses = emptyMap(),
            labels = listOf(null, label, null), unreadKana = kana,
            stages = mapOf(1 to listOf(stage), 2 to listOf("Yuki comes up behind him.")),
        )
    }

    private data class Setting(val story: StoryReading, val scale: Float)

    private var setting by mutableStateOf<Setting?>(null)

    private fun show(next: Setting) {
        val first = setting == null
        setting = next
        if (!first) return
        compose.setContent {
            val (story, scale) = setting ?: return@setContent
            val context = LocalContext.current
            val scaled = remember(scale) { context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = scale }) }
            CompositionLocalProvider(LocalDensity provides Density(scaled)) {
                Face {
                    Box(Modifier.size(411.dp, 700.dp)) {
                        key(setting) {
                            HorizontalStory(
                                reading = story, size = 26f, family = FontFamily.Default,
                                selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                                onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                                startPage = 0, onPageShown = { _, _, _, _, _ -> },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun check(name: String, reading: String?, message: Boolean, romaji: Boolean, scale: Float) {
        val where = "$name${if (message) " as a text message" else ""}${if (romaji) ", romaji" else ""}, system text size $scale"
        show(Setting(reading(name, reading, message, romaji), scale))
        compose.waitForIdle()
        val all = drawn()
        val stageText = all.first { it.text == stage }
        val (_, stageDeep) = reach(('A'..'Z') + ('a'..'z') + listOf('\'', '.', ','))
        val stageFloor = stageText.baseline(stageText.layout.lineCount - 1) + stageDeep * stageText.size
        // What the name's row draws, the highest first: its reading, else the name itself.
        val row = all.filter { it.top > stageText.top && it.top < stageText.top + 4 * stageText.size + 400f && it !== stageText && it.size > 0f }
            .filter { r -> r.text == name || r.text == reading || r.text.all { it in 'a'..'z' || it == '\'' } && r.size < all.maxOf { a -> a.size } }
        val inRow = row.filter { it.top >= stageText.node.boundsInRoot.top }
        val (readTop, _) = reach(('a'..'z') + '\'')
        val (nameTop, _) = reach(name.toList())
        val first = inRow.minBy { it.top }
        val ink = if (first.text == name) first.baseline() + nameTop * first.size else first.baseline() + readTop * first.size
        val gap = ink - stageFloor
        assertTrue("the stage line is ${gap}px from the name's top ink: $where", gap >= MIN_GAP)
    }

    @Test
    fun `a stage line keeps clear of the romaji over the next speaker's name`() {
        for (scale in listOf(1f, 2f)) check("ユキ", null, message = false, romaji = true, scale = scale)
    }

    @Test
    fun `a stage line keeps clear of a speaker's name with no reading`() {
        for (scale in listOf(1f, 2f)) check("ユキ", null, message = false, romaji = false, scale = scale)
    }

    @Test
    fun `a stage line keeps clear of a text message's name, whose row draws up`() {
        for (scale in listOf(1f, 2f)) for (romaji in listOf(false, true)) check("ユキ", null, message = true, romaji = romaji, scale = scale)
    }

    @Test
    fun `a stage line keeps clear of the furigana over a kanji name`() {
        for (scale in listOf(1f, 2f)) check("店員", "てんいん", message = false, romaji = false, scale = scale)
    }

    private companion object {
        const val MIN_GAP = 2f
    }
}
