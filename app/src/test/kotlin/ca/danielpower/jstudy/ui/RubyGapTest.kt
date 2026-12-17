package ca.danielpower.jstudy.ui

import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.danielpower.jstudy.core.CardState
import ca.danielpower.jstudy.core.GrammarTopic
import ca.danielpower.jstudy.core.LessonPiece
import ca.danielpower.jstudy.core.Lessons
import ca.danielpower.jstudy.core.PathStory
import ca.danielpower.jstudy.core.ReadingWord
import ca.danielpower.jstudy.core.Ruby
import ca.danielpower.jstudy.core.RubyPiece
import ca.danielpower.jstudy.core.SavedStory
import ca.danielpower.jstudy.core.WordKind
import ca.danielpower.jstudy.data.ReaderStyle
import ca.danielpower.jstudy.data.RecentItem
import ca.danielpower.jstudy.data.StoryReading
import ca.danielpower.jstudy.data.Word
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
                        startPage = 0, onPageShown = { _, _, _, _, _ -> },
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
                        startPage = 0, onPageShown = { _, _, _, _, _ -> },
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
                        startPage = 0, onPageShown = { _, _, _, _, _ -> },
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

    private fun story(paragraph: List<ReadingWord>, known: Set<Long>, speaker: List<ReadingWord>? = null, unread: Set<String> = emptySet()) {
        val status = WordStatus(CardState.REVIEW, suspended = false, mastery = 90)
        val name = speaker?.joinToString("") { it.surface }
        val reading = StoryReading(
            story = SavedStory(1, "c", "C", ""), paragraphs = listOf(paragraph),
            speakers = listOf(name), words = emptyMap(), statuses = known.associateWith { status },
            labels = listOf(speaker), unreadKana = unread,
        )
        compose.setContent {
            Gothic {
                Box(Modifier.size(360.dp, 500.dp)) {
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
    fun `a speaker's name has a short row of its own, with the quote under it from the margin`() {
        val name = listOf(word(null, WordKind.NAME, "モモのおばあちゃんのともだち" to null))
        story(listOf(word(null, WordKind.PUNCTUATION, "「" to null), word(1, WordKind.WORD, "十月" to "じゅうがつ"), word(null, WordKind.PUNCTUATION, "」" to null)), emptySet(), name)
        val label = compose.onAllNodesWithText("モモのおばあちゃんのともだち", useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val month = said("じゅうがつ")
        // Under the name, not beside it, though it would fit there.
        assertTrue("十月 at ${month.top}, its name at ${label.top}", month.top > label.top)
        assertTrue("十月 at ${month.left}, its name ${label.left} to ${label.right}", month.left < label.right)
    }

    /** The name's own text as drawn, not the label that says it. */
    private fun name(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().minBy { it.boundsInRoot.height }.boundsInRoot

    @Test
    fun `a speaker's name keeps clear of the furigana of its quote's first words`() {
        // The room: ユキ over 「大きくないよ。」, おお over 大 right under the name; ユキ's キ was drawn through おお (#2165).
        val yuki = listOf(word(null, WordKind.NAME, "ユキ" to null))
        story(
            listOf(word(null, WordKind.PUNCTUATION, "「" to null), word(1, WordKind.WORD, "大" to "おお", "きくない" to null), word(null, WordKind.GRAMMAR, "よ" to null), word(null, WordKind.PUNCTUATION, "。」" to null)),
            emptySet(), yuki,
        )
        val label = name("ユキ")
        val reading = ruby("おお")
        assertTrue("おお is under ユキ: ${reading.left} to ${reading.right}, ユキ ${label.left} to ${label.right}", reading.left < label.right)
        assertTrue("ユキ ends at ${label.bottom}, おお starts at ${reading.top}", label.bottom <= reading.top + 0.5f)
    }

    @Test
    fun `a speaker's name row stays short where nothing under it has a reading`() {
        // 大 known, its furigana hidden: the name sits into the empty top of its quote's line, as #2146 set it.
        val yuki = listOf(word(null, WordKind.NAME, "ユキ" to null))
        story(
            listOf(word(null, WordKind.PUNCTUATION, "「" to null), word(1, WordKind.WORD, "大" to "おお", "きくない" to null), word(null, WordKind.GRAMMAR, "よ" to null), word(null, WordKind.PUNCTUATION, "。」" to null)),
            setOf(1L), yuki,
        )
        // Its line, furigana room and all, starts before the name's own line ends: the row is shorter than the name's line.
        val big = said("おお")
        val label = name("ユキ")
        assertTrue("大's line starts at ${big.top}, ユキ ends at ${label.bottom}", big.top < label.bottom)
    }

    @Test
    fun `a speaker's name keeps clear of romaji over its quote's first kana`() {
        // The room, for a beginner: "i i" over いい ran into アレックス's ッ and ク (#2165). Its own romaji is over the name.
        val alex = listOf(word(null, WordKind.NAME, "アレックス" to null))
        story(
            listOf(word(null, WordKind.PUNCTUATION, "「" to null), word(1, WordKind.WORD, "いい" to null), word(2, WordKind.WORD, "部屋" to "へや"), word(null, WordKind.PUNCTUATION, "！」" to null)),
            setOf(2L), alex, unread = setOf("い", "ア", "レ", "ッ", "ク", "ス"),
        )
        val label = name("アレックス")
        val romaji = compose.onAllNodesWithText("i", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertTrue("no romaji over いい", romaji.isNotEmpty())
        for (i in romaji) {
            assertTrue("i at ${i.left} is under アレックス, ${label.left} to ${label.right}", i.left < label.right)
            assertTrue("アレックス ends at ${label.bottom}, i starts at ${i.top}", label.bottom <= i.top + 0.5f)
        }
    }

    /** Where [text] is drawn: a lesson's flow lays its words out once before breaking lines, and those aren't placed. */
    private fun placed(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }

    /** Each [kanji] node drawn, with the 中 right after it on its line. */
    private fun pairs(kanji: String): List<Pair<Rect, Rect>> {
        val middles = placed("中")
        val words = placed(kanji)
        assertTrue("no $kanji drawn", words.isNotEmpty())
        return words.map { word ->
            word to (middles.filter { it.bottom == word.bottom && it.left >= word.left }.minByOrNull { it.left } ?: error("中 isn't on $kanji's line"))
        }
    }

    /** How far each [kanji] is from the 中 after it, in sp. */
    private fun gaps(kanji: String) = pairs(kanji).map { (word, middle) -> (middle.left - word.right) / sp }

    private val chuuWords = mapOf(
        "仕事中" to listOf(word(1, WordKind.WORD, "仕事" to "しごと"), word(null, WordKind.GRAMMAR, "中" to "ちゅう")),
        "練習中" to listOf(word(2, WordKind.WORD, "練習" to "れんしゅう"), word(null, WordKind.GRAMMAR, "中" to "ちゅう")),
    )

    @Test
    fun `a note's 仕事中 and 練習中 keep 中 by the word before it`() {
        val reading = StoryReading(
            story = SavedStory(1, "s", "S", ""), paragraphs = emptyList(), words = emptyMap(), statuses = emptyMap(),
            noteRuns = listOf(chuuWords.getValue("仕事中"), chuuWords.getValue("練習中")),
        )
        val note = listOf(
            LessonPiece.English("In the middle of it: "), LessonPiece.Japanese("仕事中", 0), LessonPiece.English(", at work; "),
            LessonPiece.Japanese("練習中", 1), LessonPiece.English(", practicing."),
        )
        compose.setContent { Gothic { Box(Modifier.size(360.dp, 300.dp)) { NoteCard(listOf(note), reading, FontFamily.Default) } } }
        // 16 sp text under 10 sp readings: ちゅう pushed 中 6 sp from 仕事 and 17 from 練習 (#1511). 仕事中 now closes up.
        // れんしゅうちゅう is 85 sp over 50 of kanji, more than a whole character past either end, so 3 sp is left there,
        // where the English either side lets the readings run no further.
        assertTrue("仕事 to 中: ${gaps("仕事")} sp", gaps("仕事").all { it <= 0.5f })
        assertTrue("練習 to 中: ${gaps("練習")} sp", gaps("練習").all { it <= 3.5f })
        // ちゅう stays over 中, moved right by no more than half a character.
        val (_, middle) = pairs("仕事").single()
        val chuu = placed("ちゅう")
            .filter { it.bottom <= middle.top + sp }.maxBy { it.bottom * 10_000 - it.left }
        val moved = ((chuu.left + chuu.right) / 2 - (middle.left + middle.right) / 2) / sp
        assertTrue("ちゅう's centre is $moved sp right of 中's", moved in -1f..8.5f)
    }

    @Test
    fun `the ～中 lesson's summary draws 仕事中 and 練習中 with no gap between the word and 中`() = summary(known = false)

    @Test
    fun `the ～中 lesson's summary keeps 中 by 仕事 and 練習 when they're known and show no furigana`() = summary(known = true)

    private fun summary(known: Boolean, text: String = "仕事中 or 練習中.", width: Int = 360, check: (MutableState<Float>) -> Unit) {
        val scale = mutableStateOf(1f)
        // Short enough that neither word wraps from its 中 at text size 2.0, in a 360 dp phone.
        val topic = GrammarTopic(
            "chuu", "～中", "In the middle of", listOf("chuu"), text,
            PathStory("grammar/chuu", "～中", "", emptyList()),
        )
        val reading = StoryReading(
            story = SavedStory(1, "grammar/chuu", "～中", "", emptyList()), paragraphs = emptyList(), words = emptyMap(),
            statuses = if (known) listOf(1L, 2L).associateWith { WordStatus(CardState.REVIEW, suspended = false, mastery = 90) } else emptyMap(),
            lesson = topic, extra = Lessons.runs(topic).map { chuuWords.getValue(it) },
        )
        compose.setContent {
            Gothic {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                    Box(Modifier.size(width.dp, 740.dp)) { LessonPage(
                        state = Screen.StoryReader(reading, ReaderStyle(), tildeSeen = true), topic = topic, size = 22f, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null,
                        onTap = {}, onHold = {}, onBlank = {}, onRead = {}, onPlayLine = {},
                    ) }
                }
            }
        }
        check(scale)
    }

    private fun summary(known: Boolean) = summary(known, check = { scale ->
        // At text size 1.0 and 2.0 (where the lesson's Japanese stops growing at 1.3): ちゅう pushed 中 about 7 sp from
        // 仕事 and 12 from 練習 (#1511), as its readings are the reader's size over smaller text.
        for (size in listOf(1f, 2f)) {
            scale.value = size
            compose.waitForIdle()
            assertTrue("at $size, 仕事 to 中: ${gaps("仕事")} sp", gaps("仕事").all { it <= 0.5f })
            assertTrue("at $size, 練習 to 中: ${gaps("練習")} sp", gaps("練習").all { it <= 0.5f })
        }
    })

    @Test
    @Config(qualifiers = "w411dp-h914dp-xxhdpi")
    fun `the ～中 lesson's own summary keeps 練習中 and 仕事中 whole at every reader text size`() = ownSummary()

    @Test
    fun `the ～中 lesson's own summary keeps 練習中 and 仕事中 whole on a narrower phone`() = ownSummary()

    /**
     * The ～中 lesson's summary on this phone, for a learner new to 仕事 and 練習, one who knows both and one who knows
     * only 仕事 (#1692's screenshot), at each of the reader's text sizes and the phone's 1.0, 1.3 and 2.0. A lesson's
     * readings are the reader's size over smaller prose, so at the default 26 れんしゅう and ちゅう pushed 中 up to 19 sp
     * from 練習, and at 34 up to 46 sp (仕事 to 中 up to 17), where 練習中 starts a line or the English is narrow.
     * Each word stays with its 中 where they share a line, no two readings run into each other, and none leaves the column.
     */
    private fun ownSummary() {
        val scale = mutableStateOf(1f)
        val known = mutableStateOf(emptySet<Long>())
        val reader = mutableStateOf(26f)
        val topic = GrammarTopic(
            "chuu", "～中", "In the middle of", listOf("chuu"),
            "～中 after a noun says you're in the middle of it: 仕事中, at work; 練習中, practicing.",
            PathStory("grammar/chuu", "～中", "", emptyList()),
        )
        compose.setContent {
            val reading = StoryReading(
                story = SavedStory(1, "grammar/chuu", "～中", "", emptyList()), paragraphs = emptyList(), words = emptyMap(),
                statuses = known.value.associateWith { WordStatus(CardState.REVIEW, suspended = false, mastery = 90) },
                lesson = topic, extra = Lessons.runs(topic).map { chuuWords.getValue(it) },
            )
            Gothic {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                    LessonPage(
                        state = Screen.StoryReader(reading, ReaderStyle(), tildeSeen = true), topic = topic, size = reader.value, family = FontFamily.Default,
                        selected = null, lit = emptySet(), washed = emptySet(), spoken = null,
                        onTap = {}, onHold = {}, onBlank = {}, onRead = {}, onPlayLine = {},
                    )
                }
            }
        }
        val metrics = RuntimeEnvironment.getApplication().resources.displayMetrics
        val column = (24 * metrics.density)..(metrics.widthPixels - 24 * metrics.density)
        for (learner in listOf(emptySet(), setOf(1L, 2L), setOf(1L))) for (text in ReaderStyle.SIZES) for (size in listOf(1f, 1.3f, 2f)) {
            known.value = learner
            reader.value = text.toFloat()
            scale.value = size
            compose.waitForIdle()
            val at = "knowing $learner, at $text and $size"
            for (kanji in listOf("仕事", "練習")) {
                // A line may still break between a word and its 中, as a story's may.
                val middles = placed("中")
                for (word in placed(kanji)) {
                    val middle = middles.filter { it.bottom == word.bottom && it.left >= word.left }.minByOrNull { it.left } ?: continue
                    val gap = (middle.left - word.right) / sp
                    assertTrue("$at, $kanji to 中: $gap sp", gap <= 0.5f)
                }
            }
            val readings = listOf("しごと", "れんしゅう", "ちゅう").flatMap { reading -> placed(reading).filter { it.width > 0 }.map { reading to it } }
            for ((reading, r) in readings) {
                assertTrue("$at, $reading spans ${r.left / sp}..${r.right / sp} sp, the column ${column.start / sp}..${column.endInclusive / sp}", r.left >= column.start - 1 && r.right <= column.endInclusive + 1)
            }
            // A text's box is a sp or so wider than its letters, so neighbours may touch.
            for (row in readings.groupBy { it.second.bottom }.values) {
                for ((a, b) in row.sortedBy { it.second.left }.zipWithNext()) {
                    assertTrue("$at, ${a.first} runs ${(a.second.right - b.second.left) / sp} sp over ${b.first}", a.second.right <= b.second.left + sp)
                }
            }
        }
    }

    @Test
    fun `a summary's 練習中 keeps its readings inside the column where it starts or ends a line`() = summary(
        known = false, width = 280,
        // English of every length between, so 練習中 falls at the start and the end of lines.
        text = (0..14).joinToString(" ") { "練習中 " + "abcdefghijklmnop".take(it) } + ".",
        check = { scale ->
            val column = RuntimeEnvironment.getApplication().resources.displayMetrics.density.let { (24 * it)..((280 - 24) * it) }
            var starts = 0
            var ends = 0
            for (size in listOf(1f, 1.3f, 2f)) {
                scale.value = size
                compose.waitForIdle()
                val all = compose.onAllNodes(hasAnyText, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }.map { it.boundsInRoot }.filter { it.width > 0 }
                // Lines scrolled out of the page have no bounds.
                val drawn = { text: String -> placed(text).filter { it.width > 0 } }
                for (word in drawn("練習")) if (all.none { it.bottom == word.bottom && it.left < word.left - 1 }) starts++
                for (middle in drawn("中")) if (all.none { it.bottom == middle.bottom && it.left > middle.left + 1 }) ends++
                for (reading in listOf("れんしゅう", "ちゅう")) {
                    for (r in drawn(reading)) {
                        assertTrue("at $size, $reading spans ${r.left / sp}..${r.right / sp} sp, the column ${column.start / sp}..${column.endInclusive / sp}", r.left >= column.start - 1 && r.right <= column.endInclusive + 1)
                    }
                }
            }
            assertTrue("練習中 starts $starts lines and ends $ends", starts > 0 && ends > 0)
        },
    )

    @Test
    fun `two runs across a little English share it rather than draw their readings over each other`() = sharing(360)

    @Test
    fun `two runs across a little English share it in a narrower column too`() = sharing(300)

    private fun sharing(width: Int) {
        summary(
            known = false, width = width,
            text = "仕事中 or 練習中, 練習中 a 仕事中; 仕事中, 練習中 x 練習中 and 仕事中 b 練習中.",
            check = { scale ->
                val column = RuntimeEnvironment.getApplication().resources.displayMetrics.density.let { (24 * it)..((width - 24) * it) }
                for (size in listOf(1f, 1.3f, 2f)) {
                    scale.value = size
                    compose.waitForIdle()
                    val readings = listOf("しごと", "れんしゅう", "ちゅう").flatMap { text ->
                        placed(text).filter { it.width > 0 }.map { text to it }
                    }
                    for ((text, r) in readings) {
                        assertTrue("at $size in $width dp, $text spans ${r.left / sp}..${r.right / sp} sp, the column ${column.start / sp}..${column.endInclusive / sp}", r.left >= column.start - 1 && r.right <= column.endInclusive + 1)
                    }
                    // A text's box is a sp or so wider than its letters, so neighbours may touch.
                    for (row in readings.groupBy { it.second.bottom }.values) {
                        for ((a, b) in row.sortedBy { it.second.left }.zipWithNext()) {
                            assertTrue("at $size in $width dp, ${a.first} runs ${(a.second.right - b.second.left) / sp} sp over ${b.first}", a.second.right <= b.second.left + sp)
                        }
                    }
                }
            },
        )
    }

    private fun recent(title: String, vararg pieces: Pair<String, String?>) = RecentItem.NewWord(
        Word(1, title, title, false, null, 5, emptyList()), title, pieces.map { RubyPiece(it.first, it.second) }, furigana = true,
    )

    /** Home's Recent chip for [word] in [width] dp, then [check] with the text size to change. */
    private fun chip(word: RecentItem.NewWord, width: Int = 328, check: (MutableState<Float>) -> Unit) {
        val scale = mutableStateOf(1f)
        compose.setContent {
            Gothic {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.value)) {
                    Box(Modifier.size(width.dp, 600.dp)) {
                        Chip(word.title, "Word", Color.Black, Color.Black, word = word, modifier = Modifier.testTag("chip")) {}
                    }
                }
            }
        }
        check(scale)
    }

    private fun joined(word: RecentItem.NewWord) = chip(word) { scale ->
        for (size in listOf(1f, 2f)) {
            scale.value = size
            compose.waitForIdle()
            val chip = compose.onNodeWithTag("chip").fetchSemanticsNode().boundsInRoot
            for ((a, b) in word.pieces.zipWithNext()) {
                // At 14 sp a reading used to leave 3 sp or more here; a text's box is a sp or so wider than its letters.
                val gap = (bounds(b.base).left - bounds(a.base).right) / sp / size
                assertTrue("at $size, ${a.base} to ${b.base}: $gap sp", gap <= 1.5f)
            }
            for (reading in word.pieces.mapNotNull { it.ruby }) {
                val r = bounds(reading)
                assertTrue("at $size, $reading spans ${r.left}..${r.right}, its chip ${chip.left}..${chip.right}", r.left >= chip.left && r.right <= chip.right)
            }
        }
    }

    @Test
    fun `a Recent chip keeps 早く together under はや`() = joined(recent("早く", "早" to "はや", "く" to null))

    @Test
    fun `a Recent chip keeps 初めて together under はじ`() = joined(recent("初めて", "初" to "はじ", "めて" to null))

    @Test
    fun `a Recent chip keeps 思い出す together under おも`() =
        joined(recent("思い出す", "思" to "おも", "い" to null, "出" to "だ", "す" to null))

    @Test
    fun `a Recent chip keeps 一緒に together under いっしょ`() = joined(recent("一緒に", "一緒" to "いっしょ", "に" to null))

    @Test
    fun `a Recent word too long for its chip wraps between pieces`() =
        chip(recent("思い出す", "思" to "おも", "い" to null, "出" to "だ", "す" to null), width = 80) { scale ->
            scale.value = 2f
            compose.waitForIdle()
            val chip = compose.onNodeWithTag("chip").fetchSemanticsNode().boundsInRoot
            assertTrue("す is under 思", bounds("す").top >= bounds("思").bottom)
            for (text in listOf("思", "い", "出", "す")) {
                assertTrue("$text is inside its chip", bounds(text).left >= chip.left && bounds(text).right <= chip.right)
            }
        }
}
