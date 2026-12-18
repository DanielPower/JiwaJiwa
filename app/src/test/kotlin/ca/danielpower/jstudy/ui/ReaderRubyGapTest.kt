package ca.danielpower.jstudy.ui

import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import java.io.File
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The reader's readings sit closer to their text (#2170, [READER_RUBY_RISE]) but never touch it, the line above or a
 * speaker's name over their line, with every story's characters, in each of the reader's fonts and text sizes, at
 * system text size 1.0, 1.4 and 2.0, with furigana and with romaji. Where each piece is drawn comes from the reader
 * itself; how far each glyph reaches above and below its baseline, from the font: a story's lines are all laid out
 * alike, so the tallest and deepest glyphs any chapter has, drawn where the reader draws them, cover every page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderRubyGapTest {
    @get:Rule val compose = composeRuleWithActivity()

    private val fonts = listOf("zen_kaku_gothic_new_regular", "zen_old_mincho_regular", "zen_maru_gothic_regular")
        .associateWith { Typeface.createFromFile("src/main/res/font/$it.ttf") }

    /** Every story's Japanese: each chapter's text, its speakers' names and its notes. */
    private val stories by lazy { File("../tools/stories/series").walkTopDown().filter { it.extension == "json" }.map { it.readText() }.toList() }
    private val storyChars by lazy { stories.flatMap { text -> text.filter(::japanese).toList() }.toSet() }
    private val names by lazy { stories.flatMap { text -> NAME.findAll(text).flatMap { it.groupValues[1].toList() } }.toSet() }

    /** What a reading may be drawn over: kanji and kana, as a reading is over a kanji, or romaji over a kana. */
    private val readBases by lazy { storyChars.filter { Character.UnicodeScript.of(it.code) in setOf(Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA) || it == 'ー' } }
    /** What a reading may be: any kana, or romaji. */
    private val readings = (('ぁ'..'ゖ') + ('ァ'..'ヺ') + 'ー' + ('a'..'z') + '\'').toList()

    private fun japanese(c: Char) = c.code in 0x3000..0x30ff || c.code in 0x3400..0x9fff || c.code in 0xff00..0xffef || c == '々'

    /** How far [chars] reach above (negative) and below their baseline, at most, in ems of [face]. */
    private fun reach(face: Typeface, chars: Collection<Char>): Pair<Float, Float> {
        val paint = Paint().apply { typeface = face; textSize = EM }
        val bounds = Rect()
        var top = 0
        var bottom = Int.MIN_VALUE
        for (c in chars) {
            paint.getTextBounds(c.toString(), 0, 1, bounds)
            if (bounds.isEmpty) continue
            top = minOf(top, bounds.top)
            bottom = maxOf(bottom, bounds.bottom)
        }
        return top / EM to bottom / EM
    }

    private fun word(id: Long?, kind: WordKind, vararg ruby: Pair<String, String?>) = ruby.joinToString("") { it.first }.let { surface ->
        ReadingWord(surface, surface, ruby.joinToString("") { it.second ?: it.first }, kind, id, emptyList(), ruby.map { Ruby(it.first, it.second) })
    }

    @Composable
    private fun Face(face: Typeface, content: @Composable () -> Unit) {
        val resolver = remember(face) {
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

    /** A Text the reader drew, with its layout: where it is and how big its type is, in px. */
    private class Drawn(val node: SemanticsNode, val layout: TextLayoutResult) {
        val top get() = node.boundsInRoot.top
        val left get() = node.boundsInRoot.left
        val right get() = node.boundsInRoot.right
        val baseline get() = top + layout.firstBaseline
        val size get() = with(layout.layoutInput.density) { layout.layoutInput.style.fontSize.toPx() }
    }

    private val hasLayout = SemanticsMatcher("has a text layout") { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }

    private fun drawn(): List<Drawn> = compose.onAllNodes(hasLayout, useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced && it.boundsInRoot.width > 0f }
        .mapNotNull { node ->
            val results = ArrayList<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            results.firstOrNull()?.takeIf { it.layoutInput.text.text.isNotBlank() }?.let { Drawn(node, it) }
        }

    /** A narration paragraph long enough to wrap, every kanji with its reading, then a line of Yuki's under her name. */
    private fun reading(romaji: Boolean): StoryReading {
        val station = word(1, WordKind.WORD, "駅" to "えき")
        val to = word(null, WordKind.GRAMMAR, "に" to null)
        val narration = List(12) { listOf(station, to) }.flatten() + word(null, WordKind.PUNCTUATION, "。" to null)
        val quote = listOf(word(null, WordKind.PUNCTUATION, "「" to null), word(2, WordKind.WORD, "着" to "つ", "いた" to null), word(null, WordKind.PUNCTUATION, "」" to null))
        val yuki = listOf(word(null, WordKind.NAME, "ユキ" to null))
        val kana = if (romaji) (('ぁ'..'ゖ') + ('ァ'..'ヺ')).map(Char::toString).toSet() else emptySet()
        return StoryReading(
            story = SavedStory(1, "c", "C", ""), paragraphs = listOf(narration, quote),
            speakers = listOf(null, "ユキ"), words = emptyMap(), statuses = emptyMap(),
            labels = listOf(null, yuki), unreadKana = kana,
        )
    }

    /** The page [check] draws: a font, system text size, reader text size and whether kana show romaji. */
    private data class Setting(val font: String, val scale: Float, val size: Float, val romaji: Boolean)

    private var setting by mutableStateOf<Setting?>(null)

    private fun show(next: Setting) {
        val first = setting == null
        setting = next
        if (!first) return
        compose.setContent {
            val (font, scale, size, romaji) = setting ?: return@setContent
            val context = LocalContext.current
            val scaled = remember(scale) { context.createConfigurationContext(Configuration(context.resources.configuration).apply { fontScale = scale }) }
            val story = remember(romaji) { reading(romaji) }
            CompositionLocalProvider(LocalDensity provides Density(scaled)) {
                Face(fonts.getValue(font)) {
                    Box(Modifier.size(411.dp, 700.dp)) {
                        key(setting) {
                            HorizontalStory(
                                reading = story, size = size, family = FontFamily.Default,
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

    private fun check(font: String, scale: Float, size: Float, romaji: Boolean) {
        assertTrue("no stories read from tools/stories/series", storyChars.size > 500 && names.isNotEmpty())
        val face = fonts.getValue(font)
        show(Setting(font, scale, size, romaji))
        compose.waitForIdle()
        val all = drawn()
        val biggest = all.maxOf { it.size }
        val bases = all.filter { it.size == biggest }
        // ユキ, whole, or a piece at a time where each has romaji over it.
        val name = all.filter { it.layout.layoutInput.text.text in setOf("ユキ", "ユ", "キ") }
        val nameTop = name.minOf { it.top }
        val nameBaseline = name.maxOf { it.baseline }
        // The readings over the text: not the romaji over the name, nor the page's number under the text.
        val foot = bases.maxOf { it.node.boundsInRoot.bottom }
        val rubies = all.filter { it.size < biggest && it !in name && it.top < foot && !(it.top < nameTop && it.top > nameTop - 3 * it.size) }
        val where = "$font at ${size}sp, system text size $scale${if (romaji) ", romaji" else ""}"
        assertTrue("no readings drawn: $where", rubies.size > 4)

        val (readTop, readBottom) = reach(face, readings)
        val (baseTop, _) = reach(face, readBases)
        val (_, inkBottom) = reach(face, storyChars)
        val (_, nameBottom) = reach(face, names + "ユキ".toList())
        val underline = Paint().apply { typeface = face; textSize = EM }.let { (it.underlinePosition + it.underlineThickness) / EM }

        // Each reading clear of its own text: the deepest reading against the tallest kanji or kana.
        val lines = bases.groupBy { it.baseline.toInt() }.toSortedMap().values.toList()
        for (ruby in rubies) {
            val base = bases.filter { it.left < ruby.right && it.right > ruby.left && it.top > ruby.top }.minBy { it.top }
            val gap = (base.baseline + baseTop * base.size) - (ruby.baseline + readBottom * ruby.size)
            assertTrue("${ruby.layout.layoutInput.text} is ${gap}px over its text: $where", gap >= MIN_GAP)
            // Closer than its own row set it: about half a character over its kanji before #2170.
            assertEquals("${ruby.layout.layoutInput.text}'s baseline: $where", base.baseline - READER_RUBY_RISE * base.size, ruby.baseline, 1f)
        }
        // Each line's readings clear of the line above: its deepest glyph, and the underline under a new word.
        val narration = lines.filter { line -> line.any { it.layout.layoutInput.text.text == "駅" } }
        assertTrue("the narration doesn't wrap: $where", narration.size >= 2)
        for ((above, line) in narration.zipWithNext()) {
            val floor = above.first().let { it.baseline + maxOf(inkBottom, underline) * it.size }
            for (ruby in rubies.filter { r -> line.any { it.top > r.top && it.top - r.top < it.size } }) {
                val gap = ruby.baseline + readTop * ruby.size - floor
                assertTrue("${ruby.layout.layoutInput.text} is ${gap}px under the line above: $where", gap >= MIN_GAP)
            }
        }
        // The first line under a speaker's name: its readings clear of the name's deepest glyph.
        val quoteRubies = rubies.filter { it.top > nameTop }.let { below -> below.filter { it.top == below.minOf { r -> r.top } } }
        assertTrue("no reading under ユキ: $where", quoteRubies.isNotEmpty())
        for (ruby in quoteRubies) {
            val gap = ruby.baseline + readTop * ruby.size - (nameBaseline + nameBottom * name.first().size)
            assertTrue("${ruby.layout.layoutInput.text} is ${gap}px under ユキ: $where", gap >= MIN_GAP)
        }
    }

    @Test
    fun `every story's readings keep clear of their own text, the line above and a speaker's name`() {
        for (font in fonts.keys) for (scale in listOf(1f, 1.4f, 2f)) for (size in listOf(22f, 26f, 30f, 34f)) for (romaji in listOf(false, true)) {
            check(font, scale, size, romaji)
        }
    }

    @Test
    fun `a reading moves only itself down, so lines, names and pages keep their heights`() {
        // The same word drawn as before #2170 and as the reader draws it now: the same box, its text where it was.
        val word = word(1, WordKind.WORD, "駅" to "えき")
        val story = StoryReading(story = SavedStory(1, "c", "C", ""), paragraphs = listOf(listOf(word)), words = emptyMap(), statuses = emptyMap())
        compose.setContent {
            Face(fonts.values.first()) {
                Row {
                    for ((tag, rise) in listOf("before" to null, "now" to READER_RUBY_RISE)) {
                        Box(Modifier.testTag(tag)) {
                            StoryWord(
                                word = word, next = null, heard = null, reading = story, selected = false, lit = false, washed = false, spoken = false,
                                onTap = {}, onHold = {}, size = 26.sp, rubySize = (26 * RUBY_RATIO).sp, family = FontFamily.Default, rubyRise = rise,
                            )
                        }
                    }
                }
            }
        }
        val before = compose.onNodeWithTag("before", useUnmergedTree = true).fetchSemanticsNode()
        val now = compose.onNodeWithTag("now", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals(before.boundsInRoot.height, now.boundsInRoot.height, 0f)
        assertEquals(before.boundsInRoot.top, now.boundsInRoot.top, 0f)
        val texts = drawn()
        val (oldBase, newBase) = texts.filter { it.layout.layoutInput.text.text == "駅" }.sortedBy { it.left }
        val (oldRuby, newRuby) = texts.filter { it.layout.layoutInput.text.text == "えき" }.sortedBy { it.left }
        assertEquals(oldBase.top, newBase.top, 0f)
        assertTrue("えき moved from ${oldRuby.top} to ${newRuby.top}", newRuby.top > oldRuby.top)
    }

    private companion object {
        const val EM = 1000f
        /** The least room, in px, between a reading and what's next to it. */
        const val MIN_GAP = 2f
        /** A speaker's name in a story's text: `ユキ|「…」`, or `ケンタ>` before narration quoting them. */
        val NAME = Regex("\"([^\"\\[\\]|>{}:,]{1,12})[|>]")
    }
}
