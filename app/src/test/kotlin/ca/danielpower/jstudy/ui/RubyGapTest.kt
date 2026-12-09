package ca.danielpower.jstudy.ui

import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.WordStatus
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

/** A reading wider than its kanji doesn't push the text beside it away (#1170, #1217), measured in the app's own font. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RubyGapTest {
    @get:Rule val compose = composeRuleWithActivity()

    private fun word(id: Long?, kind: WordKind, vararg ruby: Pair<String, String?>) = ruby.joinToString("") { it.first }.let { surface ->
        ReadingWord(surface, surface, ruby.joinToString("") { it.second ?: it.first }, kind, id, emptyList(), ruby.map { Ruby(it.first, it.second) })
    }

    /** The app's gothic for every font, so widths are the reader's. */
    @Composable
    private fun Gothic(content: @Composable () -> Unit) {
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
        CompositionLocalProvider(LocalFontFamilyResolver provides resolver) { JStudyTheme(ThemeMode.LIGHT) { content() } }
    }

    private val sp get() = RuntimeEnvironment.getApplication().resources.displayMetrics.scaledDensity

    private fun bounds(text: String): Rect = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun `a note's Japanese sits in its English like a word, its comma beside it`() {
        // The Front Desk, chapter 2: "It's in お客様, a guest, too." きゃくさま is wider than 客様.
        val reading = StoryReading(
            story = SavedStory(1, "s", "S", ""), paragraphs = emptyList(), words = emptyMap(), statuses = emptyMap(),
            noteRuns = listOf(listOf(word(1, WordKind.WORD, "お" to null, "客様" to "きゃくさま"))),
        )
        val note = listOf(LessonPiece.English("It's in "), LessonPiece.Japanese("お客様", 0), LessonPiece.English(", a guest, too."))
        compose.setContent { Gothic { Box(Modifier.size(360.dp, 300.dp)) { NoteCard(listOf(note), reading, FontFamily.Default) } } }
        val o = bounds("お")
        val guest = bounds("客様")
        val comma = bounds(", ")
        // 16 sp text: the reading used to leave 9 sp on each side. It now takes half of お and runs over the English,
        // so about 1 sp is left before it and none after (a text's box is a pixel or so wider than its letters).
        assertTrue("お to 客様: ${(guest.left - o.right) / sp} sp", guest.left - o.right <= 2.5f * sp)
        assertTrue("客様 to its comma: ${(comma.left - guest.right) / sp} sp", comma.left - guest.right <= 1.5f * sp)
        // The reading stays centred over its kanji.
        assertEquals((guest.left + guest.right) / 2, bounds("きゃくさま").let { (it.left + it.right) / 2 }, 1.5f)
    }

    private val hasAnyText = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }
    private val SemanticsNode.said get() = config[SemanticsProperties.Text].joinToString("") { it.text }

    @Test
    fun `じゅう over 中 doesn't push it away from 一日 when 一日's reading is hidden`() {
        // The Front Desk, chapter 6: 一日中、 with 一日 known well (no furigana) and 中 still new.
        val paragraph = listOf(
            word(1, WordKind.WORD, "一日" to "いちにち"),
            word(2, WordKind.WORD, "中" to "じゅう"),
            word(null, WordKind.PUNCTUATION, "、" to null),
            word(3, WordKind.WORD, "ずっと" to null),
        )
        val known = WordStatus(CardState.REVIEW, suspended = false, mastery = 90)
        val reading = StoryReading(
            story = SavedStory(1, "ch6", "By the river", ""), paragraphs = listOf(paragraph),
            words = emptyMap(), statuses = mapOf(1L to known, 3L to known),
        )
        compose.setContent {
            Gothic {
                Box(Modifier.size(360.dp, 500.dp)) {
                    HorizontalStory(
                        reading = reading, size = 22f, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                        onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                        startPage = 0, onPageShown = { _, _, _ -> },
                    )
                }
            }
        }
        // Each word is said by its reading.
        val words = compose.onAllNodes(hasAnyText).fetchSemanticsNodes().filter { it.said.startsWith("いちにち") || it.said.startsWith("じゅう") }
        val day = words.single { it.said.startsWith("いちにち") }.boundsInRoot
        val middle = words.single { it.said.startsWith("じゅう") }.boundsInRoot
        // 中 takes about a kanji's width, as 一日 takes two: じゅう overhangs 日 and 、 rather than add space.
        // It used to take 4 sp more, all of it between 一日 and 中.
        assertTrue("中 is ${middle.width / sp} sp, 一日 ${day.width / sp}", middle.width <= day.width / 2 + sp)
        assertEquals(day.right, middle.left, 0.5f)
    }

    @Test
    fun `a reading runs at most a quarter of a character over a kanji whose reading is hidden`() {
        // 一日 known (no furigana), then a kanji with a reading 60 sp wide over its 22: 19 sp spare a side.
        val paragraph = listOf(word(1, WordKind.WORD, "一日" to "いちにち"), word(2, WordKind.WORD, "長" to "ちょうちょう"))
        val known = WordStatus(CardState.REVIEW, suspended = false, mastery = 90)
        val reading = StoryReading(
            story = SavedStory(1, "c", "C", ""), paragraphs = listOf(paragraph),
            words = emptyMap(), statuses = mapOf(1L to known),
        )
        compose.setContent {
            Gothic {
                Box(Modifier.size(360.dp, 500.dp)) {
                    HorizontalStory(
                        reading = reading, size = 22f, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                        onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                        startPage = 0, onPageShown = { _, _, _ -> },
                    )
                }
            }
        }
        val words = compose.onAllNodes(hasAnyText).fetchSemanticsNodes()
        val day = words.single { it.said.startsWith("いちにち") }.boundsInRoot
        val long = words.single { it.said.startsWith("ちょうちょう") }.boundsInRoot
        // A quarter of a character (5.5 sp) goes over 日, the rest is room before the kanji: about 55 sp wide,
        // where half a character over 日 would make it 49 and none 60 (each a sp or so more, as a text's box is).
        assertTrue("長 is ${long.width / sp} sp", long.width / sp in 53f..59f)
        assertEquals(day.right, long.left, 0.5f)
    }

    @Test
    fun `a word and its reading are drawn as wide as the reader measures them, so a full line stays on the page`() {
        // Words were measured without the reader's letter spacing (#1263), so a full line was drawn up to about 9 dp wider than it was broken for.
        val paragraph = listOf(
            word(1, WordKind.WORD, "私" to "わたし"), word(null, WordKind.GRAMMAR, "は" to null), word(null, WordKind.PUNCTUATION, "、" to null),
            word(2, WordKind.WORD, "あっち" to null), word(3, WordKind.WORD, "食べ" to "たべ", "ました" to null), word(null, WordKind.PUNCTUATION, "。" to null),
        )
        val reading = StoryReading(story = SavedStory(1, "c", "C", ""), paragraphs = listOf(paragraph), words = emptyMap(), statuses = emptyMap())
        var measured: (String, Float) -> Int = { _, _ -> 0 }
        compose.setContent {
            Gothic {
                val measurer = rememberTextMeasurer()
                measured = { text, size -> measurer.measure(text, storyText(size.sp, FontFamily.Default), softWrap = false).size.width }
                Box(Modifier.size(360.dp, 500.dp)) {
                    HorizontalStory(
                        reading = reading, size = 22f, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                        onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                        startPage = 0, onPageShown = { _, _, _ -> },
                    )
                }
            }
        }
        for ((text, size) in listOf("私" to 22f, "は" to 22f, "あっち" to 22f, "食べ" to 22f, "ました" to 22f, "わたし" to 22f * RUBY_RATIO, "たべ" to 22f * RUBY_RATIO)) {
            val drawn = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single { it.config.getOrNull(SemanticsActions.OnClick) == null }.size.width
            assertEquals("$text drawn $drawn px, measured ${measured(text, size)}", measured(text, size), drawn)
        }
    }

    @Test
    fun `a line full of words ends inside the page`() {
        // One-kana words break anywhere, so each line is as full as its measured widths let it be. Measured without
        // the letter spacing they're drawn with (#1263), 14 fit a line at 22 sp and the 14th was drawn past the edge.
        story(List(42) { word(it.toLong(), WordKind.WORD, "あ" to null) }, known = emptySet())
        val edge = (360.dp - PAGE_PADDING_H).value * RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val drawn = compose.onAllNodesWithText("あ", useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.config.getOrNull(SemanticsActions.OnClick) == null }.map { it.boundsInRoot }
        val lines = drawn.groupBy { it.bottom }.values.map { line -> line.maxOf { it.right } }
        assertTrue("${lines.size} lines", lines.size >= 3)
        assertTrue("lines end ${lines.map { it - edge }} px from the page's edge", lines.all { it <= edge })
    }

    private fun story(paragraph: List<ReadingWord>, known: Set<Long>, speaker: List<ReadingWord>? = null) {
        val status = WordStatus(CardState.REVIEW, suspended = false, mastery = 90)
        val name = speaker?.joinToString("") { it.surface }
        val reading = StoryReading(
            story = SavedStory(1, "c", "C", ""), paragraphs = listOf(paragraph),
            speakers = listOf(name), words = emptyMap(), statuses = known.associateWith { status },
            labels = listOf(speaker),
        )
        compose.setContent {
            Gothic {
                Box(Modifier.size(360.dp, 500.dp)) {
                    HorizontalStory(
                        reading = reading, size = 22f, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null, follow = null,
                        onTap = { _, _ -> }, onHold = { _, _ -> }, openNote = null, onNote = {}, onBlank = {}, onFinish = {},
                        startPage = 0, onPageShown = { _, _, _ -> },
                    )
                }
            }
        }
    }

    private fun said(start: String) = compose.onAllNodes(hasAnyText).fetchSemanticsNodes().let { nodes ->
        nodes.singleOrNull { start in it.said } ?: error("No word said $start in ${nodes.map { it.said }}")
    }.boundsInRoot

    /** A reading as drawn, not the word said by it. */
    private fun ruby(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
        .single { it.config.getOrNull(SemanticsActions.OnClick) == null }.boundsInRoot

    @Test
    fun `じゅっ over 十 runs on into ぷん over 分 rather than push 分 away`() {
        // The First Bus 1: 五十分の, read a piece at a time, 五 known (no furigana), 十 read じゅっ and 分 ぷん.
        story(
            listOf(
                word(1, WordKind.WORD, "五" to "ご"),
                word(2, WordKind.WORD, "十" to "じゅっ"),
                word(3, WordKind.WORD, "分" to "ぷん"),
                word(null, WordKind.GRAMMAR, "の" to null),
            ),
            known = setOf(1L),
        )
        val five = said("ご")
        val ten = said("じゅっ")
        val minute = said("ぷん")
        // 十 is as wide as 五, with 分 right after it; it used to take 4 sp more, all of it before 分.
        assertTrue("十 is ${ten.width / sp} sp, 五 ${five.width / sp}", ten.width <= five.width + 0.5f * sp)
        assertEquals(ten.right, minute.left, 0.5f)
        // ぷん moves right to make room, and the two readings don't overlap.
        val ju = ruby("じゅっ")
        val pun = ruby("ぷん")
        assertTrue("ぷん starts ${(pun.left - minute.left) / sp} sp into 分", pun.left > minute.left + sp)
        // A text's box is a sp or so wider than its letters (the theme's letter spacing), so the boxes may touch.
        assertTrue("じゅっ ends ${(ju.right - pun.left) / sp} sp past ぷん's start", ju.right <= pun.left + sp)
    }

    @Test
    fun `じゅうがつ over 十月 runs over the room はつか leaves over 二十日`() {
        // Dad's First Race 1: 『十月二十日。』, both words new.
        story(
            listOf(
                word(null, WordKind.PUNCTUATION, "『" to null),
                word(1, WordKind.WORD, "十月" to "じゅうがつ"),
                word(2, WordKind.WORD, "二十日" to "はつか"),
                word(null, WordKind.PUNCTUATION, "。" to null),
            ),
            known = emptySet(),
        )
        val month = said("じゅうがつ")
        val twentieth = said("はつか")
        // 十月 takes its two characters' width, as 二十日 takes three; it used to leave 3 sp before 二.
        assertTrue("十月 is ${month.width / sp} sp, 二十日 ${twentieth.width / sp}", month.width <= twentieth.width * 2 / 3 + 0.5f * sp)
        assertEquals(month.right, twentieth.left, 0.5f)
        // はつか stays centred over 二十日.
        assertEquals((twentieth.left + twentieth.right) / 2, ruby("はつか").let { (it.left + it.right) / 2 }, 1.5f)
    }

    @Test
    fun `a name set above its quote, on a line of its own, is drawn with the quote under it`() {
        // A name over three eighths of the line has its quote under it (#1184): its line has no words.
        val name = listOf(word(null, WordKind.NAME, "モモのおばあちゃんのともだち" to null))
        story(listOf(word(null, WordKind.PUNCTUATION, "「" to null), word(1, WordKind.WORD, "十月" to "じゅうがつ"), word(null, WordKind.PUNCTUATION, "」" to null)), emptySet(), name)
        val label = compose.onAllNodesWithText("モモのおばあちゃんのともだち", useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val month = said("じゅうがつ")
        // On the line under the name (its reading reaching up beside it).
        assertTrue("十月 at ${month.top}, its name at ${label.top}", month.top > label.top + 2 * sp)
    }
}
